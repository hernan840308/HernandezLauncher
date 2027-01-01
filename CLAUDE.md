# CLAUDE.md — SHT Car (fork de LiteDash)

**SHT Car** es un **fork del código fuente de LiteDash 1.15.28** (GPL-3.0), no una reimplementación.
La app, los módulos y las funciones son los originales (`app`, `core`, `feature/*`). Mantener esa base
y hacer cambios pequeños y aislados.

## Reglas

- No reimplementar LiteDash ni sustituir Compose/AndroidX por una versión propia.
- Mantener la licencia GPL-3.0 y los avisos de copyright. El nombre/logo LiteDash no están cubiertos
  por la GPL; para distribución pública hay que rebrandear.
- `upstream` es <https://github.com/IrvingGuerra/litedash>. Los cambios propios van en commits
  separados para poder actualizar desde upstream.
- Compilar con JDK 17 + SDK 37:
  ```bash
  ./gradlew :app:assembleGithubDebug
  ./gradlew :app:assembleGithubRelease
  ```
- No subir `key.properties`, keystores, APK/AAB, `build/`, `.gradle/` ni `local.properties`.

## Cambios propios que no se deben perder

1. **Radio HCN inmediata** (`feature/music/.../HcnRadio.kt`, `FactoryRadio.kt`,
   `feature/music/src/main/res/values*/strings.xml`):
   - al pulsar siguiente/anterior se emite `radio_tuning` (“Buscando emisora…”) de inmediato;
   - `seeking` ignora lecturas viejas; evento 100/103 o relectura a 3,5 s cierran la búsqueda;
   - la tarjeta nunca debe quedarse mostrando la emisora anterior mientras busca.
2. **VLinker** (`feature/obd/.../ObdRepository.kt`, `BleLink.kt`): nombres `vlinker`/`vlink`/`v-link`
   priorizados; SPP con canales seguro/inseguro/canal 1; BLE FFE0/FFF0/018F0/Vgate. No romper el
   escáner ELM327 original.
   - Los intentos/fallos van a logcat con el tag `SHT-OBD` (`note()` y `fail()`), para que el motor de
     registro los guarde. Una dirección Bluetooth guardada vacía o inválida se descarta. Las excepciones
     raras de USB/BLE se clasifican (`USB_SILENT`/`GATT_BUSY`) en vez de quedar como «desconocido».
   - **Renault KWP2000** (`RenaultKwp.kt`): si el motor no da PIDs OBD, se configura `ATSP5`, 10.4k,
     `ATIIA7A`, cabecera `82 7A F1` y se lee el marco `21A2` del DDT2000 (rpm, agua, aire, batería).
     No romper este camino al tocar Elm327/ObdRepository.
3. **Actualizador** (`app/build.gradle.kts`, flavor github): apunta a este repositorio, no al original.
4. **AI Taller** (`feature/obd/.../TallerCloud.kt`, `ObdRepository.tallerSnapshot`,
   `app/.../TallerCloudSettings.kt`, `Workshop.kt`): cada lectura OBD se guarda en la radio
   (cola local + historial rotativo) y se sube a `https://obd.yoyque.uk` cuando hay red.
   - No borrar la cola si falla la red; reintentar con backoff.
   - Mantener el token fuera del APK y del repositorio.
   - Las señales enviadas (`rpm`, `coolant_temp`, `fuel_trim_long`…) las consumen las
     gráficas y el analizador del servidor; no renombrarlas sin actualizar ambos.
   - Ver `docs/AI-TALLER.md`.

5. **Música de cualquier app** (`feature/music/.../MusicRepository.kt`, `MusicSessions.kt`,
   `AppLibrary.kt`, `MusicExpanded.kt`):
   - la tarjeta muestra en vivo lo que suenan Spotify, YouTube, Snaptube, Bluetooth y cualquier app
     con sesión de medios o aviso de música; con el método App no se fija a la app elegida;
   - al abrir la música en grande, si la app comparte cola o biblioteca (`MediaBrowserService`), se
     ven canciones/álbumes al lado de lo que suena; si no, se ofrece abrirla;
   - no filtrar YouTube en `NOT_MUSIC_APPS` ni ignorar avisos de apps no enlazadas (`liveNotes`).
6. **Radio HCN al tocar play** (`HcnRadio.kt`, `MusicCommands.kt`): además de pedir el audio a su
   servicio, se abre `com.hcn.autoradio` para que se vea la radio y suene la emisora. Desde segundo
   plano Android puede impedir abrirla; el play por el servicio debe seguir funcionando.

7. **Registro de errores del launcher** (`feature/obd/.../LauncherLog.kt`,
   `TallerCloud.kt`, `app/.../TallerCloudSettings.kt`):
   - interruptor independiente del AI Taller OBD; guarda logcat del propio UID + excepciones
     no capturadas en `filesDir/launcher-log/` (2 MB rotativos);
   - **Enviar log** hace `POST /api/log.php` con el servidor/token de AI Taller;
   - el servidor lo guarda en `/var/lib/ai-taller/logs/latest.log` (ver `docs/AI-TALLER.md`).
   - No enviar el log automáticamente: solo con el botón.
   - `app/proguard-rules.pro` NO debe volver a quitar `android.util.Log`: el motor lo lee de logcat.

8. **Taller de pruebas, centro del vehículo y rendimiento**:
   - `WorkshopTests.kt` y `ObdCommands.kt`: pestaña Pruebas con batería, CSV y consola de solo lectura;
     no permitir comandos de borrado o escritura en la consola.
   - `VehicleCenter.kt`: perfil, llenados, mantenimiento y última parada de LiteDash Connect; su almacén
     `vehicle_center` va en el respaldo.
   - `PerformanceMode` + `Preferences.performanceMode`: baja el OBD y apaga ondas/demostración/intro;
     no romper el modo normal.
   - `RadioDial.kt`: dial FM/AM en la tarjeta de Música.

## Unidad objetivo

Essgoo/Hiword 9" 1280×720, Android 15, MCU CVD1810, CAN Hiword Renault/Dacia, radio HCN
`com.hcn.autoradio`. Ver `docs/FORK-HERNANDEZ.md`.

## CI

`.github/workflows/build-apk.yml` compila `:app:assembleGithubRelease`, sube el artefacto
`HernandezLauncher-apk` y lo adjunta al release en tags `v*`.
