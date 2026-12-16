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

$configPath = __DIR__ . '/config.php';
if (!file_exists($configPath)) {
    if (PHP_SAPI === 'cli') {
        fwrite(STDERR, "CONFIG_MISSING: api/config.php tidak ditemukan.\n");
        exit(1);
    }
    kasirku_error('File api/config.php belum ditemukan di server.', 500, 'CONFIG_MISSING');
}
$config = require $configPath;

$isCli = (PHP_SAPI === 'cli');
if (!$isCli) {
    $expectedSecret = trim((string)($config['cron_secret'] ?? ''));
    $isPlaceholder = $expectedSecret === '' ||
        str_starts_with($expectedSecret, 'ISI_') ||
        str_starts_with($expectedSecret, 'GANTI_');
    if ($isPlaceholder || strlen($expectedSecret) < 16) {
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
    $dsn = sprintf(
        'mysql:host=%s;port=%d;dbname=%s;charset=%s',
        $config['db_host'] ?? 'localhost',
        (int)($config['db_port'] ?? 3306),
        $config['db_name'] ?? '',
        $config['db_charset'] ?? 'utf8mb4'
    );
    $pdo = new PDO($dsn, (string)($config['db_user'] ?? ''), (string)($config['db_pass'] ?? ''), [
        PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
        PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
        PDO::ATTR_EMULATE_PREPARES => false,
    ]);
} catch (Throwable $e) {
    if ($isCli) {
        fwrite(STDERR, "DB_CONNECTION_FAILED: Gagal terhubung ke database.\n");
        exit(1);
    }
    kasirku_error('Koneksi database MySQL gagal.', 500, 'DB_CONNECTION_FAILED');
}

try {
    $result = kasirku_cleanup_expired_tables($pdo, $config);
    if ($isCli) {
        echo json_encode($result, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES) . PHP_EOL;
        exit(0);
    }
    kasirku_json_response($result);
} catch (Throwable $e) {
    if ($isCli) {
        fwrite(STDERR, 'CLEANUP_FAILED: ' . $e->getMessage() . "\n");
        exit(1);
    }
    kasirku_error('Proses pembersihan tabel kedaluwarsa gagal.', 500, 'CLEANUP_FAILED');
}
