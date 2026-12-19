# Horizon en Battly Mobile

Horizon es un motor experimental para Minecraft 26.3 escrito en Rust. Battly lo
ejecuta directamente en Android 9 o posterior en ARM64 y x86_64. Usa el editor y
los controles de Battly, sin pasar por otro launcher. No admite mods Java de
Fabric, Forge ni NeoForge.

## Compilación

Instala el NDK indicado en el [README](../README.md) y prepara Rust para las dos
arquitecturas. Para compilar solo para el emulador, añade el parámetro
`-PbattlyDebugAbi=x86_64` al comando de Gradle.

```powershell
rustup toolchain install 1.95 --profile minimal --target aarch64-linux-android,x86_64-linux-android
cargo +1.95 install cargo-ndk --version 4.1.2 --locked
.\gradlew.bat :app_pojavlauncher:assembleDebug
```

`tools/horizon/build_native.py` descarga la revisión fijada en
`gradle/horizon-engine.json`, aplica `native/horizon/battly-host.patch` y compila
los adaptadores de Battly con audio y sin el entorno de mods nativos.

Gradle extrae los datos y las licencias del APK original, pero no instala esa
aplicación ni usa su biblioteca nativa. Si falla el enlace directo, prueba la API
de GitHub. Puedes indicar un servidor alternativo con
`-PhorizonAndroidMirror=https://servidor/ruta`. En todos los casos se comprueba
el SHA-256 del archivo.

Para reutilizar un checkout local ya fijado y compilado:

```powershell
python tools/horizon/build_native.py --abi x86_64 --ndk <NDK> --source <checkout>
.\gradlew.bat :app_pojavlauncher:assembleDebug -PbattlyDebugAbi=x86_64 -PhorizonNativeDir=build/horizon-native/jniLibs
```

Para compilar Battly sin Horizon: `-PhorizonEnabled=false`.

## Instancias y controles

Cada instancia guarda sus mundos y opciones en `files/horizon/<UUID>/`. El proceso
`:horizon` se puede cerrar sin terminar el launcher. El instalador conserva los
archivos válidos de Mojang si se interrumpe la descarga.

La superficie Vulkan del juego y el panel de controles de Android se dibujan por
separado. `CallbackBridge.NativeInputBackend` envía los eventos al hilo del juego
mediante una cola JNI. Al perder el foco se liberan las teclas y los botones. Los
mandos usan los perfiles y la calibración de Battly.

## Pruebas

En debug, `HorizonProbeActivity` usa una instancia de prueba. El parámetro
booleano `fresh` crea otra para probar la primera instalación. Entra en un mundo,
mueve la cámara mientras caminas y abre el inventario. Comprueba también que al
volver del editor no se queden botones pulsados.
