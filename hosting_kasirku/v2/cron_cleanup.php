<?php
/**
 * Kasir KU — Scheduled Cron Cleanup Script (api_rate_limits & auth_otps)
 *
 * Cara jalankan via Cron Job cPanel (disarankan setiap 15 menit):
 *   */15 * * * * php -q /home/USERNAME/public_html/kasirku/api/cron_cleanup.php >/dev/null 2>&1
 *
 * Jika dipanggil lewat HTTP (misal cron eksternal), WAJIB isi 'cron_secret' di api/config.php
 * dan kirim header HTTP:  X-Cron-Key: <nilai_cron_secret>
 */

declare(strict_types=1);

require_once __DIR__ . '/helpers.php';
require_once __DIR__ . '/rate_limit_and_pagination.php';
require_once __DIR__ . '/v2_helpers.php';

$isCli = (PHP_SAPI === 'cli');

try {
    $config = kasirku_load_config(__DIR__);
} catch (RuntimeException $e) {
    $rawMsg = $e->getMessage();
    $cleanMsg = trim((string)preg_replace('/^[A-Z_]+:\s*/', '', $rawMsg));
    if ($isCli) {
        fwrite(STDERR, $rawMsg . "\n");
        exit(1);
    }
    kasirku_error($cleanMsg !== '' ? $cleanMsg : 'File api/config.php tidak valid.', 500, 'CONFIG_MISSING');
}

if (!$isCli) {
    $expectedSecret = trim((string)($config['cron_secret'] ?? ''));
    if (kasirku_is_placeholder_value($expectedSecret) || strlen($expectedSecret) < 16) {
        kasirku_error(
            'Eksekusi HTTP cron dinonaktifkan. Jalankan via CLI Cron cPanel atau atur cron_secret (>= 16 karakter) di api/config.php.',
            403,
            'CRON_HTTP_DISABLED'
        );
    }
    $providedSecret = kasirku_get_header('X-Cron-Key');
    if ($providedSecret === '' || !hash_equals($expectedSecret, $providedSecret)) {
        kasirku_error('Header X-Cron-Key tidak valid.', 403, 'INVALID_CRON_KEY');
    }
}

try {
    $pdo = kasirku_connect_pdo($config);
} catch (RuntimeException $e) {
    $rawMsg = $e->getMessage();
    $cleanMsg = trim((string)preg_replace('/^[A-Z_]+:\s*/', '', $rawMsg));
    if ($isCli) {
        fwrite(STDERR, $rawMsg . "\n");
        exit(1);
    }
    kasirku_error($cleanMsg !== '' ? $cleanMsg : 'Koneksi database MySQL gagal.', 500, 'DB_CONNECTION_FAILED');
}

try {
    $result = kasirku_cleanup_expired_tables($pdo, $config);
    try {
        $result['payment_proofs_cleanup'] = kasirku_v2_cleanup_old_payment_proofs($pdo, $config);
    } catch (Throwable $proofErr) {
        // Aman bila schema_v2.sql (order_payments) belum diimpor
        $result['payment_proofs_cleanup'] = [
            'skipped' => true,
            'reason' => 'table_not_ready_or_error',
        ];
        error_log('[kasirku][v2][cron] Payment proof cleanup skipped: ' . $proofErr->getMessage());
    }
    if ($isCli) {
        echo json_encode($result, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES) . PHP_EOL;
        exit(0);
    }
    kasirku_json_response($result);
} catch (Throwable $e) {
    error_log('[kasirku][cron] Cleanup failed: ' . $e->getMessage());
    if ($isCli) {
        fwrite(STDERR, 'CLEANUP_FAILED: ' . $e->getMessage() . "\n");
        exit(1);
    }
    kasirku_error('Proses pembersihan tabel kedaluwarsa gagal.', 500, 'CLEANUP_FAILED');
}
