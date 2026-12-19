# Battly Mobile: producción y publicación

Battly Mobile `2.4.0` (`versionCode 10000037`). Los comandos de Gradle generan archivos locales. El workflow de publicación puede enviar el AAB al canal interno de Google Play si se ejecuta manualmente o con una etiqueta de versión.

## Variantes

- `debug`: `com.tecnobros.battlylauncher.debug`, Firebase de pruebas, firma debug local de Android.
- `release`: `com.tecnobros.battlylauncher`, Firebase de producción, sin R8 y sin firma de subida obligatoria.
- `gplay`: `com.tecnobros.battlylauncher`, Firebase de producción, sin R8 y con firma de subida obligatoria.
- `proguard` y `proguardNoDebug`: heredan de debug, usan Firebase de pruebas y conservan R8 solo para validación interna.

## Archivos privados

Estos archivos quedan ignorados por `.gitignore`:

- `keystore.properties`
- `release-secrets/`
- `*.jks`, `*.keystore`, `*.p12`, `*.pem`, `*.key`
- `**/google-services.json`
- `.env*`
- APK/AAB y capturas/dumps generados durante QA

Las plantillas publicables son:

- `app_pojavlauncher/src/debug/google-services.example.json`
- `app_pojavlauncher/src/release/google-services.example.json`
- `app_pojavlauncher/src/gplay/google-services.example.json`

## Configuración local

Firebase real:

```text
app_pojavlauncher/src/debug/google-services.json
app_pojavlauncher/src/release/google-services.json
app_pojavlauncher/src/gplay/google-services.json
```

`proguard` y `proguardNoDebug` heredan de `debug`, así que usan el `google-services.json`
de pruebas salvo que se cree un source-set específico.

Registra el paquete y la huella de cada certificado en la aplicación de Firebase correspondiente. Usa el certificado de desarrollo para debug y el de Play App Signing para las instalaciones de Google Play. Puedes cambiar los identificadores públicos de OAuth con estas variables:

```text
BATTLY_GOOGLE_DEBUG_CLIENT_ID
BATTLY_GOOGLE_RELEASE_CLIENT_ID
```

Firma de subida:

```properties
storeFile=release-secrets/battly-upload.jks
storePassword=...
keyAlias=upload
keyPassword=...
```

También se puede firmar con variables de entorno:

```text
GPLAY_KEYSTORE_FILE
GPLAY_KEYSTORE_PASSWORD
GPLAY_KEY_ALIAS
GPLAY_KEY_PASSWORD
```

## Secretos de GitHub

Las compilaciones de ramas y pull requests usan la plantilla de Firebase de debug. Para firmar una versión, configura estos secretos en el repositorio:

```text
FIREBASE_PROD_GOOGLE_SERVICES_JSON_B64
GPLAY_KEYSTORE_B64
GPLAY_KEYSTORE_PASSWORD
GPLAY_KEY_ALIAS
GPLAY_KEY_PASSWORD
GPLAY_SERVICE_JSON
CURSEFORGE_API_KEY
```

En local, CurseForge se lee desde `CURSEFORGE_API_KEY` o desde `curseforge_key.txt`.
Ambos caminos quedan fuera de Git.

Para convertir archivos a base64 desde PowerShell:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("app_pojavlauncher/src/gplay/google-services.json"))
[Convert]::ToBase64String([IO.File]::ReadAllBytes("release-secrets/battly-upload.jks"))
```

## BattlyWorlds

Battly Worlds está activado en `gradle.properties` mediante `battlyWorldsEnabled=true`. El modo VPN se controla por separado con `battlyWorldsVpnEnabled=false`: las builds actuales usan el transporte sin VPN y excluyen el servicio VPN y su permiso asociado del manifest fusionado.

## Builds

Debug local:

```powershell
.\gradlew :app_pojavlauncher:assembleDebug --console=plain
adb install .\app_pojavlauncher\build\outputs\apk\debug\app_pojavlauncher-debug.apk
```

Play Store:

```powershell
.\gradlew :app_pojavlauncher:bundleGplay -PbattlyPlayChromebook=true -PbattlyPlayDexObfuscation=false --console=plain
```

Artefacto:

```text
app_pojavlauncher/build/outputs/bundle/gplay/app_pojavlauncher-gplay.aab
```

GitHub Releases:

```powershell
.\gradlew :app_pojavlauncher:assembleGplay -PbattlyPlayChromebook=true -PbattlyPlayDexObfuscation=false --console=plain
```

Artefacto:

```text
app_pojavlauncher/build/outputs/apk/gplay/app_pojavlauncher-gplay.apk
```

## Verificación 16 KB

Google exige que las apps con código nativo soporten tamaños de página de 16 KB.

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\android\verify-native-16kb.ps1 -Path .\app_pojavlauncher\build\outputs\apk\gplay\app_pojavlauncher-gplay.apk
powershell -ExecutionPolicy Bypass -File .\tools\android\verify-native-16kb.ps1 -Path .\app_pojavlauncher\build\outputs\bundle\gplay\app_pojavlauncher-gplay.aab -SkipZipAlign
python .\tools\android\elf_16k_page_align.py --zip .\app_pojavlauncher\build\outputs\bundle\gplay\app_pojavlauncher-gplay.aab
```

Si falla una librería precompilada, hay que recompilarla con NDK r28+ y:

```text
-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384
```

La configuración de publicación mantiene estas garantías y debe validarse con los comandos de la sección anterior antes de crear cada tag:

- `.\gradlew :app_pojavlauncher:assembleGplay :app_pojavlauncher:bundleGplay -PbattlyPlayChromebook=true -PbattlyPlayDexObfuscation=false --console=plain` genera y firma correctamente el APK para GitHub y el AAB para Google Play.
- El AAB de esta versión contiene `arm64-v8a`, `armeabi-v7a` y `x86_64` en `base/lib` y no empaqueta el runtime Java 8. Los assets LWJGL conservan sus cuatro arquitecturas porque se extraen en tiempo de ejecución.
- `verify-native-16kb.ps1` valida correctamente todas las librerías de `base/lib` y las librerías LWJGL extraíbles incluidas como assets.
- El AAB firmado debe validarse para Google Play con las comprobaciones indicadas antes de publicarlo.

Si se filtra una clave, revócala y sustitúyela. Eliminar el archivo de la rama no lo borra del historial de Git.

Fuentes de las bibliotecas nativas:

- `app_pojavlauncher/src/main/jniLibs/**`
- `MobileGlues/MobileGlues-cpp/**`
- `Terracotta`/EasyTier nativo incluido en el AAR
- Dependencias nativas de Maven como `bytehook`

El workflow de GitHub ejecuta esta verificación para bloquear una publicación de Play si vuelve a aparecer un binario no compatible.

Detalles del control 16 KB:

- `gplay` incluye las dos arquitecturas ARM. Con `-PbattlyPlayChromebook=true` añade `x86_64` a `base/lib`. Los binarios LWJGL de assets se mantienen para no alterar el mecanismo de extracción del launcher y también se verifican a 16 KB.
- `libjnidispatch.so` y `libunpack200.so` se compilan desde JNA 5.13.0 y OpenJDK 8 con NDK r28.2, sin dependencias C++ externas y con segmentos `PT_LOAD` alineados a `0x4000`.
- La aplicación compila con `compileSdk` y `targetSdk` 36 y AGP 8.11.1. Los comandos anteriores desactivan R8 y la reducción de recursos para evitar regresiones en clases cargadas mediante reflexión, XML, Gson, JNI y eventos débiles.
- No actives `battlyPlayDexObfuscation` para esta versión. Las variantes `proguard` y `proguardNoDebug` son solo para pruebas internas.
- `tools/android/elf_16k_page_align.py` realinea los segmentos `PT_LOAD`, actualiza offsets de cabeceras y secciones ELF y establece `p_align` en `0x4000` antes del empaquetado.
- La tarea se ejecuta tanto sobre las librerías fusionadas como sobre los assets nativos extraíbles. También se actualizan los marcadores de LWJGL para forzar su nueva extracción en instalaciones existentes.
- ByteHook se actualiza a `1.1.1`, que sustituye el precompilado anterior usado por la aplicación.
- No debe introducirse ningún `.so` después de `fixGplayNativeLibPageSize`; el workflow vuelve a inspeccionar el artefacto final y bloquea la publicación si detecta una regresión.

## MobileGlues

Gradle compila el submódulo de MobileGlues como `libmobileglues.so` y aplica
`patches/mobileglues/2.0.0-battly.patch`. El APK y el AAB incluyen el
renderizador. Para actualizarlo hay que instalar una nueva versión de Battly.

El ajuste de SDL se conserva igualmente como parche versionado en
`patches/sdl/3.2.20-battly.patch`. Gradle aplica ambos parches de forma
idempotente antes de compilar; los submódulos pueden quedar modificados
internamente después de una build, pero ningún artefacto depende de commits
locales o privados.

No se incluye el APK de MobileGlues Plugin ni su cambio a
`MANAGE_EXTERNAL_STORAGE`; Battly utiliza únicamente el renderer nativo y
mantiene el almacenamiento privado de la aplicación.

## Calidad del código

El control de release usa Android Lint con `abortOnError = true`. Los avisos heredados permanecen visibles en `app_pojavlauncher/build/reports/lint-results-debug.html` y no se silencian como errores.

## Comprobaciones antes de publicar

1. `rg --hidden --glob '!**/.git/**' --glob '!**/build/**' --glob '!MobileGlues/**' --glob '!app_pojavlauncher/src/main/jni/SDL/**' -n "BEGIN PRIVATE KEY|storePassword|keyPassword|client_secret|FIREBASE_SERVICE_ACCOUNT" .`
2. `git status --short` y confirmar que los secretos aparecen ignorados, no como cambios.
3. `.\gradlew :app_pojavlauncher:assembleDebug --console=plain`
4. `adb install .\app_pojavlauncher\build\outputs\apk\debug\app_pojavlauncher-debug.apk`
5. `.\gradlew :app_pojavlauncher:bundleGplay -PbattlyPlayChromebook=true -PbattlyPlayDexObfuscation=false --console=plain`
6. Verificar 16 KB con el script anterior.
7. Confirmar que `versionName` es `2.4.0` y `versionCode` es `10000037` en el manifiesto del AAB y del APK firmados.
8. Ejecutar `python tools/tests/verify-release-content.py tools/releases/2.4.0.json` y `python tools/tests/verify-release-artifacts.py tools/releases/2.4.0.json <ruta-al-aab> <ruta-al-apk> --chromebook`.

## Parches nativos

Los cambios locales de los submódulos se conservan en estos archivos:

- `patches/mobileglues/2.0.0-battly.patch`
- `patches/sdl/3.2.20-battly.patch`
- `patches/ltw/battly.patch`

Gradle comprueba si cada parche ya está aplicado antes de compilar. Los parches
incluyen los archivos fuente nuevos y se validan contra una extracción limpia
del commit fijado de cada submódulo. Las carpetas `.cxx` y los demás resultados
de compilación no forman parte de estos parches.

## Chromebook con procesador Intel

- Sin el parámetro `battlyPlayChromebook`, Gradle solo incluye ARM. La compilación de la 2.4.0 y el workflow usan las tres arquitecturas. No publiques una compilación x86_64 hasta verificarla en un Chromebook Intel afectado.
- Para probar el arranque en un Android x86_64 aislado, usa `./gradlew :app_pojavlauncher:assembleDebug -PbattlyDebugAbi=x86_64 --console=plain`. El identificador `.debug` mantiene separada la instalación de producción.
- Antes de distribuirlo: ejecuta la comprobación de 16 KB y confirma que Play genera el split x86_64 para un Chromebook afectado (por ejemplo, `octopus_cheets` o `dedede_cheets`). Compara el arranque en frío de Play y del candidato en el mismo equipo, verifica el menú y prueba un arranque de Minecraft con un runtime x86_64; confirma además que ARM sigue funcionando. Un emulador Android no reproduce la capa de traducción de ChromeOS.
