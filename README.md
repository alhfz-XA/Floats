# Floats — Floating Liquid Glass Launcher & Overlay

## Persyaratan Penggunaan, Perjanjian Privasi Pengguna, Ketentuan Hak Cipta Minimum & Catatan Privasi

### 1. Persyaratan Minimum Perangkat & Penggunaan
- **Sistem Operasi Minimum**: Android 8.0 Oreo (API 26).
- **Sistem Operasi Direkomendasikan**: Android 10 (API 29) ke atas, termasuk OEM seperti **Funtouch OS 10** (contoh uji: Vivo Y50).
- **Tanpa Akses Khusus**: Berjalan dengan **zero root**, **zero Shizuku**, dan **zero ADB**.
- **Mode Freeform**: Mendukung peluncuran jendela freeform (`WINDOWING_MODE_FREEFORM = 5`) melalui `ActivityOptions` apabila didukung OEM, dengan fallback otomatis ke peluncuran standar jika ditolak sistem.

### 2. Perjanjian Privasi Pengguna & Catatan Privasi
- **Local-First & Zero Telemetry**: Floats tidak memuat SDK analitik, crash reporter pihak ketiga, pelacakan iklan, atau transmisi data ke server eksternal.
- **Penyimpanan Lokal Terisolasi**: Seluruh konfigurasi, posisi bubble, daftar aplikasi terpilih, dan metadata tersimpan di `SharedPreferences` privat (`floats_prefs`, `MODE_PRIVATE`) serta penyimpanan internal aplikasi.
- **Akses Media Persisten**: Pemilihan wallpaper/latar dan ikon kustom menggunakan `ActivityResultContracts.OpenDocument()` + `takePersistableUriPermission()` tanpa izin penyimpanan luas.
- **Izin Minimum & Eksplisit**:
  - `SYSTEM_ALERT_WINDOW`: Menampilkan bubble dan panel overlay.
  - `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_SPECIAL_USE`: Menjaga layanan overlay tetap aktif.
  - `POST_NOTIFICATIONS` (Android 13+): Menampilkan notifikasi layanan latar depan.
  - Aplikasi tidak meminta akses kontak, lokasi, mikrofon, SMS, atau pembacaan notifikasi sistem.

### 3. Ketentuan Hak Cipta Minimum
- Seluruh kode sumber, tata letak XML, dan aset drawable vektor dalam repositori ini adalah bagian dari proyek **Floats**.
- Pengguna diperbolehkan mengompilasi, memodifikasi, dan mendistribusikan ulang untuk penggunaan pribadi maupun pengembangan dengan tetap menyertakan pemberitahuan hak cipta asli serta tidak menyalahgunakan merek dagang pihak ketiga (termasuk ikon aplikasi terpasang milik pengembang masing-masing).

---

## Cara Build & Unduh APK Langsung (Tanpa ZIP)
- Jalankan lokal:
  ```bash
  ./gradlew testDebugUnitTest assembleDebug
