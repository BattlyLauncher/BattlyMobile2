# Simple Voice Chat en Android

Battly usa la entrada JavaSound del mod para grabar y OpenAL para reproducir la voz.
El agente solo interviene en Android cuando reconoce la clase `MicrophoneManager`.
No cambia el JAR que instaló el jugador.

## Uso del micrófono

El juego tiene prioridad. Antes de empezar a grabar, Battly Worlds libera el
micrófono sin cerrar la sala ni cambiar las preferencias de voz. Cuando termina
la última captura, espera 500 ms antes de reanudar la llamada. Una nueva captura
o salir de la llamada cancela esa espera.

El proveedor JavaSound escribe las muestras PCM en un búfer circular. El método
`available()` devuelve los bytes disponibles. Al parar la grabación, las lecturas
pendientes se desbloquean y el proveedor descarta las muestras antiguas.

## Pruebas

Las pruebas usan Simple Voice Chat para Fabric `1.21.11-2.6.11` (Modrinth
`1OVXKX2W`). El JAR del mod no forma parte de la aplicación.

```powershell
./tools/build-lwjgl-patch-agent.ps1
./tools/tests/run-voicechat-probes.ps1
./gradlew.bat :app_pojavlauncher:testDebugUnitTest :app_pojavlauncher:assembleDebugAndroidTest -PbattlyDebugAbi=x86_64
```

La prueba de escritorio alimenta el `JavaxMicrophone` del mod con PCM sintético
y comprueba la lectura de tramas de 20 ms, la parada y el reinicio.

En Android, `GameMicrophoneDeviceTest` comprueba la reserva y liberación del
micrófono con varias capturas. `VoiceChatProbeActivity` usa una instancia de
prueba en `files/voicechat-qa/` y solo existe en debug. El parámetro booleano
`restore` recupera la selección anterior.
