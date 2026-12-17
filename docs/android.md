# Horizon Mobile (Android)

## What it is right now

Phase 1 is an installable Android app that loads the Rust core and can share a device report. The game itself comes in Phase 2. Phase 1 exists to prove the build, signing and install path on real devices before the game is ported.

## Requirements

- Android 8.0 (API 26) or newer.
- An arm64 device (arm64-v8a).
- 3 GB of RAM.

## Build it locally

You need:

- Rust stable, plus the Android target: `rustup target add aarch64-linux-android`
- `cargo install cargo-ndk`
- JDK 17 or newer
- Android SDK platform 35 and build-tools 35
- Android NDK 27.2.12479018
- Gradle 8.14.3 (the repository has no Gradle wrapper jar, so install Gradle yourself)

Point the build at the SDK and NDK:

```sh
export ANDROID_HOME=$HOME/Android/Sdk
export ANDROID_NDK_HOME=$ANDROID_HOME/ndk/27.2.12479018
```

Then build:

```sh
cd android
gradle :app:assembleRelease
```

The Gradle build runs `cargo ndk -t arm64-v8a build --release -p horizon-mobile` from the repository root, so you do not build the Rust library by hand. The APK is written to `android/app/build/outputs/apk/release/app-release.apk`.

To check the app on an x86_64 emulator, add `-Phorizon.extraAbis=x86_64`, or `-Phorizon.abis=x86_64` to skip the arm64 build. Player builds stay arm64 only.

Without signing variables set, the APK is signed with the debug key and its version name ends in `-devsigned`. That is fine for your own devices. It cannot update an APK signed with the release key.

## Set up the signing key once

Releases from CI are signed with one key. Create it once:

```sh
keytool -genkeypair -v -keystore horizon-mobile.jks -alias horizon-mobile -keyalg RSA -keysize 4096 -validity 36500
base64 -w0 horizon-mobile.jks
```

Then open the GitHub repository, go to Settings > Secrets and variables > Actions, and add four secrets:

| Secret | Value |
| --- | --- |
| `HORIZON_MOBILE_KEYSTORE_BASE64` | the output of `base64 -w0 horizon-mobile.jks` |
| `HORIZON_MOBILE_KEYSTORE_PASSWORD` | the keystore password you chose |
| `HORIZON_MOBILE_KEY_ALIAS` | `horizon-mobile` |
| `HORIZON_MOBILE_KEY_PASSWORD` | the key password you chose |

Keep two offline backups of `horizon-mobile.jks` and of both passwords, on separate media. Android only installs an update when it is signed with the same key as the installed app. If the key is lost, every player has to uninstall the app, and loses its data, before they can install a build signed with a new key.

To build with the same key locally, set `HORIZON_MOBILE_KEYSTORE` (path to the `.jks`), `HORIZON_MOBILE_KEYSTORE_PASSWORD`, `HORIZON_MOBILE_KEY_ALIAS` and `HORIZON_MOBILE_KEY_PASSWORD` before running Gradle.

If the keystore secret is empty, the `android` workflow still builds and uploads a dev-signed APK as a workflow artifact, prints a warning, and does not publish a release.

## How a build reaches testers

The `android` workflow (`.github/workflows/android.yml`) runs on pushes to `main` that touch `android/`, `crates/horizon-mobile/`, `Cargo.lock` or the workflow, on pull requests with the same paths, and by hand. Pull requests only build and upload an artifact. They never publish.

On `main` with the secrets set, each run publishes a GitHub pre-release tagged `mobile-pNN-buildN`, where `NN` is the phase and `N` is the workflow run number. It holds `horizon-mobile-pNN-buildN.apk` and its `.sha256` file.

To install:

1. Open the repository's Releases page on the phone and pick the newest `mobile-p…` pre-release.
2. Download the APK.
3. When Android asks, allow installs from the browser you used.
4. Open the downloaded file and install it.

Later builds install over the earlier one as long as they are signed with the same key.

## Reporting a problem

Open the app and tap Share report. It builds a zip with the app version, the Rust core line and device info. Send that zip along with a short note about what you did and what you saw.
