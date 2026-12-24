# Panduan Upload Server Hosting Kasir KU (`mahika.mitraweb.it/kasirku`)

Seluruh file di dalam folder `hosting_kasirku/` siap langsung Anda unggah ke hosting cPanel / DirectAdmin / Plesk (PHP 8.0+ & MySQL 8.0+ / MariaDB 10.6+).

## Isi Folder `hosting_kasirku/`
- `.htaccess` — Routing Apache dari `/api/...` ke `api/index.php` dan proteksi file sensitif
- `index.php` — Halaman status ringan untuk URL dasar `/kasirku/`
- `schema.sql` — Struktur database MySQL/MariaDB (15 tabel POS + OTP + device binding + rate limit)
- `api/.htaccess` — Proteksi agar `api/config.php` tidak bisa dibuka lewat browser
- `api/config.php` — **File konfigurasi utama** (Database, Nomor WA Customer Service, JWT Secret, Client Key)
- `api/index.php` — Router utama REST API (`/api/health`, `/api/support`, `/api/auth/*`, `/api/sync/*`, `/api/storage/upload`)
- `api/auth_routes.php` — Endpoint registrasi, login, OTP email, device binding, & manajemen perangkat
- `api/sync_routes.php` — Endpoint sinkronisasi data 15 tabel POS & penyesuaian stok
- `api/helpers.php` — Helper token, autentikasi, email OTP, dan normalisasi nomor HP
- `api/rate_limit_and_pagination.php` — Pembatas rate limit (per `store_id` pasca-login) & paginasi sinkronisasi
- `api/cron_cleanup.php` — Script pembersihan berkala tabel `api_rate_limits` & `auth_otps`
- `uploads/kasir-images/` — Folder penyimpanan foto produk/logo warung (dilengkapi `.htaccess` anti-eksekusi PHP)

---

## Langkah Pemasangan di Hosting

### 1. Upload Isi Folder `hosting_kasirku/`
1. Buka **File Manager** di panel hosting Anda, masuk ke `public_html/`.
2. Buat folder bernama **`kasirku`** (sehingga alamatnya menjadi `https://mahika.mitraweb.it/kasirku`).
3. Upload **seluruh isi** dari folder `hosting_kasirku/` ke dalam `public_html/kasirku/`.
   > Pastikan file tersembunyi `.htaccess` dan `api/.htaccess` serta `uploads/.htaccess` ikut ter-upload (aktifkan *Show Hidden Files* di File Manager).
4. Pastikan izin folder `public_html/kasirku/uploads/` dan `uploads/kasir-images/` adalah `755`.

### 2. Buat Database & Import `schema.sql`
1. Buka **MySQL Databases** di cPanel, buat database baru + user database, lalu berikan **All Privileges**.
2. Buka **phpMyAdmin**, pilih database yang baru dibuat, klik tab **Import**, lalu pilih file `schema.sql` dan klik **Go**.

### 3. Isi Pengaturan di `api/config.php`
Edit file `public_html/kasirku/api/config.php` melalui File Manager:
- **`db_name`**, **`db_user`**, **`db_pass`**: Isi sesuai database yang Anda buat pada Langkah 2.
- **`cs_whatsapp`**: Isi nomor WhatsApp Customer Service resmi Anda (contoh: `'6281234567890'`).
  > Nomor ini otomatis dipakai oleh menu **Customer Service** di aplikasi dan tombol **Hubungi Customer Service** saat rol tinggal <= 10. Setiap Anda mengganti nomor di `api/config.php`, aplikasi langsung memakai nomor terbaru tanpa perlu update APK.
- **`jwt_secret`**: Ganti dengan teks acak panjang (minimal 32 karakter).
- **`api_client_key`** *(opsional)*: Jika diisi, masukkan nilai yang sama pada menu *Pengaturan Server* di aplikasi Android (header `X-Client-Key`). Biarkan `''` jika tidak dipakai.
- **`mail_from_email` & SMTP (`smtp_host`, `smtp_port`, `smtp_encryption`, `smtp_user`, `smtp_pass`)**: Untuk pengiriman kode OTP ke email, isi pengaturan SMTP dari menu **Email Accounts** di cPanel Anda (misal `mail.mahika.mitraweb.it`, port `465`, enkripsi `ssl`) atau SMTP lain agar email OTP langsung masuk ke Kotak Masuk. Jika kolom SMTP dibiarkan kosong, server otomatis memakai fungsi `mail()` bawaan hosting.

### 4. Jadwalkan Cron Job Pembersihan Berkala
Agar tabel `api_rate_limits` dan `auth_otps` tetap ringan:
1. Buka menu **Cron Jobs** di cPanel.
2. Pilih jadwal **Every 15 minutes** (`*/15 * * * *`) atau **Once Per Hour** (`0 * * * *`).
3. Isi perintah berikut (sesuaikan `USERNAME_CPANEL` Anda):
   ```bash
   php -q /home/USERNAME_CPANEL/public_html/kasirku/api/cron_cleanup.php >/dev/null 2>&1
   ```
   *(Opsional: jika memanggil via URL/cron eksternal, isi `'cron_secret'` minimal 16 karakter acak di `api/config.php` dan kirim header `X-Cron-Key`.)*

### 5. Uji Coba Koneksi
Buka browser atau `curl` ke:
`https://mahika.mitraweb.it/kasirku/api/health`

Jika berhasil, server akan menampilkan JSON berisi:
- `"ok": true` dan `"status": "healthy"`
- `"db_connected": true` (koneksi MySQL berhasil)
- `"tables_ready": true` (tabel utama `schema.sql` sudah tersedia)
- `"mail_configured": true` (pengaturan SMTP/email sudah terisi)
- `"jwt_configured": true` (`jwt_secret` sudah diganti dari placeholder)
- `"cs_whatsapp": "628..."`

### Catatan Update File (Jangan Timpa `api/config.php`)
Saat memperbarui backend tanpa menghapus pengaturan aktif:
- Upload ulang file di `api/`: `index.php`, `helpers.php`, `auth_routes.php`, `rate_limit_and_pagination.php`, `sync_routes.php`, `cron_cleanup.php`, dan `.htaccess`.
- **Jangan menimpa** `api/config.php` yang sudah terisi kredensial di hosting (atau pindahkan kredensial Anda ke `api/config.local.php` yang otomatis diprioritaskan server).

### 6. Cara Update Hosting Tanpa Mengganggu Pengguna (Mode Pemeliharaan)
1. **Buat file kosong** bernama `maintenance.flag` di dalam folder `public_html/kasirku/api/`.
   - Saat file ini ada, aplikasi pengguna otomatis menerima pesan rapi bahwa server sedang diperbarui sebentar. Transaksi kasir tetap bisa berjalan offline di HP dan tersinkron otomatis nanti.
2. **Upload file PHP terbaru** (jangan menimpa `config.php` / `config.local.php`).
3. **Buka** `https://mahika.mitraweb.it/kasirku/api/health` di browser. Pastikan `"db_connected": true`, `"tables_ready": true`, `"mail_configured": true`, dan `"jwt_configured": true`.
4. **Hapus file** `maintenance.flag` agar seluruh pengguna langsung tersinkron kembali.
