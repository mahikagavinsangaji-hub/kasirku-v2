<?php
/**
 * Kasir KU — Endpoint Autentikasi, OTP Email, & Manajemen Perangkat Kasir
 */

declare(strict_types=1);

function kasirku_handle_send_otp(PDO $pdo, array $config, array $body, bool $isResend = false): never
{
    $email = kasirku_normalize_email((string)($body['email'] ?? ''));
    $rawPhone = (string)($body['phone'] ?? $body['no_telepon'] ?? '');
    $phone628 = kasirku_normalize_phone_628($rawPhone);

    if (!filter_var($email, FILTER_VALIDATE_EMAIL)) {
        kasirku_error('Format email tidak valid.', 422, 'INVALID_EMAIL');
    }

    kasirku_enforce_email_otp_limit($pdo, $email, 'send_otp', 6, 600, $config);

    if (!$isResend) {
        $chkStmt = $pdo->prepare('SELECT id FROM users WHERE email = ? AND is_verified = 1 LIMIT 1');
        $chkStmt->execute([$email]);
        if ($chkStmt->fetch(PDO::FETCH_ASSOC)) {
            kasirku_error('Email sudah terdaftar pada akun aktif. Silakan langsung login.', 409, 'DUPLICATE_ACCOUNT');
        }
    }

    kasirku_create_and_send_otp(
        $pdo,
        $config,
        $email,
        $phone628,
        'register',
        'Kode Verifikasi OTP Kasir KU',
        'Berikut kode verifikasi OTP 6 digit untuk akun Kasir KU Anda.'
    );

    $rollUrl = (string)($config['roll_info_url'] ?? 'https://mahika.mitraweb.it/serverol/');
    $msg = ($isResend ? 'Kode OTP 6 digit baru telah dikirim ulang ke email ' : 'Kode verifikasi OTP 6 digit berhasil dikirim ke email ')
        . $email . '. Info selengkapnya mengenai Rol Kasir KU: ' . $rollUrl;

    kasirku_json_response([
        'ok' => true,
        'success' => true,
        'message' => $msg,
    ]);
}

function kasirku_handle_verify_otp(PDO $pdo, array $config, array $body): never
{
    $email = kasirku_normalize_email((string)($body['email'] ?? ''));
    $otp = (string)($body['otp_code'] ?? '');
    if (!filter_var($email, FILTER_VALIDATE_EMAIL)) {
        kasirku_error('Format email tidak valid.', 422, 'INVALID_EMAIL');
    }

    kasirku_enforce_email_otp_limit($pdo, $email, 'verify_otp', 10, 600, $config);

    if (!kasirku_verify_otp_code($pdo, $email, $otp)) {
        kasirku_error('Kode OTP salah atau sudah kedaluwarsa.', 422, 'INVALID_OTP');
    }

    $stmt = $pdo->prepare('SELECT * FROM users WHERE email = ? ORDER BY created_at DESC LIMIT 1');
    $stmt->execute([$email]);
    $user = $stmt->fetch(PDO::FETCH_ASSOC);

    if ($user) {
        if (strtoupper((string)($user['status_akun'] ?? 'ACTIVE')) === 'BLOCKED') {
            kasirku_error('Akun ini sedang diblokir oleh Admin/Pemilik toko.', 403, 'ACCOUNT_BLOCKED');
        }
        $upd = $pdo->prepare('UPDATE users SET is_verified = 1, updated_at_ms = ? WHERE store_id = ? AND id = ?');
        $upd->execute([kasirku_now_ms(), $user['store_id'], $user['id']]);
        $user['is_verified'] = 1;
        $token = kasirku_sign_token([
            'uid' => $user['id'],
            'store_id' => $user['store_id'],
            'role' => $user['role'],
        ], $config);
        $store = kasirku_fetch_store_settings($pdo, (string)$user['store_id']);
        kasirku_json_response([
            'ok' => true,
            'token' => $token,
            'user' => kasirku_format_user_response($user),
            'store_settings' => $store,
            'is_verified' => true,
            'requires_verification' => false,
            'message' => 'Verifikasi OTP berhasil.',
        ]);
    }

    kasirku_json_response([
        'ok' => true,
        'is_verified' => true,
        'requires_verification' => false,
        'user' => ['id' => 'PENDING', 'nama' => '', 'username' => $email, 'role' => 'Admin', 'email' => $email],
        'message' => 'Kode OTP valid. Silakan lanjutkan pendaftaran.',
    ]);
}

function kasirku_handle_register(PDO $pdo, array $config, array $body): never
{
    $name = trim((string)($body['name'] ?? $body['nama'] ?? ''));
    $storeName = trim((string)($body['store_name'] ?? $body['nama_warung'] ?? 'Kasir KU'));
    $email = kasirku_normalize_email((string)($body['email'] ?? ''));
    $rawPhone = (string)($body['phone'] ?? $body['no_telepon'] ?? '');
    $phone628 = kasirku_normalize_phone_628($rawPhone);
    $password = (string)($body['password'] ?? '');
    $otpCode = trim((string)($body['otp_code'] ?? ''));

    if ($name === '') {
        $name = explode('@', $email)[0] ?: 'Pemilik Toko';
    }
    if (!filter_var($email, FILTER_VALIDATE_EMAIL)) {
        kasirku_error('Format email tidak valid.', 422, 'INVALID_EMAIL');
    }
    if ($phone628 === '') {
        kasirku_error('Nomor HP Indonesia wajib valid (diawali 08... atau 628...).', 422, 'INVALID_PHONE');
    }
    if (strlen($password) < 4) {
        kasirku_error('Kata sandi minimal 4 karakter.', 422, 'INVALID_PASSWORD');
    }

    $requireOtp = !empty($config['require_otp_on_register']);
    $needsPendingVerification = false;

    // Cek duplikat email & nomor HP secara terpisah SEBELUM mengonsumsi OTP agar OTP tidak hangus jika duplikat
    $emailStmt = $pdo->prepare('SELECT * FROM users WHERE email = ? ORDER BY is_verified DESC, created_at DESC LIMIT 1');
    $emailStmt->execute([$email]);
    $emailExisting = $emailStmt->fetch(PDO::FETCH_ASSOC);

    $phoneStmt = $pdo->prepare('SELECT * FROM users WHERE phone_normalized = ? ORDER BY is_verified DESC, created_at DESC LIMIT 1');
    $phoneStmt->execute([$phone628]);
    $phoneExisting = $phoneStmt->fetch(PDO::FETCH_ASSOC);

    if ($phoneExisting && strtolower((string)$phoneExisting['email']) !== $email) {
        kasirku_error('Nomor HP sudah terdaftar pada akun lain.', 409, 'DUPLICATE_ACCOUNT');
    }
    if ($emailExisting && ((int)$emailExisting['is_verified'] === 1 || !$requireOtp)) {
        kasirku_error('Email atau Nomor HP sudah terdaftar pada akun lain.', 409, 'DUPLICATE_ACCOUNT');
    }

    if ($requireOtp) {
        if ($otpCode !== '') {
            kasirku_enforce_email_otp_limit($pdo, $email, 'verify_otp', 10, 600, $config);
            if (!kasirku_verify_otp_code($pdo, $email, $otpCode, ['register'])) {
                kasirku_error('Kode OTP email tidak valid atau sudah kedaluwarsa.', 422, 'INVALID_OTP');
            }
        } else {
            kasirku_enforce_email_otp_limit($pdo, $email, 'send_otp', 6, 600, $config);
            $needsPendingVerification = true;
        }
    }

    if ($emailExisting && $requireOtp && (int)$emailExisting['is_verified'] === 0) {
        // Akun sebelumnya masih belum terverifikasi OTP untuk email yang sama dan nomor HP aman
        $nowMs = kasirku_now_ms();
        $hashedPwd = password_hash($password, PASSWORD_BCRYPT);
        $phone08 = kasirku_normalize_phone_08($phone628);
        $pdo->prepare('UPDATE users SET nama = ?, password = ?, no_telepon = ?, phone_normalized = ?, active_device_phone = ?, updated_at_ms = ? WHERE store_id = ? AND id = ?')
            ->execute([$name, $hashedPwd, $phone628, $phone628, $phone628, $nowMs, $emailExisting['store_id'], $emailExisting['id']]);
        $pdo->prepare('UPDATE store_settings SET nama_warung = ?, no_telepon = ?, updated_at_ms = ? WHERE store_id = ? AND id = 1')
            ->execute([$storeName !== '' ? $storeName : 'Kasir KU', $phone08 !== '' ? $phone08 : $phone628, $nowMs, $emailExisting['store_id']]);

        if ($needsPendingVerification) {
            kasirku_create_and_send_otp(
                $pdo,
                $config,
                $email,
                $phone628,
                'register',
                'Kode Verifikasi OTP Kasir KU',
                'Berikut kode verifikasi OTP 6 digit untuk menyelesaikan pendaftaran akun Kasir KU Anda.'
            );
            $rollUrl = (string)($config['roll_info_url'] ?? 'https://mahika.mitraweb.it/serverol/');
            $freshStmt = $pdo->prepare('SELECT * FROM users WHERE store_id = ? AND id = ? LIMIT 1');
            $freshStmt->execute([$emailExisting['store_id'], $emailExisting['id']]);
            $freshUser = $freshStmt->fetch(PDO::FETCH_ASSOC);
            kasirku_json_response([
                'ok' => true,
                'token' => '',
                'email' => $email,
                'user' => kasirku_format_user_response($freshUser),
                'store_settings' => kasirku_fetch_store_settings($pdo, (string)$emailExisting['store_id']),
                'requires_verification' => true,
                'is_verified' => false,
                'message' => "Kode OTP 6 digit telah dikirim ke email {$email}. Info selengkapnya mengenai Rol Kasir KU: {$rollUrl}",
            ]);
        }

        $pdo->prepare('UPDATE users SET is_verified = 1, updated_at_ms = ? WHERE store_id = ? AND id = ?')
            ->execute([$nowMs, $emailExisting['store_id'], $emailExisting['id']]);
        $freshStmt = $pdo->prepare('SELECT * FROM users WHERE store_id = ? AND id = ? LIMIT 1');
        $freshStmt->execute([$emailExisting['store_id'], $emailExisting['id']]);
        $freshUser = $freshStmt->fetch(PDO::FETCH_ASSOC);
        $token = kasirku_sign_token([
            'uid' => $freshUser['id'],
            'store_id' => $freshUser['store_id'],
            'role' => $freshUser['role'],
        ], $config);
        kasirku_json_response([
            'ok' => true,
            'token' => $token,
            'user' => kasirku_format_user_response($freshUser),
            'store_settings' => kasirku_fetch_store_settings($pdo, (string)$freshUser['store_id']),
            'requires_verification' => false,
            'is_verified' => true,
            'message' => 'Pendaftaran & verifikasi OTP berhasil.',
        ]);
    }

    $storeId = 'STR-' . strtoupper(bin2hex(random_bytes(6)));
    $userId = 'USR-' . strtoupper(bin2hex(random_bytes(6)));
    $nowMs = kasirku_now_ms();
    $hashedPwd = password_hash($password, PASSWORD_BCRYPT);
    $phone08 = kasirku_normalize_phone_08($phone628);
    $initialVerified = $needsPendingVerification ? 0 : 1;

    $pdo->beginTransaction();
    try {
        $insUser = $pdo->prepare(
            'INSERT INTO users (id, store_id, nama, username, password, role, email, foto_url, no_telepon, phone_normalized, token_kasir, status_akun, active_device_phone, is_verified, updated_at_ms)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
        );
        $insUser->execute([
            $userId,
            $storeId,
            $name,
            $email,
            $hashedPwd,
            'Admin',
            $email,
            '',
            $phone628,
            $phone628,
            '',
            'ACTIVE',
            $phone628,
            $initialVerified,
            $nowMs,
        ]);

        $insStore = $pdo->prepare(
            'INSERT INTO store_settings (id, store_id, nama_warung, alamat, no_telepon, catatan_struk, logo_url, updated_at_ms)
             VALUES (1, ?, ?, ?, ?, ?, ?, ?)'
        );
        $insStore->execute([
            $storeId,
            $storeName !== '' ? $storeName : 'Kasir KU',
            '',
            $phone08 !== '' ? $phone08 : $phone628,
            'Terima kasih telah berbelanja!',
            '',
            $nowMs,
        ]);

        $pdo->commit();
    } catch (PDOException $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        $mysqlCode = (int)($e->errorInfo[1] ?? 0);
        if ((string)$e->getCode() === '23000' || $mysqlCode === 1062) {
            kasirku_error('Email atau Nomor HP sudah terdaftar pada akun lain.', 409, 'DUPLICATE_ACCOUNT');
        }
        error_log('[kasirku][register] DB error: ' . $e->getMessage());
        kasirku_error('Gagal mendaftarkan akun saat ini. Silakan coba lagi.', 500, 'REGISTER_ERROR');
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        error_log('[kasirku][register] Unexpected error: ' . $e->getMessage());
        kasirku_error('Gagal mendaftarkan akun saat ini. Silakan coba lagi.', 500, 'REGISTER_ERROR');
    }

    $userStmt = $pdo->prepare('SELECT * FROM users WHERE store_id = ? AND id = ? LIMIT 1');
    $userStmt->execute([$storeId, $userId]);
    $userRow = $userStmt->fetch(PDO::FETCH_ASSOC);
    $storeRow = kasirku_fetch_store_settings($pdo, $storeId);

    if ($needsPendingVerification) {
        kasirku_create_and_send_otp(
            $pdo,
            $config,
            $email,
            $phone628,
            'register',
            'Kode Verifikasi OTP Kasir KU',
            'Berikut kode verifikasi OTP 6 digit untuk menyelesaikan pendaftaran akun Kasir KU Anda.'
        );
        $rollUrl = (string)($config['roll_info_url'] ?? 'https://mahika.mitraweb.it/serverol/');
        kasirku_json_response([
            'ok' => true,
            'token' => '',
            'email' => $email,
            'user' => kasirku_format_user_response($userRow),
            'store_settings' => $storeRow,
            'requires_verification' => true,
            'is_verified' => false,
            'message' => "Kode OTP 6 digit telah dikirim ke email {$email}. Info selengkapnya mengenai Rol Kasir KU: {$rollUrl}",
        ], 201);
    }

    $token = kasirku_sign_token([
        'uid' => $userId,
        'store_id' => $storeId,
        'role' => 'Admin',
    ], $config);

    kasirku_json_response([
        'ok' => true,
        'token' => $token,
        'user' => kasirku_format_user_response($userRow),
        'store_settings' => $storeRow,
        'requires_verification' => false,
        'is_verified' => true,
        'message' => 'Pendaftaran berhasil dan tersinkron ke server.',
    ], 201);
}

function kasirku_verify_user_password(string $inputPwd, string $storedPwd): bool
{
    if ($storedPwd === '' || $inputPwd === '') {
        return false;
    }
    if (str_starts_with($storedPwd, '$2')) {
        return password_verify($inputPwd, $storedPwd);
    }
    if (str_starts_with($storedPwd, '$pbkdf2-sha256$')) {
        $parts = explode('$', $storedPwd);
        if (count($parts) !== 5 || !str_starts_with($parts[2], 'i=')) {
            return false;
        }
        $iterations = (int)substr($parts[2], 2);
        if ($iterations < 1000 || $iterations > 1000000) {
            return false;
        }
        $salt = base64_decode($parts[3], true);
        $expected = base64_decode($parts[4], true);
        if ($salt === false || $expected === false || strlen($expected) === 0) {
            return false;
        }
        $actual = hash_pbkdf2('sha256', $inputPwd, $salt, $iterations, strlen($expected), true);
        return hash_equals($expected, $actual);
    }
    return hash_equals($storedPwd, $inputPwd);
}

function kasirku_handle_login(PDO $pdo, array $config, array $body): never
{
    $identifier = trim((string)($body['identifier'] ?? $body['username'] ?? $body['email'] ?? ''));
    $password = (string)($body['password'] ?? '');
    if ($identifier === '' || $password === '') {
        kasirku_error('Username/Email/No. HP dan kata sandi wajib diisi.', 422, 'MISSING_CREDENTIALS');
    }

    $identLower = strtolower($identifier);
    $identPhone = kasirku_normalize_phone_628($identifier);

    if ($identPhone !== '') {
        $stmt = $pdo->prepare(
            'SELECT * FROM users
             WHERE email = ? OR username = ? OR no_telepon = ? OR phone_normalized = ?
             ORDER BY CASE WHEN role IN ("Admin", "Owner", "admin", "owner") THEN 0 ELSE 1 END, created_at ASC
             LIMIT 5'
        );
        $stmt->execute([$identLower, $identLower, $identifier, $identPhone]);
    } else {
        $stmt = $pdo->prepare(
            'SELECT * FROM users
             WHERE email = ? OR username = ? OR no_telepon = ?
             ORDER BY CASE WHEN role IN ("Admin", "Owner", "admin", "owner") THEN 0 ELSE 1 END, created_at ASC
             LIMIT 5'
        );
        $stmt->execute([$identLower, $identLower, $identifier]);
    }
    $candidates = $stmt->fetchAll(PDO::FETCH_ASSOC);

    $matched = null;
    foreach ($candidates as $row) {
        if (kasirku_verify_user_password($password, (string)$row['password'])) {
            $matched = $row;
            break;
        }
    }

    if (!$matched) {
        kasirku_error('Email/Username/No. HP atau kata sandi salah.', 401, 'INVALID_CREDENTIALS');
    }
    if (strtoupper((string)$matched['status_akun']) === 'BLOCKED') {
        kasirku_error('Akun ini sedang diblokir oleh Admin/Pemilik toko.', 403, 'ACCOUNT_BLOCKED');
    }
    if ((int)$matched['is_verified'] === 0) {
        kasirku_error(
            'Akun belum diverifikasi OTP email.',
            403,
            'NEEDS_VERIFICATION',
            ['needs_verification' => true, 'is_verified' => false, 'email' => $matched['email']]
        );
    }

    $token = kasirku_sign_token([
        'uid' => $matched['id'],
        'store_id' => $matched['store_id'],
        'role' => $matched['role'],
    ], $config);
    $store = kasirku_fetch_store_settings($pdo, (string)$matched['store_id']);

    kasirku_json_response([
        'ok' => true,
        'token' => $token,
        'user' => kasirku_format_user_response($matched),
        'store_settings' => $store,
        'requires_verification' => false,
        'is_verified' => true,
        'message' => 'Login berhasil.',
    ]);
}

function kasirku_handle_kasir_login(PDO $pdo, array $config, array $body): never
{
    $tokenKasir = trim((string)($body['token_kasir'] ?? ''));
    if ($tokenKasir === '') {
        kasirku_error('Token kasir wajib diisi.', 422, 'MISSING_TOKEN_KASIR');
    }
    $stmt = $pdo->prepare('SELECT * FROM users WHERE token_kasir = ? LIMIT 1');
    $stmt->execute([$tokenKasir]);
    $user = $stmt->fetch(PDO::FETCH_ASSOC);
    if (!$user) {
        kasirku_error('Token kasir tidak ditemukan.', 401, 'INVALID_TOKEN_KASIR');
    }
    if (strtoupper((string)$user['status_akun']) === 'BLOCKED') {
        kasirku_error('Akun kasir sedang diblokir.', 403, 'ACCOUNT_BLOCKED');
    }

    $token = kasirku_sign_token([
        'uid' => $user['id'],
        'store_id' => $user['store_id'],
        'role' => $user['role'],
    ], $config);
    $store = kasirku_fetch_store_settings($pdo, (string)$user['store_id']);

    kasirku_json_response([
        'ok' => true,
        'token' => $token,
        'user' => kasirku_format_user_response($user),
        'store_settings' => $store,
        'message' => 'Login kasir berhasil.',
    ]);
}

function kasirku_handle_device_bind_login(PDO $pdo, array $config, array $body): never
{
    $username = trim((string)($body['username'] ?? ''));
    $password = (string)($body['password'] ?? '');
    $tokenKasir = trim((string)($body['token_kasir'] ?? ''));
    $cashierEmail = kasirku_normalize_email((string)($body['cashier_email'] ?? kasirku_get_header('X-Cashier-Email')));
    $devicePhone = kasirku_normalize_phone_628((string)($body['device_phone'] ?? kasirku_get_header('X-Device-Phone')));
    $deviceLabel = trim((string)($body['device_label'] ?? kasirku_get_header('X-Device-Label')));
    if ($deviceLabel === '') {
        $deviceLabel = 'Perangkat Kasir';
    }

    if ($cashierEmail === '' || $devicePhone === '') {
        kasirku_error('Email kasir dan Nomor HP perangkat wajib diisi.', 422, 'MISSING_DEVICE_INFO');
    }

    if ($tokenKasir !== '') {
        $stmt = $pdo->prepare('SELECT * FROM users WHERE token_kasir = ? LIMIT 1');
        $stmt->execute([$tokenKasir]);
    } else {
        $stmt = $pdo->prepare('SELECT * FROM users WHERE username = ? OR email = ? LIMIT 1');
        $stmt->execute([strtolower($username), $cashierEmail]);
    }
    $user = $stmt->fetch(PDO::FETCH_ASSOC);
    if (!$user) {
        kasirku_error('Akun kasir tidak ditemukan.', 401, 'INVALID_CREDENTIALS');
    }
    if ($tokenKasir === '' && !kasirku_verify_user_password($password, (string)$user['password'])) {
        kasirku_error('Kata sandi kasir salah.', 401, 'INVALID_CREDENTIALS');
    }
    if (strtoupper((string)$user['status_akun']) === 'BLOCKED') {
        kasirku_error('Akun kasir ini sedang diblokir.', 403, 'ACCOUNT_BLOCKED');
    }

    $storeId = (string)$user['store_id'];
    $nowMs = kasirku_now_ms();

    $devStmt = $pdo->prepare('SELECT * FROM cashier_devices WHERE store_id = ? AND bound_email = ? LIMIT 1');
    $devStmt->execute([$storeId, $cashierEmail]);
    $existingDev = $devStmt->fetch(PDO::FETCH_ASSOC);

    if ($existingDev) {
        if (strtoupper((string)$existingDev['status_device']) === 'BLOCKED') {
            kasirku_error('Perangkat kasir ini diblokir oleh Admin.', 403, 'DEVICE_BLOCKED');
        }
        $boundPhone = (string)$existingDev['device_phone'];
        if ($boundPhone !== '' && $boundPhone !== $devicePhone && strtoupper((string)$existingDev['status_device']) === 'ACTIVE') {
            kasirku_error(
                'Email kasir sudah terikat ke perangkat dengan nomor ' . $boundPhone . '. Ajukan pindah perangkat / verifikasi OTP.',
                403,
                'DEVICE_MISMATCH',
                ['bound_phone' => $boundPhone]
            );
        }
        $updDev = $pdo->prepare(
            'UPDATE cashier_devices SET device_phone = ?, device_label = ?, status_device = "ACTIVE", last_seen = ? WHERE id = ?'
        );
        $updDev->execute([$devicePhone, $deviceLabel, $nowMs, (int)$existingDev['id']]);
    } else {
        $insDev = $pdo->prepare(
            'INSERT INTO cashier_devices (store_id, device_phone, device_label, status_device, bound_email, bound_at, last_seen)
             VALUES (?, ?, ?, "ACTIVE", ?, ?, ?)'
        );
        $insDev->execute([$storeId, $devicePhone, $deviceLabel, $cashierEmail, $nowMs, $nowMs]);
    }

    $updUser = $pdo->prepare('UPDATE users SET active_device_phone = ?, updated_at_ms = ? WHERE store_id = ? AND id = ?');
    $updUser->execute([$devicePhone, $nowMs, $storeId, $user['id']]);
    $user['active_device_phone'] = $devicePhone;

    kasirku_audit_log($pdo, $storeId, 'DEVICE_BIND_LOGIN', $cashierEmail, $devicePhone, '', $username ?: $cashierEmail, 'SUCCESS', 'Login & ikat perangkat kasir: ' . $deviceLabel);

    $token = kasirku_sign_token([
        'uid' => $user['id'],
        'store_id' => $storeId,
        'role' => $user['role'],
    ], $config);
    $store = kasirku_fetch_store_settings($pdo, $storeId);

    kasirku_json_response([
        'ok' => true,
        'token' => $token,
        'user' => kasirku_format_user_response($user),
        'store_settings' => $store,
        'binding_status' => 'BOUND',
        'device' => [
            'device_phone' => $devicePhone,
            'device_label' => $deviceLabel,
            'status_device' => 'ACTIVE',
            'bound_email' => $cashierEmail,
            'bound_at' => $existingDev ? (int)$existingDev['bound_at'] : $nowMs,
            'last_seen' => $nowMs,
        ],
        'message' => 'Login dan pengikatan perangkat berhasil.',
    ]);
}

function kasirku_handle_device_logout(PDO $pdo, array $config): never
{
    $user = kasirku_require_auth($pdo, $config);
    $email = kasirku_normalize_email((string)$user['email']);
    if ($email !== '') {
        $stmt = $pdo->prepare('UPDATE cashier_devices SET last_seen = ? WHERE store_id = ? AND bound_email = ?');
        $stmt->execute([kasirku_now_ms(), $user['store_id'], $email]);
        kasirku_audit_log($pdo, (string)$user['store_id'], 'DEVICE_LOGOUT', $email, (string)$user['active_device_phone'], '', (string)$user['username'], 'INFO', 'Logout sesi perangkat.');
    }
    kasirku_json_response(['ok' => true, 'message' => 'Sesi perangkat diakhiri.']);
}

function kasirku_handle_forgot_credentials(PDO $pdo, array $config, array $body): never
{
    $email = kasirku_normalize_email((string)($body['email'] ?? ''));
    if (!filter_var($email, FILTER_VALIDATE_EMAIL)) {
        kasirku_error('Format email tidak valid.', 422, 'INVALID_EMAIL');
    }

    kasirku_enforce_email_otp_limit($pdo, $email, 'forgot', 5, 600, $config);

    $stmt = $pdo->prepare('SELECT * FROM users WHERE email = ? LIMIT 1');
    $stmt->execute([$email]);
    $user = $stmt->fetch(PDO::FETCH_ASSOC);
    if (!$user) {
        kasirku_error('Email tidak terdaftar di server.', 404, 'EMAIL_NOT_FOUND');
    }

    $tempPassword = strtoupper(bin2hex(random_bytes(4)));
    $mailBody = "Halo {$user['nama']},\r\n\r\n"
        . "Informasi akun Kasir KU Anda:\r\n"
        . "Username: {$user['username']}\r\n"
        . "Nomor HP: {$user['no_telepon']}\r\n"
        . "Kata sandi sementara baru: {$tempPassword}\r\n\r\n"
        . "Silakan login lalu segera ganti kata sandi Anda di Pengaturan Akun.\r\n";

    // Kirim email terlebih dahulu agar kata sandi lama tidak terkunci jika pengiriman SMTP gagal
    $mailErr = '';
    if (!kasirku_send_email($config, $email, 'Pemulihan Akun Kasir KU', $mailBody, $mailErr)) {
        error_log('[kasirku][forgot] Email failed: ' . $mailErr);
        kasirku_error(
            'Gagal mengirim email pemulihan akun. Periksa pengaturan SMTP/mail di api/config.php.',
            500,
            'RECOVERY_EMAIL_FAILED'
        );
    }

    $upd = $pdo->prepare('UPDATE users SET password = ?, updated_at_ms = ? WHERE store_id = ? AND id = ?');
    $upd->execute([password_hash($tempPassword, PASSWORD_BCRYPT), kasirku_now_ms(), $user['store_id'], $user['id']]);

    kasirku_json_response([
        'ok' => true,
        'message' => "Nomor HP terdaftar dan kata sandi sementara telah dikirim ke email {$email}.",
    ]);
}

function kasirku_handle_request_phone_change_otp(PDO $pdo, array $config, array $body): never
{
    $user = kasirku_require_auth($pdo, $config);
    $email = kasirku_normalize_email((string)($body['email'] ?? $user['email']));
    $newPhone = kasirku_normalize_phone_628((string)($body['new_phone'] ?? ''));
    if (!filter_var($email, FILTER_VALIDATE_EMAIL) || $newPhone === '') {
        kasirku_error('Email dan nomor HP baru (format Indonesia) wajib valid.', 422, 'INVALID_INPUT');
    }

    kasirku_enforce_email_otp_limit($pdo, $email, 'send_otp', 6, 600, $config);

    kasirku_create_and_send_otp(
        $pdo,
        $config,
        $email,
        $newPhone,
        'phone_change',
        'OTP Ganti Nomor HP Kasir KU',
        "Gunakan kode OTP berikut untuk mengonfirmasi penggantian nomor HP akun Anda menjadi {$newPhone}."
    );

    $rollUrl = (string)($config['roll_info_url'] ?? 'https://mahika.mitraweb.it/serverol/');
    kasirku_json_response([
        'ok' => true,
        'message' => "Kode OTP 6 digit telah dikirim ke email {$email}. Info Rol Kasir KU: {$rollUrl}",
    ]);
}

function kasirku_handle_verify_phone_change_otp(PDO $pdo, array $config, array $body): never
{
    $user = kasirku_require_auth($pdo, $config);
    $email = kasirku_normalize_email((string)($body['email'] ?? $user['email']));
    $newPhone = kasirku_normalize_phone_628((string)($body['new_phone'] ?? ''));
    $otp = (string)($body['otp_code'] ?? '');
    $deviceLabel = trim((string)($body['device_label'] ?? 'Perangkat Utama'));

    kasirku_enforce_email_otp_limit($pdo, $email, 'verify_otp', 10, 600, $config);

    if ($newPhone === '' || !kasirku_verify_otp_code($pdo, $email, $otp, ['phone_change'])) {
        kasirku_error('Kode OTP salah, kedaluwarsa, atau nomor HP tidak valid.', 422, 'INVALID_OTP');
    }

    $storeId = (string)$user['store_id'];
    $oldPhone = (string)$user['no_telepon'];
    $nowMs = kasirku_now_ms();

    $upd = $pdo->prepare('UPDATE users SET no_telepon = ?, phone_normalized = ?, active_device_phone = ?, updated_at_ms = ? WHERE store_id = ? AND id = ?');
    $upd->execute([$newPhone, $newPhone, $newPhone, $nowMs, $storeId, $user['id']]);

    if (in_array(strtolower((string)$user['role']), ['admin', 'owner'], true)) {
        $updStore = $pdo->prepare('UPDATE store_settings SET no_telepon = ?, updated_at_ms = ? WHERE store_id = ? AND id = 1');
        $updStore->execute([kasirku_normalize_phone_08($newPhone) ?: $newPhone, $nowMs, $storeId]);
    }

    $devUpd = $pdo->prepare('UPDATE cashier_devices SET device_phone = ?, device_label = ?, last_seen = ? WHERE store_id = ? AND bound_email = ?');
    $devUpd->execute([$newPhone, $deviceLabel, $nowMs, $storeId, $email]);

    kasirku_audit_log($pdo, $storeId, 'PHONE_CHANGE', $email, $newPhone, $oldPhone, (string)$user['username'], 'SUCCESS', 'Ganti nomor HP terverifikasi OTP email.');

    $freshUserStmt = $pdo->prepare('SELECT * FROM users WHERE store_id = ? AND id = ? LIMIT 1');
    $freshUserStmt->execute([$storeId, $user['id']]);
    $freshUser = $freshUserStmt->fetch(PDO::FETCH_ASSOC);
    $token = kasirku_sign_token(['uid' => $user['id'], 'store_id' => $storeId, 'role' => $user['role']], $config);

    kasirku_json_response([
        'ok' => true,
        'token' => $token,
        'user' => kasirku_format_user_response($freshUser),
        'store_settings' => kasirku_fetch_store_settings($pdo, $storeId),
        'message' => 'Nomor HP akun berhasil diperbarui.',
    ]);
}

function kasirku_handle_request_account_reset_otp(PDO $pdo, array $config, array $body): never
{
    $user = kasirku_require_auth($pdo, $config);
    kasirku_require_admin($user);
    $email = kasirku_normalize_email((string)($body['email'] ?? $user['email']));
    if (!filter_var($email, FILTER_VALIDATE_EMAIL)) {
        kasirku_error('Email akun tidak valid.', 422, 'INVALID_EMAIL');
    }

    kasirku_enforce_email_otp_limit($pdo, $email, 'send_otp', 6, 600, $config);

    kasirku_create_and_send_otp(
        $pdo,
        $config,
        $email,
        (string)$user['phone_normalized'],
        'account_reset',
        'OTP Reset Akun & Data Toko Kasir KU',
        'PERINGATAN: Kode OTP ini digunakan untuk menghapus permanen akun dan seluruh data toko Anda di server.'
    );

    $rollUrl = (string)($config['roll_info_url'] ?? 'https://mahika.mitraweb.it/serverol/');
    kasirku_json_response([
        'ok' => true,
        'message' => "Kode OTP 6 digit untuk reset akun telah dikirim ke email {$email}. Info Rol Kasir KU: {$rollUrl}",
    ]);
}

function kasirku_handle_verify_account_reset_otp(PDO $pdo, array $config, array $body): never
{
    $user = kasirku_require_auth($pdo, $config);
    kasirku_require_admin($user);
    $email = kasirku_normalize_email((string)($body['email'] ?? $user['email']));
    $otp = (string)($body['otp_code'] ?? '');

    kasirku_enforce_email_otp_limit($pdo, $email, 'verify_otp', 10, 600, $config);

    if (!kasirku_verify_otp_code($pdo, $email, $otp, ['account_reset'])) {
        kasirku_error('Kode OTP reset akun salah atau sudah kedaluwarsa.', 422, 'INVALID_OTP');
    }

    $storeId = (string)$user['store_id'];
    $tables = [
        'store_settings', 'products', 'customers', 'transactions', 'cash_flows',
        'suppliers', 'stock_movements', 'stock_opname', 'product_discounts',
        'activity_logs', 'tutup_kasir', 'promo_vouchers', 'sales_returns',
        'custom_items_history', 'cashier_devices', 'device_transfer_requests',
        'device_audit_logs', 'users',
    ];

    $pdo->beginTransaction();
    try {
        foreach ($tables as $t) {
            $del = $pdo->prepare("DELETE FROM `{$t}` WHERE store_id = ?");
            $del->execute([$storeId]);
        }
        $pdo->commit();
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        error_log('[kasirku][reset] Failed store=' . $storeId . ': ' . $e->getMessage());
        kasirku_error('Gagal mereset akun saat ini. Silakan coba lagi.', 500, 'RESET_ERROR');
    }

    kasirku_json_response([
        'ok' => true,
        'message' => 'Akun, email, nomor HP, dan seluruh data toko berhasil direset dari server.',
    ]);
}

function kasirku_handle_device_request_transfer(PDO $pdo, array $config, array $body): never
{
    $email = kasirku_normalize_email((string)($body['cashier_email'] ?? ''));
    $reqPhone = kasirku_normalize_phone_628((string)($body['requested_device_phone'] ?? ''));
    $label = trim((string)($body['device_label'] ?? 'Perangkat Baru'));
    $reason = trim((string)($body['reason'] ?? 'Pindah perangkat'));

    if (!filter_var($email, FILTER_VALIDATE_EMAIL) || $reqPhone === '') {
        kasirku_error('Email kasir dan nomor HP baru wajib valid.', 422, 'INVALID_INPUT');
    }

    kasirku_enforce_email_otp_limit($pdo, $email, 'send_otp', 6, 600, $config);

    $uStmt = $pdo->prepare('SELECT store_id, active_device_phone FROM users WHERE email = ? LIMIT 1');
    $uStmt->execute([$email]);
    $u = $uStmt->fetch(PDO::FETCH_ASSOC);
    if (!$u) {
        kasirku_error('Akun kasir dengan email tersebut tidak ditemukan.', 404, 'USER_NOT_FOUND');
    }

    $storeId = (string)$u['store_id'];
    // Kirim OTP terlebih dahulu agar kegagalan SMTP tidak meninggalkan request PENDING menggantung
    kasirku_create_and_send_otp(
        $pdo,
        $config,
        $email,
        $reqPhone,
        'device_transfer',
        'OTP Pindah Perangkat Kasir KU',
        "Gunakan kode OTP ini untuk memindahkan perangkat kasir ke {$label} ({$reqPhone})."
    );

    $nowMs = kasirku_now_ms();
    $ins = $pdo->prepare(
        'INSERT INTO device_transfer_requests (id, store_id, cashier_email, old_device_phone, requested_device_phone, device_label, reason, status, created_at_ms)
         VALUES (?, ?, ?, ?, ?, ?, ?, "PENDING", ?)'
    );
    $ins->execute([
        'TRF-' . strtoupper(bin2hex(random_bytes(6))),
        $storeId,
        $email,
        (string)($u['active_device_phone'] ?? ''),
        $reqPhone,
        $label,
        $reason,
        $nowMs,
    ]);

    kasirku_audit_log($pdo, $storeId, 'TRANSFER_REQUESTED', $email, $reqPhone, (string)($u['active_device_phone'] ?? ''), $email, 'PENDING', $reason);

    $rollUrl = (string)($config['roll_info_url'] ?? 'https://mahika.mitraweb.it/serverol/');
    kasirku_json_response([
        'ok' => true,
        'message' => "Kode OTP pindah perangkat berhasil dikirim ke email {$email}. Info Rol Kasir KU: {$rollUrl}",
    ]);
}

function kasirku_handle_device_verify_transfer_otp(PDO $pdo, array $config, array $body): never
{
    $email = kasirku_normalize_email((string)($body['cashier_email'] ?? ''));
    $newPhone = kasirku_normalize_phone_628((string)($body['new_device_phone'] ?? ''));
    $label = trim((string)($body['device_label'] ?? 'Perangkat Kasir'));
    $otp = (string)($body['otp_code'] ?? '');

    kasirku_enforce_email_otp_limit($pdo, $email, 'verify_otp', 10, 600, $config);

    if ($newPhone === '' || !kasirku_verify_otp_code($pdo, $email, $otp, ['device_transfer'])) {
        kasirku_error('Kode OTP tidak valid atau sudah kedaluwarsa.', 422, 'INVALID_OTP');
    }

    $uStmt = $pdo->prepare('SELECT id, store_id, active_device_phone FROM users WHERE email = ? LIMIT 1');
    $uStmt->execute([$email]);
    $u = $uStmt->fetch(PDO::FETCH_ASSOC);
    if (!$u) {
        kasirku_error('Akun kasir tidak ditemukan.', 404, 'USER_NOT_FOUND');
    }

    $storeId = (string)$u['store_id'];
    $oldPhone = (string)($u['active_device_phone'] ?? '');
    $nowMs = kasirku_now_ms();

    $pdo->prepare('UPDATE users SET active_device_phone = ?, updated_at_ms = ? WHERE store_id = ? AND id = ?')
        ->execute([$newPhone, $nowMs, $storeId, $u['id']]);

    $pdo->prepare(
        'INSERT INTO cashier_devices (store_id, device_phone, device_label, status_device, bound_email, bound_at, last_seen)
         VALUES (?, ?, ?, "ACTIVE", ?, ?, ?)
         ON DUPLICATE KEY UPDATE device_phone = VALUES(device_phone), device_label = VALUES(device_label), status_device = "ACTIVE", last_seen = VALUES(last_seen)'
    )->execute([$storeId, $newPhone, $label, $email, $nowMs, $nowMs]);

    $pdo->prepare(
        'UPDATE device_transfer_requests SET status = "APPROVED", reviewed_by = "OTP_SELF", reviewed_at = ?
         WHERE store_id = ? AND cashier_email = ? AND status = "PENDING"'
    )->execute([$nowMs, $storeId, $email]);

    kasirku_audit_log($pdo, $storeId, 'TRANSFER_APPROVED_OTP', $email, $newPhone, $oldPhone, $email, 'SUCCESS', 'Pindah perangkat terverifikasi OTP email.');

    kasirku_json_response([
        'ok' => true,
        'message' => 'Nomor HP perangkat kasir berhasil diganti via OTP email.',
    ]);
}

function kasirku_handle_admin_devices_overview(PDO $pdo, array $config): never
{
    $admin = kasirku_require_auth($pdo, $config);
    kasirku_require_admin($admin);
    $storeId = (string)$admin['store_id'];

    $dStmt = $pdo->prepare('SELECT device_phone, device_label, status_device, bound_email, bound_at, last_seen FROM cashier_devices WHERE store_id = ? ORDER BY last_seen DESC');
    $dStmt->execute([$storeId]);

    $tStmt = $pdo->prepare('SELECT id, cashier_email, old_device_phone, requested_device_phone, device_label, reason, status, reviewed_by, reviewed_at, created_at_ms FROM device_transfer_requests WHERE store_id = ? ORDER BY created_at_ms DESC LIMIT 100');
    $tStmt->execute([$storeId]);

    $lStmt = $pdo->prepare('SELECT id, event_type, cashier_email, device_phone, previous_device_phone, actor, status, detail, created_at_ms FROM device_audit_logs WHERE store_id = ? ORDER BY created_at_ms DESC LIMIT 150');
    $lStmt->execute([$storeId]);

    kasirku_json_response([
        'ok' => true,
        'devices' => $dStmt->fetchAll(PDO::FETCH_ASSOC),
        'transfer_requests' => $tStmt->fetchAll(PDO::FETCH_ASSOC),
        'audit_logs' => $lStmt->fetchAll(PDO::FETCH_ASSOC),
    ]);
}

function kasirku_handle_admin_device_unbind(PDO $pdo, array $config, array $body): never
{
    $admin = kasirku_require_auth($pdo, $config);
    kasirku_require_admin($admin);
    $storeId = (string)$admin['store_id'];
    $email = kasirku_normalize_email((string)($body['cashier_email'] ?? ''));
    $phone = kasirku_normalize_phone_628((string)($body['device_phone'] ?? ''));

    if ($email !== '') {
        $pdo->prepare('DELETE FROM cashier_devices WHERE store_id = ? AND bound_email = ?')->execute([$storeId, $email]);
        $pdo->prepare('UPDATE users SET active_device_phone = "", updated_at_ms = ? WHERE store_id = ? AND email = ?')->execute([kasirku_now_ms(), $storeId, $email]);
    } elseif ($phone !== '') {
        $pdo->prepare('DELETE FROM cashier_devices WHERE store_id = ? AND device_phone = ?')->execute([$storeId, $phone]);
        $pdo->prepare('UPDATE users SET active_device_phone = "", updated_at_ms = ? WHERE store_id = ? AND active_device_phone = ?')->execute([kasirku_now_ms(), $storeId, $phone]);
    }

    kasirku_audit_log($pdo, $storeId, 'ADMIN_UNBIND', $email, $phone, '', (string)$admin['username'], 'SUCCESS', 'Admin melepas ikatan perangkat.');
    kasirku_json_response(['ok' => true, 'message' => 'Ikatan perangkat kasir berhasil dilepas.']);
}

function kasirku_handle_admin_device_transfer(PDO $pdo, array $config, array $body): never
{
    $admin = kasirku_require_auth($pdo, $config);
    kasirku_require_admin($admin);
    $storeId = (string)$admin['store_id'];
    $email = kasirku_normalize_email((string)($body['cashier_email'] ?? ''));
    $newPhone = kasirku_normalize_phone_628((string)($body['new_device_phone'] ?? ''));
    $newLabel = trim((string)($body['new_device_label'] ?? 'Perangkat Baru'));
    if ($email === '' || $newPhone === '') {
        kasirku_error('Email kasir dan nomor HP baru wajib diisi.', 422, 'INVALID_INPUT');
    }

    $nowMs = kasirku_now_ms();
    $pdo->prepare('UPDATE users SET active_device_phone = ?, updated_at_ms = ? WHERE store_id = ? AND email = ?')
        ->execute([$newPhone, $nowMs, $storeId, $email]);
    $pdo->prepare(
        'INSERT INTO cashier_devices (store_id, device_phone, device_label, status_device, bound_email, bound_at, last_seen)
         VALUES (?, ?, ?, "ACTIVE", ?, ?, ?)
         ON DUPLICATE KEY UPDATE device_phone = VALUES(device_phone), device_label = VALUES(device_label), status_device = "ACTIVE", last_seen = VALUES(last_seen)'
    )->execute([$storeId, $newPhone, $newLabel, $email, $nowMs, $nowMs]);

    kasirku_audit_log($pdo, $storeId, 'ADMIN_TRANSFER', $email, $newPhone, '', (string)$admin['username'], 'SUCCESS', 'Admin memindahkan perangkat ke ' . $newLabel);
    kasirku_json_response(['ok' => true, 'message' => 'Nomor HP & perangkat kasir berhasil diperbarui.']);
}

function kasirku_handle_admin_device_block(PDO $pdo, array $config, array $body): never
{
    $admin = kasirku_require_auth($pdo, $config);
    kasirku_require_admin($admin);
    $storeId = (string)$admin['store_id'];
    $userId = trim((string)($body['user_id'] ?? ''));
    $email = kasirku_normalize_email((string)($body['cashier_email'] ?? ''));
    $phone = kasirku_normalize_phone_628((string)($body['device_phone'] ?? ''));
    $blocked = filter_var($body['blocked'] ?? true, FILTER_VALIDATE_BOOLEAN);
    $statusVal = $blocked ? 'BLOCKED' : 'ACTIVE';
    $nowMs = kasirku_now_ms();

    if ($userId !== '') {
        $pdo->prepare('UPDATE users SET status_akun = ?, updated_at_ms = ? WHERE store_id = ? AND id = ?')
            ->execute([$statusVal, $nowMs, $storeId, $userId]);
    }
    if ($email !== '') {
        $pdo->prepare('UPDATE users SET status_akun = ?, updated_at_ms = ? WHERE store_id = ? AND email = ?')
            ->execute([$statusVal, $nowMs, $storeId, $email]);
        $pdo->prepare('UPDATE cashier_devices SET status_device = ? WHERE store_id = ? AND bound_email = ?')
            ->execute([$statusVal, $storeId, $email]);
    } elseif ($phone !== '') {
        $pdo->prepare('UPDATE cashier_devices SET status_device = ? WHERE store_id = ? AND device_phone = ?')
            ->execute([$statusVal, $storeId, $phone]);
    }

    kasirku_audit_log($pdo, $storeId, $blocked ? 'ADMIN_BLOCK' : 'ADMIN_UNBLOCK', $email, $phone, '', (string)$admin['username'], 'SUCCESS', 'Status diperbarui menjadi ' . $statusVal);
    kasirku_json_response(['ok' => true, 'message' => 'Status blokir berhasil diperbarui menjadi ' . $statusVal . '.']);
}
