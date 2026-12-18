# Orbit Code (Android native)

IDE agen AI untuk Android, ditulis murni **Kotlin + Android SDK** (tanpa WebView, tanpa Capacitor, tanpa library pihak ketiga).

Fitur: explorer file, editor multi-tab, agen Gemini (function calling: list/search/find/view/create/edit file,
run_command, ask_question, update_plan, read_url_content, finish), terminal mini, setelan API key/model.

## Build lewat GitHub
1. Upload seluruh isi folder ini ke repo (branch `main`). Folder `keystore/` harus ikut.
2. Tab **Actions** > **Build APK** jalan otomatis.
3. Unduh `orbit-code.apk` dari **Releases** (tag `latest`). Jangan lewat artifact ZIP.
4. Cek ukuran file di HP sama dengan ringkasan run Actions. Kalau lebih kecil, unduhan terpotong: unduh ulang (Wi-Fi).
5. Pasang langsung dari file manager, bukan dari dalam arsip.

Jika sebelumnya ada "Orbit Code" versi lama (tanda tangan beda), copot dulu sekali.

## Pakai
Buka tab **Setelan**, isi API key Gemini, **Uji koneksi**, lalu pakai tab **Agen**.

## Build lokal
`gradle :app:assembleRelease` (Gradle 8.5, JDK 17, Android SDK 34).
