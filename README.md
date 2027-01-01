# QuickRide IME

Keyboard custom Android (100% offline) buat driver ojek online biar bales chat penumpang cukup tap-tap satu tangan, nggak perlu ngetik ulang di jalan.

---

## Kenapa bikin ini?

Di aplikasi driver seperti Maxim (Taxsee Driver), belum ada fitur *quick chat* bawaan. Kalau harus ngetik manual sambil di atas motor jelas ribet, apalagi cuma pakai satu tangan. 

Solusi floating app pakai `AccessibilityService` dan overlay sebenarnya bisa, tapi terlalu berisiko kena radar anti-cheat ojol karena tekniknya sama persis dengan aplikasi *auto-bid* atau tuyul. Jadi proyek ini ambil jalur resmi Android (`InputMethodService`). Sistem dan aplikasi ojol cuma membacanya sebagai keyboard biasa, nggak baca layar, dan nggak pakai koneksi internet sama sekali.

## Fitur

* **Quick Chat 1-Tap:** Halaman utama keyboard isinya tombol template berukuran gede (`60dp`) biar jempol nggak gampang salah pencet. Sudah ada 6 template bawaan yang bisa ditambah, diedit, dihapus, digeser urutannya, dan otomatis dibagi per halaman kalau lebih dari 8.
* **Mode QWERTY & Angka di Dalam Keyboard:** Kalau tiba-tiba perlu ketik alamat atau nomor rumah, cukup 1 tap tombol **ABC** buat pindah ke QWERTY atau **123** buat angka/simbol, lalu 1 tap **Quick** buat balik lagi. Nggak perlu repot pindah-pindah ke Gboard selama narik.
  * Input langsung jalan saat jari menyentuh layar (`ACTION_DOWN`) + dukung ketik cepat dua jempol (`splitMotionEvents`) dan tanpa celah mati antar tombol (`InsetDrawable`).
  * Ikon vektor buat `Shift` / `Caps Lock` dan `Backspace` yang bisa ditahan buat hapus cepat.
  * Kalau lagi santai dan mau balik ke Gboard, tinggal tap tombol **IME** atau tahan tombol **ABC**.
* **Tombol Hapus Sekaligus (Mode Quick Chat):** Salah pencet template? 1 tap tombol **Hapus** langsung menghapus 1 pesan template terakhir secara utuh (bukan per huruf). Kalau teksnya habis diedit manual, 1 tap langsung membersihkan isi kotak chat.
* **Tombol Kirim Adaptif:** Menyesuaikan perilaku kotak chat tiap aplikasi. Kalau aplikasinya dukung kirim lewat keyboard (`IME_ACTION_SEND`), tombol jadi **Kirim** dan *Auto-Send* aktif. Kalau kayak Maxim yang nggak mendukung, tombol di Quick Chat otomatis nonaktif (**Via App**) biar nggak kepencet jadi spasi ke bawah dan keyboard nggak ketutup sendiri.
* **Tema Kontras Tinggi:** Ada pilihan **High-Contrast Dark** dan **High-Contrast Light** biar teks tetap jelas kebaca di bawah terik matahari siang. Posisi keyboard juga sudah rapi duduk di atas tombol navigasi (*Edge-to-Edge WindowInsets*).
* **Opsi Getaran (Haptic):** Mati secara bawaan biar nggak ganggu (termasuk mematikan getaran sistem pas tahan tombol), tapi tetap bisa dinyalain lewat pengaturan kalau suka ada getarnya.

## Keamanan & Privasi

Semua template dan pengaturan cuma disimpan lokal di HP pakai `SharedPreferences` (format JSON).

| Izin / Komponen | Status | Catatan |
| :--- | :--- | :--- |
| `INTERNET` | Tidak ada | Offline total, nggak ada tracking atau kirim data ke mana pun. |
| `AccessibilityService` | Tidak ada | Nggak mengintip atau menekan UI aplikasi lain. |
| `SYSTEM_ALERT_WINDOW` | Tidak ada | Nggak pakai overlay melayang di atas aplikasi. |
| `BIND_INPUT_METHOD` | Ada | Murni API keyboard resmi bawaan Android. |
| Ukuran APK Release | **1,16 MiB** | Sudah diperkecil pakai R8 *minification* & *resource shrinking*. |

## Stack & Struktur Proyek

* **Bahasa:** Kotlin
* **SDK:** `minSdk = 26` (Android 8.0), `targetSdk = 35` (Android 15), `compileSdk = 36`
* **UI Keyboard (IME):** XML ViewBinding murni (sengaja nggak pakai Compose di dalam service keyboard biar bukanya instan dan bebas bug lifecycle).
* **UI Pengaturan:** Jetpack Compose + Material 3
* **Penyimpanan:** `SharedPreferences` + `kotlinx-serialization-json`

```text
app/src/main/java/com/quickride/ime/
├── data/
│   ├── ImePreferences.kt         # Pengaturan (Auto-Send, Auto-Switch, Tema, Getaran)
│   ├── KeyboardThemeMode.kt      # Tema High-Contrast Dark & Light
│   ├── LocalKeyValueStore.kt     # Wrapper SharedPreferences
│   ├── QuickRideRepository.kt    # CRUD template, urutan, paginasi, & serialisasi JSON
│   └── QuickTemplate.kt          # Model data template
├── ime/
│   ├── ImeLogic.kt               # Logika tombol kirim, tumpukan hapus, & state QWERTY/Shift
│   ├── ImeStatusChecker.kt       # Cek apakah keyboard sudah aktif & terpilih
│   ├── ImeThemePalette.kt        # Warna tema & cache InsetDrawable tombol
│   └── QuickChatImeService.kt    # Service utama InputMethodService + WindowInsets
└── ui/
    ├── MainActivity.kt           # Entry point aplikasi pendamping
    ├── QuickRideScreen.kt        # Halaman kelola template, pengaturan, & kotak uji coba
    ├── QuickRideTheme.kt         # Tema Material 3 aplikasi
    └── QuickRideViewModel.kt     # State management layar utama
```

## Cara Pasang

1. Unduh `QuickRide-IME-v1.0.0.apk` di halaman **[Releases](https://github.com/Ranzavia23/Quickride-IME/releases)**.
2. Install APK seperti biasa (izinkan *Install unknown apps* kalau diminta).
3. Buka **QuickRide IME**, tekan **Aktifkan Keyboard**, lalu nyalakan **QuickRide IME** di setelan sistem.
4. Balik ke aplikasi, tekan **Pilih Keyboard**, lalu pilih **QuickRide IME**.
5. Bisa langsung dites di kotak uji coba bagian bawah aplikasi.

> **Catatan:** Kalau sebelumnya sempat pasang versi *debug*, uninstall dulu baru pasang versi *release* karena tanda tangan kuncinya beda.

## Cara Build Lokal

Kalau mau ngoprek atau build sendiri dari source code:

* **Kebutuhan:** JDK 17+, Android SDK (API 36), dan Android Studio atau Gradle Wrapper.

```bash
git clone [https://github.com/Ranzavia23/Quickride-IME.git](https://github.com/Ranzavia23/Quickride-IME.git)
cd Quickride-IME
```

**Jalankan unit test** (total 23 test untuk repository dan logika IME):
```powershell
.\gradlew.bat testDebugUnitTest
```

**Build & pasang versi debug lewat ADB:**
```powershell
.\gradlew.bat assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

**Build versi release (R8 + signing lokal):**
File keystore sengaja nggak ikut di-push ke repo. Buat bikin build release sendiri:
1. Generate keystore lokal pakai `keytool`:
   ```powershell
   mkdir keystore
   keytool -genkeypair -v -keystore keystore/quickride-release.jks -alias quickride-release -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Buat file `keystore.properties` di folder root (sudah otomatis diabaikan Git):
   ```properties
   storeFile=keystore/quickride-release.jks
   storePassword=PASSWORD_KEYSTORE_KAMU
   keyAlias=quickride-release
   keyPassword=PASSWORD_KEY_KAMU
   ```
3. Jalankan build release:
   ```powershell
   .\gradlew.bat assembleRelease
   ```
   File jadinya ada di `app/build/outputs/apk/release/app-release.apk`.

## Catatan Penggunaan

* **Maxim (Taxsee Driver):** Kolom chat Maxim memang nggak menerima sinyal kirim dari keyboard apa pun. Jadi di mode Quick Chat tombol kirim otomatis jadi nonaktif (**Via App**). Cara pakainya cukup 1 tap template, lalu tap tombol kirim bawaan Maxim.
* **WhatsApp:** Secara default WhatsApp juga menjadikan tombol keyboard sebagai baris baru (`Enter`). Kalau mau 1 tap langsung kirim di WA, nyalakan dulu opsi **Enter untuk mengirim** di **Setelan WhatsApp > Chat**.