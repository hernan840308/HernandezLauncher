# SHT Car — LiteDash 1.5.30

Este proyecto **no reimplementa LiteDash**: parte del código fuente original (tag `v1.5.30`,
GPL-3.0) y conserva sus módulos, diseño y funciones.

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
     cambios hechos desde el CAN/volante, que no siempre disparan el aviso 100/103.
   - Esto corrige que la tarjeta siguiera mostrando la emisora anterior “hasta que le daba la gana”.
2. **VLinker explícito**:
   - nombres `vlink`/`vlinker`/`v-link`, Vgate/iCar ya se priorizan en la lista OBD;
   - BLE por `FFE0/FFE1` (VLinker MC+), `FFF0`, `018F0` y Vgate iCar; clásico SPP con canales
     seguro/inseguro/canal 1; también Wi-Fi y USB;
   - sin cambios de protocolo: el resto del escáner ELM327 ya soporta VLinker.
3. **Actualizador** apunta a este repositorio, no al de LiteDash original, para no instalar el APK
   de otro firmante.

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
logo de LiteDash **no** están incluidos en esa licencia; si este fork se distribuye públicamente, hay
que renombrarlo y cambiar la marca, además de publicar el código (GPL). Para uso privado en la unidad
del usuario se mantiene la identidad original para no alterar la experiencia.

## Mantenimiento

- Remoto `upstream` (original): <https://github.com/IrvingGuerra/litedash>.
- Los cambios propios viven en commits separados para poder hacer merge de las versiones nuevas.
- Al actualizar, revisar sobre todo `feature/music/.../HcnRadio.kt`, `FactoryRadio.kt`, strings de
  radio y `feature/obd`.
