<p align="center">
  <img src="app/src/main/res/drawable-nodpi/ic_home_brand.png" width="96" alt="Black VPN logo">
</p>

# Black VPN

**Black VPN** is an open-source Android VPN client built with Kotlin, Jetpack Compose, and Material 3 (Carbon Black & Electric Lime theme), modified from **RewireVPN v0.9.0 — Rewire Glass 2.0**. It is designed for inspecting, building, and connecting with your own locally stored OpenVPN profiles.

- **Public edition application ID:** `com.tahmidx.vpn.community`
- **Base version:** `0.9.0` (`versionCode 11`)
- **Upstream base:** [RewireVPN-OpenSource](https://github.com/rewire-tech/RewireVPN-OpenSource)

> **Important:** This is a standalone open-source edition with no private backend, account system, analytics, advertising SDK, or mandatory social media gate. User-imported profiles stay encrypted on the device.

## Features

- **Custom Black VPN identity:** Adaptive launcher icon and Carbon Black (`#101010`) + Electric Lime (`#C8FF00`) dark theme with light theme and Reduce Motion support.
- **3 profile import methods:** Import OpenVPN (`.ovpn`) profiles via Android file picker (SAF), raw config text paste, or offline camera QR code scan (CameraX + ZXing).
- **Encrypted local storage:** Profiles are validated before storage and encrypted with an Android Keystore AES-GCM key in app-private storage.
- **Server locations & live ping latency:** Search, favorite, sort, group by country, inspect `.ovpn` metadata, and run live TCP ping latency probes with signal bars and summary stats.
- **Protocol & port overrides:** Tappable protocol/port status pill on Home and dedicated Protocol screen supporting OpenVPN UDP/TCP and custom ports applied in memory only at connect time (stored `.ovpn` files remain untouched). WireGuard selection UI is present with a pending indicator because the WireGuard native engine is not yet bundled.
- **Auto-connect on startup:** Settings toggle to automatically connect to either the **Fastest** or **Last used** VPN server when the app launches.
- **Real-time traffic graph:** Live Compose & Coroutines download/upload speed chart during active VPN sessions, plus local Data Usage accounting.
- **Privacy & tools:** DNS provider selection, custom DNS, Ad blocking, Split tunnelling, Kill Switch guidance (Android Always-on VPN/lockdown), Speed Test (Cloudflare endpoints) with history, and Quick Settings tile.
- **OpenVPN 3 native engine:** Reproducible ARM64-v8a and ARMv7 (`armeabi-v7a`) native build scripts and ProGuard/R8 JNI keep rules.

## Android compatibility

- Minimum: **Android 8.0 (API 26)**
- Target / compile SDK: **35**
- Native ABIs built and packaged: **arm64-v8a**, **armeabi-v7a**
- No x86/x86_64 VPN engine is shipped. Release builds exclude debug smoke libraries.
- Built with Kotlin 2.1.0, Jetpack Compose BOM 2025.02.00 / Material 3, Android Gradle Plugin 8.8.2, Gradle 8.10.2, JDK 21, NDK 27.0.12077973, CMake 3.22.1.

## Build prerequisites

- JDK 21
- Android SDK platform 35, build-tools 35.0.0
- Android NDK `27.0.12077973`, SDK CMake `3.22.1`, Ninja `1.10.2`
- Git and PowerShell 5.1+ / PowerShell 7+ (for pinned native build scripts)

See [`docs/BUILD.md`](docs/BUILD.md) for full instructions.

## Quick build

1. Rebuild the native OpenVPN engine libraries (needed only when `third_party/build/openvpn3-<ABI>/libtahmidx_vpn_engine.so` is absent):
   ```powershell
   cd third_party
   .\build-mbedtls-arm64.ps1 -Abi arm64-v8a
   .\build-openvpn3-arm64.ps1  -Abi arm64-v8a
   .\build-mbedtls-arm64.ps1 -Abi armeabi-v7a
   .\build-openvpn3-arm64.ps1  -Abi armeabi-v7a
   ```
2. Build a debug APK from the repository root:
   ```powershell
   .\gradlew.bat :app:assembleDebug
   ```
   The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
3. Run unit tests:
   ```powershell
   .\gradlew.bat :app:testDebugUnitTest
   ```
4. Build a release APK and App Bundle (unsigned by default unless signing properties are supplied via `TAHMIDX_SIGNING_PROPERTIES` or `-PtahmidxSigningProperties`; see `keystore.properties.example`):
   ```powershell
   .\gradlew.bat :app:assembleRelease :app:bundleRelease
   ```

## GitHub Actions CI & Releases

- **CI (`.github/workflows/ci.yml`):** Runs secret scanning, builds pinned native OpenVPN engines (ARM64 + ARMv7), ensures a temporary debug keystore exists, runs unit tests, lint, and `:app:assembleDebug`, copies the APK to `.build-outputs/app-debug.apk` and `APK_DOWNLOAD/app-debug.apk`, verifies size (> 1 MB) and SHA-256 checksums, and uploads `black-vpn-debug-apk`.
- **Android Release (`.github/workflows/android-release.yml`):** Runs on manual dispatch or `v*` tag pushes. Supports optional signing via repository secrets (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`), builds and verifies the release APK and AAB (> 1 MB + SHA-256), uploads `black-vpn-release`, and publishes a GitHub Release on `v*` tags.

## OpenVPN profile import

1. Open **Locations** and tap the import action.
2. Choose **Choose .ovpn file**, **Paste config text**, or **Scan QR code**.
3. Validated UTF-8 profiles (up to 512 KiB) are encrypted with an Android Keystore AES-GCM key and stored locally.
4. Select a profile (or enable **Auto-connect** in Settings) and connect. Android requests VPN consent on first use.

See [`docs/PROFILE_IMPORT.md`](docs/PROFILE_IMPORT.md) for supported directives and limitations.

### Supported authentication modes

- Supported: certificate-based OpenVPN client profiles with inline `ca`, `cert`, `key`, and `remote-cert-tls server` / `verify-x509-name`.
- Deferred / rejected: username/password profiles (`auth-user-pass`), external file references, scripts/plugins, and management interfaces.

## Privacy & security

- See [`PRIVACY.md`](PRIVACY.md) and [`SECURITY.md`](SECURITY.md).
- No analytics, advertising, or tracking SDKs.
- Profile contents, usage totals, speed-test history, and preferences remain on the device.
- Never commit keystores, signing properties, credentials, or operational `.ovpn` files.

## License

This project is licensed under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**.

**Copyright (C) 2026 Rewire** (upstream base) and Black VPN contributors.

See [`LICENSE`](LICENSE), [`COPYRIGHT`](COPYRIGHT), [`LICENSING.md`](LICENSING.md), [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md), [`OFFICIAL_BINARY_LICENSING.md`](OFFICIAL_BINARY_LICENSING.md), and [`licenses/`](licenses/).

## Known limitations

- WireGuard native engine is not yet bundled; selecting WireGuard displays a pending status pill on Home and leaves OpenVPN configs unchanged.
- Username/password OpenVPN profiles are rejected explicitly.
- Native OpenVPN 3 shared libraries (`.so`) are built via the scripts in `third_party/` and CI rather than committed to git.
- See [`docs/KNOWN_LIMITATIONS.md`](docs/KNOWN_LIMITATIONS.md) for full details.
