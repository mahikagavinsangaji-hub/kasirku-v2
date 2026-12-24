<?php
/**
 * Kasir KU — Contoh Konfigurasi Bersama untuk Struktur v1 / v2
 *
 * CARA PAKAI:
 * 1. Salin / ubah nama file ini di hosting menjadi:
 *    public_html/kasirku/config.local.php
 * 2. Isi kredensial asli database, jwt_secret, nomor WA CS, dan SMTP.
 * 3. File ini otomatis dibaca oleh folder `v1/`, `v2/`, maupun `api/`,
 *    sehingga saat Anda upload versi baru, kredensial hosting TIDAK PERNAH tertimpa.
 */

declare(strict_types=1);

return [
    // URL publik utama folder kasirku (tanpa garis miring di akhir)
    'base_url' => 'https://mahika.mitraweb.it/kasirku',

    // 1 Database MySQL bersama (dipakai oleh v1 dan v2 sekaligus)
    'db_host' => 'localhost',
    'db_port' => 3306,
    'db_socket' => '',
    'db_name' => 'ISI_NAMA_DATABASE_ANDA',
    'db_user' => 'ISI_USER_DATABASE_ANDA',
    'db_pass' => 'ISI_PASSWORD_DATABASE_ANDA',
    'db_charset' => 'utf8mb4',

    // Nomor WhatsApp Customer Service resmi (format 628...)
    'cs_whatsapp' => '6281234567890',

    // Kunci rahasia token login — WAJIB sama antara v1 dan v2 agar pengguna tidak ter-logout!
    'jwt_secret' => 'GANTI_DENGAN_KUNCI_RAHASIA_ACAK_MINIMAL_32_KARAKTER',

    // Opsional: Client Key tambahan (harus sama dengan pengaturan aplikasi Android jika diisi)
    'api_client_key' => '',

    // Pengaturan SMTP Email OTP (isi dengan App Password Google 16 karakter jika pakai Gmail)
    'mail_from_email' => 'ISI_EMAIL_PENGIRIM_ANDA',
    'mail_from_name' => 'Kasir KU',
    'smtp_host' => 'smtp.gmail.com',
    'smtp_port' => 465,
    'smtp_encryption' => 'ssl',
    'smtp_user' => 'ISI_EMAIL_PENGIRIM_ANDA',
    'smtp_pass' => 'ISI_APP_PASSWORD_GOOGLE_16_KARAKTER',

    // Mode pemeliharaan global (false = normal). Bisa juga cukup buat/hapus file `maintenance.flag`.
    'maintenance_mode' => false,
    'maintenance_retry_after_seconds' => 30,
];
