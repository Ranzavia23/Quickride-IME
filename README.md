# QuickRide IME

**Custom Keyboard (`InputMethodService`) offline-first untuk Android** yang dirancang agar driver ojek online dapat membalas chat pelanggan dengan satu tangan — cepat, kontras tinggi di bawah matahari, dan aman dari sistem anti-cheat aplikasi ojol.

---

## Mengapa QuickRide IME?

Banyak aplikasi ojek online (seperti Maxim / Taxsee Driver) belum menyediakan tombol balasan cepat bawaan, sementara solusi pihak ketiga berbasis *floating overlay* dan `AccessibilityService` berisiko tinggi terdeteksi sebagai aplikasi *auto-bid* atau bot.

QuickRide IME mengambil jalur resmi Android (`InputMethodService`) sehingga sistem dan aplikasi tujuan hanya membacanya sebagai papan ketik standar, tanpa membaca layar aplikasi lain dan tanpa koneksi internet.

## Fitur Utama

* **Grid Quick Chat 1-Tap:** Tombol template berukuran besar (`60dp`) dengan 6 balasan bawaan siap pakai. Mendukung tambah, ubah, hapus, atur urutan, pulihkan bawaan, dan paginasi otomatis apabila jumlah template lebih dari 8.
* **Mode QWERTY & Simbol Internal (1-Tap Bolak-Balik):** Pindah instan antara grid Quick Chat, papan ketik QWERTY, dan menu angka/simbol (`123`) tanpa perlu keluar ke keyboard lain.
  * Input responsif berbasis `ACTION_DOWN` untuk meminimalkan huruf terlewat saat mengetik cepat.
  * Dukungan *multi-touch rollover* (`splitMotionEvents`) dan *zero dead-zone* menggunakan `InsetDrawable`.
  * Ikon vektor `Shift` / `Caps Lock` serta `Backspace` tekan-tahan (*long-press repeat*).
  * Pintasan tombol `IME` (atau tekan lama `ABC`) untuk berpindah kembali ke keyboard sistem seperti Gboard.
* **Tombol Hapus Cerdas (Mode Quick Chat):** 1 tap langsung menghapus 1 template terakhir secara utuh (LIFO), atau membersihkan seluruh isi kotak teks jika teks sudah diubah manual.
* **Tombol Aksi Adaptif:** Membaca `imeOptions` dari aplikasi tujuan secara otomatis:
  * Menjalankan `Auto-Send` / tombol **Kirim** pada aplikasi yang mendukung `IME_ACTION_SEND`.
  * Menonaktifkan tombol kirim (`Via App`) pada kolom chat yang tidak mendukung kirim via keyboard (seperti Maxim) agar tidak menyisipkan baris baru secara tidak sengaja dan menjaga keyboard tetap terbuka.
* **Tema Kontras Tinggi:** Pilihan **High-Contrast Dark** dan **High-Contrast Light** untuk keterbacaan optimal siang dan malam, dengan dukungan penuh *Edge-to-Edge WindowInsets*.
* **Kontrol Getaran (Haptic Feedback):** Nonaktif secara bawaan (termasuk mematikan getaran sistem pada tombol *long-press*), dapat diaktifkan kapan saja melalui pengaturan.

## Arsitektur Keamanan & Privasi

QuickRide IME dibangun dengan prinsip *zero-network* dan *minimal-privilege*. Seluruh template dan preferensi disimpan secara lokal menggunakan `SharedPreferences` (JSON via `kotlinx.serialization`).

| Aspek | Status di QuickRide IME | Keterangan |
| :--- | :--- | :--- |
| Izin `INTERNET` | **Tidak Ada** | 100% offline, tidak ada telemetri, analitik, atau pengiriman data. |
| `AccessibilityService` | **Tidak Ada** | Tidak memindai atau menyuntikkan aksi ke hierarki UI aplikasi lain. |
| `SYSTEM_ALERT_WINDOW` | **Tidak Ada** | Tidak menggunakan jendela melayang (*overlay*). |
| Layanan Sistem | `BIND_INPUT_METHOD` | Murni API keyboard resmi Android (`InputMethodService`). |
| Ukuran APK Release | **1,16 MiB** | Dioptimasi menggunakan R8 *minification* dan *resource shrinking*. |

## Stack Teknis & Struktur Proyek

* **Bahasa:** Kotlin
* **Kompatibilitas:** `minSdk = 26` (Android 8.0 Oreo), `targetSdk = 35` (Android 15), `compileSdk = 36`
* **UI Keyboard (IME):** XML ViewBinding murni (dipilih untuk waktu buka instan dan menghindari overhead siklus hidup Compose di dalam `InputMethodService`)
* **UI Aplikasi Pendamping:** Jetpack Compose + Material 3
* **Penyimpanan & Serialisasi:** `SharedPreferences` + `kotlinx-serialization-json`

```text
app/src/main/java/com/quickride/ime/
├── data/
│   ├── ImePreferences.kt         # Model preferensi (Auto-Send, Auto-Switch, Tema, Haptic)
│   ├── KeyboardThemeMode.kt      # Enum tema High-Contrast Dark & Light
│   ├── LocalKeyValueStore.kt     # Abstraksi penyimpanan lokal SharedPreferences
│   ├── QuickRideRepository.kt    # CRUD template, urutan, paginasi, & serialisasi JSON
│   └── QuickTemplate.kt          # Model item template quick chat
├── ime/
│   ├── ImeLogic.kt               # Resolusi aksi editor, tumpukan hapus LIFO, & state QWERTY/Shift
│   ├── ImeStatusChecker.kt       # Deteksi status aktivasi IME di sistem Android
│   ├── ImeThemePalette.kt        # Token warna kontras tinggi & cache InsetDrawable
│   └── QuickChatImeService.kt    # Layanan utama InputMethodService & WindowInsets
└── ui/
    ├── MainActivity.kt           # Entry point aplikasi pendamping
    ├── QuickRideScreen.kt        # Antarmuka pengaturan, manajemen template, & kolom uji coba
    ├── QuickRideTheme.kt         # Tema editorial Material 3
    └── QuickRideViewModel.kt     # State management UI pendamping
```

## Panduan Instalasi (Pengguna)

1. Unduh file `QuickRide-IME-v1.0.0.apk` dari halaman **[Releases](https://github.com/Ranzavia23/Quickride-IME/releases)**.
2. Pasang APK di perangkat Android (aktifkan izin *Install unknown apps* jika diminta).
3. Buka aplikasi **QuickRide IME**.
4. Ketuk **Aktifkan Keyboard**, lalu nyalakan **QuickRide IME** pada daftar keyboard sistem.
5. Kembali ke aplikasi, ketuk **Pilih Keyboard**, lalu pilih **QuickRide IME**.
6. Gunakan kolom uji coba di bagian bawah aplikasi untuk menguji template, tema, dan perpindahan mode QWERTY.

> **Catatan Pembaruan:** Jika sebelumnya memasang versi *debug*, hapus (*uninstall*) versi debug terlebih dahulu sebelum memasang APK *release* karena perbedaan tanda tangan kunci (*keystore*).

## Cara Build & Pengujian Lokal

### Prasyarat
* JDK 17 atau lebih baru
* Android SDK (API 36)
* Android Studio atau Gradle Wrapper (`gradlew` / `gradlew.bat`)

### 1. Clone Repositori
```bash
git clone [https://github.com/Ranzavia23/Quickride-IME.git](https://github.com/Ranzavia23/Quickride-IME.git)
cd Quickride-IME
```

### 2. Jalankan Unit Test
Proyek ini mencakup 23 unit test (`QuickRideRepositoryTest` dan `ImeLogicTest`) untuk memverifikasi CRUD template, serialisasi, migrasi preferensi, resolusi aksi kirim, serta state QWERTY.

```powershell
.\gradlew.bat testDebugUnitTest
```

### 3. Build & Pasang APK Debug
```powershell
.\gradlew.bat assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

### 4. Build APK Release (R8 + Signing Lokal)
File keystore tidak disertakan di repositori demi keamanan. Untuk mem-build versi *release* sendiri:

1. Buat keystore lokal menggunakan `keytool`:
   ```powershell
   mkdir keystore
   keytool -genkeypair -v -keystore keystore/quickride-release.jks -alias quickride-release -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Buat file `keystore.properties` di root proyek (file ini sudah masuk `.gitignore`):
   ```properties
   storeFile=keystore/quickride-release.jks
   storePassword=PASSWORD_KEYSTORE_ANDA
   keyAlias=quickride-release
   keyPassword=PASSWORD_KEY_ANDA
   ```
3. Jalankan build release:
   ```powershell
   .\gradlew.bat assembleRelease
   ```
   Hasil kompilasi tersedia di `app/build/outputs/apk/release/app-release.apk`.

## Catatan Kompatibilitas

* **Aplikasi Maxim (Taxsee Driver):** Kolom chat Maxim tidak menerima sinyal `IME_ACTION_SEND` dari keyboard pihak ketiga. QuickRide IME otomatis mengubah tombol aksi di mode Quick Chat menjadi nonaktif (`Via App`) sehingga pesan dimasukkan lewat 1 tap template lalu dikirim lewat tombol kirim bawaan Maxim tanpa menutup keyboard.
* **WhatsApp:** Secara bawaan WhatsApp menggunakan tombol keyboard sebagai baris baru (`Enter`). Jika ingin mengaktifkan fitur **Auto-Send** 1 tap di WhatsApp, nyalakan opsi **Enter untuk mengirim** di **Setelan WhatsApp > Chat**.

## Lisensi

Proyek ini dibuat untuk kebutuhan utilitas pribadi dan pembelajaran pengembangan Android `InputMethodService`. Tambahkan file `LICENSE` (misalnya lisensi MIT) di root repositori jika ingin mengizinkan distribusi dan modifikasi terbuka.