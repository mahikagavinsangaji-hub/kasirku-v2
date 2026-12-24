<?php
/**
 * Kasir KU — Entry Point REST API Hosting Pribadi
 * URL target: https://mahika.mitraweb.it/kasirku/api/...
 */

declare(strict_types=1);

header('X-Content-Type-Options: nosniff');
header('Cache-Control: no-store');

// Normalisasi path route lebih awal agar header CORS hanya diberikan pada endpoint publik atau origin yang diizinkan
$route = '';
if (isset($_GET['route'])) {
    $route = '/' . trim((string)$_GET['route'], '/');
} else {
    $uriPath = (string)parse_url($_SERVER['REQUEST_URI'] ?? '/', PHP_URL_PATH);
    if (preg_match('#/(?:api|api_v1|api_v2|v1|v2)(?:/(.*))?$#', $uriPath, $rm)) {
        $route = '/' . trim((string)($rm[1] ?? ''), '/');
    } else {
        $route = '/';
    }
}
if ($route === '') {
    $route = '/';
}

$method = strtoupper((string)($_SERVER['REQUEST_METHOD'] ?? 'GET'));
$isPublicHealthRoute = in_array($route, ['/', '/health', '/support', '/config'], true);

require_once __DIR__ . '/helpers.php';
require_once __DIR__ . '/rate_limit_and_pagination.php';
require_once __DIR__ . '/sync_routes.php';
require_once __DIR__ . '/auth_routes.php';
require_once __DIR__ . '/v2_helpers.php';
require_once __DIR__ . '/v2_routes.php';

try {
    $config = kasirku_load_config(__DIR__);
} catch (RuntimeException $e) {
    $rawMsg = $e->getMessage();
    $code = str_starts_with($rawMsg, 'CONFIG_MISSING:') ? 'CONFIG_MISSING' : 'CONFIG_INVALID';
    $cleanMsg = trim((string)preg_replace('/^[A-Z_]+:\s*/', '', $rawMsg));
    kasirku_error($cleanMsg !== '' ? $cleanMsg : 'Konfigurasi server tidak valid.', 500, $code);
}

$requestOrigin = trim((string)($_SERVER['HTTP_ORIGIN'] ?? ''));
$allowedOrigins = $config['allowed_origins'] ?? [];
if ($requestOrigin !== '' && is_array($allowedOrigins) && in_array($requestOrigin, $allowedOrigins, true)) {
    header('Access-Control-Allow-Origin: ' . $requestOrigin);
    header('Vary: Origin');
    header('Access-Control-Allow-Methods: GET, POST, PUT, DELETE, OPTIONS');
    header('Access-Control-Allow-Headers: Content-Type, Authorization, X-Client-Key, X-Cashier-Email, X-Device-Phone, X-Device-Label, Idempotency-Key, X-Order-Token');
} elseif ($isPublicHealthRoute) {
    header('Access-Control-Allow-Origin: *');
    header('Access-Control-Allow-Methods: GET, OPTIONS');
}

if ($method === 'OPTIONS') {
    http_response_code(204);
    exit;
}

if (kasirku_is_placeholder_value((string)($config['jwt_secret'] ?? ''))) {
    error_log('[kasirku][security] jwt_secret di api/config.php masih kosong atau placeholder.');
}

// --- 0. Mode Pemeliharaan Aman (Zero-Downtime Update Hosting) ---
// Aktif jika ada file `maintenance.flag` di folder induk (global untuk v1 & v2),
// di dalam folder versi ini saja (mis. `v2/maintenance.flag`), atau `maintenance_mode => true` di config.
// Endpoint /health tetap dapat diakses admin untuk verifikasi pasca-upload sebelum membuka trafik kembali.
$globalMaintenanceFlagPath = dirname(__DIR__) . '/maintenance.flag';
$localMaintenanceFlagPath = __DIR__ . '/maintenance.flag';
$isMaintenanceMode = file_exists($globalMaintenanceFlagPath)
    || file_exists($localMaintenanceFlagPath)
    || !empty($config['maintenance_mode']);
$activeSlot = basename(__DIR__);
$maintenanceRetryAfter = max(10, min(3600, (int)($config['maintenance_retry_after_seconds'] ?? 30)));
$defaultMaintMsg = 'Server sedang diperbarui sebentar. Transaksi kasir tetap aman disimpan di perangkat dan akan tersinkron otomatis.';
$maintenanceMessage = trim((string)($config['maintenance_message'] ?? ''));
if ($maintenanceMessage === '') {
    $maintenanceMessage = $defaultMaintMsg;
}

if ($isMaintenanceMode && !$isPublicHealthRoute) {
    header('Retry-After: ' . $maintenanceRetryAfter);
    kasirku_error($maintenanceMessage, 503, 'MAINTENANCE_MODE', [
        'maintenance_mode' => true,
        'retry_after_sec' => $maintenanceRetryAfter,
    ]);
}

try {
    $pdo = kasirku_connect_pdo($config);
} catch (RuntimeException $e) {
    if ($isPublicHealthRoute && $isMaintenanceMode) {
        kasirku_json_response([
            'ok' => true,
            'status' => 'maintenance',
            'service' => 'kasirku-private-api',
            'active_slot' => $activeSlot,
            'maintenance_mode' => true,
            'db_connected' => false,
            'tables_ready' => false,
            'message' => $maintenanceMessage,
            'retry_after_sec' => $maintenanceRetryAfter,
            'timestamp' => date(DATE_ATOM),
        ]);
    }
    $cleanMsg = trim((string)preg_replace('/^[A-Z_]+:\s*/', '', $e->getMessage()));
    kasirku_error(
        $cleanMsg !== '' ? $cleanMsg : 'Koneksi database MySQL gagal. Periksa pengaturan di api/config.php.',
        500,
        'DB_CONNECTION_FAILED'
    );
}

// Ekstrak store_id & uid dari JWT terverifikasi agar rate-limit pasca-login dikunci per store_id (bukan bentrok IP Wi-Fi/CGNAT)
$rateStoreId = '';
$rateUid = '';
$bearerForRate = kasirku_extract_bearer_token();
if ($bearerForRate !== '') {
    $rateClaims = kasirku_verify_token($bearerForRate, $config);
    if (is_array($rateClaims)) {
        $rateStoreId = trim((string)($rateClaims['store_id'] ?? ''));
        $rateUid = trim((string)($rateClaims['uid'] ?? ''));
    }
}

// Terapkan rate limiter
kasirku_enforce_rate_limit($pdo, '/api' . $route, $rateUid, $rateStoreId, $config);

// Validasi X-Client-Key jika diaktifkan di config.php
kasirku_verify_client_key($config);

// --- 1. Health & Customer Service Support ---
if ($method === 'GET' && $isPublicHealthRoute) {
    $csWa = trim((string)($config['cs_whatsapp'] ?? ''));
    $smtpHost = trim((string)($config['smtp_host'] ?? ''));
    $smtpUser = trim((string)($config['smtp_user'] ?? ''));
    $smtpPass = trim((string)($config['smtp_pass'] ?? ''));
    $mailConfigured = ($smtpHost === '')
        ? !kasirku_is_placeholder_value((string)($config['mail_from_email'] ?? ''))
        : ($smtpUser !== '' && !kasirku_is_placeholder_value($smtpPass));
    $jwtConfigured = !kasirku_is_placeholder_value((string)($config['jwt_secret'] ?? ''));

    $tablesReady = false;
    $v2TablesReady = false;
    try {
        $tStmt = $pdo->query(
            "SELECT COUNT(DISTINCT table_name) FROM information_schema.tables
             WHERE table_schema = DATABASE()
               AND table_name IN ('users', 'auth_otps', 'store_settings', 'api_rate_limits')"
        );
        $tablesReady = ((int)$tStmt->fetchColumn()) === 4;

        $v2Stmt = $pdo->query(
            "SELECT COUNT(DISTINCT table_name) FROM information_schema.tables
             WHERE table_schema = DATABASE()
               AND table_name IN ('orders', 'order_items', 'outlet_tables', 'payment_methods_config', 'queue_counters', 'reservations', 'fcm_tokens', 'feature_flags', 'audit_logs_v2', 'app_releases')"
        );
        $v2TablesReady = ((int)$v2Stmt->fetchColumn()) === 10;
    } catch (Throwable $ignore) {
        $tablesReady = false;
        $v2TablesReady = false;
    }

    kasirku_json_response([
        'ok' => true,
        'status' => $isMaintenanceMode ? 'maintenance' : ($tablesReady ? 'healthy' : 'degraded'),
        'service' => 'kasirku-private-api',
        'active_slot' => $activeSlot,
        'api_version' => '2026.12-v2',
        'maintenance_mode' => $isMaintenanceMode,
        'db_connected' => true,
        'tables_ready' => $tablesReady,
        'v2_tables_ready' => $v2TablesReady,
        'mail_configured' => $mailConfigured,
        'jwt_configured' => $jwtConfigured,
        'config_ready' => $tablesReady && $mailConfigured && $jwtConfigured,
        'min_app_version_code' => max(0, (int)($config['min_app_version_code'] ?? 0)),
        'latest_app_version_code' => max(0, (int)($config['latest_app_version_code'] ?? 0)),
        'cs_whatsapp' => $csWa,
        'customer_service_whatsapp' => $csWa,
        'roll_info_url' => (string)($config['roll_info_url'] ?? 'https://mahika.mitraweb.it/serverol/'),
        'timestamp' => date(DATE_ATOM),
    ]);
}

$body = kasirku_get_json_body();

// --- 2. Auth, OTP & Device Management ---
if ($method === 'POST' && $route === '/auth/send-otp') {
    kasirku_handle_send_otp($pdo, $config, $body, false);
}
if ($method === 'POST' && $route === '/auth/resend-otp') {
    kasirku_handle_send_otp($pdo, $config, $body, true);
}
if ($method === 'POST' && $route === '/auth/verify-otp') {
    kasirku_handle_verify_otp($pdo, $config, $body);
}
if ($method === 'POST' && $route === '/auth/register') {
    kasirku_handle_register($pdo, $config, $body);
}
if ($method === 'POST' && $route === '/auth/login') {
    kasirku_handle_login($pdo, $config, $body);
}
if ($method === 'POST' && $route === '/auth/kasir-login') {
    kasirku_handle_kasir_login($pdo, $config, $body);
}
if ($method === 'POST' && $route === '/auth/device-bind-login') {
    kasirku_handle_device_bind_login($pdo, $config, $body);
}
if ($method === 'POST' && $route === '/auth/device-logout') {
    kasirku_handle_device_logout($pdo, $config);
}
if ($method === 'POST' && $route === '/auth/forgot-credentials') {
    kasirku_handle_forgot_credentials($pdo, $config, $body);
}
if ($method === 'POST' && $route === '/auth/request-phone-change-otp') {
    kasirku_handle_request_phone_change_otp($pdo, $config, $body);
}
if ($method === 'POST' && $route === '/auth/verify-phone-change-otp') {
    kasirku_handle_verify_phone_change_otp($pdo, $config, $body);
}
if ($method === 'POST' && $route === '/auth/request-account-reset-otp') {
    kasirku_handle_request_account_reset_otp($pdo, $config, $body);
}
if ($method === 'POST' && $route === '/auth/verify-account-reset-otp') {
    kasirku_handle_verify_account_reset_otp($pdo, $config, $body);
}
if ($method === 'POST' && $route === '/device/request-transfer') {
    kasirku_handle_device_request_transfer($pdo, $config, $body);
}
if ($method === 'POST' && $route === '/device/verify-transfer-otp') {
    kasirku_handle_device_verify_transfer_otp($pdo, $config, $body);
}
if ($method === 'GET' && $route === '/admin/devices') {
    kasirku_handle_admin_devices_overview($pdo, $config);
}
if ($method === 'POST' && $route === '/admin/devices/unbind') {
    kasirku_handle_admin_device_unbind($pdo, $config, $body);
}
if ($method === 'POST' && $route === '/admin/devices/transfer') {
    kasirku_handle_admin_device_transfer($pdo, $config, $body);
}
if ($method === 'POST' && $route === '/admin/devices/block') {
    kasirku_handle_admin_device_block($pdo, $config, $body);
}

// --- 3. Sync Data POS (/sync/...) ---
if ($method === 'POST' && $route === '/sync/products/adjust-stock') {
    $authUser = kasirku_require_auth($pdo, $config);
    kasirku_handle_adjust_stock($pdo, (string)$authUser['store_id'], $body);
}

if (preg_match('#^/sync/([a-zA-Z0-9_]+)(?:/(upsert|delete))?$#', $route, $m)) {
    $authUser = kasirku_require_auth($pdo, $config);
    $storeId = (string)$authUser['store_id'];
    $table = $m[1];
    $action = $m[2] ?? '';

    if ($method === 'GET' && $action === '') {
        kasirku_handle_sync_get($pdo, $table, $storeId);
    }
    if ($method === 'POST' && $action === 'upsert') {
        kasirku_handle_sync_upsert($pdo, $table, $storeId, $body);
    }
    if ($method === 'POST' && $action === 'delete') {
        kasirku_handle_sync_delete_ids($pdo, $table, $storeId, $body);
    }
    if ($method === 'DELETE' && $action === '') {
        kasirku_handle_sync_delete_all($pdo, $table, $storeId);
    }
}

// --- 4. Upload Media Gambar (/storage/upload) ---
if ($method === 'POST' && $route === '/storage/upload') {
    $authUser = kasirku_require_auth($pdo, $config);
    if (empty($_FILES['file']) || !is_array($_FILES['file'])) {
        kasirku_error('File gambar tidak ditemukan pada form upload.', 422, 'MISSING_FILE');
    }
    $file = $_FILES['file'];
    if (($file['error'] ?? UPLOAD_ERR_NO_FILE) !== UPLOAD_ERR_OK) {
        kasirku_error('Upload gagal dengan kode error PHP: ' . (int)($file['error'] ?? -1), 400, 'UPLOAD_ERROR');
    }
    $maxBytes = (int)($config['max_upload_bytes'] ?? (5 * 1024 * 1024));
    if (($file['size'] ?? 0) <= 0 || $file['size'] > $maxBytes) {
        kasirku_error('Ukuran gambar melebihi batas maksimal 5 MB.', 422, 'FILE_TOO_LARGE');
    }

    $finfo = new finfo(FILEINFO_MIME_TYPE);
    $mime = (string)$finfo->file((string)$file['tmp_name']);
    $extMap = [
        'image/jpeg' => 'jpg',
        'image/png' => 'png',
        'image/webp' => 'webp',
    ];
    if (!isset($extMap[$mime])) {
        kasirku_error('Hanya gambar JPG, PNG, atau WEBP yang diizinkan.', 422, 'INVALID_IMAGE_TYPE');
    }

    $folderRaw = preg_replace('/[^a-zA-Z0-9_-]/', '', (string)($_POST['folder'] ?? 'kasir-images')) ?? 'kasir-images';
    $folder = $folderRaw !== '' ? $folderRaw : 'kasir-images';
    $uploadsRoot = dirname(__DIR__) . '/uploads';
    if (!is_dir($uploadsRoot) && !mkdir($uploadsRoot, 0755, true) && !is_dir($uploadsRoot)) {
        kasirku_error('Server gagal membuat folder penyimpanan gambar.', 500, 'UPLOAD_DIR_ERROR');
    }
    $uploadDir = $uploadsRoot . '/' . $folder;
    if (!is_dir($uploadDir) && !mkdir($uploadDir, 0755, true) && !is_dir($uploadDir)) {
        kasirku_error('Server gagal membuat folder penyimpanan gambar.', 500, 'UPLOAD_DIR_ERROR');
    }
    $realRoot = realpath($uploadsRoot);
    $realDir = realpath($uploadDir);
    if ($realRoot === false || $realDir === false || !str_starts_with($realDir, $realRoot . DIRECTORY_SEPARATOR)) {
        kasirku_error('Folder tujuan upload tidak valid.', 400, 'INVALID_UPLOAD_FOLDER');
    }

    $safeFileName = 'img_' . date('Ymd_His') . '_' . bin2hex(random_bytes(5)) . '.' . $extMap[$mime];
    $destPath = $realDir . DIRECTORY_SEPARATOR . $safeFileName;
    if (!move_uploaded_file((string)$file['tmp_name'], $destPath)) {
        kasirku_error('Gagal memindahkan file upload ke direktori server.', 500, 'MOVE_UPLOAD_FAILED');
    }

    $baseUrl = rtrim((string)($config['base_url'] ?? 'https://mahika.mitraweb.it/kasirku'), '/');
    kasirku_json_response([
        'ok' => true,
        'url' => $baseUrl . '/uploads/' . $folder . '/' . $safeFileName,
        'store_id' => $authUser['store_id'],
    ]);
}

// --- 5. Endpoint Tambahan API v2 (Menu Pesanan, QR Meja, QRIS/Transfer Toko, Reservasi, FCM) ---
if (kasirku_v2_dispatch_routes($pdo, $config, $method, $route, $body)) {
    exit;
}

kasirku_error('Endpoint tidak ditemukan: ' . $method . ' ' . $route, 404, 'ROUTE_NOT_FOUND');
