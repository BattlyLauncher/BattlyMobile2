# Ofuscación DEX para Google Play

La versión de Google Play se compila sin ofuscación. Para probar R8 en una compilación aparte:

```powershell
.\gradlew.bat :app_pojavlauncher:bundleGplay -PbattlyPlayDexObfuscation=true
```

R8 cambia los nombres del código, sin eliminarlo ni optimizarlo y sin
reducir recursos. Las reglas conservan los nombres del launcher, sus modelos
persistidos, los puentes JNI y el host de Horizon. Gradle comprueba los nombres
críticos de XML, Gson, JNI y los listeners de inicio de sesión.

El AAB y el `mapping.txt` quedan separados de los de la versión sin ofuscar:

- `app_pojavlauncher/build/play-dex-candidate/outputs/bundle/gplay/app_pojavlauncher-gplay.aab`
- `app_pojavlauncher/build/play-dex-candidate/outputs/mapping/gplay/mapping.txt`

Conservar el mapa del mismo AAB para interpretar sus crashes. El AAB de AGP
incluye el mapa; no se necesita un ZIP de símbolos nativos para desofuscar DEX.

Antes de publicar, medir el AAB con `android analyze --analysis=optimization <AAB>`.
Probar primero una actualización desde la versión que está en Google Play en el
canal interno: inicio de sesion, carga de instancias y controles guardados,
instalación de modpacks, plugins nativos y arranque de Minecraft y Horizon.
