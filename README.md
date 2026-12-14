# AI Chat (BYOK)

Aplikasi Android chat AI dengan API key milik sendiri. Prototipe desain ada di folder `design/` (chat.html 1080x2460 + preview.html). Aplikasi Android ada di root proyek ini (Gradle Kotlin DSL + Jetpack Compose).

## Identitas aplikasi (JANGAN diubah)

- applicationId / namespace: `project.alan.aichat`
- Signing keystore: `app/aichat.jks` (alias `aichat`, password `ai-chat-2026`)

Identitas dan keystore yang tetap + versionCode yang naik adalah syarat APK baru bisa di-install langsung di atas versi lama (update tanpa install ulang, data chat dan API key tetap aman). Jangan pernah mengganti keystore atau applicationId di tengah jalan.

## Update ke versi baru (alur rutin)

1. Naikkan versi (versionCode +1, versionName patch +1, tag di workflow ikut):

       powershell -NoProfile -ExecutionPolicy Bypass -File "C:\Users\damar\.local\share\opencode\files\scripts\versi-apk.ps1" -Project "D:\opencode\project\ai-chat-apikey" -Bump

   Cek dulu tanpa mengubah apa pun: jalankan tanpa `-Bump`.
2. Commit perubahan.
3. Build lewat GitHub Actions: `ghapk.push` lalu `ghapk.build` (tipe release).
4. Install APK baru di atas aplikasi lama: Android memperbarui aplikasi yang ada, riwayat chat dan API key tidak hilang.

`dist/app-release.apk` adalah salinan APK hasil build terakhir yang diunduh dari GitHub Actions.

## Struktur kode

| File | Isi |
| --- | --- |
| `MainActivity.kt` | Entry point: edge-to-edge, tema, ViewModel |
| `ChatState.kt` | Semua state aplikasi (ViewModel): kirim pesan, riwayat, pengaturan |
| `ChatScreen.kt` | Layar chat: header, daftar pesan, composer, empty state |
| `SettingsScreen.kt` | Layar Pengaturan berbasis baris yang bisa diketuk + dialog |
| `HistorySheet.kt` | Panel riwayat dari kiri |
| `Markdown.kt` | Renderer markdown ringan + kartu kode |
| `Components.kt` | Komponen UI bersama (TopBar, NavRow, PillChip, dll.) |
| `Theme.kt` | Palet terang & gelap, tipografi |
| `Store.kt` | Provider, enkripsi API key, penyimpanan SharedPreferences + JSON |
| `ApiClient.kt` | Streaming SSE, fallback non-stream, tes koneksi |

## Build

Build dilakukan di GitHub Actions (mesin lokal tidak perlu Android SDK). Workflow `.github/workflows/android.yml` hanya berjalan lewat `workflow_dispatch`, menandatangani release dengan keystore yang sama dan menerbitkan aset di GitHub Release.

## Catatan keamanan

- API key disimpan di SharedPreferences privat aplikasi dan dienkripsi AES-256-GCM dengan kunci di AndroidKeyStore (bila keystore perangkat tersedia).
- `allowBackup=false` + `data_extraction_rules.xml` mencegah API key ikut ke cloud backup atau transfer perangkat.
- Repo ini sebaiknya privat karena keystore ikut ter-commit di dalamnya.
- Cadangkan `app/aichat.jks`; kalau file ini hilang, update tanpa install ulang tidak akan bisa dilakukan lagi.