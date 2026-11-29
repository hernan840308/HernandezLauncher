# Hernandez Launcher

Launcher de coche para pantallas de **9"**, CPU **MediaTek** y **Android 15** (compila contra API 35, funciona desde Android 8/API 26). Pensado para la unidad **Essgoo/Hiword** con radio **HCN/Hengchen** (`com.hcn.autoradio`), **VLinker OBD-II** por Bluetooth y **Waze** en segundo plano.

## Lo que hace

- **Inicio de coche** en horizontal: radio, Waze, OBD-II y accesos rápidos, todo en una pantalla sin scroll.
- **Tarjeta de radio nativa** integrada con la app FM del fabricante:
  - En la unidad de referencia se enlaza directamente al **servicio HCN/Hengchen** por Binder:
    frecuencia y nombre RDS reales, sin depender de la notificación ni de abrir la app.
  - Si la unidad no es HCN, usa la acción de la notificación de la radio, MediaSession, intent MTK
    o teclas multimedia, en ese orden.
  - Anterior / reproducir-pausa / siguiente emisora con botones grandes.
  - Muestra emisora, frecuencia, RDS y estado **EN VIVO / EN LÍNEA / EN PAUSA**.
  - **Cambio de emisora inmediato**: al pulsar siguiente/anterior se limpia el nombre anterior y el
    indicador sigue EN VIVO; la frecuencia/nombre nuevos llegan por callback HCN (o por sondeo) en
    décimas de segundo. En el modo genérico se predice +0,1 MHz (10 kHz en AM) al instante.
- **Tarjeta de navegación con información de Waze**:
  - Próxima maniobra, distancia, tiempo y ETA leídos de la notificación de navegación de Waze.
  - Botón **Abrir Waze** y **2º plano**: abre Waze, espera unos segundos y vuelve al launcher para
    que la navegación siga en segundo plano.
  - La tarjeta refleja la ruta aunque Waze no esté delante.
  - **No dibuja teselas de mapa**: Waze no ofrece una API pública de mapa para terceros. El fondo es
    un mapa decorativo; la información real viene de la notificación de Waze.
- **Tarjeta OBD-II con VLinker**:
  - Bluetooth clásico (SPP) y BLE (FFE0/FFE1, Nordic UART o el primer puerto compatible).
  - Velocidad, RPM, refrigerante, voltaje, acelerador, temperatura de admisión y códigos DTC.
  - Servicio en primer plano para seguir leyendo con Waze delante.
- **Bandeja de apps** con búsqueda, recientes y accesos rápidos automáticos.
- **Ajustes integrados** para elegir la app de radio, el dispositivo OBD, el modo de conexión y los permisos.

## Capturas

Las capturas se generan en la unidad o en un emulador con:

```bash
adb shell am start -n com.hernandez.carlauncher/.MainActivity --ez demo true
adb exec-out screencap -p > screenshots/home.png
```

No se incluyen capturas simuladas: las de este repo deben salir de la app real.

## Hardware y compatibilidad

| Elemento | Valor |
|---|---|
| Pantalla | **Essgoo 9" 1280×720** (`WD090HBM30AC-S0-50`, táctil GT9xx) |
| CPU | MediaTek (sin código específico: Java puro, sin NDK) |
| Android | **15** en la unidad de referencia; compila contra API 35, mínimo 26 |
| Radio | **HCN/Hengchen** (`com.hcn.autoradio`) en la unidad; backend genérico para otras ROM |
| OBD | VLinker MC+/FD y clones ELM327 por SPP o BLE |
| Waze | `com.waze`, acceso a notificaciones |
| MCU / CAN | `CVD1810-WJ_25.03.05_399` · Hiword Renault/DACIA `ALL_W01` |

Los datos de la unidad están en [`docs/DEVICE.md`](docs/DEVICE.md). El APK de referencia
`litedash-1.5.30.apk` se analizó para identificar el contrato HCN y el formato de frecuencia/RDS.

### Comparación con LiteDash 1.5.30

| Aspecto | LiteDash (referencia) | Hernandez Launcher |
|---|---|---|
| Radio en esta unidad | Binder a `com.hcn.autoradio/.service.FMPlugService` | Igual: `HcnRadio.java`, contratos 31/25 |
| Info de radio | Frecuencia/RDS si el fabricante los manda; botones anterior/siguiente/play | Frecuencia + RDS en la tarjeta, EN VIVO inmediato, limpieza de nombre viejo |
| Radio cerrada | Play por transacción HCN | Igual (29+30 / 25) y respaldo MEDIA_BUTTON |
| OBD | ELM327 Bluetooth/USB, múltiples sensores | VLinker SPP/BLE, PIDs básicos, DTC y voltaje |
| Waze | Enlace profundo y widget de mapa propio | Tarjeta con próxima maniobra/distancia/ETA desde la notificación de Waze |
| Internet | Radio online, mapas, etc. | Sin permiso de Internet; solo radio nativa y notificación de Waze |
| Tamaño | ~2,3 MB con Compose/AndroidX | ~200 KB, Java puro sin dependencias |

No se copió código de LiteDash; se tomaron como referencia el protocolo HCN y el comportamiento
esperado de la información de radio.

El launcher declara `QUERY_ALL_PACKAGES` porque es un launcher y necesita listar las apps instaladas. No
tiene permiso de Internet ni envía datos a ningún servidor.

## Permisos

| Permiso | Para qué | Cómo se concede |
|---|---|---|
| `hcn.permission.FM_PLUG_SERVICE` | Enlazar con la radio HCN/Hengchen | Normal, lo declara la app de radio del fabricante |
| Acceso a notificaciones | Ruta de Waze; en radios no-HCN, emisora y botones | Ajustes → Notificaciones → Acceso a notificaciones |
| Uso de apps (`PACKAGE_USAGE_STATS`) | Ordenar apps por uso reciente | Ajustes → Acceso de uso (opcional) |
| Bluetooth (Android 12+) | VLinker | Diálogo al conectar/buscar |
| `POST_NOTIFICATIONS` (Android 13+) | Aviso del servicio OBD | Diálogo al conectar |
| `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Mantener OBD en segundo plano | Normal |

`deploy.sh` intenta conceder todos por ADB. Si no hay ADB, el chip **CONFIGURAR** de la barra superior
abre el panel de permisos. En la unidad HCN la radio funciona aunque no se conceda acceso a
notificaciones; ese acceso sigue siendo necesario para la tarjeta de Waze.

## Compilar

Requisitos: JDK 17, Android SDK build-tools 35, plataforma android-35.

```bash
./build.sh      # aapt2 + javac + d8 + zipalign + apksigner -> HernandezLauncher.apk
./test.sh       # 43 pruebas de escritorio de la lógica pura
```

No usa Gradle ni AndroidX. El APK ronda los 200 KB.

### Compilar en GitHub Actions

El workflow [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml) compila el APK en cada
push a `main`, en pull requests y manualmente desde **Actions → Build APK → Run workflow**.

- Ejecuta `./test.sh` y `./build.sh` en Ubuntu con JDK 17, Android SDK 35 y build-tools 35.
- Publica el APK como artefacto **HernandezLauncher-apk** (30 días).
- Si se crea un tag `v*` (por ejemplo `git tag v1.0.1 && git push origin v1.0.1`), también adjunta el APK
  al release.
- El keystore de desarrollo se cachea entre ejecuciones para mantener la misma firma. Para firma de
  producción se pueden definir los secrets `ANDROID_KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`
  y `KEY_PASSWORD`; si no existen, usa el keystore de debug.
- La firma del CI es distinta de la del `./build.sh` local. Para actualizar una instalación, usa
  siempre el APK del mismo origen (CI o local); si no, Android rechaza la actualización por firma.

[![Build APK](https://github.com/hernan840308/HernandezLauncher/actions/workflows/build-apk.yml/badge.svg?branch=main)](https://github.com/hernan840308/HernandezLauncher/actions/workflows/build-apk.yml)

## Instalar

```bash
./deploy.sh 192.168.1.50:5555
```

Hace `adb install`, concede permisos, fija el launcher como HOME y lo abre. También se puede instalar a mano:

```bash
adb install -r HernandezLauncher.apk
adb shell cmd package set-home-activity --user 0 com.hernandez.carlauncher/.MainActivity
```

Para capturas o pruebas visuales:

```bash
adb shell am start -n com.hernandez.carlauncher/.MainActivity --ez demo true
adb shell am start -n com.hernandez.carlauncher/.MainActivity --ez demo false
adb exec-out screencap -p > screenshots/home.png
```

## Cómo se controla la radio nativa

La app **no incluye un reproductor FM**: usa la radio del fabricante.

### Unidad de referencia: HCN/Hengchen

La pantalla Essgoo/Hiword trae `com.hcn.autoradio` con el servicio
`com.hcn.autoradio.service.FMPlugService`. `HcnRadio.java` se enlaza por Binder (declarando
`hcn.permission.FM_PLUG_SERVICE`) y:

- detecta el contrato de **31** o **25** transacciones, igual que la app de referencia;
- lee frecuencia real (transacción 19/18) y nombre RDS PS (20);
- recibe eventos del callback **100** (frecuencia), **101** (fin de búsqueda) y **103** (nombre);
- envía siguiente/anterior como `MEDIA_BUTTON` (87/88) al paquete HCN;
- enciende la radio con la transacción de play 29/25 aunque la app esté cerrada.

Así la tarjeta muestra frecuencia y RDS sin depender de la notificación. Es el mismo mecanismo que
usa LiteDash 1.5.30 en esta unidad.

### Otras unidades

Si HCN no está instalado, el orden es:

1. **Acción de la notificación de la radio** (PendingIntent propio de la app). Es la vía más fiable en
   la FM de MTK: la notificación trae botones anterior / reproducir / siguiente y disparamos esa acción.
2. **MediaSession** de la radio (si publica metadatos y acciones).
3. **Intent explícito** `fmradio.seek.next` / `fmradio.seek.previous` a `FmService` (solo si el
   fabricante lo permite; se captura el error si no).
4. **Teclas multimedia** (`KEYCODE_MEDIA_NEXT/PREVIOUS/PLAY_PAUSE`).

En **Ajustes → Radio** se puede elegir la app, el modo de control y probar anterior/siguiente.

### El arreglo del cambio de emisora

Antes, al pulsar siguiente, la tarjeta seguía mostrando la emisora anterior hasta que llegaba el nuevo
metadato (a veces uno o dos segundos). Ahora:

- **HCN**: se limpia el nombre anterior al instante, el indicador sigue **EN VIVO** y el callback
  entrega frecuencia/RDS nuevos en décimas de segundo. Nunca se pinta el nombre viejo.
- **Genérico**: se predice la frecuencia (+0,1 MHz o +10 kHz) y se pinta al instante; luego se
  reconcilia con el metadato real.
- Los metadatos se refrescan por callback, por notificación y con sondeo suave (HCN 900 ms, genérico
  1,2 s). Si la radio no expone nada, las teclas multimedia siguen funcionando con la radio abierta.

## OBD-II / VLinker

- **Clásico (SPP)**: UUID `00001101-0000-1000-8000-00805F9B34FB`.
- **BLE**: servicio `FFE0` + característica `FFE1`, Nordic UART (`6E400001…`) o búsqueda del primer
  par escritura/notificación.
- Inicialización ELM327: `ATZ`, `ATE0`, `ATL0`, `ATS1`, `ATH0`, `ATSP0`, `ATDPN`.
- PIDs: `010C` RPM, `010D` velocidad, `0105` refrigerante, `0142` voltaje, `0111` acelerador,
  `010F` admisión, `012F` combustible, `0110` MAF, `015C` aceite; `03` DTC y `04` borrar DTC.
- Si `0142` no está soportado se usa `ATRV` para el voltaje del adaptador.

En Ajustes se elige el dispositivo (vinculado o buscado por BLE/descubrimiento clásico), modo
Automático/Clásico/BLE y conexión automática al iniciar. El servicio OBD es en primer plano y sigue
funcionando con Waze delante.

## Waze en segundo plano

Waze no tiene API pública de navegación. La tarjeta usa `NotificationListenerService` para leer la
notificación de navegación (título, texto, texto grande y subtexto) y extrae distancia, duración y ETA.
Funciona con Waze en segundo plano porque la notificación sigue viva.

El botón **2º PLANO** abre Waze y programa la vuelta al launcher. En unidades con restricciones de
“inicio de actividad en segundo plano”, Android puede bloquear esa vuelta automática: en ese caso basta
pulsar **Inicio**; la navegación de Waze continúa y la tarjeta se sigue actualizando.

> En Android 16 las notificaciones con “Live Updates” pueden cambiar el formato. Si Waze deja de
> mostrar la maniobra, revisa el formato de su notificación en `adb shell dumpsys notification --noredact`.

## Estructura

```
AndroidManifest.xml
src/com/hernandez/carlauncher/
  MainActivity.java            UI, tarjetas, bandeja, ajustes, permisos
  RadioController.java         control y reconciliación de la radio
  HcnRadio.java                Binder HCN/Hengchen (Essgoo/Hiword)
  RadioMeta.java               frecuencias, banda, nombres (puro)
  NotificationStore.java       última notificación de Waze/radio
  WazeNotificationService.java NotificationListenerService
  WazeMeta.java                parseo de la ruta de Waze (puro)
  ObdManager.java              SPP/BLE + ELM327
  ObdService.java              servicio en primer plano
  ObdState.java / ObdBus.java  estado compartido
  Elm327.java                  protocolo y PIDs (puro)
  RouteMapView.java            mapa decorativo + ruta
  GaugeView.java               tacómetro
  WaveformView.java            animación de radio
  Ui.java                      utilidades visuales
res/                           tema oscuro, vectores, icono adaptativo
tools/sync-upstream.sh         mejoras del repo origen
tests/LogicTest.java           pruebas de radio, ELM327 y Waze
```

## Pruebas

```bash
./test.sh
```

Cubre 43 casos de frecuencias AM/FM y HCN (99900/9990/810), paso y vuelta de banda, respuestas
ELM327 con y sin espacios, RPM/velocidad/voltaje/DTC, y parseo de notificaciones de Waze en español
e inglés.

La compilación se verificó con `aapt2`/`javac`/`d8` y las pruebas puras pasan. **No se ha podido
probar todavía en la unidad real**: el emulador Android de este entorno no arrancó de forma estable.
La unidad no está conectada por ADB. El backend HCN está contrastado con el APK de referencia
LiteDash 1.5.30, que usa el mismo servicio y transacciones; falta la prueba en hardware.

## Repo origen y mejoras

- `origin`: `hernan840308/HernandezLauncher`.
- `upstream`: `hernan840308/H20Launcher` (launcher de TV del que se reutilizan ideas y mejoras de
  rendimiento/foco/recarga de apps).
- `tools/sync-upstream.sh --check` lista commits nuevos; las mejoras se portan a mano solo si no
  chocan con el comportamiento específico del coche. Ver `CLAUDE.md` y `docs/UPSTREAM.md`.

## Limitaciones conocidas

- La información de Waze depende del texto/localización de su notificación; no es una API estable.
- No se dibujan mapas reales ni se usa Google Maps SDK (requiere clave y conexión).
- La vuelta automática desde Waze puede requerir pulsar Inicio según la ROM.
- Algunos clones ELM327 no soportan todos los PIDs; la app mantiene el último valor válido.
- En radios que no son HCN, la app necesita notificación o MediaSession, o que la app acepte teclas
  multimedia. Si el fabricante usa otro canal privado, habrá que añadir su intent concreto.
- La prueba final en la unidad requiere `adb connect` o instalar el APK y revisar los logs
  `HernandezHcn` / `HernandezRadio`.
