<?php
/**
 * Kasir KU — Konfigurasi Server Hosting Pribadi
 * Lokasi file di hosting: public_html/kasirku/api/config.php
 *
 * PENTING:
 * 1. Isi kredensial database MySQL/MariaDB dari cPanel / panel hosting Anda.
 * 2. Isi 'cs_whatsapp' dengan nomor WhatsApp Customer Service resmi toko/layanan Anda (format 628...).
 * 3. Ganti 'jwt_secret' dengan string acak panjang yang unik sebelum online.
 */

declare(strict_types=1);

return [
    // URL publik tempat folder ini di-upload (tanpa garis miring di akhir)
    'base_url' => 'https://mahika.mitraweb.it/kasirku',

    // Konfigurasi Database MySQL / MariaDB
    'db_host' => 'localhost',
    'db_port' => 3306,
    'db_name' => 'ISI_NAMA_DATABASE_ANDA',
    'db_user' => 'ISI_USER_DATABASE_ANDA',
    'db_pass' => 'ISI_PASSWORD_DATABASE_ANDA',
    'db_charset' => 'utf8mb4',

    // Nomor WhatsApp Customer Service (dibaca otomatis oleh menu "Customer Service" & notifikasi rol <= 10)
    // Format dianjurkan: 628xxxxxxxxxx (contoh: 6281234567890)
    'cs_whatsapp' => '6281234567890',

    // Keamanan API
    // Jika diisi, samakan dengan Client Key di Pengaturan Server aplikasi Android (X-Client-Key).
    // Biarkan '' (kosong) jika tidak memakai kunci klien tambahan.
    'api_client_key' => '',

    // Kunci rahasia penandatangan token sesi (WAJIB diganti dengan string acak minimal 32 karakter)
    'jwt_secret' => 'GANTI_DENGAN_KUNCI_RAHASIA_ACAK_MINIMAL_32_KARAKTER',
    'token_ttl_seconds' => 60 * 60 * 24 * 30, // 30 hari

    // Pengaturan OTP & Email
    'otp_expiry_seconds' => 600, // 10 menit
    'require_otp_on_register' => true, // true = kirim & verifikasi OTP email saat pendaftaran
    'mail_from_email' => 'wisnuajinugroho999@gmail.com',
    'mail_from_name' => 'Kasir KU',
    'roll_info_url' => 'https://mahika.mitraweb.it/serverol/',

    // Pengaturan SMTP Gmail (WAJIB pakai 16 karakter "App Password" Google, bukan password login Gmail)
    // Cara buat App Password: Akun Google -> Keamanan -> Verifikasi 2 Langkah -> Sandi Aplikasi (App Passwords).
    // Jika ingin pakai email domain hosting (noreply@mahika.mitraweb.it), ganti smtp_host/user/pass sesuai cPanel,
    // atau kosongkan semua field smtp_* untuk memakai mail() bawaan hosting.
    'smtp_host' => 'smtp.gmail.com',
    'smtp_port' => 465, // 465 ('ssl') — otomatis coba 587 ('tls') jika port 465 diblokir firewall hosting
    'smtp_encryption' => 'ssl', // 'ssl' | 'tls' | 'none'
    'smtp_user' => 'wisnuajinugroho999@gmail.com',
    'smtp_pass' => 'ISI_APP_PASSWORD_GOOGLE_16_KARAKTER',

    // Kebijakan Upload Gambar
    'max_upload_bytes' => 5 * 1024 * 1024, // 5 MB

    // Retensi & Keamanan Cron Cleanup (api/cron_cleanup.php)
    // - cron_secret: biarkan '' jika cron dijalankan langsung via CLI cPanel (`php -q .../api/cron_cleanup.php`).
    //   Isi string acak >= 16 karakter jika memanggil cron via HTTP dengan header X-Cron-Key.
    'cron_secret' => '',
    'rate_limit_retention_seconds' => 3600,  // Hapus bucket rate-limit nonaktif > 1 jam
    'otp_cleanup_grace_seconds' => 3600,     // Hapus OTP kedaluwarsa > 1 jam setelah habis masa berlaku
    'otp_used_retention_seconds' => 86400,   // Hapus OTP yang sudah dipakai > 24 jam
];
