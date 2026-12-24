# Panduan Struktur Hosting `v1` / `v2` Kasir KU (Zero-Downtime)

Struktur ini membuat Anda bisa **menguji versi baru**, **berpindah versi dalam 1 detik**, dan **kembali ke versi lama dalam 1 detik** tanpa mengganggu pengguna aplikasi di Google Play Store.

---

## Struktur Folder di Hosting (`public_html/kasirku/`)

```text
public_html/kasirku/
├── .htaccess                  ← pengatur arah /api/ (switch v1 ↔ v2 di 1 baris)
├── index.php                  ← halaman status ringan
├── config.local.php           ← 1 FILE RAHASIA bersama (DB, JWT, SMTP) — jangan dihapus!
├── config.local.example.php   ← contoh template (boleh dihapus di hosting)
├── uploads/                   ← 1 FOLDER FOTO bersama (dipakai v1 & v2)
│   └── kasir-images/
├── v1/                        ← versi aktif sekarang (diakses lewat /api/ dan /v1/)
│   ├── .htaccess
│   ├── index.php
│   ├── config.php
│   ├── helpers.php
│   ├── auth_routes.php
│   ├── sync_routes.php
│   ├── rate_limit_and_pagination.php
│   └── cron_cleanup.php
└── v2/                        ← versi cadangan / update baru (diakses lewat /v2/)
    ├── .htaccess
    └── ... (file yang sama)
```

---

## Pemasangan Awal (Sekali Saja)

1. **Buat `public_html/kasirku/config.local.php`** dari contoh `config.local.example.php`, lalu isi kredensial MySQL, `jwt_secret`, nomor WA CS, dan `smtp_pass` yang saat ini aktif di hosting Anda.
   - *Wajib sama persis `jwt_secret` lama* supaya pengguna yang sedang login tidak ter-logout.
2. **Upload folder `v1/` dan `v2/`** beserta file **`.htaccess`** utama ke `public_html/kasirku/`.
   - Aktifkan **Show Hidden Files** di File Manager cPanel supaya `.htaccess` di folder utama, `v1/`, dan `v2/` ikut ter-upload.
3. **Cek lewat browser:**
   - `https://mahika.mitraweb.it/kasirku/v1/health` → pastikan `"active_slot": "v1"` dan `db_connected`, `tables_ready`, `mail_configured`, `jwt_configured` semua `true`.
   - `https://mahika.mitraweb.it/kasirku/v2/health` → pastikan `"active_slot": "v2"` dan semua `true`.
   - `https://mahika.mitraweb.it/kasirku/api/health` → otomatis mengarah ke `"active_slot": "v1"`.

> **Catatan:** Folder `api/` lama boleh tetap dibiarkan sebagai cadangan sebelum pengetesan selesai; setelah `.htaccess` baru aktif, semua trafik `/kasirku/api/...` langsung dilayani oleh `v1/`.

---

## Cara Update Server Nanti (Tanpa Ganggu Pengguna)

1. **Upload file PHP baru ke folder yang sedang tidak aktif** (misalnya sekarang aktif `v1/`, maka upload update ke **`v2/`**).
   - Folder `config.local.php` & `uploads/` **tidak perlu disentuh**.
   - Pengguna aplikasi tetap dilayani `v1/` dengan lancar.
2. **Tes versi baru di browser:**
   Buka `https://mahika.mitraweb.it/kasirku/v2/health` dan pastikan `"ok": true`, `"db_connected": true`, `"tables_ready": true`, `"mail_configured": true`, `"jwt_configured": true`.
3. **Pindahkan trafik ke `v2` (1 detik):**
   Edit file `public_html/kasirku/.htaccess`, ubah **1 baris saja**:
   ```apache
   # Sebelum:
   RewriteRule ^api(?:/(.*))?$ v1/index.php?route=$1 [L,QSA]

   # Sesudah:
   RewriteRule ^api(?:/(.*))?$ v2/index.php?route=$1 [L,QSA]
   ```
4. **Cek ulang:** Buka `https://mahika.mitraweb.it/kasirku/api/health` → pastikan sekarang tertulis `"active_slot": "v2"`.
5. **Jika ternyata ada masalah:** Ubah kembali `v2/index.php` menjadi `v1/index.php` di `.htaccess` — langsung kembali ke versi aman dalam 1 detik!

---

## Aturan Wajib Saat Update Besar

- **Database MySQL tetap 1.** Jika `v2` butuh kolom/tabel baru, hanya boleh *menambah* (`ADD COLUMN` dengan nilai default / `CREATE TABLE IF NOT EXISTS`) — jangan menghapus atau mengganti nama kolom lama.
- **Folder `uploads/` tetap 1** agar foto produk & logo selalu sinkron di `v1` dan `v2`.
- **File `config.local.php` tetap 1** di folder `public_html/kasirku/`.
- **Untuk Cron Job cPanel**, arahkan ke slot aktif (misal `public_html/kasirku/v1/cron_cleanup.php`).
