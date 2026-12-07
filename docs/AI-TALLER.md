# AI Taller en SHT Car

## Qué hace

La pestaña **Taller → AI Taller** convierte la radio en un registrador OBD-II:

1. Mientras el módulo OBD está prendido y hay adaptador conectado, cada **15 s**
   (configurable entre 5 s y 5 min) toma una lectura completa:
   - códigos guardados, pendientes y permanentes;
   - readiness (MIL y monitores);
   - VIN, voltaje, adaptador y protocolo;
   - todos los PIDs en vivo que el auto soporta (hasta 24).
2. La guarda en la radio:
   - `filesDir/ai-taller/queue/<timestamp>-<uuid>.json` (una por lectura);
   - `filesDir/ai-taller/history.jsonl` (historial rotativo de 4 MB).
3. Si hay Internet y token, envía lotes de 10 a
   `https://obd.yoyque.uk/api/ingest.php` con `Authorization: Bearer`.
4. Si no hay red o el servidor falla, **no borra nada**: reintenta con espera creciente
   (30 s a 5 min). Al volver la conexión, vacía la cola.
5. El panel del servidor analiza, grafica y publica el informe de Claude + DeepSeek.

## Configuración en la radio

**Ajustes → Taller → AI Taller**:

- **Guardar y sincronizar**: interruptor general.
- **Servidor**: `https://obd.yoyque.uk` (producción) o `http://192.168.88.216`
  (LAN; el manifest permite HTTP solo a esa IP).
- **Token de la radio**: el que imprime el instalador del servidor.
- **En cola / Lecturas / Último envío**: estado en vivo.
- **Enviar ahora**: fuerza un envío.
- **Abrir panel**: abre el tablero web en el navegador de la pantalla.

El token se guarda en `SharedPreferences` (`ai_taller`) y **no** se incluye en el APK.
El ID de la radio es un UUID estable que se genera la primera vez.

## Archivos

| Archivo | Función |
|---|---|
| `feature/obd/.../TallerCloud.kt` | `TallerSnapshot`, cola, envío, reintentos y estado Compose |
| `feature/obd/.../ObdRepository.kt` | `tallerSnapshot()`: reporte + PIDs + protocolo |
| `app/.../TallerCloudSettings.kt` | pestaña de ajustes |
| `app/.../Workshop.kt` | sexta pestaña del Taller |
| `app/.../LiteDashApp.kt`, `Home.kt`, `MainActivity.kt` | construcción y arranque |
| `app/src/main/res/xml/network_security_config.xml` | HTTP solo para `192.168.88.216` |

## Formato enviado

```json
{
  "schema": 1,
  "device": {"id": "uuid", "name": "Essgoo ...", "vehicle": "Renault Symbol 2010 1.6 16V", "app": "1.10.0"},
  "scans": [{
    "id": "uuid", "ts": 1796611200, "kind": "periodic", "profile": "renault-symbol-2010",
    "vin": "...", "adapter": "VLinker MC+", "protocol": "ISO 15765-4 CAN",
    "voltage": 12.1, "mil": true,
    "readiness": {"mil": true, "monitors": [{"name": "CATALYST", "complete": true}]},
    "dtcs": {"stored": ["P0171"], "pending": [], "permanent": []},
    "pids": [{"code": "0C", "signal": "rpm", "value": 820, "unit": "rpm"}],
    "supported_pids": ["0C", "05", "42"]
  }]
}
```

## Probar sin el auto

- Con el emulador o una pantalla sin adaptador, la pestaña se puede configurar y la cola
  queda en 0.
- El servidor incluye `bin/seed-demo.php` para ver el panel con datos simulados.
- Para probar la captura real hace falta el VLinker conectado y el contacto puesto.

## Cuidados

- No cambiar el nombre de las señales (`rpm`, `coolant_temp`, `fuel_trim_long`…): el
  servidor y las gráficas dependen de ellas.
- No borrar la cola al actualizar la app: vive en `filesDir`, se conserva.
- Si se cambia el token en el servidor, actualizarlo también en la radio.
- Si se usa HTTP en la LAN y cambia la IP del servidor, añadirla a
  `network_security_config.xml` o usar HTTPS.
