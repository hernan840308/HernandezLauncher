# Unidad de referencia (fotos del 29 nov 2026)

Datos leídos de las fotos de la pantalla y del APK `litedash-1.5.30.apk` que subió el usuario.

| Dato | Valor |
|---|---|
| Pantalla | 9" horizontal, **1280×720** (`1280*720_WD090HBM30AC-S0-50`) |
| Panel táctil | `GT9xx_1080x600` |
| Plataforma | **Essgoo** (familia Hiword/HCN) |
| Android | **15.0** (build `AJ_2025.06.18.19_3_2424`) |
| RAM / ROM | 4 GB / 64 GB |
| MCU | `CVD1810-WJ_25.03.05_399` |
| CAN | `Hiword>Renault/DACIA>ALL_W01`, versión `41.0.1.20260701` |
| Batería mostrada | 11,9 V |

## Radio

La app de radio del fabricante es **Hengchen/HCN**:

```
package  com.hcn.autoradio
service  com.hcn.autoradio.service.FMPlugService
action   com.hcn.autoradio.FM_PLUG_SERVICE
AIDL     com.hcn.autoradio.IRadioServiceAPI
callback com.hcn.autoradio.IRadioCallBack
permiso  hcn.permission.FM_PLUG_SERVICE
```

El APK de referencia LiteDash 1.5.30 se enlaza a ese servicio y usa dos contratos:

- **31 transacciones** (nuevo): frecuencia en la transacción 19, nombre RDS PS en la 20,
  play en la 29 + foco en la 30, stop en la 31.
- **25 transacciones** (antiguo): frecuencia en la 18, play en la 25.

La frecuencia llega como `99900` (kHz), `9990` (10 kHz) o `810` (AM). Los eventos del callback
son 100 (frecuencia), 101 (fin de búsqueda) y 103 (nombre de estación).

Los botones de la app de radio se pueden disparar con `MEDIA_BUTTON` dirigido a
`com.hcn.autoradio`: 87 = siguiente, 88 = anterior, 127 = pausa.

Hernandez Launcher implementa ese backend en `HcnRadio.java` y lo usa como primera opción.

## Consecuencias para el diseño

- 1280×720: el layout de dos columnas y dock inferior entra sin scroll.
- La radio no necesita acceso a notificaciones para funcionar en esta unidad; el Binder HCN da
  frecuencia y RDS directamente. El acceso a notificaciones sigue siendo necesario para Waze.
- El voltaje de 11,9 V que muestra la barra del sistema no viene de Android; el OBD lo aporta cuando
  el VLinker está conectado.
