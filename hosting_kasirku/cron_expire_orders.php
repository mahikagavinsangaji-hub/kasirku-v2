<?php
/**
 * Kasir KU — Cron Job Auto-Batal Pesanan Non-Tunai Lewat 5 Menit
 *
 * Cara pakai di cPanel Cron Jobs (disarankan setiap 1 atau 5 menit):
 *   php /home/USER/public_html/kasirku/cron_expire_orders.php
 *
 * Atau via HTTP Cron (opsional, wajib menyertakan key rahasia):
 *   https://mahika.mitraweb.it/kasirku/cron_expire_orders.php?key=<cron_secret>
 *
 * Nilai cron_secret dapat ditambahkan ke config.local.php ('cron_secret' => '...').
 * Jika belum diset, server menurunkan kunci deterministik dari HMAC-SHA256 jwt_secret.
 */

declare(strict_types=1);

require_once __DIR__ . '/v2/helpers.php';
require_once __DIR__ . '/v2/v2_helpers.php';

try {
    $config = kasirku_load_config(__DIR__ . '/v2');
    $isCli = (PHP_SAPI === 'cli');

    if (!$isCli) {
        header('Content-Type: application/json; charset=utf-8');
        header('X-Content-Type-Options: nosniff');
        header('Cache-Control: no-store');

        $explicitSecret = trim((string)($config['cron_secret'] ?? ''));
        $jwtSecret = trim((string)($config['jwt_secret'] ?? ''));
        $expectedSecret = ($explicitSecret !== '' && !kasirku_is_placeholder_value($explicitSecret))
            ? $explicitSecret
            : (($jwtSecret !== '' && !kasirku_is_placeholder_value($jwtSecret))
                ? substr(hash_hmac('sha256', 'kasirku-cron-expire-v2', $jwtSecret), 0, 32)
                : '');

        $providedKey = trim((string)($_GET['key'] ?? kasirku_get_header('X-Cron-Key')));
        if ($expectedSecret === '' || $providedKey === '' || !hash_equals($expectedSecret, $providedKey)) {
            http_response_code(403);
            echo json_encode(['ok' => false, 'error' => 'FORBIDDEN'], JSON_UNESCAPED_UNICODE);
            exit;
        }
    }

    $pdo = kasirku_connect_pdo($config);
    $expiredCount = kasirku_v2_expire_unpaid_orders($pdo);

    $result = [
        'ok' => true,
        'expired_count' => $expiredCount,
        'checked_at_ms' => kasirku_now_ms(),
    ];

    if ($isCli) {
        echo json_encode($result, JSON_UNESCAPED_UNICODE) . PHP_EOL;
    } else {
        echo json_encode($result, JSON_UNESCAPED_UNICODE);
    }
} catch (Throwable $e) {
    error_log('[kasirku][cron_expire_orders] ' . $e->getMessage());
    if (PHP_SAPI !== 'cli') {
        http_response_code(500);
        header('Content-Type: application/json; charset=utf-8');
    }
    echo json_encode(['ok' => false, 'error' => 'CRON_ERROR'], JSON_UNESCAPED_UNICODE) . (PHP_SAPI === 'cli' ? PHP_EOL : '');
    exit(1);
}
