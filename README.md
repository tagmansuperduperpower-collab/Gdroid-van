![GVAN](img/gvan-icon.png)

Gdroid van is a full fork of [Nullgate](https://github.com/steeb-k/nullgate) for Android, maintained by **Sham**, owner of the Gvan Discord community.

## About Gdroid van

Gdroid van is the Android version of Nullgate, a peer-to-peer mesh network that lets devices connect directly over an encrypted link. The app is built with Kotlin, Jetpack Compose Material Design 3, Rust, UniFFI and Android VPN Service.

> The project is still in development and may have bugs, including the ping and the Jetpack Compose Material Design 3 animations built for Gdroid van.

## Gdroid van v1.0.0

The first Gdroid van release ships two APKs:

- **Modern phones** — `arm64-v8a`, for most modern 64-bit Android phones.
- **Older phones** — `armeabi-v7a`, for older 32-bit Android phones that are still supported.

Download both versions from the [GitHub Releases](https://github.com/tagmansuperduperpower-collab/Gdroid-van/releases) page.

## Roadmap

Current status (1.9.3, final release):

- **Chat** — done: text, photos, reply, delete and clear local history
- **Profile** — done: name, bio, picture, image or video background
- **Add friends** — done: 5-character code or QR
- **Voice chat** — done
- **Other** — new FLUX interface, new GVAN logo, steadier ping and relay fixes

GVAN 1.9.3 is the last version. There will be no more GVAN updates after it.

## How Sham builds the APK

Requirements:

- JDK 17
- Android SDK 35
- Android NDK 27.3
- Rust stable
- `cargo-ndk`
- Rust targets `aarch64-linux-android` and `armv7-linux-androideabi`

Clone the repo and build the release APK:

```bash
git clone https://github.com/tagmansuperduperpower-collab/Gdroid-van.git
cd Gdroid-van
rustup target add aarch64-linux-android armv7-linux-androideabi
cargo install cargo-ndk
cd android
./gradlew :app:assembleRelease
```

Gradle builds the Rust engine for both ABIs and produces two APK files at:

```text
android/app/build/outputs/apk/release/app-arm64-v8a-release.apk
android/app/build/outputs/apk/release/app-armeabi-v7a-release.apk
```

Release APKs must be signed with the same Android keystore for every release so users can update the app without uninstalling the previous version. Never commit `keystore.properties` or the keystore file to the repo.

## Development notes

Gdroid van is still in development. If you run into a problem, include your phone model, Android version, which APK you installed (64-bit or 32-bit), logcat and the steps to reproduce it.

Finally, this was made by **Sham**. Sorry for any problems, and thanks for trying Gdroid van.

## Credits and license

Gdroid van is a fork of Nullgate and keeps the original Rust, iroh and Android VPN foundation plus the GPL-3.0-or-later license. See [LICENSE](LICENSE) and the [`docs/`](docs/) folder for technical details.
