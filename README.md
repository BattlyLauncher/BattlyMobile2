# Battly Mobile 2.4

Battly Mobile is a Minecraft: Java Edition launcher for Android. It builds on PojavLauncher and Boardwalk and adds Battly accounts, skins and touch controls.

See the [changelog](CHANGELOG.md) for release notes. Before a Google Play release, follow the [16 KB page-size checks](docs/android-production-release.md) for each bundled native library.

## Features

- Java 8, 17, 21 and 25 runtime management.
- Installers for vanilla Minecraft, Forge, Fabric, Quilt, NeoForge and LegacyFabric.
- Microsoft account linking, a skin marketplace and a 3D home screen preview.
- Battly Replay saves recent gameplay. Battly Studio lets you pose for photos with friends.
- [Battly Worlds](#battly-worlds) rooms with shared mods and resource packs. Guests download verified files from Modrinth or CurseForge without changing their own instances.
- Custom touch profiles, controller mapping and an experimental [Horizon](docs/horizon.md) client.
- [Physics Mod on ARM64](docs/physics-mod.md). Supported versions run without a separate adapter.
- Battly+ modules: BattlyWorlds Plus, Cloud Sync, Google Drive backups, shared installations, mod updates, Battly Boost, premium download queue, custom backgrounds and app icons.
- Marketplace and local management for mods, resource packs, shader packs, datapacks and control layouts.
- Firebase push notifications and in-app messages for Battly updates and friend invites.
- Android scoped storage: game data is stored in the app-owned external files directory.

## Repository Layout

- `app_pojavlauncher/`: Android app module.
- `jre_lwjgl3glfw/`, `lwjgl2_methods_injector/`, `arc_dns_injector/`, `forge_installer/`: launcher support modules.
- `Terracotta/`: BattlyWorlds/Terracotta integration.
- `docs/`: build instructions and compatibility notes.
- `scripts/`: helper scripts used by the Android project.

## Local Build

Requirements:

- Android Studio or Android SDK command-line tools.
- JDK 21 for Gradle and a JDK 8 toolchain for the LWJGL component.
- Android SDK 36 and Android NDK `28.2.13676358`.
- Python 3, CMake and Ninja for the native libraries.
- Rust 1.95 and cargo-ndk 4.1.2 for Horizon. See the [build instructions](docs/horizon.md) or pass `-PhorizonEnabled=false` to skip it.
- `local.properties` pointing to your Android SDK, or the `ANDROID_HOME` environment variable.

From the repository root, initialize the native sources and build the debug app. The example Firebase file is enough to compile. It won't connect to production.

```powershell
git submodule update --init --recursive
$debug = 'app_pojavlauncher/src/debug'
if (!(Test-Path "$debug/google-services.json")) {
    Copy-Item "$debug/google-services.example.json" "$debug/google-services.json"
}
.\gradlew :app_pojavlauncher:assembleDebug --console=plain
```

Install debug build:

```powershell
adb install .\app_pojavlauncher\build\outputs\apk\debug\app_pojavlauncher-debug.apk
```

Signed release artifacts for GitHub and Google Play:

```powershell
.\gradlew :app_pojavlauncher:assembleGplay :app_pojavlauncher:bundleGplay --console=plain
```

Generated files:

```powershell
app_pojavlauncher/build/outputs/apk/gplay/app_pojavlauncher-gplay.apk
app_pojavlauncher/build/outputs/bundle/gplay/app_pojavlauncher-gplay.aab
```

The Google Play build requires release signing configuration, described below.

## Secrets And Local Configuration

Do not commit signing keys, Firebase service accounts or API keys. The repository `.gitignore` excludes the expected local secret files.

Supported local inputs:

- `CURSEFORGE_API_KEY` environment variable, or local `curseforge_key.txt`.
- `keystore.properties`, or `GPLAY_KEYSTORE_FILE`, `GPLAY_KEYSTORE_PASSWORD`, `GPLAY_KEY_ALIAS`, `GPLAY_KEY_PASSWORD`.
- Variant-specific Firebase configs under local-only source sets when needed.
- `BATTLY_GOOGLE_DEBUG_CLIENT_ID` and `BATTLY_GOOGLE_RELEASE_CLIENT_ID` when overriding the public OAuth client IDs for either environment.
- Service account JSON files outside the repo or in ignored local secret folders.

Example `keystore.properties`:

```properties
storeFile=release-secrets/battly-upload.jks
storePassword=change-me
keyAlias=upload
keyPassword=change-me
```

## Firebase Variants

Debug and release must use separate Firebase Android apps:

- Debug application id: `com.tecnobros.battlylauncher.debug`
- Release application id: `com.tecnobros.battlylauncher`

Keep production and test Firebase configuration separated. Do not commit private Firebase Admin service account files.

## Notifications

Battly Mobile uses Firebase Cloud Messaging for:

- BattlyWorlds friend invites.
- Important Battly announcements.
- Background install/download status.
- In-app messages shown while the launcher is open.

The small notification icon uses the alpha channel of the Battly logo.

## Battly Worlds

Battly Worlds is on by default. The VPN service is off. Only builds with both `battlyWorldsEnabled` and `battlyWorldsVpnEnabled` set to `true` include the VPN service and the `FOREGROUND_SERVICE_CONNECTED_DEVICE` permission.

## Storage

Battly Mobile does not require `MANAGE_EXTERNAL_STORAGE`. Runtime data, versions, assets, libraries, logs, worlds, mods, resource packs, shaders and launcher configuration are stored under the app-owned external files directory returned by `getExternalFilesDir(null)`.

External imports should use Android document pickers (`ACTION_OPEN_DOCUMENT` or `ACTION_OPEN_DOCUMENT_TREE`) and then copy selected files into Battly storage.

## Release Checklist

1. Verify that Battly-owned UI text is localized and no translatable text bypasses Android resources:

   ```powershell
   python .\tools\i18n\audit_android_i18n.py
   ```

2. Review tracked and untracked files. List potential matches by filename so the terminal does not display credential values:

   ```powershell
   git status --short --untracked-files=all
   git grep -IlE "BEGIN PRIVATE KEY|storePassword|keyPassword|client_secret|FIREBASE_SERVICE_ACCOUNT"
   ```

   The search covers tracked files only. Review new files and inspect the staged diff before pushing. If a credential was ever committed, rotate it. Ignoring the file won't remove it from earlier commits.

3. Build and test debug:

   ```powershell
   .\gradlew :app_pojavlauncher:assembleDebug --console=plain
   adb install .\app_pojavlauncher\build\outputs\apk\debug\app_pojavlauncher-debug.apk
   ```

4. Build the signed GitHub and Play artifacts:

   ```powershell
   .\gradlew :app_pojavlauncher:assembleGplay :app_pojavlauncher:bundleGplay --console=plain
   ```

5. Verify native libraries are packaged with 16 KB page-size compatibility.
6. Test Battly login, Battly+, Firebase notifications and Minecraft launch on a real device. Test BattlyWorlds separately with the feature enabled.

## Credits

Battly Mobile builds on work from PojavLauncher, Boardwalk, LWJGL, LWJGLX, GL4ES, MobileGlues, LTW, ANGLE, Mesa, OpenJDK, OpenAL-Soft, SDL and the wider open-source Android Minecraft launcher ecosystem.

See source headers and bundled license files for dependency-specific licensing.
