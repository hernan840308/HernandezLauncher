# OBD-II / VLinker

## Transportes

- **SPP clásico**: `createRfcommSocketToServiceRecord(00001101-0000-1000-8000-00805F9B34FB)`.
- **BLE**: `connectGatt(..., TRANSPORT_LE)` y, tras descubrir servicios:
  1. `FFE0` / `FFE1` (el más común en VLinker/clones).
  2. Nordic UART: servicio `6E400001-B5A3-F393-E0A9-E50E24DCCA9E`, RX `6E400002…`, TX `6E400003…`.
  3. Primer servicio con una característica de escritura y otra de notificación.
- Modo Automático: intenta SPP y, si falla, BLE.

Las respuestas BLE se trocean en escrituras de 20 bytes y se acumulan hasta `>`.

## Inicialización

```
ATZ 3500 ms
ATE0, ATL0, ATS1, ATH0
ATSP0 3500 ms
ATDPN
```

`ATS1` mantiene espacios; los parsers aceptan también `410C1AF8` sin espacios y respuestas con
cabeceras. Se ignoran `SEARCHING...`, `NO DATA`, `STOPPED` y errores; un PID no soportado conserva el
último valor válido.

## PIDs

| Comando | Valor |
|---|---|
| `010C` | RPM = ((A×256)+B)/4 |
| `010D` | Velocidad km/h = A |
| `0105` | Refrigerante = A−40 |
| `0142` | Voltaje = ((A×256)+B)/1000 |
| `0111` | Acelerador = A×100/255 |
| `010F` | Admisión = A−40 |
| `012F` | Combustible = A×100/255 |
| `0110` | MAF = ((A×256)+B)/100 |
| `015C` | Aceite = A−40 |
| `03` | DTC (2 bytes por código) |
| `04` | Borrar DTC |
| `ATRV` | Voltaje del adaptador si `0142` no existe |

## Servicio

`ObdService` es un foreground service de tipo `connectedDevice`. Mantiene el hilo de sondeo aunque el
launcher pase a segundo plano (Waze delante) y publica el estado por `ObdBus` (en proceso).

## Problemas típicos

- **No aparece el dispositivo**: vincular primero el VLinker clásico en Ajustes Bluetooth; para BLE usar
  BUSCAR (escaneo BLE + descubrimiento clásico).
- **Conecta y no responde**: probar modo Clásico o BLE forzado; algunos clones BLE no aceptan SPP.
- **Permiso Bluetooth**: Android 12+ pide `BLUETOOTH_CONNECT` y `BLUETOOTH_SCAN`; `deploy.sh` los concede
  por ADB.
- **El coche apaga el adaptador**: el servicio reintenta cada 3 s; con `ATZ` se reinicia el ELM327.
