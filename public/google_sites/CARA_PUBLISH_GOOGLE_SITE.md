# Panduan Publish Kebijakan Privasi & Hapus Akun ke Google Sites / Hosting

Folder ini berisi 2 halaman HTML mandiri (siap langsung di-embed ke **Google Sites** atau di-upload ke hosting `mahika.mitraweb.it/kasirku/`):
- `privacy-policy.html` — Halaman **Kebijakan Privasi & Ketentuan Layanan** sesuai standar **Google Play Data Safety**.
- `delete-account.html` — Halaman **Permintaan Penghapusan Akun & Data** sesuai syarat **Google Play Account Deletion Policy**.

---

## Opsi A: Publish di Google Sites (Disarankan untuk Cepat)

1. Buka [https://sites.google.com](https://sites.google.com) dan buat 1 situs baru (misalnya judul: **Kasir KU Legal**).
2. Pada halaman utama (atau halaman baru bernama **`privacy-policy`**):
   - Klik **Sisipkan (Insert) -> Sematkan (Embed) -> Sematkan kode (Embed code)**.
   - Buka file `privacy-policy.html`, salin seluruh isinya, lalu tempel dan klik **Simpan**.
   - Atur tinggi kotak embed hingga seluruh teks tampil penuh tanpa terpotong.
3. Buat halaman kedua bernama **`delete-account`**:
   - Klik **Halaman (Pages) -> + Halaman Baru -> `delete-account`**.
   - Klik **Sisipkan -> Sematkan -> Sematkan kode**, tempel seluruh isi `delete-account.html`.
4. Klik **Publikasikan (Publish)** di kanan atas (pastikan akses diset ke **Publik / Siapa saja**).
5. Salin 2 tautan HTTPS publik Google Sites Anda, misalnya:
   - `https://sites.google.com/view/kasirku-legal/privacy-policy`
   - `https://sites.google.com/view/kasirku-legal/delete-account`
6. Tempelkan kedua URL tersebut ke:
   - **Google Play Console -> Kebijakan Aplikasi -> Kebijakan Privasi** & **Keamanan Data (URL Penghapusan Akun)**.
   - (Opsional di aplikasi) Buka **Pengaturan -> ketuk teks Versi / Package ID 7 kali** untuk membuka **Mode Pengembang**, lalu perbarui URL Kebijakan Privasi & URL Hapus Akun jika berbeda dari default.

---

## Opsi B: Upload ke Hosting Sendiri (`mahika.mitraweb.it/kasirku/`)

Kedua file HTML yang sama juga sudah disalin ke dalam folder `hosting_kasirku/`:
- `hosting_kasirku/privacy-policy.html` -> `https://mahika.mitraweb.it/kasirku/privacy-policy.html`
- `hosting_kasirku/delete-account.html` -> `https://mahika.mitraweb.it/kasirku/delete-account.html`

Secara default, aplikasi Kasir KU sudah mengarah ke dua URL tersebut sehingga jika Anda mengunggah isi `hosting_kasirku/` ke `public_html/kasirku/`, kedua halaman web langsung aktif tanpa perlu update APK.
