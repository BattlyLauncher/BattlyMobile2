# Running Physics Mod on Android

Install the matching [Physics Mod](https://modrinth.com/mod/physicsmod) build for your Minecraft version and loader. Keep its usual dependencies. On supported ARM64 phones, Battly loads PhysX from the APK. You don't need Physics Droid, and Battly doesn't rewrite the mod JAR.

If an instance already has Physics Droid, Battly leaves it in charge. Don't install two copies of Physics Mod. Battly won't guess which native library to load if another mod also supplies the PhysX loader.

## What we tested

These are single-player tests on a Galaxy S26 with 4 KB pages and MobileGlues. Each run used a separate game directory, without Physics Droid. We broke blocks, checked that the fragments moved, and saved the world.

| Minecraft | Loader | Physics Mod | Java | JNI in the mod | Android library |
| --- | --- | --- | --- | --- | --- |
| 1.19.2 | Forge 43.5.2, Horror OneBlock 1.0.9 (bundled map) | 2.12.5 | 17 | 1.1.0 | 1.1.0 |
| 1.20.1 | Forge 47.4.10 | 3.0.14 | 17 | 2.2.2 | 2.3.2 |
| 1.21.1 | NeoForge 21.1.248 | 3.0.32 | 21 | 2.3.2 | 2.3.2 |
| 26.4 | Fabric 0.20.1 with Fabric API | 3.2.8 | 25 | 2.5.1 | 2.5.1 |

The loader checks cover samples from 1.16.5 through 26.4, including Forge archives with nested PhysX JARs. The launcher checks the embedded loader class, not the mod filename or Minecraft version. A match does not establish that the whole modpack works.

For 1.16.5 and 1.17.1, Physics Mod 2.6.9 uses the 0.4.15 binding. The same mod version on 1.18.2 uses 1.0.0, whose JNI calls are all present in 1.1.0. Much older builds based on Bullet are outside this integration.

### Device limits

- All four libraries target ARM64 with 16 KB alignment. We checked the ELF segments, not gameplay on a 16 KB phone.
- The Android 2.3.2 binding requires API 24 or later. For 2.5.1, Battly also checks for API 29 because the binary uses [ELF TLS](https://android.googlesource.com/platform/bionic/+/master/android-changes-for-ndk-developers.md).
- On Java 8 through 16, Battly enables only the PhysX transformer and only when a compatible library was found. Java 17 and later use the regular agent.

## Performance settings

On Android 8 or later, Battly sets three client options the first time a recognized build runs. The mod controls the remaining settings. The object count is a simulation budget, not a hard cap.

| Device RAM | Physics objects | Block range | Ragdolls |
| --- | ---: | ---: | ---: |
| Up to 4 GiB | 400 | 24 | 4 |
| Over 4 through 6 GiB | 800 | 32 | 6 |
| Over 6 GiB | 1,600 | 48 | 8 |

Change them in Physics Mod's settings. If `config/physicsmod/physics_client_config.json` already exists, Battly leaves it alone, including settings supplied by a modpack.

## Building and testing

Gradle downloads the [PhysX-Android release](https://github.com/BattlyLauncher/PhysX-Android/releases), verifies the pinned SHA-256 values in `gradle/physx-v1.0.1.sha256`, and packages the native libraries and notices in the APK. For 2.3.2 and 2.5.1, `tools/android/build-physx-16kb.py` rebuilds the matching SDK revisions with NDK r28c, CMake and Ninja. It checks every exported JNI name against the release. Run the first build online to cache the pinned sources. No native code is downloaded at launch.

The 2.2.2 adapter uses the 2.3.2 scene flags because the Android library lacks two old GPU readback functions. For 2.5.1, [SceneDebug.cpp](https://github.com/BattlyLauncher/PhysX-Android/blob/v1.0.1/native/scene/SceneDebug.cpp) exposes extra scene queries for the debug overlay.

Run the agent build after changing its Java sources. For the optional archive test, point `PHYSX_JARS` to an absolute directory of unmodified `physics-mod-*.jar` files. Keep them out of source control.

```powershell
.\tools\build-lwjgl-patch-agent.ps1
$env:PHYSX_JARS = (Resolve-Path .\build\physx-matrix).Path
.\gradlew.bat -PbattlyDebugAbi=arm64-v8a :app_pojavlauncher:testDebugUnitTest :app_pojavlauncher:assembleDebug
```

For a device test, use the debug app and a fresh instance. Check `latestlog.txt` for `[BattlyNative] Loaded Android PhysX`, then play in a world. On 26.4, assign a key to the Physics Mod debug overlay and toggle it while breaking blocks. Look for moving outlines and a changing object count. Save, reopen the world, and confirm the mod and your existing settings are still there.
