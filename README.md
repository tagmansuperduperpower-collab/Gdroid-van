![GVAN](img/gvan-icon.png)

Gdroid van ialah fork penuh [Nullgate](https://github.com/steeb-k/nullgate) untuk Android. Projek ni dibawa oleh **Sham**, owner server Discord Nullgate.

## Tentang Gdroid van

Gdroid van ialah versi Android Nullgate, rangkaian mesh peer-to-peer yang bagi peranti boleh berhubung terus dengan sambungan terenkripsi. App ni guna Kotlin, Jetpack Compose Material Design 3, Rust, UniFFI dan Android VPN Service.

> Projek ni masih dibangunkan dan mungkin ada bug, termasuk bahagian ping dan animasi Jetpack Compose Material Design 3 yang dibuat untuk Gdroid van.

## Gdroid van v1.0.0

Release pertama Gdroid van menyediakan dua APK:

- **Telefon moden** — `arm64-v8a`, untuk kebanyakan telefon Android moden 64-bit.
- **Telefon lama** — `armeabi-v7a`, untuk telefon Android lama 32-bit yang masih disokong.

Muat turun kedua-dua versi daripada halaman [GitHub Releases](https://github.com/tagmansuperduperpower-collab/Gdroid-van/releases).

## Roadmap

Status sekarang (1.9.2):

- **Bot Gdroid van** — masih dalam perancangan
- **Profile** — dah ada: nama, bio, gambar dan background
- **Add friends** — dah ada: guna kod 5 aksara atau QR
- **Chat dan voice P2P** — dah ada
- **Ping** — label Direct/Relay dah ada, kerja kurangkan ping masih jalan

Sham sambung update GVAN dari 1.9.0 sampai 1.9.3. 1.9.3 ialah versi terakhir, lepas tu tak ada update lagi.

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

Gdroid van masih dibangunkan. Kalau ada masalah, hantar model telefon, versi Android, APK yang dipasang (64-bit atau 32-bit), logcat dan langkah untuk ulang masalah tu.

Akhir sekali, ini dibuat oleh **Sham**. Mohon maaf jika terdapat sebarang masalah dan terima kasih kerana mencuba Gdroid van.

## Kredit dan lesen

Gdroid van ialah fork Nullgate dan kekalkan asas rangkaian Rust, iroh, Android VPN serta lesen GPL-3.0-or-later daripada projek asal. Detail teknikal ada dalam [LICENSE](LICENSE) dan folder [`docs/`](docs/).
