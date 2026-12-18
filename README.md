# Antigravity (Android native)

Aplikasi **chat AI saja**, ditulis murni Kotlin + Android SDK (tanpa WebView, tanpa library pihak ketiga).
Memakai Gemini lewat streaming (SSE), jadi jawaban tampil **real-time** kata demi kata.

## Fitur
- Tampilan AMOLED (hitam murni, datar, satu aksen biru), animasi halus: pesan masuk, titik mengetik, logo berputar saat berpikir,
  tombol kirim/stop, bottom sheet setelan yang bisa digeser.
- Logo Antigravity (desain orisinal) di ikon aplikasi, header, dan avatar jawaban.
- Markdown: judul, tebal, miring, daftar, kutipan, `kode`, dan blok kode dengan tombol Salin.
- Salin jawaban, buat ulang jawaban, ketuk lama pesan untuk menyalin, riwayat chat tersimpan.

## Perbaikan HTTP 503 ("model is currently experiencing high demand")
- Coba ulang otomatis dengan backoff eksponensial + jitter (1.5 dtk, 3, 6, 12…), hormati header `Retry-After`.
  Berlaku juga untuk 429, 500, 502, 504, dan gangguan koneksi.
- Hitung mundur tampil langsung di layar ("Mencoba lagi dalam 4 dtk · 2/4").
- Bila model utama tetap sibuk, otomatis pindah ke model cadangan
  (`gemini-2.5-flash`, `gemini-flash-lite-latest`, `gemini-2.5-flash-lite`). Bisa dimatikan di Setelan.
- Bila gagal di tengah jawaban, teks yang sudah tampil dipertahankan dan muncul tombol **Coba lagi**.

## Build lewat GitHub
1. Upload seluruh isi folder ini ke repo (branch `main`). Folder `keystore/` harus ikut.
2. Tab **Actions** > **Build APK** jalan otomatis.
3. Unduh `antigravity.apk` dari **Releases** (tag `latest`). Jangan lewat artifact ZIP.
4. Cek ukuran file di HP sama dengan ringkasan run Actions. Kalau lebih kecil, unduh ulang.

ID aplikasi sekarang `com.antigravity.chat` (nama: **Antigravity**), jadi terpasang sebagai aplikasi baru
berdampingan dengan "Orbit Code" lama. API key perlu diisi sekali lagi.

## Pakai
Buka ikon pengaturan di kanan atas, isi API key Gemini (aistudio.google.com), **Uji koneksi**, lalu mulai chat.

## Build lokal
`gradle :app:assembleRelease` (Gradle 8.5, JDK 17, Android SDK 34).
