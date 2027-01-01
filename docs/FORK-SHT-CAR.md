# SHT Car — LiteDash 1.15.28

Este proyecto **no reimplementa LiteDash**: parte del código fuente original (tag `v1.15.28`,
GPL-3.0) y conserva sus módulos, diseño y funciones. La versión 1.18.0 de SHT Car integra las
novedades de LiteDash 1.14.23–1.15.28 (OBD multi-centralita y datos propios, consumo y autonomía,
respaldo, servicio por kilometraje, Diseños, mapas en SD, cámaras, proyección, radio/Bluetooth y
buscador de Ajustes) y añade pruebas de taller, perfil/mantenimiento, modo rendimiento y dial de radio, sin perder las personalizaciones del fork.

## Unidad objetivo

- Essgoo/Hiword 9" **1280×720**, Android **15**, 4/64 GB.
- MCU `CVD1810-WJ_25.03.05_399`, CAN Hiword Renault/Dacia `ALL_W01`.
- Radio de fábrica **HCN/Hengchen** `com.hcn.autoradio` (`FMPlugService`).

## Identidad

- Nombre visible: **SHT Car** (`app_name`).
- Paquete instalado / `applicationId`: **`com.sthlauncher.tv`**.
- Icono: emblema STH (adaptativo y PNG para Android 6–7).
- El `namespace` del código sigue siendo el de LiteDash para no romper los cientos de imports;
  el paquete que ve Android y la Play/instalador es `com.sthlauncher.tv`.
- El catálogo de autos se copió al release `catalogo` de este repo y `CATALOG_URL` apunta aquí;
  se aceptan también las URLs originales por compatibilidad.

## Cambios propios

1. **Radio HCN inmediata** (`feature/music/.../HcnRadio.kt`):
   - al pulsar siguiente/anterior se borra el nombre anterior y se publica `radio_tuning`
     (“Buscando emisora…”) en el mismo instante, con el indicador de reproducción;
   - mientras busca se ignoran lecturas viejas del sintonizador;
   - el aviso 100/103 de HCN (o una relectura a los 3,5 s) trae la frecuencia/RDS nuevos;
   - además se relee el sintonizador cada 900 ms con la tarjeta visible, para reflejar los
     cambios hechos desde el CAN/volante, que no siempre disparan el aviso 100/103;
   - tocar play abre `com.hcn.autoradio` y pide el audio a su servicio para que empiece a sonar la emisora;
   - al reabrir la pieza se cancela cualquier búsqueda pendiente, para que no se quede en «Buscando emisora…».
   - Esto corrige que la tarjeta siguiera mostrando la emisora anterior “hasta que le daba la gana”.
   - **La base HCN del repo original está completa y sin recortes:** el servicio `FMPlugService`, los contratos
     de 31/25 llamadas, los avisos 100/101/103, frecuencia/RDS, play/pausa/foco y las teclas de siguiente/anterior
     siguen igual. El fork solo añade lo anterior encima.
2. **VLinker explícito**:
   - nombres `vlink`/`vlinker`/`v-link`, Vgate/iCar ya se priorizan en la lista OBD;
   - BLE por `FFE0/FFE1` (VLinker MC+), `FFF0`, `018F0` y Vgate iCar; clásico SPP con canales
     seguro/inseguro/canal 1; también Wi-Fi y USB;
   - sin cambios de protocolo: el resto del escáner ELM327 ya soporta VLinker.
3. **Actualizador** apunta a este repositorio, no al de LiteDash original, para no instalar el APK
   de otro firmante.
4. **AI Taller** (`feature/obd/.../TallerCloud.kt`, `ObdRepository.tallerSnapshot`,
   `app/.../TallerCloudSettings.kt`): guarda cada lectura OBD en la radio y la envía a
   `https://obd.yoyque.uk` cuando hay conexión, con cola local y reintentos. La pestaña
   **Taller → AI Taller** configura servidor, token y estado. Ver `docs/AI-TALLER.md`.

4. **Música de cualquier app y su lista**:
   - la pieza Música sigue en vivo cualquier sesión de medios o aviso de música (Spotify, YouTube,
     Snaptube, Bluetooth…), sin quedarse con la app elegida en Ajustes;
   - al abrirla en grande se ve, junto a lo que suena, la cola que publica la app y su biblioteca
     (`MediaBrowserService`: canciones, álbumes y listas) cuando la comparte;
   - si la app no comparte nada, se ofrece abrirla para elegir ahí.
5. **Radio HCN**: tocar play abre `com.hcn.autoradio` y pide el audio a su servicio para que empiece
   a sonar la emisora. Desde segundo plano Android puede impedir abrir la app; el audio se pide igual.

6. **Taller de pruebas** (`app/.../WorkshopTests.kt`, `feature/obd/.../ObdCommands.kt`):
   - pestaña **Taller → Pruebas** con batería/alternador, registro de sensores a CSV y consola OBD;
   - la consola solo acepta lecturas (`01`, `02`, `03`, `07`, `09`, `0A`, `ATDP`, `ATDPN`, `ATRV`, `ATI`);
   - el CSV graba las señales que el Taller puede leer y se guarda con el selector de archivos.

7. **Centro del vehículo** (`app/.../VehicleCenter.kt`):
   - perfil del coche, rendimiento real entre llenados y expediente de mantenimiento;
   - muestra la última parada que guardó LiteDash Connect y la abre en el mapa;
   - el almacén `vehicle_center` se incluye en el respaldo.

8. **Modo rendimiento y dial de radio** (`core/vehicle/.../PerformanceMode.kt`, `feature/music/.../RadioDial.kt`):
   - baja la frecuencia OBD y apaga ondas, demostración de Diseños y animación de entrada;
   - la tarjeta de Música muestra un dial cuando la emisora FM/AM se puede leer del título o del artista.

## Compilar

```bash
./gradlew :app:assembleGithubDebug     # prueba
./gradlew :app:assembleGithubRelease   # APK minificado, como el original
# Gradle configuration cache activada en gradle.properties.
```

El workflow `.github/workflows/build-apk.yml` compila el release y lo publica como artefacto; en tags
`v*` lo adjunta al release.

## Licencia y marca

El código sigue bajo **GPL-3.0** (ver `LICENSE`) y conserva los avisos de copyright. El nombre y el
logo de LiteDash **no** están incluidos en esa licencia; este fork usa la identidad **SHT Car**
(`com.sthlauncher.tv`). Si se distribuye, debe publicar el código (GPL) y mantener el aviso de que es
un fork de LiteDash.

## Mantenimiento

- Remoto `upstream` (original): <https://github.com/IrvingGuerra/litedash>.
- Los cambios propios viven en commits separados para poder hacer merge de las versiones nuevas.
- LiteDash publicó etiquetas `v1.15.0`–`v1.15.28`; para no chocar con ellas, SHT Car usa `v1.18.x`
  en adelante.
- Al actualizar, revisar sobre todo `feature/music/.../HcnRadio.kt`, `FactoryRadio.kt`, strings de
  radio y `feature/obd`.
