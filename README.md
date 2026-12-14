# Gdroid van

Gdroid van adalah **fork penuh daripada [Gvan](https://github.com/tagmansuperduperpower-collab/Gdroid-van)** untuk Android. Projek ini dibawa dan dikembangkan oleh **Sham**, selaku owner server Discord community Gvan.

## Tentang Gdroid van

Gdroid van ialah port Android daripada Gvan, sebuah rangkaian mesh peer-to-peer yang membolehkan peranti berhubung secara terus dengan sambungan terenkripsi. Versi Android menggunakan Kotlin, Jetpack Compose Material Design 3, Rust, UniFFI, dan Android VPN Service.

> Projek ini masih dalam tahap pembangunan dan mungkin mempunyai bug. Ping, optimasi ping, serta animasi Jetpack Compose Material Design 3 yang dibuat khas untuk Gdroid van juga mungkin mempunyai masalah atau masih buggy.

## Gdroid van v1.0.0

Release pertama Gdroid van menyediakan dua APK:

- **Telefon moden** — `arm64-v8a`, untuk kebanyakan telefon Android moden 64-bit.
- **Telefon lama** — `armeabi-v7a`, untuk telefon Android lama 32-bit yang masih disokong.

Muat turun kedua-dua versi daripada halaman [GitHub Releases](https://github.com/tagmansuperduperpower-collab/Gdroid-van/releases).

## Roadmap fitur

Sham ingin menambah fitur berikut secara berperingkat:

- **Bot Gdroid van**
- **Profile**
- **Add friends**
- **Sistem multiplayer P2P**
- **Optimise ping on/off**

Roadmap ini boleh berubah mengikut keperluan komuniti dan keadaan pembangunan projek.

## Chat teks-only (v2.0.0)

Halaman **Members** kini menjadi **Chat** untuk ahli network yang sudah masuk. Semua ahli boleh
melihat dan membalas mesej teks melalui sambungan P2P yang disahkan. Setiap mesej memaparkan nama
penghantar dan warna bubble yang konsisten; `typing . . .` muncul apabila ahli lain sedang menaip.

Chat ini sengaja hanya menyokong teks: fail, foto, video dan voice message tidak boleh dihantar.
Apabila ahli baharu masuk, semua ahli yang sedang berada dalam network akan melihat notis
`(nama) ahli telah masuk`.

## Cara Sham membina APK

Keperluan utama:

- JDK 17
- Android SDK 35
- Android NDK 27.3
- Rust stable
- `cargo-ndk`
- Target Rust `aarch64-linux-android` dan `armv7-linux-androideabi`

Clone repo dan bina APK release:

```bash
git clone https://github.com/tagmansuperduperpower-collab/Gdroid-van.git
cd Gdroid-van
rustup target add aarch64-linux-android armv7-linux-androideabi
cargo install cargo-ndk
cd android
./gradlew :app:assembleRelease
```

Gradle akan membina engine Rust untuk kedua-dua ABI dan menghasilkan dua fail APK di:

```text
android/app/build/outputs/apk/release/app-arm64-v8a-release.apk
android/app/build/outputs/apk/release/app-armeabi-v7a-release.apk
```

APK release perlu ditandatangani dengan keystore Android yang sama untuk setiap release supaya pengguna boleh mengemas kini aplikasi tanpa uninstall versi sebelumnya. Jangan commit `keystore.properties` atau fail keystore ke repo.

## Nota pembangunan

Gdroid van masih dalam pembangunan aktif. Jika menemui masalah, sila sertakan model telefon, versi Android, jenis APK yang dipasang, logcat, dan langkah untuk menghasilkan semula masalah tersebut.

Akhir sekali, ini dibuat oleh **Sham**. Mohon maaf jika terdapat sebarang masalah dan terima kasih kerana mencuba Gdroid van.

## Kredit dan lesen

Gdroid van ialah fork daripada Gvan dan mengekalkan asas rangkaian Rust, iroh, Android VPN, dan lesen GPL-3.0-or-later daripada projek asal. Sila lihat [LICENSE](LICENSE) dan dokumentasi dalam folder [`docs/`](docs/) untuk maklumat teknikal lanjut.
