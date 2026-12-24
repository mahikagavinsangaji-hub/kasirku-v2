<?php
/**
 * Kasir KU — Private Hosting Rate-Limiter & Sync Pagination Module
 * Compatible with PHP 8.0+ & MySQL/MariaDB (InnoDB) via PDO.
 */

declare(strict_types=1);

/**
 * Resolves the caller IP address safely without trusting arbitrary multi-hop headers blindly.
 */
function kasirku_client_ip(): string
{
    $remote = trim((string)($_SERVER['REMOTE_ADDR'] ?? '0.0.0.0'));
    if (!empty($_SERVER['HTTP_CF_CONNECTING_IP'])) {
        $cfIp = trim((string)$_SERVER['HTTP_CF_CONNECTING_IP']);
        if (filter_var($cfIp, FILTER_VALIDATE_IP)) {
            return $cfIp;
        }
    }
    return filter_var($remote, FILTER_VALIDATE_IP) ? $remote : '0.0.0.0';
}

/**
 * Maps an API route path to its rate-limit policy: [bucketGroup, maxRequests, windowSeconds].
 * Limits are tuned for multi-device store networks (multiple cashiers on shared shop Wi-Fi / CGNAT),
 * with higher ceilings when authenticated requests are scoped by verified store_id + uid.
 */
function kasirku_rate_limit_policy(
    string $routePath,
    bool $isAuthenticatedStore = false,
    array $config = []
): array {
    $normalized = strtolower(trim($routePath));
    if (str_contains($normalized, '/auth/send-otp') ||
        str_contains($normalized, '/auth/resend-otp') ||
        str_contains($normalized, '/auth/forgot-credentials') ||
        str_contains($normalized, '/auth/request-account-reset-otp') ||
        str_contains($normalized, '/auth/request-phone-change-otp') ||
        str_contains($normalized, '/device/request-transfer')
    ) {
        $group = 'auth_otp';
        // Longgar untuk pendaftaran massal / Wi-Fi bersama; proteksi anti-spam dikunci per-email di auth_routes.php
        $defaultPolicy = [$group, 120, 120];
    } elseif (str_contains($normalized, '/auth/') || str_contains($normalized, '/device/') || str_contains($normalized, '/admin/')) {
        $group = 'auth_login';
        $defaultPolicy = [$group, 180, 60];
    } elseif (str_contains($normalized, '/storage/upload')) {
        $group = 'storage_upload';
        $defaultPolicy = [$group, $isAuthenticatedStore ? 90 : 60, 60];
    } elseif (str_contains($normalized, '/sync/')) {
        $group = 'sync_api';
        $defaultPolicy = [$group, $isAuthenticatedStore ? 600 : 360, 60];
    } else {
        $group = 'general_api';
        $defaultPolicy = [$group, $isAuthenticatedStore ? 500 : 300, 60];
    }

    $override = $config['rate_limits'][$group] ?? null;
    if (is_array($override)) {
        $max = max(1, (int)($override['max'] ?? $defaultPolicy[1]));
        $win = max(10, (int)($override['window'] ?? $defaultPolicy[2]));
        return [$group, $max, $win];
    }
    return $defaultPolicy;
}

/**
 * Atomic fixed-window rate limiter backed by MySQL `api_rate_limits`.
 * - Authenticated requests (with verified store_id from JWT) are bucketed by store_id (+ uid),
 *   eliminating cross-store collisions on shared Wi-Fi / CGNAT IPs.
 * - Pre-auth requests fall back to client IP bucketing with multi-device store headroom.
 * Emits HTTP 429 + Retry-After header and terminates when exceeded.
 */
function kasirku_enforce_rate_limit(
    PDO $pdo,
    string $routePath,
    string $userIdentity = '',
    string $storeId = '',
    array $config = []
): void {
    $cleanStoreId = trim($storeId);
    $cleanUid = trim($userIdentity);
    $isAuthStore = $cleanStoreId !== '';

    [$group, $maxHits, $windowSec] = kasirku_rate_limit_policy($routePath, $isAuthStore, $config);
    if ($isAuthStore) {
        $storeHash = substr(sha1($cleanStoreId), 0, 24);
        $userHash = $cleanUid !== '' ? substr(sha1($cleanUid), 0, 16) : 'store';
        $bucketKey = substr($group . ':s:' . $storeHash . ':u:' . $userHash, 0, 160);
    } else {
        $ip = kasirku_client_ip();
        $identityPart = $cleanUid !== '' ? sha1($cleanUid) : sha1($ip);
        $bucketKey = substr($group . ':' . $ip . ':' . $identityPart, 0, 160);
    }
    $now = time();

    try {
        $pdo->beginTransaction();

        // Race-safe bucket initialization untuk lonjakan pendaftaran massal bersamaan
        $initStmt = $pdo->prepare(
            'INSERT IGNORE INTO api_rate_limits (bucket_key, window_start_sec, hit_count, blocked_until_sec) VALUES (?, ?, 0, 0)'
        );
        $initStmt->execute([$bucketKey, $now]);

        $selectStmt = $pdo->prepare(
            'SELECT window_start_sec, hit_count, blocked_until_sec FROM api_rate_limits WHERE bucket_key = ? FOR UPDATE'
        );
        $selectStmt->execute([$bucketKey]);
        $row = $selectStmt->fetch(PDO::FETCH_ASSOC);

        if (!$row) {
            $pdo->commit();
            return;
        }

        $windowStart = (int)$row['window_start_sec'];
        $hitCount = (int)$row['hit_count'];
        $blockedUntil = (int)$row['blocked_until_sec'];

        if ($blockedUntil > $now) {
            $retryAfter = max(1, $blockedUntil - $now);
            $pdo->commit();
            kasirku_send_rate_limit_response($retryAfter, $maxHits);
        }

        if (($now - $windowStart) >= $windowSec) {
            $windowStart = $now;
            $hitCount = 1;
            $blockedUntil = 0;
        } else {
            $hitCount++;
            if ($hitCount > $maxHits) {
                $retryAfter = max(1, ($windowStart + $windowSec) - $now);
                $blockedUntil = $now + $retryAfter;
                $blockStmt = $pdo->prepare(
                    'UPDATE api_rate_limits SET hit_count = ?, blocked_until_sec = ? WHERE bucket_key = ?'
                );
                $blockStmt->execute([$hitCount, $blockedUntil, $bucketKey]);
                $pdo->commit();
                kasirku_send_rate_limit_response($retryAfter, $maxHits);
            }
        }

        $updateStmt = $pdo->prepare(
            'UPDATE api_rate_limits SET window_start_sec = ?, hit_count = ?, blocked_until_sec = ? WHERE bucket_key = ?'
        );
        $updateStmt->execute([$windowStart, $hitCount, $blockedUntil, $bucketKey]);
        $pdo->commit();

        header('X-RateLimit-Limit: ' . $maxHits);
        header('X-RateLimit-Remaining: ' . max(0, $maxHits - $hitCount));
        header('X-RateLimit-Scope: ' . ($isAuthStore ? 'store' : 'ip'));

        // Pembersihan ringan (0.2% peluang) agar tidak membebani lonjakan registrasi
        if (random_int(1, 500) === 1) {
            $cutoffSec = $now - max(300, (int)($config['rate_limit_retention_seconds'] ?? 3600));
            $trimStmt = $pdo->prepare(
                'DELETE FROM api_rate_limits WHERE blocked_until_sec <= ? AND window_start_sec < ? LIMIT 250'
            );
            $trimStmt->execute([$now, $cutoffSec]);
        }
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        // Fail open only if rate_limit table has not been migrated yet; never crash legitimate traffic.
    }
}

/**
 * Per-email atomic rate limiter for OTP send/verify and password recovery.
 * Protects individual mailboxes from spam/brute-force without blocking mass registration on shared Wi-Fi/CGNAT.
 */
function kasirku_enforce_email_otp_limit(
    PDO $pdo,
    string $email,
    string $purpose,
    int $defaultMaxHits,
    int $defaultWindowSec,
    array $config = []
): void {
    $cleanEmail = strtolower(trim($email));
    if ($cleanEmail === '') {
        return;
    }

    $overrideKey = 'email_' . $purpose;
    $override = $config['rate_limits'][$overrideKey] ?? null;
    $maxHits = is_array($override) ? max(1, (int)($override['max'] ?? $defaultMaxHits)) : $defaultMaxHits;
    $windowSec = is_array($override) ? max(30, (int)($override['window'] ?? $defaultWindowSec)) : $defaultWindowSec;

    $bucketKey = substr('email:' . $purpose . ':' . sha1($cleanEmail), 0, 160);
    $now = time();

    try {
        $pdo->beginTransaction();

        $initStmt = $pdo->prepare(
            'INSERT IGNORE INTO api_rate_limits (bucket_key, window_start_sec, hit_count, blocked_until_sec) VALUES (?, ?, 0, 0)'
        );
        $initStmt->execute([$bucketKey, $now]);

        $selectStmt = $pdo->prepare(
            'SELECT window_start_sec, hit_count, blocked_until_sec FROM api_rate_limits WHERE bucket_key = ? FOR UPDATE'
        );
        $selectStmt->execute([$bucketKey]);
        $row = $selectStmt->fetch(PDO::FETCH_ASSOC);

        if (!$row) {
            $pdo->commit();
            return;
        }

        $windowStart = (int)$row['window_start_sec'];
        $hitCount = (int)$row['hit_count'];
        $blockedUntil = (int)$row['blocked_until_sec'];

        if ($blockedUntil > $now) {
            $retryAfter = max(1, $blockedUntil - $now);
            $pdo->commit();
            kasirku_send_rate_limit_response($retryAfter, $maxHits);
        }

        if (($now - $windowStart) >= $windowSec) {
            $windowStart = $now;
            $hitCount = 1;
            $blockedUntil = 0;
        } else {
            $hitCount++;
            if ($hitCount > $maxHits) {
                $retryAfter = max(1, ($windowStart + $windowSec) - $now);
                $blockedUntil = $now + $retryAfter;
                $blockStmt = $pdo->prepare(
                    'UPDATE api_rate_limits SET hit_count = ?, blocked_until_sec = ? WHERE bucket_key = ?'
                );
                $blockStmt->execute([$hitCount, $blockedUntil, $bucketKey]);
                $pdo->commit();
                kasirku_send_rate_limit_response($retryAfter, $maxHits);
            }
        }

        $updateStmt = $pdo->prepare(
            'UPDATE api_rate_limits SET window_start_sec = ?, hit_count = ?, blocked_until_sec = ? WHERE bucket_key = ?'
        );
        $updateStmt->execute([$windowStart, $hitCount, $blockedUntil, $bucketKey]);
        $pdo->commit();
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
    }
}

/**
 * Purges expired rows from `api_rate_limits` and `auth_otps` in safe InnoDB batches.
 * Intended to be invoked periodically by `api/cron_cleanup.php` via cPanel/system Cron.
 */
function kasirku_cleanup_expired_tables(PDO $pdo, array $config = []): array
{
    $nowSec = time();
    $nowMs = (int)floor(microtime(true) * 1000);

    $rateRetentionSec = max(300, (int)($config['rate_limit_retention_seconds'] ?? 3600));
    $otpExpiredGraceSec = max(60, (int)($config['otp_cleanup_grace_seconds'] ?? 3600));
    $otpUsedRetentionSec = max(300, (int)($config['otp_used_retention_seconds'] ?? 86400));

    $rateCutoffSec = $nowSec - $rateRetentionSec;
    $otpExpireCutoffMs = $nowMs - ($otpExpiredGraceSec * 1000);
    $otpUsedCutoffMs = $nowMs - ($otpUsedRetentionSec * 1000);

    $batchLimit = 2000;
    $maxBatches = 25;

    $deletedRateLimits = 0;
    $rateStmt = $pdo->prepare(
        sprintf(
            'DELETE FROM api_rate_limits WHERE blocked_until_sec <= ? AND window_start_sec < ? LIMIT %d',
            $batchLimit
        )
    );
    for ($i = 0; $i < $maxBatches; $i++) {
        $rateStmt->execute([$nowSec, $rateCutoffSec]);
        $affected = $rateStmt->rowCount();
        $deletedRateLimits += $affected;
        if ($affected < $batchLimit) {
            break;
        }
    }

    $deletedOtps = 0;
    $otpStmt = $pdo->prepare(
        sprintf(
            'DELETE FROM auth_otps WHERE expires_at_ms < ? OR (used_at_ms IS NOT NULL AND used_at_ms < ?) LIMIT %d',
            $batchLimit
        )
    );
    for ($i = 0; $i < $maxBatches; $i++) {
        $otpStmt->execute([$otpExpireCutoffMs, $otpUsedCutoffMs]);
        $affected = $otpStmt->rowCount();
        $deletedOtps += $affected;
        if ($affected < $batchLimit) {
            break;
        }
    }

    return [
        'ok' => true,
        'deleted_rate_limits' => $deletedRateLimits,
        'deleted_otps' => $deletedOtps,
        'ran_at' => date(DATE_ATOM),
    ];
}

function kasirku_send_rate_limit_response(int $retryAfterSec, int $limit): never
{
    http_response_code(429);
    header('Content-Type: application/json; charset=utf-8');
    header('X-Content-Type-Options: nosniff');
    header('Cache-Control: no-store');
    header('Retry-After: ' . $retryAfterSec);
    header('X-RateLimit-Limit: ' . $limit);
    header('X-RateLimit-Remaining: 0');
    echo json_encode([
        'ok' => false,
        'code' => 'RATE_LIMITED',
        'retry_after_sec' => $retryAfterSec,
        'message' => "Terlalu banyak permintaan dalam waktu singkat. Coba lagi dalam {$retryAfterSec} detik.",
    ], JSON_UNESCAPED_UNICODE);
    exit;
}

/**
 * Strict allowlist of syncable tables and their primary-key + delta-timestamp columns.
 */
function kasirku_sync_table_spec(string $table): ?array
{
    $map = [
        'users' => ['pk' => 'id', 'ts' => 'updated_at_ms'],
        'store_settings' => ['pk' => 'id', 'ts' => 'updated_at_ms'],
        'products' => ['pk' => 'id', 'ts' => 'updated_at_ms'],
        'customers' => ['pk' => 'id', 'ts' => 'updated_at_ms'],
        'transactions' => ['pk' => 'id_transaksi', 'ts' => 'updated_at_ms'],
        'cash_flows' => ['pk' => 'id_kas', 'ts' => 'updated_at_ms'],
        'suppliers' => ['pk' => 'id', 'ts' => 'updated_at_ms'],
        'stock_movements' => ['pk' => 'id', 'ts' => 'updated_at_ms'],
        'stock_opname' => ['pk' => 'id', 'ts' => 'updated_at_ms'],
        'product_discounts' => ['pk' => 'product_id', 'ts' => 'updated_at_ms'],
        'activity_logs' => ['pk' => 'id', 'ts' => 'created_at_ms'],
        'tutup_kasir' => ['pk' => 'id', 'ts' => 'created_at_ms'],
        'promo_vouchers' => ['pk' => 'id', 'ts' => 'updated_at_ms'],
        'sales_returns' => ['pk' => 'id', 'ts' => 'updated_at_ms'],
        'custom_items_history' => ['pk' => 'id', 'ts' => 'last_used_at_ms'],
    ];
    return $map[$table] ?? null;
}

/**
 * Fetches paginated rows for GET /api/sync/{table} using parameterized queries only.
 * Supports ?limit=200&offset=0&updated_after_ms=...&cursor=...
 */
function kasirku_fetch_paginated_sync_rows(
    PDO $pdo,
    string $table,
    ?string $scopeColumn,
    ?string $scopeValue,
    array $queryParams
): array {
    $spec = kasirku_sync_table_spec($table);
    if ($spec === null) {
        http_response_code(404);
        return ['ok' => false, 'code' => 'UNKNOWN_TABLE', 'message' => 'Tabel sinkronisasi tidak dikenal.'];
    }

    $pkCol = $spec['pk'];
    $tsCol = $spec['ts'];

    $rawLimit = isset($queryParams['limit']) ? (int)$queryParams['limit'] : 200;
    $limit = max(1, min(500, $rawLimit));

    $rawOffset = isset($queryParams['offset']) ? (int)$queryParams['offset'] : 0;
    $offset = max(0, $rawOffset);

    $updatedAfterMs = isset($queryParams['updated_after_ms']) ? (int)$queryParams['updated_after_ms'] : 0;
    $cursorId = isset($queryParams['cursor']) ? trim((string)$queryParams['cursor']) : '';

    $whereClauses = [];
    $params = [];

    if ($scopeColumn !== null && preg_match('/^[a-zA-Z0-9_]+$/', $scopeColumn) && $scopeValue !== null) {
        $whereClauses[] = "`{$scopeColumn}` = ?";
        $params[] = $scopeValue;
    }

    if ($updatedAfterMs > 0) {
        $whereClauses[] = "`{$tsCol}` >= ?";
        $params[] = $updatedAfterMs;
    }

    if ($cursorId !== '') {
        $whereClauses[] = "`{$pkCol}` > ?";
        $params[] = $cursorId;
        $offset = 0; // Keyset cursor takes precedence over numeric offset
    }

    $whereSql = count($whereClauses) > 0 ? ('WHERE ' . implode(' AND ', $whereClauses)) : '';
    $fetchLimit = $limit + 1;

    $sql = sprintf(
        'SELECT * FROM `%s` %s ORDER BY `%s` ASC LIMIT %d OFFSET %d',
        $table,
        $whereSql,
        $pkCol,
        $fetchLimit,
        $offset
    );

    $stmt = $pdo->prepare($sql);
    $stmt->execute($params);
    $rows = $stmt->fetchAll(PDO::FETCH_ASSOC);

    $hasMore = count($rows) > $limit;
    if ($hasMore) {
        $rows = array_slice($rows, 0, $limit);
    }

    if ($table === 'users') {
        foreach ($rows as &$r) {
            $r['password'] = '';
            unset($r['otp_code'], $r['otp_expires_at'], $r['session_token']);
        }
        unset($r);
    }

    $nextOffset = $hasMore ? ($offset + count($rows)) : null;
    $lastRow = $hasMore && count($rows) > 0 ? $rows[count($rows) - 1] : null;
    $nextCursor = ($hasMore && $lastRow !== null && isset($lastRow[$pkCol]))
        ? (string)$lastRow[$pkCol]
        : null;

    return [
        'ok' => true,
        'rows' => $rows,
        'pagination' => [
            'limit' => $limit,
            'offset' => $offset,
            'has_more' => $hasMore,
            'next_offset' => $nextOffset,
            'next_cursor' => $nextCursor,
        ],
    ];
}
