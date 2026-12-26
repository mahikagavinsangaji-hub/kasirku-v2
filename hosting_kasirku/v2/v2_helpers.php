<?php
/**
 * Kasir KU API v2 — Helper Keamanan, Queue FIFO Atomik, Signed QR, Idempotency & Audit Log
 */

declare(strict_types=1);

function kasirku_v2_uuid(string $prefix = 'id'): string
{
    return $prefix . '_' . bin2hex(random_bytes(10));
}

function kasirku_v2_client_ip(): string
{
    $ip = trim((string)($_SERVER['REMOTE_ADDR'] ?? ''));
    return substr($ip, 0, 64);
}

function kasirku_v2_qr_secret(array $config): string
{
    $explicit = trim((string)($config['qr_signing_secret'] ?? ''));
    if ($explicit !== '' && !kasirku_is_placeholder_value($explicit)) {
        return $explicit;
    }
    $jwt = trim((string)($config['jwt_secret'] ?? ''));
    if ($jwt !== '' && !kasirku_is_placeholder_value($jwt)) {
        return hash_hmac('sha256', 'kasirku-qr-table-v2', $jwt);
    }
    throw new RuntimeException('Konfigurasi jwt_secret/qr_signing_secret belum diisi di config.local.php.');
}

function kasirku_v2_sign_table_token(string $storeId, string $tableCode, int $tokenVersion, array $config): string
{
    $payload = $storeId . '|' . strtoupper($tableCode) . '|' . $tokenVersion;
    return hash_hmac('sha256', $payload, kasirku_v2_qr_secret($config));
}

function kasirku_v2_verify_table_signature(
    string $storeId,
    string $tableCode,
    int $tokenVersion,
    string $providedSig,
    array $config
): bool {
    if ($providedSig === '' || strlen($providedSig) < 32) {
        return false;
    }
    $expected = kasirku_v2_sign_table_token($storeId, $tableCode, $tokenVersion, $config);
    return hash_equals($expected, strtolower(trim($providedSig)));
}

function kasirku_v2_build_table_qr_url(
    string $storeId,
    string $tableCode,
    int $tokenVersion,
    array $config
): string {
    $baseUrl = rtrim((string)($config['base_url'] ?? 'https://mahika.mitraweb.it/kasirku'), '/');
    $sig = kasirku_v2_sign_table_token($storeId, $tableCode, $tokenVersion, $config);
    $query = http_build_query([
        'outlet' => $storeId,
        'table' => strtoupper($tableCode),
        'v' => $tokenVersion,
        'sig' => $sig,
    ]);
    return $baseUrl . '/order?' . $query;
}

function kasirku_v2_flag_enabled(PDO $pdo, string $storeId, string $flagKey, bool $default = true): bool
{
    try {
        $stmt = $pdo->prepare(
            'SELECT is_enabled FROM feature_flags WHERE store_id = ? AND flag_key = ? LIMIT 1'
        );
        $stmt->execute([$storeId, $flagKey]);
        $val = $stmt->fetchColumn();
        if ($val === false) {
            return $default;
        }
        return ((int)$val) === 1;
    } catch (Throwable $ignore) {
        return $default;
    }
}

function kasirku_v2_audit(
    PDO $pdo,
    string $storeId,
    string $actorUserId,
    string $actorRole,
    string $entityType,
    string $entityId,
    string $action,
    string $reason,
    array $before = [],
    array $after = []
): void {
    try {
        $stmt = $pdo->prepare(
            'INSERT INTO audit_logs_v2
                (id, store_id, actor_user_id, actor_role, entity_type, entity_id, action, reason, before_json, after_json, ip_addr, created_at_ms)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
        );
        $stmt->execute([
            kasirku_v2_uuid('aud'),
            $storeId,
            substr($actorUserId, 0, 64),
            substr($actorRole, 0, 32),
            substr($entityType, 0, 48),
            substr($entityId, 0, 64),
            substr($action, 0, 64),
            substr(trim($reason), 0, 255),
            (string)json_encode($before, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES),
            (string)json_encode($after, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES),
            kasirku_v2_client_ip(),
            kasirku_now_ms(),
        ]);
    } catch (Throwable $e) {
        error_log('[kasirku][v2][audit] ' . $e->getMessage());
    }
}

function kasirku_v2_emit_event(
    PDO $pdo,
    string $storeId,
    string $orderId,
    string $eventType,
    array $payload,
    string $deterministicEventId = ''
): string {
    $eventId = $deterministicEventId !== '' ? substr($deterministicEventId, 0, 64) : kasirku_v2_uuid('evt');
    try {
        $stmt = $pdo->prepare(
            'INSERT IGNORE INTO notification_events
                (event_id, store_id, order_id, event_type, payload_json, created_at_ms)
             VALUES (?, ?, ?, ?, ?, ?)'
        );
        $stmt->execute([
            $eventId,
            $storeId,
            substr($orderId, 0, 64),
            substr($eventType, 0, 40),
            (string)json_encode(array_merge($payload, ['event_id' => $eventId]), JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES),
            kasirku_now_ms(),
        ]);
    } catch (Throwable $e) {
        error_log('[kasirku][v2][event] ' . $e->getMessage());
    }
    return $eventId;
}

/**
 * Ambil nomor antrean harian secara atomik (FIFO ascending, aman dari tabrakan paralel).
 * Wajib dipanggil di dalam PDO transaction.
 */
function kasirku_v2_next_queue(PDO $pdo, string $storeId, string $queueDate): array
{
    $nowMs = kasirku_now_ms();
    $init = $pdo->prepare(
        'INSERT IGNORE INTO queue_counters (store_id, queue_date, last_seq, updated_at_ms) VALUES (?, ?, 0, ?)'
    );
    $init->execute([$storeId, $queueDate, $nowMs]);

    $lock = $pdo->prepare(
        'SELECT last_seq FROM queue_counters WHERE store_id = ? AND queue_date = ? FOR UPDATE'
    );
    $lock->execute([$storeId, $queueDate]);
    $currentSeq = (int)($lock->fetchColumn() ?: 0);
    $nextSeq = $currentSeq + 1;

    $upd = $pdo->prepare(
        'UPDATE queue_counters SET last_seq = ?, updated_at_ms = ? WHERE store_id = ? AND queue_date = ?'
    );
    $upd->execute([$nextSeq, $nowMs, $storeId, $queueDate]);

    $queueCode = 'A-' . str_pad((string)$nextSeq, 3, '0', STR_PAD_LEFT);
    return [
        'queue_date' => $queueDate,
        'queue_seq' => $nextSeq,
        'queue_code' => $queueCode,
    ];
}

function kasirku_v2_idempotency_replay(
    PDO $pdo,
    string $storeId,
    string $endpoint,
    string $idemKey,
    array $body
): void {
    $cleanKey = substr(trim($idemKey), 0, 128);
    if ($cleanKey === '') {
        return;
    }
    $nowMs = kasirku_now_ms();
    $reqHash = hash('sha256', (string)json_encode($body, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES));

    $stmt = $pdo->prepare(
        'SELECT request_hash, response_code, response_json, expires_at_ms
         FROM idempotency_keys
         WHERE store_id = ? AND idem_key = ? AND endpoint = ?
         LIMIT 1'
    );
    $stmt->execute([$storeId, $cleanKey, $endpoint]);
    $row = $stmt->fetch(PDO::FETCH_ASSOC);
    if (!$row || (int)$row['expires_at_ms'] < $nowMs) {
        return;
    }
    if (!hash_equals((string)$row['request_hash'], $reqHash)) {
        kasirku_error('Idempotency-Key sudah dipakai dengan isi permintaan berbeda.', 409, 'IDEMPOTENCY_CONFLICT');
    }
    $decoded = json_decode((string)$row['response_json'], true);
    if (is_array($decoded)) {
        $decoded['idempotent_replay'] = true;
        kasirku_json_response($decoded, max(200, (int)$row['response_code']));
    }
}

function kasirku_v2_idempotency_save(
    PDO $pdo,
    string $storeId,
    string $endpoint,
    string $idemKey,
    array $body,
    int $statusCode,
    array $response
): void {
    $cleanKey = substr(trim($idemKey), 0, 128);
    if ($cleanKey === '') {
        return;
    }
    try {
        $reqHash = hash('sha256', (string)json_encode($body, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES));
        $expiresAt = kasirku_now_ms() + (24 * 60 * 60 * 1000);
        $stmt = $pdo->prepare(
            'REPLACE INTO idempotency_keys
                (store_id, idem_key, endpoint, request_hash, response_code, response_json, expires_at_ms)
             VALUES (?, ?, ?, ?, ?, ?, ?)'
        );
        $stmt->execute([
            $storeId,
            $cleanKey,
            substr($endpoint, 0, 120),
            $reqHash,
            $statusCode,
            (string)json_encode($response, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES),
            $expiresAt,
        ]);
    } catch (Throwable $e) {
        error_log('[kasirku][v2][idempotency] ' . $e->getMessage());
    }
}

function kasirku_v2_allowed_transitions(string $paymentMethod): array
{
    $isCash = strtoupper($paymentMethod) === 'TUNAI';
    if ($isCash) {
        return [
            'MENUNGGU_VALIDASI' => ['DIPROSES', 'DITOLAK', 'DIBATALKAN'],
            'DIPROSES' => ['SIAP_DIAMBIL', 'SELESAI', 'DIBATALKAN'],
            'SIAP_DIAMBIL' => ['SELESAI', 'DIBATALKAN'],
            'SELESAI' => [],
            'DITOLAK' => [],
            'DIBATALKAN' => [],
        ];
    }
    return [
        'MENUNGGU_VALIDASI' => ['MENUNGGU_UPLOAD_BUKTI', 'DIPROSES', 'DITOLAK', 'DIBATALKAN'],
        'MENUNGGU_UPLOAD_BUKTI' => ['MENUNGGU_VALIDASI_BAYAR', 'DIBATALKAN'],
        'MENUNGGU_VALIDASI_BAYAR' => ['DIPROSES', 'MENUNGGU_UPLOAD_BUKTI', 'DITOLAK', 'DIBATALKAN'],
        'DIPROSES' => ['SIAP_DIAMBIL', 'SELESAI', 'DIBATALKAN'],
        'SIAP_DIAMBIL' => ['SELESAI', 'DIBATALKAN'],
        'SELESAI' => [],
        'DITOLAK' => [],
        'DIBATALKAN' => [],
    ];
}

function kasirku_v2_private_proofs_dir(): string
{
    $root = dirname(__DIR__) . '/uploads_private';
    if (!is_dir($root) && !mkdir($root, 0750, true) && !is_dir($root)) {
        throw new RuntimeException('Gagal membuat direktori penyimpanan privat bukti bayar.');
    }
    $htaccess = $root . '/.htaccess';
    if (!file_exists($htaccess)) {
        @file_put_contents($htaccess, "Order allow,deny\nDeny from all\n<IfModule mod_authz_core.c>\nRequire all denied\n</IfModule>\n");
    }
    $proofsDir = $root . '/payment_proofs';
    if (!is_dir($proofsDir) && !mkdir($proofsDir, 0750, true) && !is_dir($proofsDir)) {
        throw new RuntimeException('Gagal membuat subfolder bukti pembayaran.');
    }
    return $proofsDir;
}

function kasirku_v2_resolve_private_proof_path(string $storageKey): ?string
{
    $key = trim($storageKey);
    if (
        $key === '' ||
        str_contains($key, '\\') ||
        str_contains($key, '..') ||
        str_starts_with($key, '/') ||
        !preg_match('#^(?:\d{4}-\d{2}/)?proof_[A-Za-z0-9_.-]+$#', $key)
    ) {
        return null;
    }
    $baseDir = realpath(kasirku_v2_private_proofs_dir());
    if ($baseDir === false) {
        return null;
    }
    $candidate = $baseDir . DIRECTORY_SEPARATOR . str_replace('/', DIRECTORY_SEPARATOR, $key);
    $fullPath = realpath($candidate);
    if ($fullPath === false || !is_file($fullPath) || !str_starts_with($fullPath, $baseDir . DIRECTORY_SEPARATOR)) {
        return null;
    }
    return $fullPath;
}

function kasirku_v2_apply_exif_orientation(mixed $image, string $tmpPath, string $mime): mixed
{
    if ($mime !== 'image/jpeg' || !function_exists('exif_read_data') || !function_exists('imagerotate')) {
        return $image;
    }
    $exif = @exif_read_data($tmpPath);
    $orientation = is_array($exif) ? (int)($exif['Orientation'] ?? 1) : 1;
    $angle = match ($orientation) {
        3 => 180,
        6 => -90,
        8 => 90,
        default => 0,
    };
    if ($angle === 0) {
        return $image;
    }
    $rotated = @imagerotate($image, $angle, 0);
    return $rotated !== false ? $rotated : $image;
}

function kasirku_v2_compress_proof_image(
    string $tmpPath,
    string $sourceMime,
    string $destBaseNoExt,
    int $maxDimension,
    int $quality
): ?array {
    if (!extension_loaded('gd') || !function_exists('imagecreatetruecolor') || !function_exists('imagecopyresampled')) {
        return null;
    }

    $src = match ($sourceMime) {
        'image/jpeg' => function_exists('imagecreatefromjpeg') ? @imagecreatefromjpeg($tmpPath) : false,
        'image/png' => function_exists('imagecreatefrompng') ? @imagecreatefrompng($tmpPath) : false,
        'image/webp' => function_exists('imagecreatefromwebp') ? @imagecreatefromwebp($tmpPath) : false,
        default => false,
    };
    if ($src === false) {
        return null;
    }

    $src = kasirku_v2_apply_exif_orientation($src, $tmpPath, $sourceMime);
    $srcW = imagesx($src);
    $srcH = imagesy($src);
    if ($srcW <= 0 || $srcH <= 0) {
        return null;
    }

    $longest = max($srcW, $srcH);
    if ($longest > $maxDimension) {
        $scale = $maxDimension / $longest;
        $dstW = max(1, (int)round($srcW * $scale));
        $dstH = max(1, (int)round($srcH * $scale));
    } else {
        $dstW = $srcW;
        $dstH = $srcH;
    }

    $canvas = @imagecreatetruecolor($dstW, $dstH);
    if ($canvas === false) {
        return null;
    }

    // Latar putih agar screenshot PNG/WEBP transparan tetap jelas dan lebih hemat ukuran file
    $white = imagecolorallocate($canvas, 255, 255, 255);
    imagefilledrectangle($canvas, 0, 0, $dstW, $dstH, $white);
    imagealphablending($canvas, true);
    imagecopyresampled($canvas, $src, 0, 0, 0, 0, $dstW, $dstH, $srcW, $srcH);

    $useWebp = function_exists('imagewebp');
    $ext = $useWebp ? 'webp' : 'jpg';
    $outMime = $useWebp ? 'image/webp' : 'image/jpeg';
    $destPath = $destBaseNoExt . '.' . $ext;

    $ok = $useWebp
        ? @imagewebp($canvas, $destPath, $quality)
        : (function_exists('imagejpeg') ? @imagejpeg($canvas, $destPath, $quality) : false);

    if (!$ok || !is_file($destPath)) {
        return null;
    }
    $outSize = (int)filesize($destPath);
    if ($outSize <= 0) {
        @unlink($destPath);
        return null;
    }
    @chmod($destPath, 0640);

    return [
        'ext' => $ext,
        'mime' => $outMime,
        'size' => $outSize,
        'path' => $destPath,
    ];
}

function kasirku_v2_save_private_proof(array $file, array $config): array
{
    if (($file['error'] ?? UPLOAD_ERR_NO_FILE) !== UPLOAD_ERR_OK) {
        kasirku_error('Upload bukti pembayaran gagal.', 400, 'UPLOAD_ERROR');
    }
    $maxBytes = min((int)($config['max_upload_bytes'] ?? (5 * 1024 * 1024)), 5 * 1024 * 1024);
    $originalSize = (int)($file['size'] ?? 0);
    if ($originalSize <= 0 || $originalSize > $maxBytes) {
        kasirku_error('Ukuran bukti pembayaran maksimal 5 MB.', 422, 'FILE_TOO_LARGE');
    }
    $tmp = (string)($file['tmp_name'] ?? '');
    if ($tmp === '' || !is_uploaded_file($tmp)) {
        kasirku_error('File unggahan tidak valid.', 422, 'INVALID_UPLOAD');
    }
    $finfo = new finfo(FILEINFO_MIME_TYPE);
    $mime = (string)$finfo->file($tmp);
    $extMap = [
        'image/jpeg' => 'jpg',
        'image/png' => 'png',
        'image/webp' => 'webp',
    ];
    if (!isset($extMap[$mime])) {
        kasirku_error('Bukti bayar harus berupa gambar JPG, PNG, atau WEBP.', 422, 'INVALID_IMAGE_TYPE');
    }
    $imgInfo = @getimagesize($tmp);
    if (!is_array($imgInfo)) {
        kasirku_error('File gambar bukti pembayaran tidak valid atau rusak.', 422, 'CORRUPT_IMAGE');
    }
    $imgW = (int)($imgInfo[0] ?? 0);
    $imgH = (int)($imgInfo[1] ?? 0);
    if ($imgW <= 0 || $imgH <= 0 || $imgW > 6000 || $imgH > 6000 || ($imgW * $imgH) > 25000000) {
        kasirku_error('Dimensi gambar terlalu besar (maksimal 6000 px / 25 MP).', 422, 'IMAGE_DIMENSIONS_TOO_LARGE');
    }

    $dir = kasirku_v2_private_proofs_dir();
    $monthBucket = date('Y-m');
    $bucketDir = $dir . DIRECTORY_SEPARATOR . $monthBucket;
    if (!is_dir($bucketDir) && !mkdir($bucketDir, 0750, true) && !is_dir($bucketDir)) {
        kasirku_error('Gagal menyiapkan folder bulanan bukti bayar.', 500, 'STORAGE_BUCKET_ERROR');
    }
    $realDir = realpath($bucketDir);
    $realRoot = realpath($dir);
    if ($realDir === false || $realRoot === false || !str_starts_with($realDir, $realRoot . DIRECTORY_SEPARATOR)) {
        kasirku_error('Direktori bukti bayar tidak valid.', 500, 'STORAGE_DIR_ERROR');
    }

    $maxDim = max(640, min(2048, (int)($config['payment_proof_max_dimension'] ?? 1280)));
    $quality = max(45, min(90, (int)($config['payment_proof_quality'] ?? 72)));
    $baseName = 'proof_' . date('Ymd_His') . '_' . bin2hex(random_bytes(8));
    $destBase = $realDir . DIRECTORY_SEPARATOR . $baseName;

    $compressed = kasirku_v2_compress_proof_image($tmp, $mime, $destBase, $maxDim, $quality);
    if ($compressed !== null) {
        return [
            'storage_key' => $monthBucket . '/' . $baseName . '.' . $compressed['ext'],
            'mime' => $compressed['mime'],
            'size' => $compressed['size'],
            'original_size' => $originalSize,
            'compressed' => true,
        ];
    }

    // Fallback aman jika ekstensi GD tidak aktif di hosting
    $storageKey = $monthBucket . '/' . $baseName . '.' . $extMap[$mime];
    $destPath = $destBase . '.' . $extMap[$mime];
    if (!move_uploaded_file($tmp, $destPath)) {
        kasirku_error('Gagal menyimpan bukti pembayaran di server.', 500, 'MOVE_UPLOAD_FAILED');
    }
    @chmod($destPath, 0640);
    return [
        'storage_key' => $storageKey,
        'mime' => $mime,
        'size' => $originalSize,
        'original_size' => $originalSize,
        'compressed' => false,
    ];
}

function kasirku_v2_cleanup_old_payment_proofs(PDO $pdo, array $config): array
{
    $retentionDays = max(7, min(3650, (int)($config['payment_proof_retention_days'] ?? 90)));
    $cutoffMs = kasirku_now_ms() - ($retentionDays * 86400 * 1000);
    $deletedFiles = 0;
    $clearedRows = 0;
    $freedBytes = 0;
    $removedDirs = 0;

    $stmt = $pdo->prepare(
        "SELECT store_id, id, proof_storage_key, proof_size
         FROM order_payments
         WHERE proof_storage_key <> ''
           AND review_status IN ('APPROVED', 'REJECTED')
           AND created_at_ms > 0
           AND created_at_ms < ?
         ORDER BY created_at_ms ASC
         LIMIT 200"
    );
    $stmt->execute([$cutoffMs]);
    $rows = $stmt->fetchAll(PDO::FETCH_ASSOC);

    $upd = $pdo->prepare(
        "UPDATE order_payments SET proof_storage_key = '', proof_size = 0 WHERE store_id = ? AND id = ?"
    );

    foreach ($rows as $row) {
        $key = (string)($row['proof_storage_key'] ?? '');
        $path = kasirku_v2_resolve_private_proof_path($key);
        if ($path !== null && is_file($path)) {
            $bytes = (int)(@filesize($path) ?: ($row['proof_size'] ?? 0));
            if (@unlink($path)) {
                $deletedFiles++;
                $freedBytes += max(0, $bytes);
            }
        }
        $upd->execute([(string)$row['store_id'], (string)$row['id']]);
        $clearedRows++;
    }

    // Bersihkan subfolder bulan lama yang sudah kosong
    $rootDir = realpath(kasirku_v2_private_proofs_dir());
    $currentMonth = date('Y-m');
    if ($rootDir !== false) {
        $entries = @scandir($rootDir);
        if (is_array($entries)) {
            foreach ($entries as $entry) {
                if (!preg_match('/^\d{4}-\d{2}$/', $entry) || $entry >= $currentMonth) {
                    continue;
                }
                $subDir = $rootDir . DIRECTORY_SEPARATOR . $entry;
                if (!is_dir($subDir)) {
                    continue;
                }
                $items = @scandir($subDir);
                if (is_array($items) && count(array_diff($items, ['.', '..'])) === 0) {
                    if (@rmdir($subDir)) {
                        $removedDirs++;
                    }
                }
            }
        }
    }

    return [
        'retention_days' => $retentionDays,
        'deleted_files' => $deletedFiles,
        'cleared_rows' => $clearedRows,
        'freed_bytes' => $freedBytes,
        'removed_empty_month_dirs' => $removedDirs,
    ];
}

function kasirku_v2_compute_fee(string $feeType, int $feeValue, int $baseAmount): int
{
    if ($feeValue <= 0 || $baseAmount <= 0) {
        return 0;
    }
    if (strtoupper($feeType) === 'PERCENT') {
        return (int)round($baseAmount * ($feeValue / 100.0));
    }
    return $feeValue;
}

const KASIRKU_V2_PAYMENT_TIMEOUT_MS = 5 * 60 * 1000;

/**
 * Mengembalikan stok varian / produk dari item pesanan secara aman.
 * Wajib dipanggil di dalam PDO transaction.
 */
function kasirku_v2_restore_order_stock(PDO $pdo, string $storeId, string $orderId, int $nowMs): void
{
    $itStmt = $pdo->prepare(
        'SELECT product_id, variant_id, qty FROM order_items WHERE store_id = ? AND order_id = ?'
    );
    $itStmt->execute([$storeId, $orderId]);
    foreach ($itStmt->fetchAll(PDO::FETCH_ASSOC) ?: [] as $it) {
        $qty = max(0, (int)($it['qty'] ?? 0));
        if ($qty <= 0) {
            continue;
        }
        $variantId = trim((string)($it['variant_id'] ?? ''));
        $productId = trim((string)($it['product_id'] ?? ''));
        if ($variantId !== '') {
            $pdo->prepare(
                'UPDATE product_variants SET stok = stok + ?, updated_at_ms = ? WHERE store_id = ? AND id = ? AND is_unlimited = 0'
            )->execute([$qty, $nowMs, $storeId, $variantId]);
        } elseif ($productId !== '') {
            $pdo->prepare(
                'UPDATE products SET stok = stok + ?, updated_at_ms = ? WHERE store_id = ? AND id = ? AND stok >= 0 AND stok < 999999'
            )->execute([$qty, $nowMs, $storeId, $productId]);
        }
    }
    kasirku_v2_restore_order_addons($pdo, $storeId, $orderId, $nowMs);
}

/**
 * Membatalkan 1 pesanan secara atomik (hanya jika status masih termasuk $allowedStatuses)
 * dan mengembalikan stok produk/varian.
 */
function kasirku_v2_cancel_order_and_restore_stock(
    PDO $pdo,
    string $storeId,
    string $orderId,
    array $allowedStatuses,
    string $newPaymentStatus,
    string $reason,
    string $actorUserId,
    string $actorRole,
    string $auditAction
): array {
    $nowMs = kasirku_now_ms();
    $cleanReason = substr(trim($reason), 0, 255);
    $pdo->beginTransaction();
    try {
        $stmt = $pdo->prepare(
            'SELECT * FROM orders WHERE store_id = ? AND id = ? AND is_deleted = 0 LIMIT 1 FOR UPDATE'
        );
        $stmt->execute([$storeId, $orderId]);
        $order = $stmt->fetch(PDO::FETCH_ASSOC);
        if (!$order) {
            $pdo->rollBack();
            return ['ok' => false, 'code' => 'ORDER_NOT_FOUND'];
        }
        $currentStatus = (string)($order['order_status'] ?? '');
        if (!in_array($currentStatus, $allowedStatuses, true)) {
            $pdo->rollBack();
            return ['ok' => false, 'code' => 'INVALID_ORDER_STATUS', 'current_status' => $currentStatus];
        }

        kasirku_v2_restore_order_stock($pdo, $storeId, $orderId, $nowMs);

        $upd = $pdo->prepare(
            "UPDATE orders
             SET order_status = 'DIBATALKAN',
                 payment_status = ?,
                 rejection_reason = ?,
                 updated_at_ms = ?,
                 version = version + 1
             WHERE store_id = ? AND id = ?"
        );
        $upd->execute([$newPaymentStatus, $cleanReason, $nowMs, $storeId, $orderId]);

        kasirku_v2_emit_event($pdo, $storeId, $orderId, 'ORDER_STATUS_CHANGED', [
            'order_id' => $orderId,
            'queue_code' => (string)($order['queue_code'] ?? ''),
            'order_status' => 'DIBATALKAN',
            'payment_status' => $newPaymentStatus,
            'reason' => $cleanReason,
        ], 'cancel_' . $orderId . '_' . $nowMs);

        kasirku_v2_audit(
            $pdo,
            $storeId,
            $actorUserId,
            $actorRole,
            'orders',
            $orderId,
            $auditAction,
            $cleanReason,
            ['order_status' => $currentStatus],
            ['order_status' => 'DIBATALKAN', 'payment_status' => $newPaymentStatus]
        );

        $pdo->commit();
        return [
            'ok' => true,
            'order_id' => $orderId,
            'order_status' => 'DIBATALKAN',
            'payment_status' => $newPaymentStatus,
            'rejection_reason' => $cleanReason,
            'updated_at_ms' => $nowMs,
        ];
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        error_log('[kasirku][v2][cancel_order] ' . $e->getMessage());
        return ['ok' => false, 'code' => 'CANCEL_FAILED'];
    }
}

/**
 * Lazy sweep tanpa cron: otomatis membatalkan pesanan non-tunai yang sudah diterima penjual
 * (MENUNGGU_UPLOAD_BUKTI) namun tidak mengunggah bukti pembayaran selama 5 menit.
 */
function kasirku_v2_expire_unpaid_orders(PDO $pdo, string $storeId = '', string $onlyOrderId = ''): int
{
    $nowMs = kasirku_now_ms();
    $cutoffMs = $nowMs - KASIRKU_V2_PAYMENT_TIMEOUT_MS;
    $sql = "SELECT store_id, id
            FROM orders
            WHERE order_status = 'MENUNGGU_UPLOAD_BUKTI'
              AND UPPER(payment_method) <> 'TUNAI'
              AND is_deleted = 0
              AND updated_at_ms > 0
              AND updated_at_ms <= ?";
    $params = [$cutoffMs];
    if ($storeId !== '') {
        $sql .= ' AND store_id = ?';
        $params[] = $storeId;
    }
    if ($onlyOrderId !== '') {
        $sql .= ' AND id = ?';
        $params[] = $onlyOrderId;
    }
    $sql .= ' ORDER BY updated_at_ms ASC LIMIT 50';

    try {
        $stmt = $pdo->prepare($sql);
        $stmt->execute($params);
        $candidates = $stmt->fetchAll(PDO::FETCH_ASSOC) ?: [];
    } catch (Throwable $e) {
        return 0;
    }

    $expiredCount = 0;
    foreach ($candidates as $cand) {
        $sid = (string)($cand['store_id'] ?? '');
        $oid = (string)($cand['id'] ?? '');
        if ($sid === '' || $oid === '') {
            continue;
        }
        $res = kasirku_v2_cancel_order_and_restore_stock(
            $pdo,
            $sid,
            $oid,
            ['MENUNGGU_UPLOAD_BUKTI'],
            'EXPIRED',
            'Dibatalkan otomatis (melewati batas 5 menit tanpa bukti pembayaran)',
            'SYSTEM',
            'SYSTEM',
            'AUTO_EXPIRE_UNPAID'
        );
        if (!empty($res['ok'])) {
            $expiredCount++;
        }
    }
    return $expiredCount;
}

function kasirku_v2_web_meta_path(string $storeId): ?string
{
    $safeStore = preg_replace('/[^a-zA-Z0-9_-]/', '', trim($storeId)) ?? '';
    if ($safeStore === '') {
        return null;
    }
    $root = dirname(__DIR__) . '/uploads_private';
    if (!is_dir($root) && !mkdir($root, 0750, true) && !is_dir($root)) {
        return null;
    }
    $htaccess = $root . '/.htaccess';
    if (!file_exists($htaccess)) {
        @file_put_contents($htaccess, "Order allow,deny\nDeny from all\n<IfModule mod_authz_core.c>\nRequire all denied\n</IfModule>\n");
    }
    $metaDir = $root . '/web_meta';
    if (!is_dir($metaDir) && !mkdir($metaDir, 0750, true) && !is_dir($metaDir)) {
        return null;
    }
    $realDir = realpath($metaDir);
    if ($realDir === false) {
        return null;
    }
    $target = $realDir . DIRECTORY_SEPARATOR . $safeStore . '.json';
    if (!str_starts_with($target, $realDir . DIRECTORY_SEPARATOR)) {
        return null;
    }
    return $target;
}

function kasirku_v2_get_web_meta(string $storeId): array
{
    $defaults = ['prep_minutes' => 15];
    $path = kasirku_v2_web_meta_path($storeId);
    if ($path === null || !is_file($path)) {
        return $defaults;
    }
    $raw = @file_get_contents($path);
    $decoded = is_string($raw) ? json_decode($raw, true) : null;
    if (!is_array($decoded)) {
        return $defaults;
    }
    return [
        'prep_minutes' => max(5, min(120, (int)($decoded['prep_minutes'] ?? 15))),
    ];
}

function kasirku_v2_save_web_meta(string $storeId, array $meta): bool
{
    $path = kasirku_v2_web_meta_path($storeId);
    if ($path === null) {
        return false;
    }
    $clean = [
        'prep_minutes' => max(5, min(120, (int)($meta['prep_minutes'] ?? 15))),
        'updated_at_ms' => kasirku_now_ms(),
    ];
    $ok = @file_put_contents($path, (string)json_encode($clean, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES), LOCK_EX);
    if ($ok !== false) {
        @chmod($path, 0640);
        return true;
    }
    return false;
}

function kasirku_v2_order_addons_path(string $orderId): ?string
{
    $safeOrder = preg_replace('/[^a-zA-Z0-9_-]/', '', trim($orderId)) ?? '';
    if ($safeOrder === '') {
        return null;
    }
    $root = dirname(__DIR__) . '/uploads_private';
    if (!is_dir($root) && !mkdir($root, 0750, true) && !is_dir($root)) {
        return null;
    }
    $htaccess = $root . '/.htaccess';
    if (!file_exists($htaccess)) {
        @file_put_contents($htaccess, "Order allow,deny\nDeny from all\n<IfModule mod_authz_core.c>\nRequire all denied\n</IfModule>\n");
    }
    $dir = $root . '/order_addons';
    if (!is_dir($dir) && !mkdir($dir, 0750, true) && !is_dir($dir)) {
        return null;
    }
    $realDir = realpath($dir);
    if ($realDir === false) {
        return null;
    }
    $target = $realDir . DIRECTORY_SEPARATOR . $safeOrder . '.json';
    if (!str_starts_with($target, $realDir . DIRECTORY_SEPARATOR)) {
        return null;
    }
    return $target;
}

function kasirku_v2_save_order_addons(string $orderId, array $decrementedAddons): void
{
    if (count($decrementedAddons) === 0) {
        return;
    }
    $path = kasirku_v2_order_addons_path($orderId);
    if ($path === null) {
        return;
    }
    $clean = [];
    foreach ($decrementedAddons as $entry) {
        $vid = trim((string)($entry['variant_id'] ?? ''));
        $qty = max(0, (int)($entry['qty'] ?? 0));
        if ($vid !== '' && $qty > 0) {
            $clean[] = ['variant_id' => $vid, 'qty' => $qty];
        }
    }
    if (count($clean) > 0) {
        @file_put_contents($path, (string)json_encode($clean, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES), LOCK_EX);
        @chmod($path, 0640);
    }
}

function kasirku_v2_restore_order_addons(PDO $pdo, string $storeId, string $orderId, int $nowMs): void
{
    $path = kasirku_v2_order_addons_path($orderId);
    if ($path === null || !is_file($path)) {
        return;
    }
    $raw = @file_get_contents($path);
    $entries = is_string($raw) ? json_decode($raw, true) : null;
    if (is_array($entries)) {
        foreach ($entries as $entry) {
            $vid = trim((string)($entry['variant_id'] ?? ''));
            $qty = max(0, (int)($entry['qty'] ?? 0));
            if ($vid !== '' && $qty > 0) {
                $pdo->prepare(
                    'UPDATE product_variants SET stok = stok + ?, updated_at_ms = ? WHERE store_id = ? AND id = ? AND is_unlimited = 0'
                )->execute([$qty, $nowMs, $storeId, $vid]);
            }
        }
    }
    @unlink($path);
}
