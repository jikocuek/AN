# Orbit Code

IDE agen AI untuk Android: editor kode, Agent Manager, explorer file, terminal mini, dan agen coding berbasis Gemini.
Dibuat dengan Capacitor + React + CodeMirror 6. Arsitektur agennya mengikuti konsep **Google Antigravity SDK (Python)**
yang diport ke JavaScript. Ini proyek orisinal, bukan produk Google dan tidak berafiliasi dengan Google.

## Kenapa bukan SDK Python langsung?
SDK Python memakai binary runtime desktop (`localharness`) yang tidak ada di repo dan tidak tersedia untuk Android.
Jadi konsepnya diport, lalu aplikasi memanggil Gemini API langsung.

## Fitur (dan padanannya di SDK)
| Fitur | Keterangan |
|---|---|
| Tool bawaan | `list_directory`, `search_directory`, `find_file`, `view_file`, `create_file`, `edit_file`, `run_command`, `ask_question`, `invoke_subagent`, `search_web`, `read_url_content`, `finish` (+ `update_plan`) |
| Policy izin | Allow / Ask / Deny per tool, prioritas spesifik > global seperti SDK. Bawaan: `run_command` selalu tanya. Kartu persetujuan muncul di chat. |
| Perilaku agen | Interaktif (boleh `ask_question`) atau Otonom |
| `/plan` | Agen menyusun rencana, Anda setujui atau revisi. Tool tulis diblokir sampai disetujui. |
| Subagen | `invoke_subagent` dengan `self`, `researcher`, `code_reviewer`, atau buatan sendiri (JSON di Setelan). Ada batas kedalaman. |
| Budget | Batas panggilan model, panggilan tool, total token. Berhenti dengan alasan seperti `MAX_MODEL_CALLS_EXCEEDED`. |
| Usage | Token dan jumlah panggilan tampil per agen |
| Kompaksi | Riwayat panjang diringkas otomatis di atas ambang token, atau manual lewat `/compact` |
| Skills | Letakkan `.skills/nama/SKILL.md` di workspace (ada contoh `code-review`) |
| Persona | Instruksi sistem tambahan di Setelan |
| Agent Manager | Banyak agen berjalan paralel dengan status, rencana, dan tombol berhenti |
| Editor | CodeMirror: JS/TS/HTML/CSS/JSON/Markdown/Python, tab banyak file, sinkron saat agen mengedit |
| Terminal mini | `ls cat cd tree mkdir touch rm mv cp echo grep node preview` |
| Pratinjau | HTML (CSS/JS lokal digabung) dan jalankan JS dari editor |

## Belum diport dari SDK
`run_workflow`, triggers/`schedule`, MCP server, `generate_image`, model lokal (LiteRT/OpenAI-compatible), Vertex AI,
sandbox OS, input multimodal, dan hooks kustom. Terminal bukan shell Linux: tidak ada npm, pip, atau git.

## Build APK lewat GitHub
1. Upload seluruh isi folder ini ke repo GitHub (branch `main`).
2. Buka tab **Actions**: workflow **Build APK** berjalan otomatis (atau *Run workflow* manual).
3. Unduh APK mentah dari **Releases** (tag `latest`): file `orbit-code-universal.apk`. Cara ini paling mudah.
   Alternatif: artifact **orbit-code-apk** di halaman run, tapi itu berupa ZIP, jadi **ekstrak dulu** sebelum dipasang.
4. Pasang APK di HP (izinkan "instal dari sumber tidak dikenal").

### Kompatibilitas
APK berisi web app tanpa kode native, jadi jalan di semua arsitektur CPU (arm64, armv7, x86). Minimum Android 5.1 (API 22),
batas bawaan Capacitor 6. Kode dikompilasi untuk WebView Chrome 61 ke atas; di Android lama, perbarui "Android System WebView" lewat Play Store.

### Error "Ada masalah saat mengurai paket" / "Kesalahan Data"
Penyebab paling umum: file unduhan **terpotong/rusak** (ukuran lebih kecil dari aslinya), atau APK dibuka dari dalam ZIP.
1. Unduh `orbit-code-universal.apk` dari **Releases** (jangan dari artifact ZIP), sebaiknya lewat Wi-Fi.
2. Cek ukuran file di HP sama dengan ukuran di ringkasan run Actions (sekitar 3,9 MB). Kalau lebih kecil, unduh ulang.
3. Pasang langsung dengan penginstal bawaan; jangan lewat ZArchiver.

## Jalankan lokal
```
npm install
npm run dev
npm run build && npx cap add android && npx cap sync android
```

## Pakai
Buka **Setelan**, isi API key Gemini (aistudio.google.com), tekan **Uji koneksi** dan **Muat daftar model**, lalu buat agen di tab **Agen**.

### Error "Aplikasi tidak diinstal karena paket tampaknya tidak valid"
APK-nya sudah utuh, tapi ditolak penginstal. Build sekarang memakai kunci tanda tangan tetap (`keystore/orbit.jks`, v1+v2+v3)
dan memeriksa zipalign serta `resources.arsc`. Jika sebelumnya sudah ada "Orbit Code" terpasang dari build lain,
**copot dulu** karena tanda tangannya beda, lalu pasang yang baru. Build berikutnya bisa saling menimpa tanpa mencopot.
