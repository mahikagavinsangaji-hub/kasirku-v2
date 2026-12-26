<?php
/**
 * Kasir KU — Halaman Publik Menu Web & Self-Order Pelanggan
 * URL:
 *   https://mahika.mitraweb.it/kasirku/order?outlet=<store_id_atau_slug>
 *   https://mahika.mitraweb.it/kasirku/order?outlet=<store_id>&mode=DINE_IN&table=M01
 *   https://mahika.mitraweb.it/kasirku/order?outlet=<store_id>&mode=TAKE_AWAY
 *
 * CATATAN: Tidak mengubah folder v1/ atau api/. Menggunakan konfigurasi bersama config.local.php
 * melalui helper di v2/helpers.php & v2/v2_helpers.php.
 */

declare(strict_types=1);

header('X-Content-Type-Options: nosniff');
header('X-Frame-Options: SAMEORIGIN');
header('Referrer-Policy: strict-origin-when-cross-origin');

require_once __DIR__ . '/v2/helpers.php';
require_once __DIR__ . '/v2/v2_helpers.php';
require_once __DIR__ . '/v2/v2_routes.php';

function ku_e(string $s): string
{
    return htmlspecialchars($s, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8');
}

function ku_slug(string $s): string
{
    $slug = strtolower(trim($s));
    $slug = (string)preg_replace('/[^a-z0-9]+/', '-', $slug);
    return trim($slug, '-');
}

function ku_https_url(string $url): string
{
    $u = trim($url);
    return (stripos($u, 'https://') === 0) ? $u : '';
}

function ku_fetch_payment_config_for_order(PDO $pdo, array $order): ?array
{
    $method = strtoupper((string)($order['payment_method'] ?? 'TUNAI'));
    if ($method === 'TUNAI') {
        return null;
    }
    $storeId = (string)($order['store_id'] ?? '');
    $pmId = trim((string)($order['payment_method_id'] ?? ''));
    try {
        $row = null;
        if ($pmId !== '') {
            $stmt = $pdo->prepare(
                'SELECT id, method_type, label, bank_name, account_number, account_holder, qris_image_url, instructions
                 FROM payment_methods_config
                 WHERE store_id = ? AND id = ? AND is_active = 1 LIMIT 1'
            );
            $stmt->execute([$storeId, $pmId]);
            $row = $stmt->fetch(PDO::FETCH_ASSOC) ?: null;
        }
        if (!$row) {
            $stmt = $pdo->prepare(
                'SELECT id, method_type, label, bank_name, account_number, account_holder, qris_image_url, instructions
                 FROM payment_methods_config
                 WHERE store_id = ? AND method_type = ? AND is_active = 1
                 ORDER BY sort_order ASC LIMIT 1'
            );
            $stmt->execute([$storeId, $method]);
            $row = $stmt->fetch(PDO::FETCH_ASSOC) ?: null;
        }
        if (!$row) {
            return null;
        }
        return [
            'id' => (string)($row['id'] ?? ''),
            'method_type' => (string)($row['method_type'] ?? $method),
            'label' => (string)($row['label'] ?? $method),
            'bank_name' => (string)($row['bank_name'] ?? ''),
            'account_number' => (string)($row['account_number'] ?? ''),
            'account_holder' => (string)($row['account_holder'] ?? ''),
            'qris_image_url' => ku_https_url((string)($row['qris_image_url'] ?? '')),
            'instructions' => (string)($row['instructions'] ?? ''),
        ];
    } catch (Throwable $ignore) {
        return null;
    }
}

function ku_resolve_store(PDO $pdo, string $outletParam, array &$diag = []): ?array
{
    $needle = trim($outletParam);
    $needleLower = strtolower($needle);
    $needleSlug = ku_slug($needle);
    $genericAliases = ['', 'outlet', 'kasir-ku', 'warung-kasir-ku', 'store_id', 'store_id_atau_slug'];
    $isGeneric = in_array($needleSlug, $genericAliases, true) || str_contains($needleLower, '<');

    // 1. Jika parameter kosong atau masih placeholder/default dan hanya ada 1 toko unik, buka otomatis
    if ($isGeneric) {
        $stmt = $pdo->query('SELECT * FROM store_settings ORDER BY updated_at_ms DESC LIMIT 50');
        $rows = $stmt ? ($stmt->fetchAll(PDO::FETCH_ASSOC) ?: []) : [];
        $uniqueStoreRows = [];
        foreach ($rows as $r) {
            $sid = trim((string)($r['store_id'] ?? ''));
            if ($sid !== '' && !isset($uniqueStoreRows[$sid])) {
                $uniqueStoreRows[$sid] = $r;
            }
        }
        $diag['store_count'] = count($uniqueStoreRows);
        if (count($uniqueStoreRows) === 1) {
            return reset($uniqueStoreRows);
        }
        if (count($uniqueStoreRows) === 0) {
            try {
                $uAll = $pdo->query("SELECT store_id, nama, no_telepon FROM users WHERE store_id IS NOT NULL AND TRIM(store_id) <> '' LIMIT 50");
                $uRows = $uAll ? ($uAll->fetchAll(PDO::FETCH_ASSOC) ?: []) : [];
                $uniqueUsers = [];
                foreach ($uRows as $ur) {
                    $sid = trim((string)($ur['store_id'] ?? ''));
                    if ($sid !== '' && !isset($uniqueUsers[$sid])) {
                        $uniqueUsers[$sid] = $ur;
                    }
                }
                if (count($uniqueUsers) > 0) {
                    $diag['store_count'] = count($uniqueUsers);
                }
                if (count($uniqueUsers) === 1) {
                    $only = reset($uniqueUsers);
                    return [
                        'store_id' => (string)$only['store_id'],
                        'nama_warung' => trim((string)($only['nama'] ?? '')) ?: 'Kasir KU',
                        'alamat' => '',
                        'no_telepon' => (string)($only['no_telepon'] ?? ''),
                        'logo_url' => '',
                    ];
                }
            } catch (Throwable $ignore) {
                // Lewati jika tabel users tidak dapat dibaca
            }
            try {
                $pAll = $pdo->query("SELECT DISTINCT store_id FROM products WHERE store_id IS NOT NULL AND TRIM(store_id) <> '' LIMIT 10");
                $pRows = $pAll ? ($pAll->fetchAll(PDO::FETCH_ASSOC) ?: []) : [];
                if (count($pRows) > 0) {
                    $diag['store_count'] = count($pRows);
                }
                if (count($pRows) === 1 && !empty($pRows[0]['store_id'])) {
                    return [
                        'store_id' => trim((string)$pRows[0]['store_id']),
                        'nama_warung' => 'Kasir KU',
                        'alamat' => '',
                        'no_telepon' => '',
                        'logo_url' => '',
                    ];
                }
            } catch (Throwable $ignore) {
                // Lewati jika tabel products tidak dapat dibaca
            }
        }
        if ($needle === '' || str_contains($needleLower, '<')) {
            return null;
        }
    }

    // 2. Cocokkan persis berdasarkan store_id (tidak peka huruf besar/kecil)
    $stmt = $pdo->prepare('SELECT * FROM store_settings WHERE LOWER(TRIM(store_id)) = LOWER(?) LIMIT 1');
    $stmt->execute([$needle]);
    $row = $stmt->fetch(PDO::FETCH_ASSOC);
    if ($row) {
        return $row;
    }

    // 3. Cek jika store_id ada di tabel users tapi baris store_settings belum tersinkron
    try {
        $uStmt = $pdo->prepare('SELECT store_id, nama, no_telepon FROM users WHERE LOWER(TRIM(store_id)) = LOWER(?) LIMIT 1');
        $uStmt->execute([$needle]);
        $uRow = $uStmt->fetch(PDO::FETCH_ASSOC);
        if ($uRow && !empty($uRow['store_id'])) {
            return [
                'store_id' => (string)$uRow['store_id'],
                'nama_warung' => trim((string)($uRow['nama'] ?? '')) ?: 'Kasir KU',
                'alamat' => '',
                'no_telepon' => (string)($uRow['no_telepon'] ?? ''),
                'logo_url' => '',
            ];
        }
    } catch (Throwable $ignore) {
        // Lewati jika tabel users tidak dapat dibaca
    }

    // 4. Cocokkan berdasarkan slug nama_warung (exact match, atau partial match jika unik 1 toko)
    if ($needleSlug !== '') {
        $all = $pdo->query('SELECT * FROM store_settings ORDER BY updated_at_ms DESC LIMIT 200');
        $rows = $all ? ($all->fetchAll(PDO::FETCH_ASSOC) ?: []) : [];
        $uniqueIds = [];
        $partialMatches = [];
        foreach ($rows as $cand) {
            $sid = trim((string)($cand['store_id'] ?? ''));
            if ($sid !== '') {
                $uniqueIds[$sid] = true;
            }
            $candSlug = ku_slug((string)($cand['nama_warung'] ?? ''));
            $candIdSlug = ku_slug($sid);
            if ($candSlug !== '' && $candSlug === $needleSlug) {
                return $cand;
            }
            if ($candIdSlug !== '' && $candIdSlug === $needleSlug) {
                return $cand;
            }
            if ($candSlug !== '' && strlen($needleSlug) >= 4 && (str_contains($candSlug, $needleSlug) || str_contains($needleSlug, $candSlug))) {
                $partialMatches[$sid] = $cand;
            }
        }
        if (!isset($diag['store_count'])) {
            $diag['store_count'] = count($uniqueIds);
        }
        if (count($partialMatches) === 1) {
            return reset($partialMatches);
        }
    }

    return null;
}

try {
    $config = kasirku_load_config(__DIR__ . '/v2');
    $pdo = kasirku_connect_pdo($config);
} catch (Throwable $e) {
    http_response_code(503);
    header('Content-Type: text/html; charset=utf-8');
    echo '<!DOCTYPE html><html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Menu Web — Sedang Disiapkan</title></head><body style="font-family:system-ui,sans-serif;background:#F8FAFC;color:#0F172A;padding:32px;text-align:center;"><h2>Menu Web Sedang Disiapkan</h2><p style="color:#475569;">Silakan coba beberapa saat lagi atau hubungi kasir toko.</p></body></html>';
    exit;
}

$reqMethod = strtoupper((string)($_SERVER['REQUEST_METHOD'] ?? 'GET'));
$action = trim((string)($_GET['action'] ?? ''));
$outletParam = trim((string)($_GET['outlet'] ?? $_GET['store'] ?? $_GET['id'] ?? $_POST['outlet'] ?? ''));
$storeDiag = [];
$store = ku_resolve_store($pdo, $outletParam, $storeDiag);

// --- Action 1: Buat pesanan pelanggan ---
if ($reqMethod === 'POST' && $action === 'create_order') {
    header('Content-Type: application/json; charset=utf-8');
    $body = kasirku_get_json_body();
    $postOutlet = trim((string)($body['outlet'] ?? $outletParam));
    $targetStore = ku_resolve_store($pdo, $postOutlet);
    if (!$targetStore) {
        kasirku_error('Toko / outlet tidak ditemukan.', 404, 'OUTLET_NOT_FOUND');
    }
    $resolvedStoreId = (string)$targetStore['store_id'];
    $body['outlet'] = $resolvedStoreId;

    try {
        $pdo->query('SELECT 1 FROM orders LIMIT 1');
    } catch (Throwable $e) {
        kasirku_error('Fitur pesanan online belum aktif. Pemilik toko perlu mengimpor schema_v2.sql di hosting.', 503, 'V2_SCHEMA_REQUIRED');
    }

    if (!kasirku_v2_flag_enabled($pdo, $resolvedStoreId, 'self_order_enabled', true)) {
        kasirku_error('Pemesanan mandiri sedang dinonaktifkan sementara oleh toko.', 403, 'FEATURE_DISABLED');
    }

    $source = 'WEB_SELF_ORDER';
    $tableCode = strtoupper(trim((string)($body['table_code'] ?? '')));
    $serviceMode = strtoupper(trim((string)($body['service_mode'] ?? 'TAKE_AWAY')));
    if ($serviceMode === 'DINE_IN' && $tableCode !== '') {
        $sig = trim((string)($body['sig'] ?? ''));
        $ver = (int)($body['v'] ?? 0);
        if ($sig !== '' && $ver > 0) {
            try {
                $tStmt = $pdo->prepare('SELECT token_version, is_active FROM outlet_tables WHERE store_id = ? AND table_code = ? LIMIT 1');
                $tStmt->execute([$resolvedStoreId, $tableCode]);
                $tableRow = $tStmt->fetch(PDO::FETCH_ASSOC);
                if ($tableRow && ((int)$tableRow['is_active']) === 1 && $ver === (int)$tableRow['token_version'] && kasirku_v2_verify_table_signature($resolvedStoreId, $tableCode, $ver, $sig, $config)) {
                    $source = 'QR_MEJA';
                }
            } catch (Throwable $ignore) {
                $source = 'WEB_SELF_ORDER';
            }
        }
    }

    $resp = kasirku_v2_create_order($pdo, $config, $resolvedStoreId, $source, $body, '', 'CUSTOMER');
    kasirku_json_response($resp, 201);
}

// --- Action 2: Cek status pesanan pelanggan (wajib tracking_token terverifikasi SHA-256) ---
if ($reqMethod === 'GET' && $action === 'order_status') {
    header('Content-Type: application/json; charset=utf-8');
    $orderId = trim((string)($_GET['order_id'] ?? ''));
    $trackingToken = trim((string)($_GET['token'] ?? kasirku_get_header('X-Order-Token')));
    if ($orderId === '' || $trackingToken === '') {
        kasirku_error('ID pesanan dan token pelacakan diperlukan.', 401, 'MISSING_TRACKING_TOKEN');
    }
    kasirku_v2_expire_unpaid_orders($pdo, '', $orderId);
    $stmt = $pdo->prepare(
        'SELECT id, store_id, queue_date, queue_seq, queue_code, service_mode, table_code,
                customer_name, payment_method, payment_method_id, payment_status, order_status,
                grand_total, rejection_reason, is_edited, is_deleted, updated_at_ms
         FROM orders
         WHERE id = ? AND tracking_token_hash = ? LIMIT 1'
    );
    $stmt->execute([$orderId, hash('sha256', $trackingToken)]);
    $order = $stmt->fetch(PDO::FETCH_ASSOC);
    if (!$order) {
        kasirku_error('Pesanan tidak ditemukan atau token tidak valid.', 404, 'ORDER_NOT_FOUND');
    }

    $itStmt = $pdo->prepare(
        'SELECT item_name, variant_label, qty, unit_price, line_total, item_note
         FROM order_items WHERE store_id = ? AND order_id = ? ORDER BY id ASC'
    );
    $itStmt->execute([(string)$order['store_id'], $orderId]);
    $items = $itStmt->fetchAll(PDO::FETCH_ASSOC) ?: [];
    $paymentConfig = ku_fetch_payment_config_for_order($pdo, $order);

    $nowMs = kasirku_now_ms();
    $isCashOrder = strtoupper((string)($order['payment_method'] ?? 'TUNAI')) === 'TUNAI';
    $paymentDeadlineMs = (!$isCashOrder && (string)$order['order_status'] === 'MENUNGGU_UPLOAD_BUKTI' && (int)$order['updated_at_ms'] > 0)
        ? ((int)$order['updated_at_ms'] + KASIRKU_V2_PAYMENT_TIMEOUT_MS)
        : 0;
    if ($paymentConfig && !empty($paymentConfig['qris_image_url'])) {
        $paymentConfig['download_qris_url'] = 'order.php?action=download_qris&order_id='
            . rawurlencode($orderId) . '&token=' . rawurlencode($trackingToken);
    }

    $webMeta = kasirku_v2_get_web_meta((string)$order['store_id']);
    $prepMinutes = max(5, min(120, (int)($webMeta['prep_minutes'] ?? 15)));

    unset($order['store_id'], $order['payment_method_id']);
    kasirku_json_response([
        'ok' => true,
        'server_now_ms' => $nowMs,
        'payment_deadline_ms' => $paymentDeadlineMs,
        'prep_minutes' => $prepMinutes,
        'order' => $order,
        'items' => $items,
        'payment_config' => $paymentConfig,
    ]);
}

// --- Action 2b: Unduh gambar QRIS penjual (token-verified, confined path) ---
if ($reqMethod === 'GET' && $action === 'download_qris') {
    $orderId = trim((string)($_GET['order_id'] ?? ''));
    $trackingToken = trim((string)($_GET['token'] ?? kasirku_get_header('X-Order-Token')));
    if ($orderId === '' || $trackingToken === '') {
        http_response_code(401);
        exit('Token pesanan diperlukan.');
    }
    $stmt = $pdo->prepare(
        'SELECT store_id, payment_method, payment_method_id FROM orders WHERE id = ? AND tracking_token_hash = ? LIMIT 1'
    );
    $stmt->execute([$orderId, hash('sha256', $trackingToken)]);
    $order = $stmt->fetch(PDO::FETCH_ASSOC);
    if (!$order) {
        http_response_code(404);
        exit('Pesanan tidak ditemukan.');
    }
    $pm = ku_fetch_payment_config_for_order($pdo, $order);
    $qrisUrl = trim((string)($pm['qris_image_url'] ?? ''));
    if ($qrisUrl === '' || stripos($qrisUrl, 'https://') !== 0) {
        http_response_code(404);
        exit('Gambar QRIS penjual belum tersedia.');
    }

    // Jika URL berada di folder /uploads/ hosting ini, sajikan langsung dari disk dengan batas realpath ketat
    $parsedPath = (string)(parse_url($qrisUrl, PHP_URL_PATH) ?? '');
    $uploadsMarker = '/uploads/';
    $pos = strpos($parsedPath, $uploadsMarker);
    $baseHost = strtolower((string)(parse_url((string)($config['base_url'] ?? 'https://mahika.mitraweb.it/kasirku'), PHP_URL_HOST) ?? ''));
    $targetHost = strtolower((string)(parse_url($qrisUrl, PHP_URL_HOST) ?? ''));

    if ($pos !== false && $baseHost !== '' && $targetHost === $baseHost) {
        $rel = substr($parsedPath, $pos + strlen($uploadsMarker));
        $rel = ltrim(str_replace('\\', '/', $rel), '/');
        if ($rel !== '' && !str_contains($rel, '..')) {
            $uploadsRoot = realpath(__DIR__ . '/uploads');
            $candidate = ($uploadsRoot !== false) ? realpath($uploadsRoot . DIRECTORY_SEPARATOR . str_replace('/', DIRECTORY_SEPARATOR, $rel)) : false;
            if ($uploadsRoot !== false && $candidate !== false && is_file($candidate) && str_starts_with($candidate, $uploadsRoot . DIRECTORY_SEPARATOR)) {
                $finfo = new finfo(FILEINFO_MIME_TYPE);
                $mime = (string)$finfo->file($candidate);
                $extMap = [
                    'image/jpeg' => 'jpg',
                    'image/png' => 'png',
                    'image/webp' => 'webp',
                ];
                if (isset($extMap[$mime])) {
                    $dlName = 'QRIS_Pembayaran.' . $extMap[$mime];
                    header('Content-Type: ' . $mime);
                    header('Content-Disposition: attachment; filename="' . $dlName . '"');
                    header('Content-Length: ' . filesize($candidate));
                    header('Cache-Control: private, max-age=300');
                    readfile($candidate);
                    exit;
                }
            }
        }
    }

    // Fallback aman untuk URL HTTPS eksternal (tanpa fetch sisi server)
    header('Location: ' . $qrisUrl, true, 302);
    exit;
}

// --- Action 2c: Batalkan pesanan oleh pembeli sebelum upload bukti pembayaran ---
if ($reqMethod === 'POST' && $action === 'cancel_order') {
    header('Content-Type: application/json; charset=utf-8');
    $body = kasirku_get_json_body();
    $orderId = trim((string)($body['order_id'] ?? $_POST['order_id'] ?? ''));
    $trackingToken = trim((string)($body['tracking_token'] ?? $_POST['tracking_token'] ?? kasirku_get_header('X-Order-Token')));
    if ($orderId === '' || $trackingToken === '') {
        kasirku_error('ID pesanan dan token pelacakan diperlukan.', 401, 'MISSING_TRACKING_TOKEN');
    }

    kasirku_v2_expire_unpaid_orders($pdo, '', $orderId);
    $oStmt = $pdo->prepare(
        'SELECT store_id, order_status FROM orders WHERE id = ? AND tracking_token_hash = ? AND is_deleted = 0 LIMIT 1'
    );
    $oStmt->execute([$orderId, hash('sha256', $trackingToken)]);
    $order = $oStmt->fetch(PDO::FETCH_ASSOC);
    if (!$order) {
        kasirku_error('Pesanan tidak ditemukan atau token tidak valid.', 404, 'ORDER_NOT_FOUND');
    }

    $res = kasirku_v2_cancel_order_and_restore_stock(
        $pdo,
        (string)$order['store_id'],
        $orderId,
        ['MENUNGGU_VALIDASI', 'MENUNGGU_UPLOAD_BUKTI'],
        'CANCELLED_BY_CUSTOMER',
        'Dibatalkan oleh pembeli sebelum upload bukti pembayaran',
        'CUSTOMER',
        'CUSTOMER',
        'CUSTOMER_CANCEL_ORDER'
    );
    if (empty($res['ok'])) {
        $code = (string)($res['code'] ?? 'CANCEL_FAILED');
        if ($code === 'INVALID_ORDER_STATUS') {
            kasirku_error('Pesanan tidak dapat dibatalkan karena bukti pembayaran sudah dikirim atau pesanan sedang diproses.', 409, 'INVALID_ORDER_STATUS');
        }
        kasirku_error('Gagal membatalkan pesanan.', 500, $code);
    }
    kasirku_json_response($res, 200);
}

// --- Action 3: Upload bukti pembayaran QRIS / Transfer Bank oleh pelanggan ---
if ($reqMethod === 'POST' && $action === 'upload_proof') {
    header('Content-Type: application/json; charset=utf-8');
    $orderId = trim((string)($_POST['order_id'] ?? ''));
    $trackingToken = trim((string)($_POST['tracking_token'] ?? kasirku_get_header('X-Order-Token')));
    if ($orderId === '' || $trackingToken === '') {
        kasirku_error('ID pesanan dan token pelacakan diperlukan.', 401, 'MISSING_TRACKING_TOKEN');
    }

    kasirku_v2_expire_unpaid_orders($pdo, '', $orderId);
    $oStmt = $pdo->prepare(
        'SELECT * FROM orders WHERE id = ? AND tracking_token_hash = ? AND is_deleted = 0 LIMIT 1'
    );
    $oStmt->execute([$orderId, hash('sha256', $trackingToken)]);
    $order = $oStmt->fetch(PDO::FETCH_ASSOC);
    if (!$order) {
        kasirku_error('Pesanan tidak ditemukan atau token tidak valid.', 404, 'ORDER_NOT_FOUND');
    }
    if (strtoupper((string)$order['payment_method']) === 'TUNAI') {
        kasirku_error('Pesanan Tunai tidak memerlukan bukti transfer.', 422, 'NOT_NON_CASH_ORDER');
    }
    if ((string)$order['order_status'] === 'DIBATALKAN') {
        kasirku_error('Pesanan sudah dibatalkan (termasuk bila melewati batas waktu 5 menit).', 409, 'ORDER_CANCELLED');
    }
    if ((string)$order['order_status'] !== 'MENUNGGU_UPLOAD_BUKTI') {
        kasirku_error('Pesanan belum diterima penjual atau tidak sedang menunggu bukti pembayaran.', 409, 'INVALID_ORDER_STATUS');
    }
    if (empty($_FILES['proof']) || !is_array($_FILES['proof'])) {
        kasirku_error('Pilih foto bukti pembayaran (JPG, PNG, atau WEBP) terlebih dahulu.', 422, 'MISSING_FILE');
    }

    $saved = kasirku_v2_save_private_proof($_FILES['proof'], $config);
    $nowMs = kasirku_now_ms();
    $resolvedStoreId = (string)$order['store_id'];
    $paymentId = kasirku_v2_uuid('pay');

    $pdo->beginTransaction();
    try {
        $ins = $pdo->prepare(
            'INSERT INTO order_payments (id, store_id, order_id, payment_method, amount, proof_storage_key, proof_mime, proof_size, review_status, created_at_ms)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
        );
        $ins->execute([
            $paymentId, $resolvedStoreId, $orderId, (string)$order['payment_method'],
            (int)$order['grand_total'], $saved['storage_key'], $saved['mime'],
            $saved['size'], 'PENDING', $nowMs,
        ]);

        $upd = $pdo->prepare(
            "UPDATE orders SET order_status = 'MENUNGGU_VALIDASI_BAYAR', payment_status = 'WAITING_VALIDATION', updated_at_ms = ?, version = version + 1
             WHERE store_id = ? AND id = ? AND order_status = 'MENUNGGU_UPLOAD_BUKTI'"
        );
        $upd->execute([$nowMs, $resolvedStoreId, $orderId]);
        if ($upd->rowCount() === 0) {
            throw new RuntimeException('ORDER_STATUS_CHANGED');
        }

        kasirku_v2_emit_event(
            $pdo,
            $resolvedStoreId,
            $orderId,
            'PAYMENT_PROOF_UPLOADED',
            [
                'order_id' => $orderId,
                'payment_id' => $paymentId,
                'queue_code' => (string)$order['queue_code'],
                'customer_name' => (string)$order['customer_name'],
                'service_mode' => (string)$order['service_mode'],
                'payment_method' => (string)$order['payment_method'],
                'order_status' => 'MENUNGGU_VALIDASI_BAYAR',
            ],
            'proof_' . $paymentId
        );
        $pdo->commit();
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        $orphanPath = kasirku_v2_resolve_private_proof_path((string)($saved['storage_key'] ?? ''));
        if ($orphanPath !== null && is_file($orphanPath)) {
            @unlink($orphanPath);
        }
        if ($e->getMessage() === 'ORDER_STATUS_CHANGED') {
            kasirku_error('Status pesanan berubah atau melewati batas waktu pembayaran 5 menit.', 409, 'ORDER_STATUS_CHANGED');
        }
        error_log('[kasirku][order.php][upload_proof] ' . $e->getMessage());
        kasirku_error('Gagal menyimpan bukti pembayaran.', 500, 'PROOF_SAVE_FAILED');
    }

    kasirku_json_response([
        'ok' => true,
        'order_id' => $orderId,
        'order_status' => 'MENUNGGU_VALIDASI_BAYAR',
        'payment_status' => 'WAITING_VALIDATION',
    ], 201);
}

header('Content-Type: text/html; charset=utf-8');

if (!$store) {
    http_response_code(404);
    $storeCount = (int)($storeDiag['store_count'] ?? -1);
    $serverHint = $storeCount === 0
        ? 'Belum ada toko yang tersinkron ke server ini. Silakan login & sinkronisasi data dari aplikasi Kasir KU terlebih dahulu.'
        : ($storeCount > 1
            ? 'Server memiliki ' . $storeCount . ' toko terdaftar. Gunakan tautan / QR Code terbaru langsung dari menu Atur Produk Menu Web di aplikasi Kasir KU.'
            : 'Gunakan tautan / QR Code terbaru dari menu Atur Produk Menu Web di aplikasi Kasir KU.');
    $isPlaceholder = $outletParam === '' || str_contains(strtolower($outletParam), '<');
    $reqLabel = $isPlaceholder
        ? 'Parameter <code>outlet</code> belum terisi ID toko yang valid.'
        : ('Parameter yang dicari: <strong>' . ku_e($outletParam) . '</strong>');
    $safeInputVal = $isPlaceholder ? '' : $outletParam;
    echo '<!DOCTYPE html><html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Outlet Tidak Ditemukan</title><style>body{font-family:system-ui,sans-serif;background:#F8FAFC;color:#0F172A;margin:0;padding:24px;display:flex;align-items:center;justify-content:center;min-height:100vh;box-sizing:border-box;}.box{max-width:440px;width:100%;background:#fff;border:1px solid #E2E8F0;border-radius:18px;padding:26px;text-align:center;box-shadow:0 10px 30px rgba(15,23,42,.06);}h1{font-size:20px;margin:0 0 8px;}p{color:#475569;font-size:13.5px;line-height:1.5;margin:0 0 12px;}.hint{background:#F1F5F9;border-radius:10px;padding:10px 12px;font-size:12.5px;color:#334155;margin-bottom:12px;}form{display:flex;flex-wrap:wrap;gap:8px;margin-top:6px;}input{flex:1 1 180px;min-width:0;border:1px solid #CBD5E1;border-radius:10px;padding:10px 12px;font-size:13.5px;}button{flex:0 0 auto;border:none;background:#1D4ED8;color:#fff;border-radius:10px;padding:10px 14px;font-weight:700;cursor:pointer;}</style></head><body><div class="box"><h1>Menu Outlet Tidak Ditemukan</h1><p>' . ku_e($serverHint) . '</p><div class="hint">' . $reqLabel . '</div><p style="font-size:12.5px;">Atau masukkan <strong>ID Toko (STR-...)</strong> secara manual:</p><form method="get" action="order"><input type="text" name="outlet" value="' . ku_e($safeInputVal) . '" placeholder="Contoh: STR-XXXXXX" required /><button type="submit">Buka Menu</button></form></div></body></html>';
    exit;
}

$storeId = (string)$store['store_id'];
$storeName = trim((string)($store['nama_warung'] ?? 'Kasir KU')) ?: 'Kasir KU';
$address = trim((string)($store['alamat'] ?? ''));
$phone = trim((string)($store['no_telepon'] ?? ''));
$logoUrl = ku_https_url((string)($store['logo_url'] ?? ''));

$reqMode = strtoupper(trim((string)($_GET['mode'] ?? '')));
$reqTable = strtoupper(trim((string)($_GET['table'] ?? '')));
$reqV = (int)($_GET['v'] ?? 0);
$reqSig = trim((string)($_GET['sig'] ?? ''));
$initialMode = ($reqMode === 'TAKE_AWAY') ? 'TAKE_AWAY' : 'DINE_IN';

$productsStmt = $pdo->prepare(
    'SELECT id, nama_produk, kategori, harga_jual, stok, satuan, foto_url
     FROM products
     WHERE store_id = ?
     ORDER BY kategori ASC, nama_produk ASC'
);
$productsStmt->execute([$storeId]);
$productRows = $productsStmt->fetchAll(PDO::FETCH_ASSOC) ?: [];

$variantsByProduct = [];
$productBasePriceMap = [];
foreach ($productRows as $pr) {
    $productBasePriceMap[(string)$pr['id']] = max(0, (int)($pr['harga_jual'] ?? 0));
}
try {
    $vStmt = $pdo->prepare(
        'SELECT id, product_id, variant_name, attributes_json, harga_jual, stok, is_unlimited
         FROM product_variants
         WHERE store_id = ? AND is_active = 1
         ORDER BY variant_name ASC'
    );
    $vStmt->execute([$storeId]);
    foreach ($vStmt->fetchAll(PDO::FETCH_ASSOC) ?: [] as $vr) {
        $pid = (string)($vr['product_id'] ?? '');
        if ($pid === '') {
            continue;
        }
        $vName = trim((string)($vr['variant_name'] ?? 'Varian')) ?: 'Varian';
        $vPrice = max(0, (int)($vr['harga_jual'] ?? 0));
        $baseP = $productBasePriceMap[$pid] ?? $vPrice;
        $attrs = json_decode((string)($vr['attributes_json'] ?? '{}'), true);
        $attrs = is_array($attrs) ? $attrs : [];

        $groupName = trim((string)($attrs['group_name'] ?? ''));
        $optLabel = trim((string)($attrs['option_label'] ?? ''));
        if ($groupName === '' && str_contains($vName, ': ')) {
            [$gPart, $oPart] = explode(': ', $vName, 2);
            $groupName = trim($gPart);
            if ($optLabel === '') {
                $optLabel = trim($oPart);
            }
        }
        if ($groupName === '') {
            $groupName = 'Pilihan Varian';
        }
        if ($optLabel === '') {
            $optLabel = $vName;
        }
        $extraPrice = (isset($attrs['extra_price']) && is_numeric($attrs['extra_price']))
            ? max(0, (int)$attrs['extra_price'])
            : max(0, $vPrice - $baseP);
        $vStok = (int)($vr['stok'] ?? 0);
        $vUnlimited = ((int)($vr['is_unlimited'] ?? 0) === 1) || $vStok < 0 || $vStok >= 999999;

        $variantsByProduct[$pid][] = [
            'id' => (string)($vr['id'] ?? ''),
            'name' => $vName,
            'groupName' => $groupName,
            'optionLabel' => $optLabel,
            'extraPrice' => $extraPrice,
            'price' => $vPrice,
            'isRequired' => !empty($attrs['is_required']),
            'allowMultiple' => !empty($attrs['allow_multiple']),
            'soldOut' => (!$vUnlimited && $vStok <= 0),
        ];
    }
} catch (Throwable $ignore) {
    $variantsByProduct = [];
}

$webMeta = kasirku_v2_get_web_meta($storeId);
$prepMinutes = max(5, min(120, (int)($webMeta['prep_minutes'] ?? 15)));

$categories = ['Semua'];
$productItems = [];
foreach ($productRows as $row) {
    $cat = trim((string)($row['kategori'] ?? '')) ?: 'Menu Lainnya';
    if (!in_array($cat, $categories, true)) {
        $categories[] = $cat;
    }
    $name = trim((string)($row['nama_produk'] ?? 'Produk'));
    $words = array_values(array_filter(preg_split('/\s+/', $name) ?: [], fn($w) => $w !== ''));
    $initials = count($words) === 1
        ? strtoupper(substr($words[0], 0, 2))
        : strtoupper(substr($words[0] ?? 'K', 0, 1) . substr($words[1] ?? 'U', 0, 1));
    $stok = (int)($row['stok'] ?? 0);
    $isUnlimited = ($stok < 0 || $stok >= 999999);
    $pid = (string)$row['id'];
    $pVars = $variantsByProduct[$pid] ?? [];
    $allVarsSoldOut = count($pVars) > 0 && count(array_filter($pVars, fn($v) => empty($v['soldOut']))) === 0;
    $productItems[] = [
        'id' => $pid,
        'name' => $name,
        'cat' => $cat,
        'price' => (int)($row['harga_jual'] ?? 0),
        'unit' => trim((string)($row['satuan'] ?? 'pcs')) ?: 'pcs',
        'soldOut' => count($pVars) > 0 ? $allVarsSoldOut : (!$isUnlimited && $stok <= 0),
        'img' => ku_https_url((string)($row['foto_url'] ?? '')),
        'initials' => $initials !== '' ? $initials : 'KU',
        'variants' => $pVars,
    ];
}

// Cek kesiapan ordering v2 & muat opsi QRIS / Transfer Bank / Tunai
$selfOrderReady = false;
$paymentMethods = [];
$hasQrisMethod = false;
try {
    $pdo->query('SELECT 1 FROM orders LIMIT 1');
    $selfOrderReady = kasirku_v2_flag_enabled($pdo, $storeId, 'self_order_enabled', true);
    $pmStmt = $pdo->prepare(
        'SELECT id, method_type, label, bank_name, account_number, account_holder, qris_image_url, instructions
         FROM payment_methods_config
         WHERE store_id = ? AND is_active = 1
         ORDER BY sort_order ASC'
    );
    $pmStmt->execute([$storeId]);
    foreach ($pmStmt->fetchAll(PDO::FETCH_ASSOC) ?: [] as $pm) {
        $mType = strtoupper((string)($pm['method_type'] ?? 'TUNAI'));
        if ($mType === 'QRIS') {
            $hasQrisMethod = true;
        }
        $paymentMethods[] = [
            'id' => (string)($pm['id'] ?? ''),
            'method_type' => $mType,
            'label' => (string)($pm['label'] ?? $mType),
            'bank_name' => (string)($pm['bank_name'] ?? ''),
            'account_number' => (string)($pm['account_number'] ?? ''),
            'account_holder' => (string)($pm['account_holder'] ?? ''),
            'qris_image_url' => ku_https_url((string)($pm['qris_image_url'] ?? '')),
            'instructions' => (string)($pm['instructions'] ?? ''),
        ];
    }
} catch (Throwable $ignore) {
    $selfOrderReady = false;
}
if (!$hasQrisMethod) {
    array_unshift($paymentMethods, [
        'id' => '',
        'method_type' => 'QRIS',
        'label' => 'QRIS (Bayar setelah diterima penjual)',
        'bank_name' => '',
        'account_number' => '',
        'account_holder' => '',
        'qris_image_url' => '',
        'instructions' => 'Kirim pesanan dulu. Setelah diterima penjual, kode QRIS & tombol upload bukti pembayaran akan tampil otomatis.',
    ]);
}
$paymentMethods[] = [
    'id' => '',
    'method_type' => 'TUNAI',
    'label' => 'Bayar di Kasir (Tunai)',
    'bank_name' => '',
    'account_number' => '',
    'account_holder' => '',
    'qris_image_url' => '',
    'instructions' => 'Bayar tunai langsung di kasir saat pesanan diproses atau diambil.',
];

$jsonFlags = JSON_HEX_TAG | JSON_HEX_AMP | JSON_HEX_APOS | JSON_HEX_QUOT | JSON_UNESCAPED_UNICODE;
$safeProductsJson = json_encode($productItems, $jsonFlags) ?: '[]';
$safeCatsJson = json_encode($categories, $jsonFlags) ?: '["Semua"]';
$safePaymentsJson = json_encode($paymentMethods, $jsonFlags) ?: '[]';
$safeConfigJson = json_encode([
    'outlet' => $storeId,
    'initialMode' => $initialMode,
    'tableCode' => $reqTable,
    'v' => $reqV,
    'sig' => $reqSig,
    'selfOrderReady' => $selfOrderReady,
    'prepMinutes' => $prepMinutes,
], $jsonFlags) ?: '{}';

$waDigits = preg_replace('/[^0-9]/', '', $phone) ?: '';
if (str_starts_with($waDigits, '0')) {
    $waDigits = '62' . substr($waDigits, 1);
}
?>
<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<title><?= ku_e($storeName) ?> — Menu Web</title>
<style>
  :root {
    --bg: #F8F7F4;
    --surface: #FFFFFF;
    --surface-alt: #F1EFEA;
    --ink: #111827;
    --muted: #64748B;
    --accent: #1D4ED8;
    --accent-dark: #1E3A8A;
    --accent-ink: #FFFFFF;
    --border: #E2E0DA;
    --danger: #B91C1C;
    --success: #15803D;
    --warn-bg: #FEF3C7;
    --warn-ink: #92400E;
  }
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  html, body {
    margin: 0; padding: 0; width: 100%; overflow-x: hidden;
    background: var(--bg); color: var(--ink);
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif;
    line-height: 1.45;
  }
  .shell { max-width: 1080px; margin: 0 auto; min-height: 100vh; padding-bottom: 48px; }
  .hero {
    background: var(--surface);
    border-bottom: 1px solid var(--border);
    padding: 20px 16px 16px;
  }
  .hero-top { display: flex; align-items: center; gap: 12px; }
  .store-logo {
    width: 50px; height: 50px; border-radius: 14px; object-fit: cover;
    border: 1px solid var(--border); background: var(--surface-alt); flex: 0 0 50px;
  }
  .eyebrow {
    font-size: 11px; font-weight: 700; letter-spacing: .08em;
    text-transform: uppercase; color: var(--accent); margin-bottom: 2px;
  }
  h1 { margin: 0; font-size: clamp(20px, 4.5vw, 26px); line-height: 1.2; color: var(--ink); word-break: break-word; }
  .meta-row { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 10px; font-size: 12px; color: var(--muted); }
  .meta-pill { background: var(--surface-alt); border: 1px solid var(--border); padding: 4px 10px; border-radius: 999px; }
  .mode-row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin-top: 14px; }
  .mode-switch {
    display: inline-flex; flex-wrap: wrap; gap: 4px;
    background: var(--surface-alt); border: 1px solid var(--border);
    border-radius: 999px; padding: 3px;
  }
  .mode-btn {
    border: none; background: transparent; color: var(--muted);
    font-size: 12.5px; font-weight: 600; padding: 8px 13px;
    border-radius: 999px; cursor: pointer; white-space: nowrap;
  }
  .mode-btn.active { background: var(--accent); color: var(--accent-ink); }
  .header-cart-btn {
    display: inline-flex; align-items: center; gap: 6px;
    border: 1.5px solid var(--accent); background: var(--surface); color: var(--accent);
    font-size: 12.5px; font-weight: 700; padding: 8px 13px; border-radius: 999px;
    cursor: pointer; white-space: nowrap;
  }
  .header-cart-btn.has-items { background: var(--accent); color: var(--accent-ink); }
  .cart-badge {
    min-width: 20px; height: 20px; padding: 0 6px; border-radius: 999px;
    display: inline-flex; align-items: center; justify-content: center;
    background: rgba(255,255,255,.24); font-size: 11px; font-weight: 800;
  }
  .header-cart-btn:not(.has-items) .cart-badge { background: var(--surface-alt); color: var(--accent); }
  .panel-box {
    display: none; margin: 14px 16px 0; background: var(--surface);
    border: 1.5px solid var(--accent); border-radius: 18px; padding: 16px;
    box-shadow: 0 10px 28px rgba(15,23,42,.08);
  }
  .panel-box.show { display: block; }
  .panel-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap; }
  .panel-head h3 { margin: 0; font-size: 17px; }
  .panel-sub { font-size: 12.5px; color: var(--muted); margin: 4px 0 10px; }
  .cart-row { display: flex; justify-content: space-between; align-items: center; gap: 10px; padding: 9px 0; border-bottom: 1px solid var(--border); }
  .cart-total { display: flex; justify-content: space-between; align-items: center; padding: 12px 0; font-size: 16px; font-weight: 800; }
  .field-label { display: block; font-size: 12px; font-weight: 700; margin: 6px 0 4px; color: var(--ink); }
  .field { width: 100%; border: 1px solid var(--border); border-radius: 10px; padding: 10px 12px; font-size: 13.5px; margin-bottom: 4px; background: var(--surface); color: var(--ink); }
  .btn-primary {
    border: none; background: var(--accent); color: var(--accent-ink);
    border-radius: 12px; padding: 11px 16px; font-size: 13.5px; font-weight: 700; cursor: pointer;
  }
  .btn-primary:disabled { opacity: .55; cursor: not-allowed; }
  .btn-outline {
    border: 1px solid var(--border); background: var(--surface-alt); color: var(--ink);
    border-radius: 10px; padding: 8px 12px; font-size: 12.5px; font-weight: 600; cursor: pointer;
  }
  .status-pill {
    display: inline-block; padding: 5px 10px; border-radius: 999px; font-size: 12px; font-weight: 700;
    background: #DBEAFE; color: var(--accent-dark); margin: 4px 0 8px;
  }
  .status-pill.ok { background: #DCFCE7; color: var(--success); }
  .status-pill.warn { background: var(--warn-bg); color: var(--warn-ink); }
  .status-pill.err { background: #FEE2E2; color: var(--danger); }
  .steps { display: flex; flex-direction: column; gap: 8px; margin: 10px 0 12px; }
  .step-row { display: flex; align-items: flex-start; gap: 9px; font-size: 12.5px; color: var(--muted); }
  .step-dot {
    width: 20px; height: 20px; border-radius: 50%; flex: 0 0 20px; border: 2px solid var(--border);
    display: flex; align-items: center; justify-content: center; font-size: 10.5px; font-weight: 800; background: var(--surface);
  }
  .step-row.done { color: var(--ink); }
  .step-row.done .step-dot { background: var(--success); border-color: var(--success); color: #fff; }
  .step-row.active { color: var(--ink); font-weight: 700; }
  .step-row.active .step-dot { background: var(--accent); border-color: var(--accent); color: #fff; }
  .pay-panel {
    background: var(--surface-alt); border: 1px solid var(--border); border-radius: 14px;
    padding: 12px; margin: 10px 0; text-align: center;
  }
  .qris-img { max-width: 240px; width: 100%; height: auto; border-radius: 12px; border: 1px solid var(--border); background: #fff; padding: 8px; margin: 8px auto; display: block; }
  .dl-qris-btn {
    display: inline-flex; align-items: center; justify-content: center; gap: 6px;
    text-decoration: none; border: 1.5px solid var(--accent); background: #fff; color: var(--accent);
    border-radius: 10px; padding: 9px 14px; font-size: 13px; font-weight: 700; margin: 4px auto 8px; cursor: pointer;
  }
  .countdown-bar {
    background: var(--warn-bg); color: var(--warn-ink); border: 1px solid #FCD34D;
    border-radius: 10px; padding: 8px 10px; font-size: 13px; font-weight: 700; margin: 6px 0 8px;
  }
  .countdown-bar.urgent { background: #FEE2E2; color: var(--danger); border-color: #FCA5A5; }
  .btn-danger-outline {
    border: 1.5px solid var(--danger); background: #fff; color: var(--danger);
    border-radius: 12px; padding: 10px 14px; font-size: 13px; font-weight: 700; cursor: pointer; width: 100%; margin-top: 8px;
  }
  .btn-danger-outline:disabled { opacity: .55; cursor: not-allowed; }
  .toolbar {
    position: sticky; top: 0; z-index: 20; background: var(--bg);
    padding: 12px 16px 10px; border-bottom: 1px solid var(--border);
  }
  .search-input {
    width: 100%; border: 1px solid var(--border); border-radius: 12px;
    padding: 11px 14px; font-size: 14px; background: var(--surface); margin-bottom: 10px; outline: none;
  }
  .cats { display: flex; gap: 8px; overflow-x: auto; scrollbar-width: none; }
  .cats::-webkit-scrollbar { display: none; }
  .cat-pill {
    flex: 0 0 auto; border: 1px solid var(--border); background: var(--surface); color: var(--muted);
    font-size: 12.5px; font-weight: 600; padding: 7px 14px; border-radius: 999px; cursor: pointer;
  }
  .cat-pill.active { background: var(--accent); color: var(--accent-ink); border-color: var(--accent); }
  .count-line { padding: 12px 16px 6px; font-size: 12px; font-weight: 600; color: var(--muted); text-transform: uppercase; letter-spacing: .04em; }
  .grid { display: grid; grid-template-columns: minmax(0, 1fr); gap: 12px; padding: 6px 16px 20px; }
  @media (min-width: 680px) { .grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
  @media (min-width: 1000px) { .grid { grid-template-columns: repeat(3, minmax(0, 1fr)); } }
  .card {
    display: flex; gap: 12px; background: var(--surface); border: 1px solid var(--border);
    border-radius: 16px; padding: 12px; min-width: 0;
  }
  .card.sold { opacity: .6; }
  .thumb {
    width: 78px; height: 78px; flex: 0 0 78px; border-radius: 12px; overflow: hidden;
    background: #DBEAFE; color: var(--accent-dark); border: 1px solid var(--border);
    display: flex; align-items: center; justify-content: center; text-align: center;
    padding: 6px; font-weight: 800; font-size: 19px; line-height: 1.15; word-break: break-word;
  }
  .thumb.text-name { font-size: 11px; }
  .thumb img { width: 100%; height: 100%; object-fit: cover; }
  .body { flex: 1; min-width: 0; display: flex; flex-direction: column; justify-content: space-between; }
  .name { margin: 0; font-size: 14.5px; font-weight: 700; color: var(--ink); line-height: 1.25; word-break: break-word; }
  .price { font-size: 14.5px; font-weight: 800; color: var(--accent); }
  .unit { font-size: 11.5px; color: var(--muted); }
  .footer { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 8px; margin-top: 10px; }
  .add-btn {
    border: none; background: var(--accent); color: var(--accent-ink);
    border-radius: 10px; padding: 8px 12px; font-size: 12.5px; font-weight: 700; cursor: pointer;
  }
  .add-btn:disabled { background: var(--surface-alt); color: var(--muted); cursor: not-allowed; }
  .qty-box { display: inline-flex; align-items: center; gap: 6px; background: var(--surface-alt); border: 1px solid var(--border); border-radius: 10px; padding: 3px; }
  .qty-btn { width: 28px; height: 28px; border: none; border-radius: 8px; background: var(--surface); font-size: 15px; font-weight: 700; cursor: pointer; }
  .amount-box {
    background: #FFFFFF; border: 1.5px solid var(--accent); border-radius: 12px;
    padding: 12px; margin: 8px 0; display: flex; flex-direction: column; align-items: center; gap: 6px;
  }
  .amount-label { font-size: 11.5px; font-weight: 700; color: var(--muted); text-transform: uppercase; letter-spacing: .04em; }
  .amount-val { font-size: 24px; font-weight: 900; color: var(--accent-dark); line-height: 1.15; }
  .copy-btn {
    display: inline-flex; align-items: center; justify-content: center; gap: 5px;
    border: 1px solid var(--accent); background: #EFF6FF; color: var(--accent-dark);
    border-radius: 8px; padding: 7px 12px; font-size: 12px; font-weight: 700; cursor: pointer;
    min-height: 36px;
  }
  .copy-btn.copied { border-color: var(--success); background: #DCFCE7; color: var(--success); }
  .acc-card {
    background: #FFFFFF; border: 1px solid var(--border); border-radius: 12px;
    padding: 12px; margin: 8px 0; text-align: center;
  }
  .acc-num { font-size: 18px; font-weight: 800; color: var(--ink); letter-spacing: .03em; margin: 2px 0; }
  .var-hint { display: inline-block; font-size: 11px; font-weight: 600; color: var(--accent-dark); background: #EFF6FF; border-radius: 6px; padding: 2px 6px; margin-top: 4px; width: fit-content; }
  .cart-subline { display: block; font-size: 11.5px; color: var(--muted); }
  .cart-note { display: block; font-size: 11.5px; color: var(--warn-ink); font-style: italic; margin-top: 2px; }
  .modal-backdrop {
    display: none; position: fixed; inset: 0; z-index: 60;
    background: rgba(15, 23, 42, .48); padding: 16px;
    align-items: center; justify-content: center;
  }
  .modal-backdrop.show { display: flex; }
  .modal-card {
    width: 100%; max-width: 420px; max-height: 88vh; overflow-y: auto;
    background: var(--surface); border-radius: 18px; padding: 18px;
    box-shadow: 0 20px 44px rgba(15,23,42,.22); border: 1px solid var(--border);
  }
  .modal-title { margin: 0 0 4px; font-size: 17px; font-weight: 800; color: var(--ink); }
  .var-list { display: flex; flex-direction: column; gap: 10px; margin: 12px 0; }
  .var-group { display: flex; flex-direction: column; gap: 6px; padding-bottom: 8px; border-bottom: 1px solid var(--border); }
  .var-group:last-child { border-bottom: none; padding-bottom: 0; }
  .var-group-head { display: flex; align-items: center; justify-content: space-between; gap: 6px; }
  .var-group-title { font-size: 13px; font-weight: 800; color: var(--ink); }
  .var-group-badge { font-size: 10.5px; font-weight: 700; color: var(--muted); background: var(--surface-alt); border-radius: 999px; padding: 2px 8px; }
  .var-group-badge.req { background: #FEE2E2; color: var(--danger); }
  .var-opt {
    display: flex; align-items: center; justify-content: space-between; gap: 10px;
    border: 1.5px solid var(--border); background: var(--surface); border-radius: 12px;
    padding: 10px 12px; cursor: pointer; text-align: left; width: 100%; min-height: 44px;
  }
  .var-opt.selected { border-color: var(--accent); background: #EFF6FF; }
  .var-opt:disabled { opacity: .5; cursor: not-allowed; }
  .var-opt-left { display: flex; align-items: center; gap: 8px; min-width: 0; }
  .var-check { width: 16px; height: 16px; flex: 0 0 16px; border: 2px solid var(--muted); border-radius: 50%; display: inline-flex; align-items: center; justify-content: center; font-size: 10px; font-weight: 900; color: #fff; }
  .var-check.multi { border-radius: 4px; }
  .var-opt.selected .var-check { background: var(--accent); border-color: var(--accent); }
  .var-total-line { display: flex; justify-content: space-between; align-items: center; padding: 8px 10px; border-radius: 10px; background: var(--surface-alt); font-size: 13.5px; font-weight: 800; margin-top: 8px; }
  .var-opt-name { font-size: 13.5px; font-weight: 700; color: var(--ink); }
  .var-opt-price { font-size: 13px; font-weight: 800; color: var(--accent); white-space: nowrap; }
  .prep-pill {
    display: inline-block; padding: 4px 10px; border-radius: 999px; font-size: 11.5px; font-weight: 700;
    background: #EFF6FF; color: var(--accent-dark); border: 1px solid #BFDBFE; margin: 2px 0 6px 6px;
  }
  .msg { padding: 10px 12px; border-radius: 10px; font-size: 13px; margin-top: 10px; }
  .msg.ok { background: #DCFCE7; color: var(--success); border: 1px solid #86EFAC; }
  .msg.err { background: #FEE2E2; color: var(--danger); border: 1px solid #FCA5A5; }
  .empty { text-align: center; padding: 40px 20px; color: var(--muted); background: var(--surface); border: 1px dashed var(--border); border-radius: 16px; margin: 10px 16px; }
  @media (max-width: 480px) {
    .hero { padding: 16px 12px 14px; }
    .toolbar { padding: 10px 12px 8px; }
    .grid { padding: 6px 12px 18px; }
    .panel-box { margin: 12px 12px 0; padding: 14px; }
    .thumb { width: 66px; height: 66px; flex: 0 0 66px; }
  }
</style>
</head>
<body>
<div class="shell">
  <header class="hero">
    <div class="hero-top">
      <?php if ($logoUrl !== ''): ?>
        <img class="store-logo" src="<?= ku_e($logoUrl) ?>" alt="Logo <?= ku_e($storeName) ?>" />
      <?php endif; ?>
      <div style="min-width:0;">
        <div class="eyebrow">Menu Digital • Kasir KU</div>
        <h1><?= ku_e($storeName) ?></h1>
      </div>
    </div>
    <div class="meta-row">
      <?php if ($address !== ''): ?><span class="meta-pill"><?= ku_e($address) ?></span><?php endif; ?>
      <?php if ($phone !== ''): ?><span class="meta-pill"><?= ku_e($phone) ?></span><?php endif; ?>
      <?php if ($reqTable !== ''): ?><span class="meta-pill">Meja <?= ku_e($reqTable) ?></span><?php endif; ?>
      <span class="meta-pill">Estimasi siap ~<?= (int)$prepMinutes ?> mnt</span>
    </div>
    <div class="mode-row">
      <div class="mode-switch">
        <button class="mode-btn<?= $initialMode === 'DINE_IN' ? ' active' : '' ?>" data-mode="DINE_IN" type="button">Makan di Tempat</button>
        <button class="mode-btn<?= $initialMode === 'TAKE_AWAY' ? ' active' : '' ?>" data-mode="TAKE_AWAY" type="button">Take Away</button>
      </div>
      <button id="headerCartBtn" class="header-cart-btn" type="button">
        <span>Keranjang</span>
        <span id="headerCartBadge" class="cart-badge">0</span>
      </button>
      <button id="headerStatusBtn" class="header-cart-btn" type="button" style="display:none;">
        <span>Status Pesanan</span>
      </button>
    </div>
  </header>

  <section id="orderStatusPanel" class="panel-box" aria-live="polite">
    <div class="panel-head">
      <h3>Status Pesanan Anda</h3>
      <div style="display:flex;gap:6px;">
        <button id="refreshStatusBtn" class="btn-outline" type="button">Refresh</button>
        <button id="newOrderBtn" class="btn-outline" type="button">Pesan Baru</button>
      </div>
    </div>
    <div id="statusMeta" class="panel-sub"></div>
    <div id="statusPillWrap"></div>
    <div id="statusSteps" class="steps"></div>
    <div id="statusPaymentArea"></div>
    <div id="statusItemsList" style="border-top:1px solid var(--border);margin-top:10px;padding-top:8px;"></div>
    <div id="statusMsg"></div>
  </section>

  <section id="inlineCartPanel" class="panel-box" aria-live="polite">
    <div class="panel-head">
      <h3>Keranjang &amp; Rincian Pesanan</h3>
      <button id="closeCartBtn" class="btn-outline" type="button">Tutup</button>
    </div>
    <div id="cartModeLabel" class="panel-sub"></div>
    <div id="cartItemsList"></div>
    <div class="cart-total">
      <span>Estimasi Total</span>
      <span id="cartTotalVal">Rp 0</span>
    </div>

    <?php if ($selfOrderReady): ?>
      <div style="border-top:1px solid var(--border);padding-top:10px;">
        <label class="field-label" for="custName">Nama Pemesan (wajib)</label>
        <input id="custName" class="field" type="text" placeholder="Masukkan nama lengkap" maxlength="120" required />
        <label class="field-label" for="custWa">No. WhatsApp Aktif (wajib)</label>
        <input id="custWa" class="field" type="tel" placeholder="Contoh: 081234567890" maxlength="20" required />
        <label class="field-label" for="custNote">Catatan Pesanan (opsional)</label>
        <input id="custNote" class="field" type="text" placeholder="Level pedas, tanpa es, dll." maxlength="300" />
        <label class="field-label" for="payMethod">Metode Pembayaran</label>
        <select id="payMethod" class="field" aria-label="Metode Pembayaran"></select>
        <div id="payInfo" style="font-size:12px;color:var(--muted);margin:4px 0 10px;"></div>
        <div style="display:flex;gap:8px;flex-wrap:wrap;">
          <button id="clearCartBtn" class="btn-outline" type="button">Kosongkan</button>
          <button id="submitOrderBtn" class="btn-primary" style="flex:1 1 180px;" type="button">Kirim Pesanan</button>
        </div>
      </div>
    <?php else: ?>
      <div style="display:flex;gap:8px;flex-wrap:wrap;">
        <button id="clearCartBtn" class="btn-outline" type="button">Kosongkan</button>
        <?php if ($waDigits !== ''): ?>
          <button id="orderWaBtn" class="btn-primary" style="flex:1 1 180px;" type="button">Kirim via WhatsApp</button>
        <?php endif; ?>
      </div>
    <?php endif; ?>
    <div id="orderMsg"></div>
  </section>

  <div class="toolbar">
    <input id="searchInput" class="search-input" type="search" placeholder="Cari menu..." />
    <div id="catBar" class="cats"></div>
  </div>

  <div id="countLine" class="count-line"></div>
  <div id="menuGrid" class="grid"></div>
  <div id="emptyBox" class="empty" style="display:none;">Belum ada produk yang tersedia.</div>
</div>

<div id="variantModal" class="modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="variantModalTitle">
  <div class="modal-card">
    <h3 id="variantModalTitle" class="modal-title">Pilih Varian</h3>
    <div id="variantModalSub" class="panel-sub" style="margin-top:2px;"></div>
    <div id="variantOptionsList" class="var-list"></div>
    <label class="field-label" for="variantNoteInput">Catatan Item (opsional)</label>
    <input id="variantNoteInput" class="field" type="text" placeholder="Contoh: less sugar, ekstra pedas..." maxlength="150" />
    <div id="variantModalErr" class="msg err" style="display:none;margin-top:6px;"></div>
    <div class="var-total-line">
      <span>Subtotal Item</span>
      <span id="variantModalTotal">Rp 0</span>
    </div>
    <div style="display:flex;gap:8px;margin-top:10px;">
      <button id="variantCancelBtn" class="btn-outline" style="flex:0 0 auto;" type="button">Batal</button>
      <button id="variantAddBtn" class="btn-primary" style="flex:1 1 auto;" type="button">Tambah ke Keranjang</button>
    </div>
  </div>
</div>

<script>
(function(){
  var PRODUCTS = <?= $safeProductsJson ?>;
  var CATS = <?= $safeCatsJson ?>;
  var PAYMENTS = <?= $safePaymentsJson ?>;
  var CFG = <?= $safeConfigJson ?>;
  var WA_TOKO = <?= json_encode($waDigits, $jsonFlags) ?>;
  var STORE_NAME = <?= json_encode($storeName, $jsonFlags) ?>;

  var activeCat = "Semua";
  var searchQuery = "";
  var serviceMode = CFG.initialMode || "DINE_IN";
  var cart = {};
  var cartOpen = false;
  var ticketKey = "kasirku_ticket_" + (CFG.outlet || "default");
  var pollTimer = null;
  var countdownTimer = null;
  var deadlineOffsetMs = 0;
  var modalProd = null;
  var modalGroups = [];
  var modalSelections = {};

  function rupiah(n){
    var num = Math.max(0, Math.round(Number(n) || 0));
    return "Rp " + num.toString().replace(/\B(?=(\d{3})+(?!\d))/g, ".");
  }
  function el(tag, cls, text){
    var node = document.createElement(tag);
    if (cls) node.className = cls;
    if (typeof text === "string") node.textContent = text;
    return node;
  }
  function modeLabel(m){
    var mode = m || serviceMode;
    if (mode === "DINE_IN") return CFG.tableCode ? ("Makan di Tempat (Meja " + CFG.tableCode + ")") : "Makan di Tempat";
    return "Take Away";
  }
  function readyText(mode){
    return mode === "DINE_IN" ? "Pesanan Siap" : "Pesanan Siap Diambil";
  }
  function makeCartKey(productId, variantIds, note){
    var ids = Array.isArray(variantIds) ? variantIds.slice().sort().join(",") : (variantIds || "");
    return productId + "|" + ids + "|" + (note || "").trim();
  }
  function productTotalQty(productId){
    var sum = 0;
    Object.keys(cart).forEach(function(k){
      if (cart[k] && cart[k].product_id === productId) sum += cart[k].qty;
    });
    return sum;
  }
  function addToCartEntry(prod, selectedVariants, note){
    var vars = Array.isArray(selectedVariants) ? selectedVariants : (selectedVariants ? [selectedVariants] : []);
    var allIds = vars.map(function(v){ return v.id; });
    var vId = allIds.length > 0 ? allIds[0] : "";
    var addonIds = allIds.length > 1 ? allIds.slice(1) : [];
    var vLabel = vars.map(function(v){ return v.name; }).join(", ");
    var uPrice = prod.price;
    if (vars.length > 0){
      uPrice = vars[0].price;
      for (var i = 1; i < vars.length; i++){
        uPrice += Number(vars[i].extraPrice || 0);
      }
    }
    var cleanNote = (note || "").trim();
    var key = makeCartKey(prod.id, allIds, cleanNote);
    if (!cart[key]){
      cart[key] = {
        product_id: prod.id,
        variant_id: vId,
        addon_variant_ids: addonIds,
        variant_label: vLabel,
        unit_price: uPrice,
        item_note: cleanNote,
        qty: 1
      };
    } else {
      cart[key].qty += 1;
    }
    renderGrid();
    renderCart();
  }
  function copyText(text, btn, defaultLabel){
    function flashDone(){
      btn.classList.add("copied");
      btn.textContent = "Tersalin ✓";
      setTimeout(function(){
        btn.classList.remove("copied");
        btn.textContent = defaultLabel;
      }, 1800);
    }
    if (navigator.clipboard && navigator.clipboard.writeText){
      navigator.clipboard.writeText(text).then(flashDone).catch(function(){ fallbackCopy(); });
    } else {
      fallbackCopy();
    }
    function fallbackCopy(){
      try {
        var ta = document.createElement("textarea");
        ta.value = text;
        ta.setAttribute("readonly", "");
        ta.style.position = "fixed";
        ta.style.opacity = "0";
        document.body.appendChild(ta);
        ta.select();
        document.execCommand("copy");
        document.body.removeChild(ta);
        flashDone();
      } catch (e) {}
    }
  }
  function groupVariantsForProduct(prod){
    var map = {};
    var groups = [];
    (prod.variants || []).forEach(function(v){
      var gName = v.groupName || "Pilihan Varian";
      if (!map[gName]){
        map[gName] = {
          name: gName,
          isRequired: !!v.isRequired,
          allowMultiple: !!v.allowMultiple,
          options: []
        };
        groups.push(map[gName]);
      } else {
        if (v.isRequired) map[gName].isRequired = true;
        if (v.allowMultiple) map[gName].allowMultiple = true;
      }
      map[gName].options.push(v);
    });
    return groups;
  }
  function getSelectedModalVariants(){
    var selected = [];
    modalGroups.forEach(function(g){
      var pickedIds = modalSelections[g.name] || [];
      g.options.forEach(function(opt){
        if (pickedIds.indexOf(opt.id) >= 0 && !opt.soldOut) selected.push(opt);
      });
    });
    return selected;
  }
  function updateVariantModalTotal(){
    var elTotal = document.getElementById("variantModalTotal");
    if (!modalProd || !elTotal) return;
    var selected = getSelectedModalVariants();
    var total = modalProd.price;
    if (selected.length > 0){
      total = selected[0].price;
      for (var i = 1; i < selected.length; i++){
        total += Number(selected[i].extraPrice || 0);
      }
    }
    elTotal.textContent = rupiah(total);
  }
  function closeVariantModal(){
    modalProd = null;
    modalGroups = [];
    modalSelections = {};
    document.getElementById("variantModal").classList.remove("show");
  }
  function renderVariantModalOptions(){
    var list = document.getElementById("variantOptionsList");
    list.innerHTML = "";
    if (!modalProd) return;
    modalGroups.forEach(function(g){
      var wrap = el("div", "var-group");
      var head = el("div", "var-group-head");
      head.appendChild(el("div", "var-group-title", g.name));
      var badgeText = g.isRequired ? "Wajib • " : "Opsional • ";
      badgeText += g.allowMultiple ? "Bisa lebih dari 1" : "Pilih 1";
      head.appendChild(el("span", "var-group-badge" + (g.isRequired ? " req" : ""), badgeText));
      wrap.appendChild(head);

      var pickedIds = modalSelections[g.name] || [];
      g.options.forEach(function(v){
        var isSel = pickedIds.indexOf(v.id) >= 0;
        var b = el("button", "var-opt" + (isSel ? " selected" : ""));
        b.type = "button";
        b.disabled = !!v.soldOut;
        var left = el("div", "var-opt-left");
        var chk = el("span", "var-check" + (g.allowMultiple ? " multi" : ""), isSel ? "✓" : "");
        left.appendChild(chk);
        left.appendChild(el("span", "var-opt-name", (v.optionLabel || v.name) + (v.soldOut ? " (Habis)" : "")));
        b.appendChild(left);
        var priceLabel = (g.allowMultiple || modalGroups.length > 1)
          ? (Number(v.extraPrice || 0) > 0 ? ("+" + rupiah(v.extraPrice)) : "Gratis")
          : rupiah(v.price);
        b.appendChild(el("span", "var-opt-price", priceLabel));
        b.addEventListener("click", function(){
          document.getElementById("variantModalErr").style.display = "none";
          var cur = (modalSelections[g.name] || []).slice();
          if (g.allowMultiple){
            var idx = cur.indexOf(v.id);
            if (idx >= 0) cur.splice(idx, 1); else cur.push(v.id);
            modalSelections[g.name] = cur;
          } else {
            if (!g.isRequired && cur.length === 1 && cur[0] === v.id){
              modalSelections[g.name] = [];
            } else {
              modalSelections[g.name] = [v.id];
            }
          }
          renderVariantModalOptions();
          updateVariantModalTotal();
        });
        wrap.appendChild(b);
      });
      list.appendChild(wrap);
    });
  }
  function openVariantModal(prod){
    modalProd = prod;
    modalGroups = groupVariantsForProduct(prod);
    modalSelections = {};
    modalGroups.forEach(function(g){
      if (g.isRequired || (modalGroups.length === 1 && !g.allowMultiple)){
        var firstAvail = g.options.find(function(v){ return !v.soldOut; });
        modalSelections[g.name] = firstAvail ? [firstAvail.id] : [];
      } else {
        modalSelections[g.name] = [];
      }
    });
    document.getElementById("variantModalTitle").textContent = prod.name;
    document.getElementById("variantModalSub").textContent = modalGroups.length > 1
      ? "Sesuaikan tiap grup pilihan & topping di bawah."
      : "Pilih varian yang diinginkan lalu tambahkan catatan bila perlu.";
    document.getElementById("variantNoteInput").value = "";
    var errEl = document.getElementById("variantModalErr");
    errEl.style.display = "none";
    errEl.textContent = "";
    renderVariantModalOptions();
    updateVariantModalTotal();
    document.getElementById("variantModal").classList.add("show");
  }
  function loadTicket(){
    try {
      var raw = localStorage.getItem(ticketKey);
      if (!raw) return null;
      var parsed = JSON.parse(raw);
      return (parsed && parsed.order_id && parsed.tracking_token) ? parsed : null;
    } catch (e) { return null; }
  }
  function saveTicket(orderId, token){
    try {
      localStorage.setItem(ticketKey, JSON.stringify({ order_id: orderId, tracking_token: token }));
    } catch (e) {}
  }
  function stopCountdown(){
    if (countdownTimer) { clearInterval(countdownTimer); countdownTimer = null; }
  }
  function clearTicket(){
    try { localStorage.removeItem(ticketKey); } catch (e) {}
    if (pollTimer) { clearInterval(pollTimer); pollTimer = null; }
    stopCountdown();
    document.getElementById("headerStatusBtn").style.display = "none";
    document.getElementById("orderStatusPanel").classList.remove("show");
  }

  function renderCats(){
    var bar = document.getElementById("catBar");
    bar.innerHTML = "";
    CATS.forEach(function(cat){
      var b = el("button", "cat-pill" + (activeCat === cat ? " active" : ""), cat);
      b.type = "button";
      b.addEventListener("click", function(){ activeCat = cat; renderCats(); renderGrid(); });
      bar.appendChild(b);
    });
  }

  function renderGrid(){
    var grid = document.getElementById("menuGrid");
    var empty = document.getElementById("emptyBox");
    grid.innerHTML = "";
    var q = searchQuery.trim().toLowerCase();
    var filtered = PRODUCTS.filter(function(p){
      return (activeCat === "Semua" || p.cat === activeCat) && (!q || p.name.toLowerCase().indexOf(q) >= 0);
    });
    document.getElementById("countLine").textContent = filtered.length + " Menu • " + modeLabel();
    empty.style.display = filtered.length ? "none" : "block";

    filtered.forEach(function(item){
      var hasVars = Array.isArray(item.variants) && item.variants.length > 0;
      var card = el("article", "card" + (item.soldOut ? " sold" : ""));
      var thumb = el("div", "thumb");
      function fallbackText(){
        thumb.innerHTML = "";
        if (item.name && item.name.length <= 22){
          thumb.classList.add("text-name");
          thumb.textContent = item.name;
        } else {
          thumb.classList.remove("text-name");
          thumb.textContent = item.initials;
        }
      }
      if (item.img && item.img.indexOf("https://") === 0){
        var img = document.createElement("img");
        img.src = item.img;
        img.alt = item.name;
        img.onerror = fallbackText;
        thumb.appendChild(img);
      } else {
        fallbackText();
      }
      card.appendChild(thumb);

      var body = el("div", "body");
      var topWrap = el("div");
      topWrap.appendChild(el("h2", "name", item.name));
      if (hasVars){
        topWrap.appendChild(el("span", "var-hint", item.variants.length + " pilihan varian"));
      }
      body.appendChild(topWrap);

      var footer = el("div", "footer");
      var pw = el("div");
      var displayPrice = item.price;
      if (hasVars){
        var minP = item.variants.reduce(function(m, v){ return v.price < m ? v.price : m; }, item.variants[0].price);
        displayPrice = minP;
      }
      pw.appendChild(el("span", "price", (hasVars ? "Mulai " : "") + rupiah(displayPrice)));
      pw.appendChild(el("span", "unit", " / " + item.unit));
      footer.appendChild(pw);

      var qty = productTotalQty(item.id);
      if (item.soldOut){
        var off = el("button", "add-btn", "Habis");
        off.disabled = true;
        footer.appendChild(off);
      } else if (hasVars){
        var pickBtn = el("button", "add-btn", qty > 0 ? ("+ Varian (" + qty + ")") : "+ Pilih");
        pickBtn.type = "button";
        pickBtn.addEventListener("click", function(){ openVariantModal(item); });
        footer.appendChild(pickBtn);
      } else if (qty <= 0){
        var add = el("button", "add-btn", "+ Tambah");
        add.type = "button";
        add.addEventListener("click", function(){ addToCartEntry(item, null, ""); });
        footer.appendChild(add);
      } else {
        var simpleKey = makeCartKey(item.id, "", "");
        var qb = el("div", "qty-box");
        var mi = el("button", "qty-btn", "−"); mi.type = "button";
        mi.addEventListener("click", function(){
          if (!cart[simpleKey]) return;
          cart[simpleKey].qty = Math.max(0, cart[simpleKey].qty - 1);
          if (!cart[simpleKey].qty) delete cart[simpleKey];
          renderGrid(); renderCart();
        });
        var pl = el("button", "qty-btn", "+"); pl.type = "button";
        pl.addEventListener("click", function(){ addToCartEntry(item, null, ""); });
        qb.appendChild(mi);
        qb.appendChild(el("span", "", String(qty)));
        qb.appendChild(pl);
        footer.appendChild(qb);
      }
      body.appendChild(footer);
      card.appendChild(body);
      grid.appendChild(card);
    });
  }

  function renderCart(){
    var totalItems = 0, totalPrice = 0;
    var list = document.getElementById("cartItemsList");
    list.innerHTML = "";
    Object.keys(cart).forEach(function(key){
      var entry = cart[key];
      if (!entry || entry.qty <= 0) return;
      var prod = PRODUCTS.find(function(p){ return p.id === entry.product_id; });
      if (!prod) return;
      var sub = entry.unit_price * entry.qty;
      totalItems += entry.qty;
      totalPrice += sub;
      var row = el("div", "cart-row");
      var info = el("div");
      var titleText = prod.name + (entry.variant_label ? (" • " + entry.variant_label) : "");
      var titleNode = el("div", "", titleText);
      titleNode.style.fontWeight = "700";
      info.appendChild(titleNode);
      info.appendChild(el("small", "cart-subline", rupiah(entry.unit_price) + " × " + entry.qty + " = " + rupiah(sub)));
      if (entry.item_note){
        info.appendChild(el("span", "cart-note", "Catatan: " + entry.item_note));
      }
      row.appendChild(info);

      var qb = el("div", "qty-box");
      var mi = el("button", "qty-btn", "−"); mi.type = "button";
      mi.addEventListener("click", function(){
        if (!cart[key]) return;
        cart[key].qty = Math.max(0, cart[key].qty - 1);
        if (!cart[key].qty) delete cart[key];
        renderGrid(); renderCart();
      });
      var pl = el("button", "qty-btn", "+"); pl.type = "button";
      pl.addEventListener("click", function(){
        if (!cart[key]) return;
        cart[key].qty += 1;
        renderGrid(); renderCart();
      });
      qb.appendChild(mi); qb.appendChild(el("span", "", String(entry.qty))); qb.appendChild(pl);
      row.appendChild(qb);
      list.appendChild(row);
    });
    if (!totalItems){
      list.appendChild(el("div", "panel-sub", "Keranjang masih kosong. Klik '+ Tambah' pada menu di bawah."));
    }
    document.getElementById("headerCartBadge").textContent = String(totalItems);
    document.getElementById("headerCartBtn").classList.toggle("has-items", totalItems > 0);
    document.getElementById("cartModeLabel").textContent = "Layanan: " + modeLabel() + " • " + totalItems + " item";
    document.getElementById("cartTotalVal").textContent = rupiah(totalPrice);
    document.getElementById("inlineCartPanel").classList.toggle("show", cartOpen);
  }

  function statusHuman(order){
    var st = order.order_status || "";
    var isNonCash = (order.payment_method || "TUNAI").toUpperCase() !== "TUNAI";
    if (st === "MENUNGGU_VALIDASI") return { text: "Menunggu Diterima Penjual", cls: "warn" };
    if (st === "MENUNGGU_UPLOAD_BUKTI") return { text: "Diterima Penjual • Silakan Bayar & Upload Bukti", cls: "warn" };
    if (st === "MENUNGGU_VALIDASI_BAYAR") return { text: "Bukti Terkirim • Menunggu Verifikasi", cls: "" };
    if (st === "DIPROSES") return { text: "Pesanan Sedang Diproses", cls: "" };
    if (st === "SIAP_DIAMBIL") return { text: readyText(order.service_mode), cls: "ok" };
    if (st === "SELESAI") return { text: "Pesanan Selesai", cls: "ok" };
    if (st === "DITOLAK") return { text: "Pesanan Ditolak", cls: "err" };
    if (st === "DIBATALKAN") return { text: "Pesanan Dibatalkan", cls: "err" };
    return { text: isNonCash ? "Diproses" : st, cls: "" };
  }

  function renderOrderStatus(data){
    var order = data.order;
    var items = data.items || [];
    var pm = data.payment_config || null;
    if (!order) return;

    document.getElementById("headerStatusBtn").style.display = "inline-flex";
    document.getElementById("orderStatusPanel").classList.add("show");

    var mText = order.service_mode === "DINE_IN"
      ? (order.table_code ? ("Makan di Tempat (Meja " + order.table_code + ")") : "Makan di Tempat")
      : "Take Away";
    document.getElementById("statusMeta").textContent =
      "Antrean " + (order.queue_code || "-") + " • " + (order.customer_name || "-") + " • " + mText + " • " + (order.payment_method || "TUNAI") + " • " + rupiah(order.grand_total);

    var pillWrap = document.getElementById("statusPillWrap");
    pillWrap.innerHTML = "";
    var h = statusHuman(order);
    pillWrap.appendChild(el("span", "status-pill " + h.cls, h.text));
    var prepMin = Number(data.prep_minutes || CFG.prepMinutes || 15);
    if (order.order_status === "MENUNGGU_VALIDASI" || order.order_status === "MENUNGGU_UPLOAD_BUKTI" || order.order_status === "MENUNGGU_VALIDASI_BAYAR" || order.order_status === "DIPROSES") {
      pillWrap.appendChild(el("span", "prep-pill", "Estimasi siap ~" + prepMin + " mnt"));
    }
    if (order.rejection_reason) {
      pillWrap.appendChild(el("div", "msg err", "Alasan: " + order.rejection_reason));
    }

    var isCash = (order.payment_method || "TUNAI").toUpperCase() === "TUNAI";
    var steps = isCash
      ? [
          { k: "MENUNGGU_VALIDASI", label: "Pesanan dikirim ke penjual" },
          { k: "DIPROSES", label: "Diterima & sedang diproses" },
          { k: "SIAP_DIAMBIL", label: readyText(order.service_mode) },
          { k: "SELESAI", label: "Selesai" }
        ]
      : [
          { k: "MENUNGGU_VALIDASI", label: "Pesanan dikirim ke penjual" },
          { k: "MENUNGGU_UPLOAD_BUKTI", label: "Diterima penjual • Bayar & upload bukti" },
          { k: "MENUNGGU_VALIDASI_BAYAR", label: "Bukti terkirim • Menunggu validasi" },
          { k: "DIPROSES", label: "Pembayaran valid • Sedang diproses" },
          { k: "SIAP_DIAMBIL", label: readyText(order.service_mode) },
          { k: "SELESAI", label: "Selesai" }
        ];
    var activeIdx = steps.findIndex(function(s){ return s.k === order.order_status; });
    var stepsEl = document.getElementById("statusSteps");
    stepsEl.innerHTML = "";
    steps.forEach(function(st, i){
      var cls = "step-row" + (activeIdx > i || order.order_status === "SELESAI" ? " done" : (activeIdx === i ? " active" : ""));
      var row = el("div", cls);
      row.appendChild(el("span", "step-dot", (activeIdx > i || order.order_status === "SELESAI") ? "✓" : String(i + 1)));
      row.appendChild(el("span", "", st.label));
      stepsEl.appendChild(row);
    });

    var payArea = document.getElementById("statusPaymentArea");
    payArea.innerHTML = "";
    stopCountdown();

    if (!isCash && order.order_status === "MENUNGGU_UPLOAD_BUKTI") {
      var box = el("div", "pay-panel");
      var exactAmount = Math.max(0, Math.round(Number(order.grand_total) || 0));
      var amtBox = el("div", "amount-box");
      amtBox.appendChild(el("div", "amount-label", "Total Bayar Tepat"));
      amtBox.appendChild(el("div", "amount-val", rupiah(exactAmount)));
      var copyAmtBtn = el("button", "copy-btn", "Salin Nominal");
      copyAmtBtn.type = "button";
      copyAmtBtn.addEventListener("click", function(){
        copyText(String(exactAmount), copyAmtBtn, "Salin Nominal");
      });
      amtBox.appendChild(copyAmtBtn);
      box.appendChild(amtBox);

      var deadlineMs = Number(data.payment_deadline_ms || 0);
      var serverNowMs = Number(data.server_now_ms || 0);
      if (deadlineMs > 0 && serverNowMs > 0) {
        deadlineOffsetMs = serverNowMs - Date.now();
        var cdBar = el("div", "countdown-bar", "Sisa waktu pembayaran: 05:00");
        box.appendChild(cdBar);
        function updateCd(){
          var remMs = Math.max(0, deadlineMs - (Date.now() + deadlineOffsetMs));
          var totalSec = Math.ceil(remMs / 1000);
          var mm = String(Math.floor(totalSec / 60)).padStart(2, "0");
          var ss = String(totalSec % 60).padStart(2, "0");
          if (remMs <= 0) {
            cdBar.className = "countdown-bar urgent";
            cdBar.textContent = "Waktu pembayaran habis — memeriksa pembatalan otomatis...";
            stopCountdown();
            fetchOrderStatus(false);
          } else {
            cdBar.className = totalSec <= 60 ? "countdown-bar urgent" : "countdown-bar";
            cdBar.textContent = "Batas waktu konfirmasi bayar: " + mm + ":" + ss + " (otomatis batal jika lewat)";
          }
        }
        updateCd();
        countdownTimer = setInterval(updateCd, 1000);
      }

      if (pm && pm.qris_image_url && pm.qris_image_url.indexOf("https://") === 0) {
        var qLabel = el("div", "", "Scan QRIS Penjual di Bawah Ini");
        qLabel.style.fontWeight = "700";
        qLabel.style.fontSize = "13px";
        qLabel.style.marginTop = "6px";
        box.appendChild(qLabel);

        var qi = document.createElement("img");
        qi.className = "qris-img";
        qi.src = pm.qris_image_url;
        qi.alt = "QRIS Penjual";
        box.appendChild(qi);

        var dlLink = document.createElement("a");
        dlLink.className = "dl-qris-btn";
        dlLink.href = (pm.download_qris_url && pm.download_qris_url.indexOf("order.php?") === 0)
          ? pm.download_qris_url
          : pm.qris_image_url;
        dlLink.setAttribute("download", "QRIS_Pembayaran.jpg");
        dlLink.textContent = "⬇ Download QRIS Penjual";
        box.appendChild(dlLink);

        var qrisNote = el("div", "panel-sub", "Pastikan nominal pembayaran persis sesuai angka di atas. Kasir akan memverifikasi segera setelah bukti diunggah.");
        qrisNote.style.marginTop = "2px";
        box.appendChild(qrisNote);
      } else if (pm && (pm.bank_name || pm.account_number)) {
        var accCard = el("div", "acc-card");
        if (pm.bank_name) {
          var bankTitle = el("div", "amount-label", pm.bank_name);
          accCard.appendChild(bankTitle);
        }
        if (pm.account_number) {
          accCard.appendChild(el("div", "acc-num", pm.account_number));
        }
        if (pm.account_holder) {
          accCard.appendChild(el("div", "panel-sub", "a.n. " + pm.account_holder));
        }
        if (pm.account_number) {
          var copyAccBtn = el("button", "copy-btn", "Salin No. Rekening");
          copyAccBtn.type = "button";
          copyAccBtn.addEventListener("click", function(){
            copyText(String(pm.account_number).replace(/\s+/g, ""), copyAccBtn, "Salin No. Rekening");
          });
          accCard.appendChild(copyAccBtn);
        }
        box.appendChild(accCard);
      } else {
        box.appendChild(el("div", "panel-sub", "Gambar QRIS penjual belum diunggah di aplikasi kasir. Gunakan QRIS fisik di meja kasir, lalu unggah bukti transfer di bawah."));
      }
      if (pm && pm.instructions) {
        box.appendChild(el("div", "panel-sub", pm.instructions));
      }

      var upLabel = el("label", "field-label", "Upload Bukti Pembayaran (JPG / PNG / WEBP)");
      upLabel.style.textAlign = "left";
      upLabel.style.marginTop = "10px";
      box.appendChild(upLabel);

      var fileInput = document.createElement("input");
      fileInput.type = "file";
      fileInput.accept = "image/jpeg,image/png,image/webp";
      fileInput.className = "field";
      box.appendChild(fileInput);

      var upBtn = el("button", "btn-primary", "Upload Bukti Pembayaran");
      upBtn.type = "button";
      upBtn.style.width = "100%";
      upBtn.addEventListener("click", function(){
        var statusMsg = document.getElementById("statusMsg");
        statusMsg.innerHTML = "";
        if (!fileInput.files || !fileInput.files[0]) {
          statusMsg.appendChild(el("div", "msg err", "Pilih foto bukti pembayaran terlebih dahulu."));
          return;
        }
        var t = loadTicket();
        if (!t) return;
        var fd = new FormData();
        fd.append("order_id", t.order_id);
        fd.append("tracking_token", t.tracking_token);
        fd.append("proof", fileInput.files[0]);
        upBtn.disabled = true;
        upBtn.textContent = "Mengunggah...";
        fetch("order.php?action=upload_proof", { method: "POST", body: fd })
          .then(function(r){ return r.json().then(function(j){ return { ok: r.ok, data: j }; }); })
          .then(function(res){
            if (!res.ok || res.data.ok === false) {
              statusMsg.appendChild(el("div", "msg err", (res.data && res.data.message) ? res.data.message : "Gagal upload bukti."));
              fetchOrderStatus(false);
            } else {
              statusMsg.appendChild(el("div", "msg ok", "Bukti pembayaran berhasil dikirim. Menunggu validasi penjual."));
              fetchOrderStatus(false);
            }
          })
          .catch(function(){
            statusMsg.appendChild(el("div", "msg err", "Koneksi bermasalah saat mengunggah bukti."));
          })
          .finally(function(){
            upBtn.disabled = false;
            upBtn.textContent = "Upload Bukti Pembayaran";
          });
      });
      box.appendChild(upBtn);
      payArea.appendChild(box);
    }

    // Pembeli dapat membatalkan pesanan sebelum upload bukti pembayaran
    if (order.order_status === "MENUNGGU_VALIDASI" || order.order_status === "MENUNGGU_UPLOAD_BUKTI") {
      var cancelBtn = el("button", "btn-danger-outline", "Batalkan Pesanan");
      cancelBtn.type = "button";
      cancelBtn.addEventListener("click", function(){
        if (!window.confirm("Yakin ingin membatalkan pesanan ini?")) return;
        var t = loadTicket();
        if (!t) return;
        var statusMsg = document.getElementById("statusMsg");
        statusMsg.innerHTML = "";
        cancelBtn.disabled = true;
        cancelBtn.textContent = "Membatalkan...";
        fetch("order.php?action=cancel_order", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ order_id: t.order_id, tracking_token: t.tracking_token })
        })
          .then(function(r){ return r.json().then(function(j){ return { ok: r.ok, data: j }; }); })
          .then(function(res){
            if (!res.ok || res.data.ok === false) {
              statusMsg.appendChild(el("div", "msg err", (res.data && res.data.message) ? res.data.message : "Pesanan gagal dibatalkan."));
            } else {
              statusMsg.appendChild(el("div", "msg ok", "Pesanan berhasil dibatalkan."));
            }
            fetchOrderStatus(false);
          })
          .catch(function(){
            statusMsg.appendChild(el("div", "msg err", "Koneksi bermasalah saat membatalkan pesanan."));
          })
          .finally(function(){
            cancelBtn.disabled = false;
            cancelBtn.textContent = "Batalkan Pesanan";
          });
      });
      payArea.appendChild(cancelBtn);
    }

    var itemsEl = document.getElementById("statusItemsList");
    itemsEl.innerHTML = "";
    if (items.length) {
      var title = el("div", "", "Rincian Menu Dipesan");
      title.style.fontWeight = "700";
      title.style.fontSize = "13px";
      title.style.marginBottom = "4px";
      itemsEl.appendChild(title);
      items.forEach(function(it){
        var noteSuffix = it.item_note ? (" — Catatan: " + it.item_note) : "";
        var line = el("div", "panel-sub", it.qty + "× " + it.item_name + (it.variant_label ? (" (" + it.variant_label + ")") : "") + " — " + rupiah(it.line_total) + noteSuffix);
        line.style.margin = "2px 0";
        itemsEl.appendChild(line);
      });
    }

    if (order.order_status === "SELESAI" || order.order_status === "DITOLAK" || order.order_status === "DIBATALKAN") {
      if (pollTimer) { clearInterval(pollTimer); pollTimer = null; }
      stopCountdown();
    }
  }

  function fetchOrderStatus(showErr){
    var t = loadTicket();
    if (!t) return;
    var url = "order.php?action=order_status&order_id=" + encodeURIComponent(t.order_id) + "&token=" + encodeURIComponent(t.tracking_token);
    fetch(url)
      .then(function(r){ return r.json().then(function(j){ return { ok: r.ok, data: j }; }); })
      .then(function(res){
        if (!res.ok || res.data.ok === false) {
          if (showErr) {
            document.getElementById("statusMsg").innerHTML = "";
            document.getElementById("statusMsg").appendChild(el("div", "msg err", "Status pesanan tidak ditemukan."));
          }
          return;
        }
        renderOrderStatus(res.data);
      })
      .catch(function(){});
  }

  function startPolling(){
    if (pollTimer) clearInterval(pollTimer);
    fetchOrderStatus(false);
    pollTimer = setInterval(function(){ fetchOrderStatus(false); }, 10000);
  }

  var paySel = document.getElementById("payMethod");
  if (paySel){
    PAYMENTS.forEach(function(pm, idx){
      var opt = document.createElement("option");
      opt.value = String(idx);
      opt.textContent = pm.label;
      paySel.appendChild(opt);
    });
    function updatePayInfo(){
      var pm = PAYMENTS[Number(paySel.value) || 0];
      var info = document.getElementById("payInfo");
      if (!pm || pm.method_type === "TUNAI"){ info.textContent = "Bayar langsung saat pesanan diterima / di kasir."; return; }
      var parts = [];
      if (pm.bank_name) parts.push(pm.bank_name);
      if (pm.account_number) parts.push(pm.account_number);
      if (pm.account_holder) parts.push("a.n. " + pm.account_holder);
      if (pm.instructions) parts.push(pm.instructions);
      info.textContent = parts.join(" • ");
    }
    paySel.addEventListener("change", updatePayInfo);
    updatePayInfo();
  }

  document.getElementById("searchInput").addEventListener("input", function(e){ searchQuery = e.target.value || ""; renderGrid(); });
  document.querySelectorAll(".mode-btn").forEach(function(b){
    b.addEventListener("click", function(){
      serviceMode = b.getAttribute("data-mode") || "DINE_IN";
      document.querySelectorAll(".mode-btn").forEach(function(x){ x.classList.remove("active"); });
      b.classList.add("active");
      renderGrid(); renderCart();
    });
  });
  document.getElementById("headerCartBtn").addEventListener("click", function(){
    cartOpen = !cartOpen; renderCart();
    if (cartOpen){ document.getElementById("inlineCartPanel").scrollIntoView({behavior:"smooth", block:"start"}); }
  });
  document.getElementById("headerStatusBtn").addEventListener("click", function(){
    document.getElementById("orderStatusPanel").classList.add("show");
    document.getElementById("orderStatusPanel").scrollIntoView({behavior:"smooth", block:"start"});
    fetchOrderStatus(true);
  });
  document.getElementById("refreshStatusBtn").addEventListener("click", function(){ fetchOrderStatus(true); });
  document.getElementById("newOrderBtn").addEventListener("click", function(){ clearTicket(); });
  document.getElementById("closeCartBtn").addEventListener("click", function(){ cartOpen = false; renderCart(); });
  document.getElementById("clearCartBtn").addEventListener("click", function(){ cart = {}; renderGrid(); renderCart(); });

  document.getElementById("variantCancelBtn").addEventListener("click", closeVariantModal);
  document.getElementById("variantModal").addEventListener("click", function(e){
    if (e.target && e.target.id === "variantModal") closeVariantModal();
  });
  document.getElementById("variantAddBtn").addEventListener("click", function(){
    if (!modalProd) return;
    var errEl = document.getElementById("variantModalErr");
    for (var i = 0; i < modalGroups.length; i++){
      var g = modalGroups[i];
      if (g.isRequired && (!modalSelections[g.name] || modalSelections[g.name].length === 0)){
        errEl.textContent = "Silakan pilih opsi wajib pada grup: " + g.name;
        errEl.style.display = "block";
        return;
      }
    }
    var selectedVars = getSelectedModalVariants();
    var note = (document.getElementById("variantNoteInput").value || "").trim();
    addToCartEntry(modalProd, selectedVars, note);
    closeVariantModal();
  });

  var waBtn = document.getElementById("orderWaBtn");
  if (waBtn){
    waBtn.addEventListener("click", function(){
      var lines = ["Halo " + STORE_NAME + ", saya ingin memesan (" + modeLabel() + "):"];
      var total = 0;
      Object.keys(cart).forEach(function(key){
        var entry = cart[key];
        if (!entry || entry.qty <= 0) return;
        var p = PRODUCTS.find(function(x){ return x.id === entry.product_id; });
        if (!p) return;
        var sub = entry.unit_price * entry.qty;
        total += sub;
        var label = p.name + (entry.variant_label ? (" (" + entry.variant_label + ")") : "");
        if (entry.item_note) label += " [Catatan: " + entry.item_note + "]";
        lines.push("- " + entry.qty + "x " + label + " (" + rupiah(sub) + ")");
      });
      if (total <= 0) return;
      lines.push("Total Estimasi: " + rupiah(total));
      window.location.href = "https://wa.me/" + WA_TOKO + "?text=" + encodeURIComponent(lines.join("\n"));
    });
  }

  var submitBtn = document.getElementById("submitOrderBtn");
  if (submitBtn){
    submitBtn.addEventListener("click", function(){
      var msg = document.getElementById("orderMsg");
      msg.innerHTML = "";
      var items = [];
      Object.keys(cart).forEach(function(key){
        var entry = cart[key];
        if (entry && entry.qty > 0){
          items.push({
            product_id: entry.product_id,
            variant_id: entry.variant_id || "",
            addon_variant_ids: Array.isArray(entry.addon_variant_ids) ? entry.addon_variant_ids : [],
            qty: entry.qty,
            item_note: entry.item_note || ""
          });
        }
      });
      if (!items.length){
        msg.appendChild(el("div", "msg err", "Keranjang masih kosong."));
        return;
      }
      var name = (document.getElementById("custName").value || "").trim();
      var wa = (document.getElementById("custWa").value || "").trim();
      if (!name){
        msg.appendChild(el("div", "msg err", "Nama pemesan wajib diisi."));
        return;
      }
      if (!wa || wa.replace(/\D/g, "").length < 9){
        msg.appendChild(el("div", "msg err", "Nomor WhatsApp aktif wajib diisi."));
        return;
      }
      var pm = PAYMENTS[Number(paySel.value) || 0] || { method_type: "QRIS", id: "" };
      submitBtn.disabled = true;
      submitBtn.textContent = "Mengirim...";
      fetch("order.php?action=create_order", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          outlet: CFG.outlet,
          service_mode: serviceMode,
          table_code: serviceMode === "DINE_IN" ? (CFG.tableCode || "") : "",
          v: CFG.v || 0,
          sig: CFG.sig || "",
          customer_name: name,
          customer_whatsapp: wa,
          customer_note: (document.getElementById("custNote").value || "").trim(),
          payment_method: pm.method_type || "QRIS",
          payment_method_id: pm.id || "",
          items: items
        })
      }).then(function(r){ return r.json().then(function(j){ return { ok: r.ok, data: j }; }); })
      .then(function(res){
        if (!res.ok || res.data.ok === false){
          msg.appendChild(el("div", "msg err", (res.data && res.data.message) ? res.data.message : "Gagal mengirim pesanan."));
        } else {
          var qno = res.data.queue_code || "";
          msg.appendChild(el("div", "msg ok", "Pesanan berhasil dikirim!" + (qno ? (" Nomor Antrean: " + qno) : "")));
          if (res.data.order_id && res.data.tracking_token) {
            saveTicket(res.data.order_id, res.data.tracking_token);
            cartOpen = false;
            startPolling();
            document.getElementById("orderStatusPanel").scrollIntoView({behavior:"smooth", block:"start"});
          }
          cart = {};
          renderGrid(); renderCart();
        }
      }).catch(function(){
        msg.appendChild(el("div", "msg err", "Koneksi bermasalah. Silakan coba lagi."));
      }).finally(function(){
        submitBtn.disabled = false;
        submitBtn.textContent = "Kirim Pesanan";
      });
    });
  }

  renderCats();
  renderGrid();
  renderCart();
  if (loadTicket()) {
    startPolling();
  }
})();
</script>
</body>
</html>
