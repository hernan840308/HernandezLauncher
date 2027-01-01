<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="brand/png/litedash-horizontal-sobre-oscuro.png">
    <img src="brand/png/litedash-horizontal-sobre-claro.png" alt="LiteDash" width="420">
  </picture>
</p>

> **SHT Car (fork personal de LiteDash)** · **v1.18.0** · base **LiteDash 1.15.28**, **GPL-3.0**
>
> Launcher adaptado para la pantalla **Essgoo/Hiword 9" 1280×720, Android 15, MTK**, MCU
> **CVD1810**, CAN Hiword Renault/Dacia y radio **HCN/Hengchen**. Se conservan todos los módulos y
> funciones del proyecto original; encima van las personalizaciones de SHT Car:
>
> - **Identidad propia:** nombre **SHT Car**, icono **STH** y paquete **`com.sthlauncher.tv`**.
> - **Radio HCN:** “Buscando emisora…” al instante al cambiar con los botones o con el volante/CAN,
>   relectura cada 900 ms y play que abre la app de radio y sintoniza la emisora.
> - **OBD/VLinker:** soporte explícito de **VLinker FS/MC+** y modo **Renault KWP2000** para el
>   Sim321/EMS3132 (rpm, refrigerante, aire, batería, sondas O2, MAP y TPS por los marcos `21A2/21A1/21A8`).
>   La presión de aceite no la publica este ECU (solo interruptor).
> - **AI Taller:** cada lectura OBD se guarda en la radio y se sube a **`https://obd.yoyque.uk`**,
>   con cola local, reintentos y análisis con IA en el panel.
> - **Registro de errores:** interruptor que guarda el log del launcher y botón para enviarlo al
>   servidor de AI Taller.
> - **Música universal:** muestra en vivo Spotify, YouTube, Snaptube, Bluetooth y cualquier app;
>   cola/biblioteca al abrir la música y anterior/siguiente.
> - **Catálogo propio:** 28 autos servidos desde este repositorio, sin depender del release original.
> - **Actualizador propio:** el APK GitHub busca versiones en este repo y se firma siempre con la
>   misma clave de CI.
>
> El nombre y el logo LiteDash no están cubiertos por la GPL; este fork mantiene la atribución y el
> código bajo GPL-3.0. Ver [`docs/FORK-SHT-CAR.md`](docs/FORK-SHT-CAR.md),
> [`docs/AI-TALLER.md`](docs/AI-TALLER.md) y [`docs/CAR_MODELS.md`](docs/CAR_MODELS.md).

<p align="center">
  <b>El launcher para pantallas Android de auto y moto: 3.1 MB con navegación sin conexión, escáner OBD2, presión de llantas, radio FM, música USB y Diseños de un toque.</b><br>
  <i>The car launcher for Android head units: 3.1 MB with offline navigation, an OBD2 scanner, TPMS, FM radio, USB music and one-tap Designs.</i><br><br>
  <b>Android 6.0+ · Gratis · Sin anuncios · GPL-3.0</b><br><br>
  <a href="https://litedash.dev/">Sitio</a> ·
  <a href="https://github.com/hernan840308/HernandezLauncher/releases/latest">Descargar SHT Car</a> ·
  <a href="https://github.com/hernan840308/HernandezLauncher">Repositorio</a> ·
  <a href="https://litedash.dev/compare/">Comparativa</a> ·
  <a href="https://litedash.dev/en/">English</a>
</p>

<p align="center">
  <a href="https://github.com/IrvingGuerra/litedash/stargazers"><img src="https://img.shields.io/github/stars/IrvingGuerra/litedash?style=social" alt="Estrellas en GitHub"></a>
  <a href="https://github.com/IrvingGuerra/litedash/releases"><img src="https://img.shields.io/github/downloads/IrvingGuerra/litedash/total?label=descargas" alt="Descargas"></a>
  <a href="https://github.com/hernan840308/HernandezLauncher/releases/latest"><img src="https://img.shields.io/github/v/release/hernan840308/HernandezLauncher?label=versi%C3%B3n" alt="Versión"></a>
</p>

<p align="center">
  <b>⭐ ¿Te sirve? Dale una estrella arriba a la derecha:</b> ayuda a que más gente lo encuentre.<br>
  <i>Like it? Star the repo (top right): it helps more people find it.</i>
</p>

<p align="center">
  <a href="https://ko-fi.com/irvingguerradev"><img src="https://ko-fi.com/img/githubbutton_sm.svg" alt="Apóyame en Ko-fi"></a>
</p>

---

## Qué es

LiteDash es la pantalla de inicio (launcher) para las pantallas Android de autos y motos
(*head units*, las "chinas" de 7" a 11"), tablets y teléfonos. **En 3.1 MB trae navegación sin
conexión, escáner OBD2, presión de llantas, la radio FM de tu pantalla, reproductor USB,
velocímetros y tu auto en 3D.** Todo es opcional y viene apagado, para que vuele hasta en una pantalla de 1 GB de RAM: lo
apagado no gasta memoria, batería ni permisos. Tú acomodas tu inicio: deja presionado para mover,
agrandar o quitar widgets, o cámbialo todo de un toque con un Diseño.

## SHT Car: qué cambia respecto a LiteDash

SHT Car no es una reimplementación: es el código de LiteDash 1.15.28 con cambios aislados.

### Identidad e instalación
- Nombre visible **SHT Car**, icono **STH** y paquete instalado **`com.sthlauncher.tv`**.
- El `namespace` Kotlin sigue siendo el de LiteDash para no romper imports; el paquete Android es el nuevo.
- Actualizador y catálogo apuntan a **`hernan840308/HernandezLauncher`**.
- El APK se firma con la misma clave en cada release de CI, así las actualizaciones se instalan encima.

### Radio HCN (Essgoo/Hiword, `com.hcn.autoradio`)
- Al pulsar siguiente/anterior se limpia la estación anterior y se muestra **“Buscando emisora…”** al instante.
- Se ignoran las lecturas viejas del sintonizador; el aviso 100/103 o una relectura a 3,5 s traen la emisora nueva.
- Se relee frecuencia/RDS cada **900 ms** mientras la tarjeta está visible, para reflejar cambios hechos desde el **CAN/volante**.
- Tocar **play** abre la app de radio y pide el audio a su servicio para que empiece a sonar la emisora.

### OBD, VLinker y Renault
- Reconocimiento explícito de **VLinker FS/MC+**: SPP con canales seguro/inseguro/canal 1 y BLE FFE0/FFF0/018F0/Vgate.
- **VLinker FS USB** (FTDI 0403:6015): prueba 115200, 2 Mbaud y 1 Mbaud; el Symbol quedó funcionando a 1 Mbaud.
- **Modo Renault KWP2000** para Sim321/EMS3132: si el motor no da PIDs OBD, configura `ATSP5`, 10,4 kbaud,
  `ATIIA7A` y cabecera `82 7A F1`, y lee el marco **`21A2`** del XML DDT2000.
- Publica **rpm, temperatura de agua, temperatura de aire, tensión de batería, sondas O2 anterior/posterior, MAP y TPS** en widgets, medidores y AI Taller.
- Log de diagnóstico OBD con el tag **`SHT-OBD`** (intentos, excepción, paso GATT/socket/ELM).

### AI Taller y registro de errores
- **Taller → AI Taller:** guarda cada lectura (códigos, readiness, VIN, voltaje y PIDs) en la radio y la sube a
  **`https://obd.yoyque.uk`**; sin red queda en cola local y reintenta con backoff.
- El panel web muestra salud, DTC, anomalías, gráficas, historial y análisis con Claude + DeepSeek.
- **Registro de errores del launcher:** interruptor independiente que guarda logcat del propio UID y excepciones no
  capturadas (2 MB rotativos). **Enviar log** lo sube al servidor; en el contenedor queda en
  `/var/lib/ai-taller/logs/latest.log` (ver `docs/AI-TALLER.md`).

### Música
- La tarjeta muestra en vivo lo que suena en **Spotify, YouTube, Snaptube, Bluetooth o cualquier app** con sesión de
  medios o aviso de música; no se queda fijada a la app elegida.
- Al abrir la música en grande se ve la **cola** de la app y, si comparte su biblioteca (`MediaBrowserService`), sus
  canciones, álbumes y listas; si no comparte nada, ofrece abrirla.
- Anterior/siguiente funcionan por la sesión, el receptor o las teclas del sistema.

### Funciones nuevas traídas de LiteDash 1.14.14–1.15.28
- **App en ventana:** Waze, Maps o cualquier app dentro de un widget del inicio (Android 10+ y ventanas libres).
- **Widgets de otras apps** en el inicio, con vista previa y tamaño; ahora también se pueden **mover a otra página**.
- **Horómetro**, horas en la barra, hasta 3 **datos OBD en la barra** y **consumo del viaje**.
- **Consumo estimado:** con «Tamaño del motor» en Taller → Adaptador, usando rpm y presión de admisión cuando el auto no trae MAF. El modo Renault ya publica MAP, así que puede aprovecharlo.
- **OBD multi-centralita:** suma los PIDs de todas las computadoras del auto, no solo de la primera que responde.
- **Servicio por kilometraje:** recordatorios cada 5.000–15.000 km con distancia del OBD o del GPS, y **distancia desde el borrado de códigos**.
- **Respaldo y restauración** de inicio, widgets, apariencia, fondos, diseños y ajustes de cada sección.
- **Puertas abiertas** en pantallas HCN con CarInfo.
- **Columnas del cajón**, **insignias de notificaciones**, **pantalla siempre encendida** y **regreso automático al inicio**.
- **Carriles 3D estables**, línea de ruta suave, **calles que cruzan**, **radares sin ruta**, guía por voz sin glorietas repetidas y **viajes largos sin conexión**.
- **Doce Diseños** con tonos, ondas en el widget de Música, widget claro/oscuro, vista del auto con faros y paleta «Costa».
- **Volumen:** número visible y botón de silencio.
- **Consumo en la unidad que quieras:** km/L, km/gal, L/100 km o mpg, sin importar si usas kilómetros o millas.
- **Aviso de proyección:** cuando LiteDash Connect empieza a proyectar, la pantalla lo avisa y ofrece abrirlo en grande.
- **Página 1 eliminable** cuando hay más de una; la página 2 toma su lugar.
- **Tamaño del auto en el mapa:** Chico, Mediano o Grande, también durante la guía.
- **TopWay:** día y noche con las luces del auto; **NWD:** play ya no pausa la música si el celular ya sonaba.
- **Barra superior:** fecha e iconos legibles de día sobre fondos oscuros.
- **Ajustes e inicio:** buscador de Ajustes, flechas para cambiar de página, mover/redimensionar widgets con botones, deshacer una plantilla y un widget para abrir la pantalla de otra app.
- **Taller avanzado:** datos propios del escáner (también importados de Torque), dato propio en el medidor, autonomía, gasto de gasolina por día/semana/mes/viaje y servicio restante en el widget Viaje.
- **Música:** letra `.lrc` en grande, favoritas, salto de canciones dañadas, radio por internet que reintenta y recuerda la última emisora, y controles de fábrica en FYT/NWD.
- **Mapas:** mapas sin conexión en tarjeta SD o USB, aviso de antena GPS, reanudar una ruta, ruta estable en túneles y límite/radares aunque el GPS no mande velocidad.
- **Pantallas:** radio de fábrica enlazada sola en HCN/NWD/FYT/Jancar, Bluetooth de Microntek, detección de encendido/apagado y volumen por el chip en TopWay/NWD.
- **Cámaras:** módulo opcional con vista en vivo, aviso si una cámara abre sin imagen y datos USB/DVR en los reportes. Todavía no graba.
- **Taller → Pruebas:** batería/alternador, registro de sensores a CSV y consola OBD de solo lectura.
- **Mi vehículo:** perfil, rendimiento real entre llenados, expediente de mantenimiento y última parada de LiteDash Connect.
- **Modo rendimiento:** menos frecuencia OBD y sin ondas, demostración de Diseños ni animación de entrada.
- **Dial de radio:** la tarjeta de Música muestra la emisora FM/AM como un dial.
- **Más:** corrección del velocímetro, bienvenida con permisos básicos, pronóstico de 7 días, aviso de novedades, récords 0–100/0–60, respaldo más seguro y encontrar el auto con LiteDash Connect.
- **Catálogo de 28 autos** servido desde este repositorio, incluido el Jeep Patriot, Wrangler, Audi A3, Corolla, SEAT León, Dodge Journey y el Trineo. El código también admite el Nissan Qashqai 2010–2013 y los paquetes cerrados del catálogo original; estos últimos solo se abren con el módulo oficial, que no forma parte de este fork.

## Qué trae

| | |
| --- | --- |
| **Navegación sin conexión** | Baja tu estado o región, o una zona, y busca, traza tu ruta y síguela vuelta por vuelta con tu auto en 3D: ruta azul, edificios en 3D y tu música junto al mapa. Sin internet, sin claves de API ni cuentas. Mapas de OpenStreetMap de 82 países, por estado o región ([pide el tuyo](https://github.com/IrvingGuerra/litedash/issues) o desde la app). Los viajes largos entre estados ya salen sin conexión y, si te sales de la ruta, se recalcula con las carreteras principales. |
| **Escáner OBD2** (Taller) | Adaptador ELM327/VLinker por Bluetooth, BLE, Wi‑Fi o USB. Salud del auto, códigos, monitores, gráficas, 0 a 100 y viajes. Suma los datos de todas las centralitas y estima el consumo con el tamaño del motor si el auto no trae MAF. En el Symbol usa **Renault KWP2000** (rpm, agua, aire, batería, O2, MAP y TPS). |
| **Pruebas y vehículo** | Batería/alternador, registro de sensores a CSV, consola OBD de solo lectura, perfil del coche, rendimiento real entre llenados, expediente de mantenimiento y última parada de LiteDash Connect. |
| **Presión de llantas (TPMS)** | Kits con receptor USB, sensores Bluetooth comunes o la presión de fábrica por OBD en algunos autos. Avisos de presión baja, fuga, calor y pila. |
| **Radio FM de tu pantalla** | Controla la radio de fábrica (TopWay, NWD, Hengchen) desde su widget. En la HCN muestra “Buscando emisora…” al instante, relee el CAN/volante y el play abre la radio. |
| **Música** | Reproductor USB propio, Bluetooth y **cualquier app** (Spotify, YouTube, Snaptube…). Muestra la canción en vivo, anterior/siguiente, la cola/biblioteca de la app y un dial cuando suena la radio FM/AM. |
| **Mapa** | Tu posición en vivo, plano o en 3D aunque no lleves ruta, con brújula y el nombre de la calle bajo tu flecha; en vez de la flecha, tu auto. De fondo en tu inicio, y Waze o Google Maps a un toque. |
| **Velocímetros y medidores** | Por OBD o GPS: esfera, aguja, digital, barra o degradado; tacómetro, temperatura, gasolina, batería, turbo. |
| **Tu auto en 3D** | Catálogo de 28 modelos, del color que quieras, con giro de 360°; si quieres, gira solo en tu inicio. |
| **Diseños** | Doce estilos completos (Grafito, Nube, Pista, Ruta, Neón, Esmeralda, Cenit, Mosaico, Aro, Malecón, Cabina y Horizonte) que ponen acomodo, colores, tonos y una foto de fondo de día y otra de noche de un toque, con «Deshacer». Guarda tu inicio como **Diseño tuyo**, con su nombre, y vuelve a él cuando quieras. |
| **Rendimiento** | Modo para pantallas de 1 GB: menos frecuencia OBD y sin ondas, demostración de Diseños ni animación de entrada. |
| **Tu inicio** | Widgets que se mueven, crecen y **se pasan a otra página**; **App en ventana** (Waze/Maps dentro del inicio), **widgets de otras apps**, 5 páginas, tarjetas de vidrio/esmeriladas, plantillas, barra y cajón configurables, mandos al volante, día/noche y pantalla dividida. |
| **Servicio y respaldo** | Recordatorio de servicio por kilometraje, distancia desde el borrado de códigos y **respaldo/restauración** de todos tus ajustes en un archivo. |
| **23 idiomas** | Español e inglés incluidos y 21 más que se descargan desde la app. |
| **Android Auto y CarPlay** | Zlink, AutoKit, CarLink u Open Headunit a un toque. |
| **AI Taller** | Guarda cada lectura OBD y la sube a `https://obd.yoyque.uk` con cola local y reintentos. Panel con salud, DTC, gráficas, historial y análisis Claude + DeepSeek. Incluye registro de errores del launcher. |
| **App del celular** | [LiteDash Connect](https://litedash.dev/connect/) (opcional): tu garage con cada auto aunque no esté conectado, el historial de viajes, llantas y motor, cambiar el color y el acabado de tu auto, el aspecto de la pantalla y su foto de fondo, y lo que suena en tu celular con carátula y controles. Se vincula con un código QR o de 6 dígitos. |

¿Cómo se compara con StradaOS, AGAMA o CarWebGuru? → [litedash.dev/compare](https://litedash.dev/compare/)

## What it is (English)

LiteDash is a home screen (launcher) for Android car and motorcycle head units, tablets and phones.
**In 3.1 MB it packs offline turn-by-turn navigation (82 countries), an OBD2 scanner, TPMS tire pressure, your
unit's factory FM radio, its own USB music player, speedometers and your car in 3D.** One-tap Designs restyle the
whole home screen (layout, colors, a day and a night photo), and you can save your own. Liquid-glass, frosted or
plain cards, a different wallpaper per page, and your car on the map. Everything is optional and off by
default, so it stays fast on 1 GB units running Android 6.0 or newer. No ads, no tracking, no
account. See the [comparison with other car launchers](https://litedash.dev/en/compare/).

## Instalar / Install

1. Descarga el APK de [Releases de SHT Car](https://github.com/hernan840308/HernandezLauncher/releases/latest)
   (`litedash-1.18.0.apk` o `litedash.apk`). El paquete instalado es **`com.sthlauncher.tv`** y se
   actualiza desde **Ajustes → Acerca de y ayuda → Acerca de**, buscando en este repositorio.
2. Ábrelo y toca **Hazlo tu inicio**. En la pantalla Essgoo/Hiword también está en Ajustes →
   Aplicaciones → Pantalla de inicio, o en el menú del fabricante para elegir el launcher.
3. Para el OBD, en **Taller → Adaptador y viajes** elige el VLinker; en el Symbol usa el modo
   Renault KWP2000 automático. Para AI Taller, escribe el servidor y el token en
   **Ajustes → Taller → AI Taller**.

Requiere Android 6.0 o más nuevo; la unidad objetivo es Android 15. *Requires Android 6.0+.*

**¿Te sirve? Dale una ⭐ al repo:** ayuda a que más gente lo encuentre. *Like it? Star the repo.*

## Compilar / Build

JDK 17 y el SDK de Android con la plataforma 37.

```bash
./gradlew :app:assembleGithubDebug     # APK de prueba
./gradlew :app:assembleGithubRelease   # APK minificado para Releases
./gradlew :app:testGithubDebugUnitTest # pruebas unitarias
tools/avd.sh                           # emuladores de pantallas de auto (1024×600 a 2000×1200)
tools/spin.sh                          # qué tan fluido gira el auto (cuadros por segundo)
tools/measure.sh                       # medir arranque, memoria y fluidez en un equipo conectado
```

- **JDK 17 + SDK 37**, Gradle 9.8.2 y **configuration cache** activada en `gradle.properties`.
- El workflow `.github/workflows/build-apk.yml` compila `:app:assembleGithubRelease`, firma con el
  keystore de CI cacheado (`hernandez-ci-keystore-v1`) y publica `litedash-X.Y.Z.apk`, `litedash.apk`
  y `SHA256SUMS.txt` en cada tag `v*`.
- Hay dos variantes del mismo código, con el mismo paquete y número de versión: `play` y `github`.
  La de GitHub es la que usa este fork y trae el actualizador propio; verifica la versión nueva con
  SHA-256 y la instala con confirmación.
- El catálogo de autos se sirve desde el release **`catalogo`** de este repositorio; no depende del
  release original.

## Contribuir / Contributing

Lee [`CONTRIBUTING.md`](CONTRIBUTING.md). Los reportes de pantallas, sensores y
cajas CAN son de lo más útil.

## Licencia / License

Código bajo [GPL-3.0](LICENSE). **SHT Car** es un fork de LiteDash 1.15.28: conserva la licencia,
los avisos de copyright y la atribución al proyecto original. El nombre y el logo de LiteDash no están
incluidos en esa licencia; el nombre e icono STH son propios de este fork. *The LiteDash name and logo are not covered by the
code license.*

Las recetas para leer la presión de llantas de fábrica por OBD
(`feature/obd/.../FactoryTires.kt`) son derivadas de [OBDb](https://github.com/OBDb),
[CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), adaptadas. *The factory
tire-pressure recipes are derived from OBDb (CC BY-SA 4.0), adapted.*

El control de la radio FM de las pantallas NWD y Hengchen (`feature/music/.../NwdRadio.kt`, `HcnRadio.kt`) usa
la información de [OpenRadioFM](https://github.com/kapi21/OpenRadioFM) (Apache-2.0) y de
[Radio+](https://github.com/edman01/radio-plus-open) (MIT). *NWD and Hengchen FM radio control is based on
information from OpenRadioFM (Apache-2.0) and Radio+ (MIT).*

Los faros, el encendido, el ecualizador y la canción del Bluetooth de las pantallas NWD (`CarLights.kt`, `BootLaunch.kt`, `NwdEqualizer.kt`,
`FactoryBluetooth.kt`) usan los nombres de señales que documentó [CleanLauncher](https://github.com/jhontandazo008/CleanLauncher)
de Jhon Jairo; el código es nuestro. *NWD headlights, power-on, equalizer and Bluetooth song signals follow the names documented
by CleanLauncher; the code is our own.*

La música del Bluetooth de las pantallas QF (`QfBluetoothLink.kt`, `FactoryBluetooth.kt`) usa el protocolo que documentó
[Astra H Launcher](https://github.com/Koretion/Astra-H-Launcher) (GPL-3.0); el código es nuestro. *QF Bluetooth music
follows the protocol documented by Astra H Launcher (GPL-3.0); the code is our own.*
