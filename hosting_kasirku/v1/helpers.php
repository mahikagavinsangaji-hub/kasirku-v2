<?php
/**
 * Kasir KU — Helper Autentikasi, Keamanan, OTP, & Utilitas Database
 */

declare(strict_types=1);

function kasirku_json_response(array $data, int $status = 200): never
{
    http_response_code($status);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

function kasirku_error(string $message, int $status = 400, string $code = 'ERROR', array $extra = []): never
{
    kasirku_json_response(array_merge([
        'ok' => false,
        'success' => false,
        'code' => $code,
        'message' => $message,
    ], $extra), $status);
}

function kasirku_is_placeholder_value(string $value): bool
{
    $trimmed = trim($value);
    if ($trimmed === '') {
        return true;
    }
    $upper = strtoupper($trimmed);
    foreach (['ISI_', 'GANTI_', 'YOUR_', 'CHANGE_', 'MASUKKAN_'] as $prefix) {
        if (str_starts_with($upper, $prefix)) {
            return true;
        }
    }
    return false;
}

function kasirku_load_config(string $apiDir): array
{
    $configPath = rtrim($apiDir, '/\\') . '/config.php';
    if (!file_exists($configPath)) {
        throw new RuntimeException('CONFIG_MISSING: File api/config.php belum ditemukan di server.');
    }
    $config = require $configPath;
    if (!is_array($config)) {
        throw new RuntimeException('CONFIG_INVALID: Format api/config.php harus mengembalikan array PHP.');
    }

    // 1. Kredensial bersama untuk seluruh versi (public_html/kasirku/config.local.php)
    //    dipakai otomatis oleh folder v1/, v2/, maupun api/ agar upload ulang tidak menimpa setting hosting.
    $sharedLocalConfigPath = dirname(rtrim($apiDir, '/\\')) . '/config.local.php';
    if (file_exists($sharedLocalConfigPath)) {
        $sharedLocal = require $sharedLocalConfigPath;
        if (is_array($sharedLocal)) {
            $config = array_replace_recursive($config, $sharedLocal);
        }
    }

    // 2. Opsional: override khusus per versi (mis. v2/config.local.php atau api/config.local.php)
    $localConfigPath = rtrim($apiDir, '/\\') . '/config.local.php';
    if (file_exists($localConfigPath)) {
        $local = require $localConfigPath;
        if (is_array($local)) {
            $config = array_replace_recursive($config, $local);
        }
    }

    return $config;
}

function kasirku_pdo_create(array $config, string $host, int $port, string $socket): PDO
{
    $dbName = trim((string)($config['db_name'] ?? ''));
    $dbCharset = trim((string)($config['db_charset'] ?? 'utf8mb4')) ?: 'utf8mb4';
    $dbUser = (string)($config['db_user'] ?? '');
    $dbPass = (string)($config['db_pass'] ?? '');

    if ($socket !== '') {
        $dsn = sprintf('mysql:unix_socket=%s;dbname=%s;charset=%s', $socket, $dbName, $dbCharset);
    } else {
        $dsn = sprintf('mysql:host=%s;port=%d;dbname=%s;charset=%s', $host, $port, $dbName, $dbCharset);
    }

    return new PDO($dsn, $dbUser, $dbPass, [
        PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
        PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
        PDO::ATTR_EMULATE_PREPARES => false,
        PDO::ATTR_TIMEOUT => 5,
    ]);
}

function kasirku_connect_pdo(array $config): PDO
{
    $dbName = trim((string)($config['db_name'] ?? ''));
    $dbUser = trim((string)($config['db_user'] ?? ''));
    $dbPass = (string)($config['db_pass'] ?? '');

    if (kasirku_is_placeholder_value($dbName) || kasirku_is_placeholder_value($dbUser) || kasirku_is_placeholder_value($dbPass)) {
        error_log('[kasirku][db] Kredensial MySQL di api/config.php masih kosong atau placeholder.');
        throw new RuntimeException(
            'DB_PLACEHOLDER: Koneksi database MySQL gagal. Nilai db_name, db_user, atau db_pass di api/config.php belum diisi.'
        );
    }

    $host = trim((string)($config['db_host'] ?? 'localhost')) ?: 'localhost';
    $port = max(1, (int)($config['db_port'] ?? 3306));
    $socket = trim((string)($config['db_socket'] ?? ''));

    $attempts = [[$host, $port, $socket]];
    // Beberapa shared hosting menolak socket 'localhost' namun menerima TCP '127.0.0.1'
    if ($socket === '' && strtolower($host) === 'localhost') {
        $attempts[] = ['127.0.0.1', $port, ''];
    }

    $transientCodes = [1040, 1203, 2002, 2006, 2013];
    $lastException = null;

    foreach ($attempts as $idx => [$tryHost, $tryPort, $trySocket]) {
        for ($retry = 0; $retry < 2; $retry++) {
            try {
                return kasirku_pdo_create($config, $tryHost, $tryPort, $trySocket);
            } catch (PDOException $e) {
                $lastException = $e;
                $mysqlCode = (int)($e->errorInfo[1] ?? 0);
                error_log(sprintf(
                    '[kasirku][db] Attempt %d.%d failed (sqlstate=%s code=%d host=%s): %s',
                    $idx + 1,
                    $retry + 1,
                    (string)$e->getCode(),
                    $mysqlCode,
                    $trySocket !== '' ? 'unix_socket' : "{$tryHost}:{$tryPort}",
                    $e->getMessage()
                ));

                // Error autentikasi/database tidak ditemukan (1044/1045/1049) tidak perlu retry
                if (in_array($mysqlCode, [1044, 1045, 1049], true)) {
                    throw new RuntimeException(
                        'DB_AUTH_OR_NAME: Koneksi database MySQL gagal. Periksa db_name, db_user, dan db_pass di api/config.php.',
                        0,
                        $e
                    );
                }

                if ($retry === 0 && in_array($mysqlCode, $transientCodes, true)) {
                    usleep(random_int(150000, 350000));
                    continue;
                }
                break;
            } catch (Throwable $e) {
                $lastException = $e;
                error_log('[kasirku][db] Unexpected connection error: ' . $e->getMessage());
                break;
            }
        }
    }

    throw new RuntimeException(
        'DB_CONNECTION_FAILED: Koneksi database MySQL gagal. Periksa pengaturan di api/config.php.',
        0,
        $lastException
    );
}

function kasirku_now_ms(): int
{
    return (int)floor(microtime(true) * 1000);
}

function kasirku_get_json_body(): array
{
    $raw = file_get_contents('php://input');
    if ($raw === false || trim($raw) === '') {
        return $_POST ?: [];
    }
    $decoded = json_decode($raw, true);
    return is_array($decoded) ? $decoded : [];
}

function kasirku_normalize_email(string $email): string
{
    return strtolower(trim($email));
}

function kasirku_normalize_phone_628(string $raw): string
{
    $digits = preg_replace('/\D+/', '', trim($raw)) ?? '';
    if ($digits === '') {
        return '';
    }
    if (str_starts_with($digits, '08')) {
        $digits = '62' . substr($digits, 1);
    } elseif (str_starts_with($digits, '8')) {
        $digits = '62' . $digits;
    }
    if (preg_match('/^628[0-9]{7,13}$/', $digits)) {
        return $digits;
    }
    return '';
}

function kasirku_normalize_phone_08(string $raw): string
{
    $p628 = kasirku_normalize_phone_628($raw);
    if ($p628 === '') {
        return '';
    }
    return '0' . substr($p628, 2);
}

function kasirku_get_header(string $name): string
{
    $upper = strtoupper(str_replace('-', '_', $name));
    $candidates = [
        'HTTP_' . $upper,
        'REDIRECT_HTTP_' . $upper,
    ];
    if ($upper === 'AUTHORIZATION') {
        $candidates[] = 'Authorization';
    }
    foreach ($candidates as $key) {
        if (!empty($_SERVER[$key])) {
            return trim((string)$_SERVER[$key]);
        }
    }
    if (function_exists('apache_request_headers')) {
        $headers = apache_request_headers();
        if (is_array($headers)) {
            foreach ($headers as $k => $v) {
                if (strcasecmp((string)$k, $name) === 0) {
                    return trim((string)$v);
                }
            }
        }
    }
    return '';
}

function kasirku_verify_client_key(array $config): void
{
    $expected = trim((string)($config['api_client_key'] ?? ''));
    if ($expected === '') {
        return;
    }
    $provided = kasirku_get_header('X-Client-Key');
    if ($provided === '' || !hash_equals($expected, $provided)) {
        kasirku_error(
            'X-Client-Key tidak valid atau belum diisi.',
            403,
            'INVALID_CLIENT_KEY'
        );
    }
}

function kasirku_base64url_encode(string $data): string
{
    return rtrim(strtr(base64_encode($data), '+/', '-_'), '=');
}

function kasirku_base64url_decode(string $data): string
{
    $pad = strlen($data) % 4;
    if ($pad > 0) {
        $data .= str_repeat('=', 4 - $pad);
    }
    $decoded = base64_decode(strtr($data, '-_', '+/'), true);
    return $decoded === false ? '' : $decoded;
}

function kasirku_sign_token(array $payload, array $config): string
{
    $secret = (string)($config['jwt_secret'] ?? '');
    if ($secret === '') {
        $secret = 'kasirku_fallback_secret_change_in_config';
    }
    $ttl = max(3600, (int)($config['token_ttl_seconds'] ?? 2592000));
    $now = time();
    $body = array_merge($payload, [
        'iat' => $now,
        'exp' => $now + $ttl,
    ]);
    $headerB64 = kasirku_base64url_encode((string)json_encode(['alg' => 'HS256', 'typ' => 'JWT']));
    $payloadB64 = kasirku_base64url_encode((string)json_encode($body));
    $sig = hash_hmac('sha256', $headerB64 . '.' . $payloadB64, $secret, true);
    return $headerB64 . '.' . $payloadB64 . '.' . kasirku_base64url_encode($sig);
}

function kasirku_verify_token(string $token, array $config): ?array
{
    $parts = explode('.', trim($token));
    if (count($parts) !== 3) {
        return null;
    }
    [$headerB64, $payloadB64, $sigB64] = $parts;
    $secret = (string)($config['jwt_secret'] ?? '');
    if ($secret === '') {
        $secret = 'kasirku_fallback_secret_change_in_config';
    }
    $expectedSig = kasirku_base64url_encode(
        hash_hmac('sha256', $headerB64 . '.' . $payloadB64, $secret, true)
    );
    if (!hash_equals($expectedSig, $sigB64)) {
        return null;
    }
    $payloadJson = kasirku_base64url_decode($payloadB64);
    $payload = json_decode($payloadJson, true);
    if (!is_array($payload)) {
        return null;
    }
    if (isset($payload['exp']) && (int)$payload['exp'] < time()) {
        return null;
    }
    return $payload;
}

function kasirku_extract_bearer_token(): string
{
    $auth = kasirku_get_header('Authorization');
    if (preg_match('/Bearer\s+(.+)$/i', $auth, $m)) {
        return trim($m[1]);
    }
    return '';
}

function kasirku_require_auth(PDO $pdo, array $config): array
{
    $bearer = kasirku_extract_bearer_token();
    if ($bearer === '') {
        kasirku_error('Header Authorization Bearer diperlukan.', 401, 'UNAUTHORIZED');
    }
    $claims = kasirku_verify_token($bearer, $config);
    if ($claims === null || empty($claims['uid']) || empty($claims['store_id'])) {
        kasirku_error('Token sesi tidak valid atau sudah kedaluwarsa. Silakan login ulang.', 401, 'INVALID_SESSION');
    }

    $stmt = $pdo->prepare('SELECT * FROM users WHERE store_id = ? AND id = ? LIMIT 1');
    $stmt->execute([(string)$claims['store_id'], (string)$claims['uid']]);
    $user = $stmt->fetch(PDO::FETCH_ASSOC);
    if (!$user) {
        kasirku_error('Akun tidak ditemukan atau sudah dihapus.', 401, 'USER_NOT_FOUND');
    }
    if (strtoupper((string)($user['status_akun'] ?? 'ACTIVE')) === 'BLOCKED') {
        kasirku_error('Akun ini sedang diblokir oleh Admin/Pemilik toko.', 403, 'ACCOUNT_BLOCKED');
    }
    return $user;
}

function kasirku_require_admin(array $authUser): void
{
    $role = strtolower(trim((string)($authUser['role'] ?? '')));
    if (!in_array($role, ['admin', 'owner'], true)) {
        kasirku_error('Fitur ini hanya dapat diakses oleh Pemilik/Admin toko.', 403, 'FORBIDDEN_ADMIN_ONLY');
    }
}

function kasirku_generate_otp_code(): string
{
    return str_pad((string)random_int(0, 999999), 6, '0', STR_PAD_LEFT);
}

function kasirku_smtp_read_response($socket): string
{
    $response = '';
    while (($line = fgets($socket, 1024)) !== false) {
        $response .= $line;
        if (isset($line[3]) && $line[3] === ' ') {
            break;
        }
        $meta = stream_get_meta_data($socket);
        if (!empty($meta['timed_out'])) {
            break;
        }
    }
    return $response;
}

function kasirku_smtp_command($socket, string $cmd, array $expectedCodes, string &$lastResp = ''): bool
{
    if ($cmd !== '') {
        fwrite($socket, $cmd . "\r\n");
    }
    $lastResp = trim(kasirku_smtp_read_response($socket));
    $code = (int)substr($lastResp, 0, 3);
    return in_array($code, $expectedCodes, true);
}

function kasirku_send_email_smtp_attempt(
    string $host,
    int $port,
    string $enc,
    string $user,
    string $pass,
    string $fromEmail,
    string $fromName,
    string $toEmail,
    string $subject,
    string $bodyText,
    string &$errorDetail,
    string $bodyHtml = ''
): bool {
    $remote = ($enc === 'ssl' ? 'ssl://' : 'tcp://') . $host . ':' . $port;
    $errno = 0;
    $errstr = '';
    $context = stream_context_create([
        'ssl' => [
            'verify_peer' => true,
            'verify_peer_name' => true,
            'allow_self_signed' => false,
        ],
    ]);
    $socket = @stream_socket_client($remote, $errno, $errstr, 10, STREAM_CLIENT_CONNECT, $context);
    if (!$socket) {
        $errorDetail = "Koneksi SMTP {$host}:{$port} gagal ({$errno}: {$errstr}).";
        return false;
    }
    stream_set_timeout($socket, 10);

    try {
        $lastResp = '';
        if (!kasirku_smtp_command($socket, '', [220], $lastResp)) {
            $errorDetail = "Banner SMTP tidak valid: {$lastResp}";
            return false;
        }
        $rawHttpHost = trim((string)($_SERVER['HTTP_HOST'] ?? 'localhost'));
        $hostNoPort = preg_replace('/:\d+$/', '', $rawHttpHost) ?? 'localhost';
        $ehloHost = preg_replace('/[^a-zA-Z0-9.-]/', '', $hostNoPort) ?: 'localhost';
        if (!kasirku_smtp_command($socket, 'EHLO ' . $ehloHost, [250], $lastResp)) {
            $errorDetail = "EHLO ditolak: {$lastResp}";
            return false;
        }
        if ($enc === 'tls') {
            if (!kasirku_smtp_command($socket, 'STARTTLS', [220], $lastResp)) {
                $errorDetail = "STARTTLS ditolak: {$lastResp}";
                return false;
            }
            $cryptoMethod = STREAM_CRYPTO_METHOD_TLSv1_2_CLIENT;
            if (defined('STREAM_CRYPTO_METHOD_TLSv1_3_CLIENT')) {
                $cryptoMethod |= STREAM_CRYPTO_METHOD_TLSv1_3_CLIENT;
            }
            if (!@stream_socket_enable_crypto($socket, true, $cryptoMethod)) {
                $errorDetail = 'Negosiasi TLS gagal.';
                return false;
            }
            if (!kasirku_smtp_command($socket, 'EHLO ' . $ehloHost, [250], $lastResp)) {
                $errorDetail = "EHLO pasca-TLS ditolak: {$lastResp}";
                return false;
            }
        }
        $authOk = kasirku_smtp_command($socket, 'AUTH LOGIN', [334], $lastResp)
            && kasirku_smtp_command($socket, base64_encode($user), [334], $lastResp)
            && kasirku_smtp_command($socket, base64_encode($pass), [235], $lastResp);
        if (!$authOk) {
            // Fallback ke AUTH PLAIN untuk server Exim/cPanel/Brevo yang tidak memakai AUTH LOGIN
            $plainToken = base64_encode("\0" . $user . "\0" . $pass);
            $authOk = kasirku_smtp_command($socket, 'AUTH PLAIN ' . $plainToken, [235], $lastResp);
        }
        if (!$authOk) {
            $errorDetail = "Autentikasi SMTP gagal (periksa smtp_user / App Password): {$lastResp}";
            return false;
        }
        $cleanFrom = str_replace(["\r", "\n"], '', trim($fromEmail));
        $cleanTo = str_replace(["\r", "\n"], '', trim($toEmail));
        if (!filter_var($cleanFrom, FILTER_VALIDATE_EMAIL) || !filter_var($cleanTo, FILTER_VALIDATE_EMAIL)) {
            $errorDetail = 'Alamat email pengirim atau penerima tidak valid.';
            return false;
        }
        if (!kasirku_smtp_command($socket, 'MAIL FROM:<' . $cleanFrom . '>', [250], $lastResp) ||
            !kasirku_smtp_command($socket, 'RCPT TO:<' . $cleanTo . '>', [250, 251], $lastResp) ||
            !kasirku_smtp_command($socket, 'DATA', [354], $lastResp)
        ) {
            $errorDetail = "Pengirim/penerima SMTP ditolak: {$lastResp}";
            return false;
        }

        $encodedSubject = '=?UTF-8?B?' . base64_encode($subject) . '?=';
        $encodedFromName = '=?UTF-8?B?' . base64_encode($fromName) . '?=';
        $headers = [
            'Date: ' . date('r'),
            'From: ' . $encodedFromName . ' <' . $fromEmail . '>',
            'Reply-To: ' . $fromEmail,
            'To: <' . $toEmail . '>',
            'Subject: ' . $encodedSubject,
            'MIME-Version: 1.0',
        ];
        if (trim($bodyHtml) !== '') {
            $boundary = 'b_' . bin2hex(random_bytes(12));
            $headers[] = 'Content-Type: multipart/alternative; boundary="' . $boundary . '"';
            $mimeBody = implode("\r\n", [
                '--' . $boundary,
                'Content-Type: text/plain; charset=UTF-8',
                'Content-Transfer-Encoding: base64',
                '',
                chunk_split(base64_encode($bodyText)),
                '--' . $boundary,
                'Content-Type: text/html; charset=UTF-8',
                'Content-Transfer-Encoding: base64',
                '',
                chunk_split(base64_encode($bodyHtml)),
                '--' . $boundary . '--',
            ]);
            $message = implode("\r\n", $headers) . "\r\n\r\n" . $mimeBody . "\r\n.";
        } else {
            $headers[] = 'Content-Type: text/plain; charset=UTF-8';
            $headers[] = 'Content-Transfer-Encoding: base64';
            $safeBody = chunk_split(base64_encode($bodyText));
            $message = implode("\r\n", $headers) . "\r\n\r\n" . $safeBody . "\r\n.";
        }
        if (!kasirku_smtp_command($socket, $message, [250], $lastResp)) {
            $errorDetail = "Pengiriman isi email SMTP ditolak: {$lastResp}";
            return false;
        }
        kasirku_smtp_command($socket, 'QUIT', [221, 250], $lastResp);
        return true;
    } finally {
        fclose($socket);
    }
}

function kasirku_send_email_smtp(
    array $config,
    string $toEmail,
    string $subject,
    string $bodyText,
    string &$errorDetail = '',
    string $bodyHtml = ''
): bool {
    $host = trim((string)($config['smtp_host'] ?? ''));
    $port = (int)($config['smtp_port'] ?? 465);
    $enc = strtolower(trim((string)($config['smtp_encryption'] ?? 'ssl')));
    $user = trim((string)($config['smtp_user'] ?? ''));
    $pass = str_replace(' ', '', trim((string)($config['smtp_pass'] ?? '')));
    $fromEmail = trim((string)($config['mail_from_email'] ?? $user));
    $fromName = trim((string)($config['mail_from_name'] ?? 'Kasir KU'));

    if ($host === '' || $user === '' || kasirku_is_placeholder_value($pass)) {
        $errorDetail = 'smtp_pass di api/config.php masih kosong/placeholder (isi dengan App Password Google 16 karakter).';
        return false;
    }

    if (kasirku_send_email_smtp_attempt($host, $port, $enc, $user, $pass, $fromEmail, $fromName, $toEmail, $subject, $bodyText, $errorDetail, $bodyHtml)) {
        return true;
    }

    // Jika port 465 SSL diblokir firewall atau negosiasi TLS gagal, otomatis coba port 587 STARTTLS
    if ($port === 465 && $enc === 'ssl' && (
        str_starts_with($errorDetail, 'Koneksi SMTP') ||
        str_starts_with($errorDetail, 'Banner SMTP') ||
        str_contains($errorDetail, 'Negosiasi TLS')
    )) {
        $fallbackErr = '';
        if (kasirku_send_email_smtp_attempt($host, 587, 'tls', $user, $pass, $fromEmail, $fromName, $toEmail, $subject, $bodyText, $fallbackErr, $bodyHtml)) {
            return true;
        }
        $errorDetail .= ' | Fallback 587: ' . $fallbackErr;
    }

    error_log('[kasirku][smtp] Send failed to ' . $toEmail . ': ' . $errorDetail);
    return false;
}

function kasirku_send_email(array $config, string $toEmail, string $subject, string $bodyText, string &$errorDetail = '', string $bodyHtml = ''): bool
{
    $smtpHost = trim((string)($config['smtp_host'] ?? ''));
    $smtpUser = trim((string)($config['smtp_user'] ?? ''));
    $smtpPass = trim((string)($config['smtp_pass'] ?? ''));

    if ($smtpHost !== '') {
        if ($smtpUser === '' || kasirku_is_placeholder_value($smtpPass)) {
            $errorDetail = 'SMTP diaktifkan di api/config.php tetapi smtp_pass belum diisi (gunakan App Password Google 16 karakter).';
            error_log('[kasirku][smtp] ' . $errorDetail);
            return false;
        }
        return kasirku_send_email_smtp($config, $toEmail, $subject, $bodyText, $errorDetail, $bodyHtml);
    }

    $fromEmail = str_replace(["\r", "\n"], '', trim((string)($config['mail_from_email'] ?? 'noreply@mahika.mitraweb.it')));
    $fromName = str_replace(["\r", "\n"], '', trim((string)($config['mail_from_name'] ?? 'Kasir KU')));
    $encodedFromName = '=?UTF-8?B?' . base64_encode($fromName) . '?=';
    $hasHtml = trim($bodyHtml) !== '';
    $headers = [
        'MIME-Version: 1.0',
        'Content-Type: ' . ($hasHtml ? 'text/html; charset=UTF-8' : 'text/plain; charset=UTF-8'),
        'From: ' . $encodedFromName . ' <' . $fromEmail . '>',
        'Reply-To: ' . $fromEmail,
    ];
    $encodedSubject = '=?UTF-8?B?' . base64_encode($subject) . '?=';
    $body = $hasHtml ? $bodyHtml : $bodyText;
    $extraParam = '';
    if (filter_var($fromEmail, FILTER_VALIDATE_EMAIL) && preg_match('/^[a-zA-Z0-9._%+\-]+@[a-zA-Z0-9.\-]+\.[a-zA-Z]{2,}$/', $fromEmail)) {
        $extraParam = '-f' . $fromEmail;
    }
    $ok = $extraParam !== ''
        ? @mail($toEmail, $encodedSubject, $body, implode("\r\n", $headers), $extraParam)
        : @mail($toEmail, $encodedSubject, $body, implode("\r\n", $headers));
    if (!$ok) {
        $errorDetail = 'Fungsi mail() PHP ditolak atau tidak aktif di server hosting.';
        error_log('[kasirku][mail] ' . $errorDetail . ' to=' . $toEmail);
    }
    return $ok;
}

function kasirku_send_otp_email(
    array $config,
    string $toEmail,
    string $otpCode,
    string $subject,
    string $purposeDesc,
    string &$errorDetail = ''
): bool {
    $fromName = (string)($config['mail_from_name'] ?? 'Kasir KU');
    $rollInfoUrl = (string)($config['roll_info_url'] ?? 'https://mahika.mitraweb.it/serverol/');

    $bodyText = implode("\r\n", [
        'Halo,',
        '',
        $purposeDesc,
        '',
        '================================',
        'KODE OTP ANDA:   ' . $otpCode,
        '================================',
        'Berlaku selama 10 menit. Jangan bagikan kode ini kepada siapa pun.',
        '',
        'Tingkatkan Performa Bisnis Anda dengan Sistem Rol Kasir KU!',
        'Transaksi lebih cepat, stok & laporan sinkron real-time antar perangkat, serta pilihan paket Rol hemat untuk kelancaran usaha Anda.',
        'Klik link berikut untuk info promo & keunggulan lengkapnya:',
        $rollInfoUrl,
        '',
        'Salam hangat,',
        $fromName,
    ]);

    $safeFromName = htmlspecialchars($fromName, ENT_QUOTES, 'UTF-8');
    $safePurpose = htmlspecialchars($purposeDesc, ENT_QUOTES, 'UTF-8');
    $safeOtp = htmlspecialchars($otpCode, ENT_QUOTES, 'UTF-8');
    $safeRollUrl = htmlspecialchars($rollInfoUrl, ENT_QUOTES, 'UTF-8');

    $bodyHtml = <<<HTML
<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>{$safeFromName} - Kode Verifikasi OTP</title>
</head>
<body style="margin:0;padding:0;background-color:#F1F5F9;font-family:Arial,Helvetica,sans-serif;color:#0F172A;">
  <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="background-color:#F1F5F9;padding:24px 12px;">
    <tr>
      <td align="center">
        <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="max-width:560px;background-color:#FFFFFF;border-radius:18px;overflow:hidden;border:1px solid #E2E8F0;box-shadow:0 4px 14px rgba(15,23,42,0.06);">
          <tr>
            <td style="background-color:#1D4ED8;padding:24px 24px 20px 24px;text-align:center;">
              <div style="font-size:22px;font-weight:800;color:#FFFFFF;letter-spacing:0.4px;">{$safeFromName}</div>
              <div style="font-size:13px;color:#DBEAFE;margin-top:4px;">Sistem Kasir Pintar &amp; Terintegrasi</div>
            </td>
          </tr>
          <tr>
            <td style="padding:26px 24px 20px 24px;">
              <p style="margin:0 0 12px 0;font-size:15px;line-height:1.5;color:#1E293B;">Halo,</p>
              <p style="margin:0 0 20px 0;font-size:15px;line-height:1.6;color:#334155;">{$safePurpose}</p>

              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="background-color:#EFF6FF;border:2px dashed #2563EB;border-radius:16px;margin:0 0 18px 0;">
                <tr>
                  <td style="padding:22px 16px;text-align:center;">
                    <div style="font-size:12px;font-weight:700;letter-spacing:1.4px;color:#1D4ED8;text-transform:uppercase;margin-bottom:10px;">
                      Kode Verifikasi OTP Anda
                    </div>
                    <div style="font-size:40px;font-weight:800;letter-spacing:10px;color:#0F172A;font-family:'Courier New',Consolas,monospace;line-height:1.2;">
                      {$safeOtp}
                    </div>
                    <div style="font-size:13px;color:#475569;margin-top:12px;">
                      Berlaku selama <strong>10 menit</strong>. Demi keamanan, jangan bagikan kode ini kepada siapa pun.
                    </div>
                  </td>
                </tr>
              </table>

              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="background-color:#F8FAFC;border:1px solid #CBD5E1;border-radius:14px;margin-top:20px;">
                <tr>
                  <td style="padding:18px 18px 20px 18px;">
                    <div style="font-size:17px;font-weight:800;color:#1E3A8A;margin-bottom:8px;line-height:1.35;">
                      Kelola Toko Makin Cepat &amp; Untung dengan Sistem Rol Kasir KU!
                    </div>
                    <p style="margin:0 0 14px 0;font-size:14px;line-height:1.6;color:#334155;">
                      Nikmati kemudahan kasir anti-ribet, sinkronisasi stok dan laporan cabang otomatis secara real-time, transaksi tetap aman saat offline, serta pilihan paket Rol hemat untuk bisnis Anda!
                    </p>
                    <div style="text-align:center;margin:14px 0 10px 0;">
                      <a href="{$safeRollUrl}" target="_blank" rel="noopener noreferrer" style="display:inline-block;background-color:#2563EB;color:#FFFFFF;font-size:16px;font-weight:700;text-decoration:none;padding:12px 24px;border-radius:10px;">
                        Lihat Info &amp; Paket Rol Sekarang &rarr;
                      </a>
                    </div>
                    <div style="text-align:center;margin-top:8px;">
                      <a href="{$safeRollUrl}" target="_blank" rel="noopener noreferrer" style="font-size:16px;font-weight:700;color:#1D4ED8;text-decoration:underline;word-break:break-all;">
                        {$safeRollUrl}
                      </a>
                    </div>
                  </td>
                </tr>
              </table>

              <p style="margin:22px 0 0 0;font-size:13px;line-height:1.6;color:#64748B;">
                Salam hangat,<br>
                <strong style="color:#1E293B;">Tim {$safeFromName}</strong>
              </p>
            </td>
          </tr>
        </table>
      </td>
    </tr>
  </table>
</body>
</html>
HTML;

    return kasirku_send_email($config, $toEmail, $subject, $bodyText, $errorDetail, $bodyHtml);
}

function kasirku_create_and_send_otp(
    PDO $pdo,
    array $config,
    string $email,
    string $phone628,
    string $purpose,
    string $subject,
    string $purposeDesc
): string {
    $otp = kasirku_generate_otp_code();
    $ttlMs = max(60, (int)($config['otp_expiry_seconds'] ?? 600)) * 1000;
    $expiresAtMs = kasirku_now_ms() + $ttlMs;

    $stmt = $pdo->prepare(
        'INSERT INTO auth_otps (email, phone_628, purpose, otp_code, expires_at_ms) VALUES (?, ?, ?, ?, ?)'
    );
    $stmt->execute([
        kasirku_normalize_email($email),
        $phone628,
        $purpose,
        $otp,
        $expiresAtMs,
    ]);

    $otpRowId = (int)$pdo->lastInsertId();

    $errorDetail = '';
    $sent = kasirku_send_otp_email($config, $email, $otp, $subject, $purposeDesc, $errorDetail);
    if (!$sent) {
        if ($otpRowId > 0) {
            try {
                $pdo->prepare('DELETE FROM auth_otps WHERE id = ?')->execute([$otpRowId]);
            } catch (Throwable $ignore) {
                // Abaikan error pembersihan agar pesan utama tetap dikembalikan
            }
        }
        $clientMsg = str_contains($errorDetail, 'api/config.php')
            ? 'Server gagal mengirim email OTP. Pengaturan smtp_pass di api/config.php masih kosong atau belum valid.'
            : 'Server gagal mengirim email OTP saat ini. Silakan periksa pengaturan SMTP di api/config.php atau coba lagi beberapa saat.';
        kasirku_error(
            $clientMsg,
            500,
            'OTP_EMAIL_FAILED'
        );
    }
    return $otp;
}

function kasirku_verify_otp_code(PDO $pdo, string $email, string $otpCode, array $allowedPurposes = []): bool
{
    $cleanEmail = kasirku_normalize_email($email);
    $cleanOtp = preg_replace('/\D+/', '', $otpCode) ?? '';
    if ($cleanEmail === '' || strlen($cleanOtp) !== 6) {
        return false;
    }

    $nowMs = kasirku_now_ms();
    if (count($allowedPurposes) > 0) {
        $placeholders = implode(',', array_fill(0, count($allowedPurposes), '?'));
        $sql = "SELECT id FROM auth_otps WHERE email = ? AND otp_code = ? AND used_at_ms IS NULL AND expires_at_ms >= ? AND purpose IN ({$placeholders}) ORDER BY id DESC LIMIT 1";
        $params = array_merge([$cleanEmail, $cleanOtp, $nowMs], $allowedPurposes);
    } else {
        $sql = 'SELECT id FROM auth_otps WHERE email = ? AND otp_code = ? AND used_at_ms IS NULL AND expires_at_ms >= ? ORDER BY id DESC LIMIT 1';
        $params = [$cleanEmail, $cleanOtp, $nowMs];
    }

    $stmt = $pdo->prepare($sql);
    $stmt->execute($params);
    $row = $stmt->fetch(PDO::FETCH_ASSOC);
    if (!$row) {
        return false;
    }

    $upd = $pdo->prepare('UPDATE auth_otps SET used_at_ms = ? WHERE id = ?');
    $upd->execute([$nowMs, (int)$row['id']]);
    return true;
}

function kasirku_fetch_store_settings(PDO $pdo, string $storeId): ?array
{
    $stmt = $pdo->prepare('SELECT * FROM store_settings WHERE store_id = ? AND id = 1 LIMIT 1');
    $stmt->execute([$storeId]);
    $row = $stmt->fetch(PDO::FETCH_ASSOC);
    if (!$row) {
        return null;
    }
    return [
        'id' => (int)$row['id'],
        'nama_warung' => (string)$row['nama_warung'],
        'alamat' => (string)$row['alamat'],
        'no_telepon' => (string)$row['no_telepon'],
        'catatan_struk' => (string)$row['catatan_struk'],
        'logo_url' => (string)$row['logo_url'],
        'printer_modul' => (string)$row['printer_modul'],
        'printer_tipe' => (string)$row['printer_tipe'],
        'kertas_ukuran' => (string)$row['kertas_ukuran'],
        'tampil_alamat' => (bool)$row['tampil_alamat'],
        'tampil_telp' => (bool)$row['tampil_telp'],
        'service_fee_enabled' => (bool)$row['service_fee_enabled'],
        'service_fee_name' => (string)$row['service_fee_name'],
        'service_fee_type' => (string)$row['service_fee_type'],
        'service_fee_value' => (int)$row['service_fee_value'],
        'tax_enabled' => (bool)$row['tax_enabled'],
        'tax_name' => (string)$row['tax_name'],
        'tax_percent' => (float)$row['tax_percent'],
        'updated_at_ms' => (int)$row['updated_at_ms'],
    ];
}

function kasirku_format_user_response(array $u): array
{
    return [
        'id' => (string)$u['id'],
        'store_id' => (string)$u['store_id'],
        'nama' => (string)$u['nama'],
        'username' => (string)$u['username'],
        'role' => (string)$u['role'],
        'email' => (string)$u['email'],
        'foto_url' => (string)($u['foto_url'] ?? ''),
        'no_telepon' => (string)($u['no_telepon'] ?? ''),
        'token_kasir' => (string)($u['token_kasir'] ?? ''),
        'status_akun' => (string)($u['status_akun'] ?? 'ACTIVE'),
        'active_device_phone' => (string)($u['active_device_phone'] ?? ''),
        'is_verified' => (bool)($u['is_verified'] ?? true),
    ];
}

function kasirku_audit_log(
    PDO $pdo,
    string $storeId,
    string $eventType,
    string $cashierEmail,
    string $devicePhone,
    string $prevPhone,
    string $actor,
    string $status,
    string $detail
): void {
    $stmt = $pdo->prepare(
        'INSERT INTO device_audit_logs (id, store_id, event_type, cashier_email, device_phone, previous_device_phone, actor, status, detail, created_at_ms)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
    );
    $stmt->execute([
        'LOG-' . bin2hex(random_bytes(8)),
        $storeId,
        $eventType,
        $cashierEmail,
        $devicePhone,
        $prevPhone,
        $actor,
        $status,
        $detail,
        kasirku_now_ms(),
    ]);
}
