# CLAUDE.md — Hernandez Launcher

Launcher de coche para pantalla de 9", CPU MediaTek, Android 15. Proyecto independiente
derivado de las ideas de `hernan840308/H20Launcher`.

## Reglas del proyecto

- UI y textos en **español**. Pantalla horizontal; no añadir scroll a la pantalla de inicio.
- Java puro, sin AndroidX ni Gradle. Compilar con `./build.sh` (aapt2/javac/d8) y probar con `./test.sh`.
- Objetivo `targetSdk 35`, mínimo 26. Mantener compatibilidad con Android 8.
- No añadir permiso de Internet, analítica ni SDKs de terceros.
- No subir `keystore/`, `.jks`, APK/AAB, `build/`, `build-test/` ni `local.properties`.
- Mantener el paquete `com.hernandez.carlauncher` y la firma; los cambios de paquete rompen la
  actualización sobre la app instalada.
- No degradar estas garantías sin pedido explícito del usuario:
  1. La radio actualiza frecuencia y estado **al instante** al pulsar anterior/siguiente (HCN por
     callback/Binder; predicción optimista + reconciliación en el modo genérico) y nunca muestra el
     nombre de la emisora anterior.
  2. Waze se lee por notificación y puede quedar en segundo plano.
  3. El OBD sigue funcionando con el launcher en segundo plano (servicio en primer plano).
  4. Los botones son táctiles y grandes; el D-pad también debe funcionar.

La unidad del usuario es **Essgoo/Hiword 9" 1280×720, Android 15, radio HCN (`com.hcn.autoradio`)**.
Ver `docs/DEVICE.md`. El backend HCN va primero; no romper el orden HCN → notificación → MediaSession →
intent MTK → teclas.

## Al empezar una sesión

1. `git pull --ff-only origin main` para tomar cambios del repo.
2. `./tools/sync-upstream.sh --check` para ver mejoras nuevas de H20Launcher.

Si hay commits nuevos del upstream, revisa cada uno y **porta solo las mejoras compatibles**
(rendimiento, recarga de apps, foco, robustez). No hagas merge/cherry-pick ciego: H20Launcher es un
launcher de TV con otra UI y otro paquete. Si una mejora choca con un cambio pedido por el usuario,
prevalece el cambio del usuario. Después de portar, actualiza el baseline:

```bash
./tools/sync-upstream.sh --update-baseline
```

## Compilar, probar y desplegar

```bash
./test.sh
./build.sh
./deploy.sh 192.168.1.50:5555
```

Para capturas:

```bash
adb shell am start -n com.hernandez.carlauncher/.MainActivity --ez demo true
adb exec-out screencap -p > screenshots/home.png
adb shell am start -n com.hernandez.carlauncher/.MainActivity --ez demo false
```

## Arquitectura rápida

- `MainActivity` construye toda la UI por código y maneja diálogos/permisos.
- `RadioController` prioriza la radio HCN (`HcnRadio`, Binder `FMPlugService`); luego la acción
  PendingIntent de la notificación, MediaSession, intent MTK y teclas multimedia. La predicción de
  frecuencia está en `RadioMeta` y la normalización HCN en `RadioMeta.hcnFrequency`.
- `WazeNotificationService` + `NotificationStore` + `WazeMeta` alimentan la tarjeta de ruta.
- `ObdService` + `ObdManager` + `Elm327` mantienen SPP/BLE y el sondeo de PIDs.
- `RouteMapView`, `GaugeView` y `WaveformView` son vistas de dibujo propias.

## Estilo

- Paleta oscura `#080C11`, tarjetas `#111A23`, acento `#38BDF8`, ámbar `#F59E0B`, verde `#34D399`.
- Radios de esquina 12–20 dp, botones de 40–53 dp, tipografía sans-serif.
- Preferir `Ui.dp/text/rounded/chip/actionButton` antes que duplicar estilos.
- Mantener el APK pequeño; nada de recursos pesados ni librerías.
