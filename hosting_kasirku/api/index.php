<?php
/**
 * Kasir KU — Entry Point REST API Hosting Pribadi
 * URL target: https://mahika.mitraweb.it/kasirku/api/...
 */

declare(strict_types=1);

header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Methods: GET, POST, PUT, DELETE, OPTIONS');
header('Access-Control-Allow-Headers: Content-Type, Authorization, X-Client-Key, X-Cashier-Email, X-Device-Phone, X-Device-Label');

if (($_SERVER['REQUEST_METHOD'] ?? 'GET') === 'OPTIONS') {
    http_response_code(204);
    exit;
}

require_once __DIR__ . '/helpers.php';
require_once __DIR__ . '/rate_limit_and_pagination.php';
require_once __DIR__ . '/sync_routes.php';
require_once __DIR__ . '/auth_routes.php';

$configPath = __DIR__ . '/config.php';
if (!file_exists($configPath)) {
    kasirku_error('File api/config.php belum ditemukan di server.', 500, 'CONFIG_MISSING');
}
$config = require $configPath;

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
    kasirku_error('Koneksi database MySQL gagal. Periksa pengaturan di api/config.php.', 500, 'DB_CONNECTION_FAILED');
}

// Normalisasi path route agar selalu berbentuk '/health', '/auth/login', '/sync/products', dll.
$route = '';
if (isset($_GET['route'])) {
    $route = '/' . trim((string)$_GET['route'], '/');
} else {
    $uriPath = (string)parse_url($_SERVER['REQUEST_URI'] ?? '/', PHP_URL_PATH);
    $pos = strpos($uriPath, '/api/');
    if ($pos !== false) {
        $route = '/' . trim(substr($uriPath, $pos + 5), '/');
    } else {
        $route = '/';
    }
}
if ($route === '') {
    $route = '/';
}

$method = strtoupper((string)($_SERVER['REQUEST_METHOD'] ?? 'GET'));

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
if ($method === 'GET' && ($route === '/' || $route === '/health' || $route === '/support' || $route === '/config')) {
    $csWa = trim((string)($config['cs_whatsapp'] ?? ''));
    kasirku_json_response([
        'ok' => true,
        'status' => 'healthy',
        'service' => 'kasirku-private-api',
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
    $uploadDir = dirname(__DIR__) . '/uploads/' . $folder;
    if (!is_dir($uploadDir) && !mkdir($uploadDir, 0755, true) && !is_dir($uploadDir)) {
        kasirku_error('Server gagal membuat folder penyimpanan gambar.', 500, 'UPLOAD_DIR_ERROR');
    }

    $safeFileName = 'img_' . date('Ymd_His') . '_' . bin2hex(random_bytes(5)) . '.' . $extMap[$mime];
    $destPath = $uploadDir . '/' . $safeFileName;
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

kasirku_error('Endpoint tidak ditemukan: ' . $method . ' ' . $route, 404, 'ROUTE_NOT_FOUND');
