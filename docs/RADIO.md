# Radio nativa — notas de integración

## Unidad de referencia: HCN/Hengchen (Essgoo/Hiword)

El APK de referencia LiteDash 1.5.30 y la pantalla del usuario usan:

```
package  com.hcn.autoradio
service  com.hcn.autoradio.service.FMPlugService
action   com.hcn.autoradio.FM_PLUG_SERVICE
AIDL     com.hcn.autoradio.IRadioServiceAPI
callback com.hcn.autoradio.IRadioCallBack
permiso  hcn.permission.FM_PLUG_SERVICE
```

`HcnRadio.java` implementa el Binder a mano para no depender de AIDL generado:

- detecta contrato 31/25 probando la frecuencia de la transacción 19/18;
- lee frecuencia y RDS PS (transacción 20 en el contrato 31);
- registra un Binder callback (`onTransact` 1) que recibe eventos 100/101/103;
- envía MEDIA_BUTTON 87/88 al paquete HCN para siguiente/anterior;
- play 29+30 / 25 y stop 31 (o MEDIA_BUTTON 127 en el contrato viejo).

La frecuencia HCN viene en kHz (`99900`), en unidades de 10 kHz (`9990`) o AM (`810`);
`RadioMeta.hcnFrequency()` la normaliza. Al cambiar de frecuencia se borra el nombre
anterior y se espera el evento 103 o la lectura de RDS, para no enseñar la emisora vieja.

## Otras ROM

La FM de AOSP/MediaTek (`com.android.fmradio`) declara `FmService` con `android:exported="false"`.
Aunque se conozcan sus acciones:

- `fmradio.seek.next`
- `fmradio.seek.previous`
- `fmradio.turnoff`

un `startService()` desde otra app falla con `SecurityException`. Las acciones se usan internamente
desde los `PendingIntent` de la notificación.

## Orden de `RadioController`

0. **HCN** si `com.hcn.autoradio` está instalado y no se eligió otra app.
1. **PendingIntent de la notificación de la radio** (`Notification.Action.actionIntent.send()`).
   La notificación típica tiene 3 acciones: anterior, reproducir/detener, siguiente. Se buscan etiquetas
   localizadas ("next", "siguiente", "prev", "anterior"…) y, si no hay etiquetas, se usan primero/último.
2. **MediaSession** (`skipToNext`, `skipToPrevious`, `play`, `pause`) si la sesión declara esas acciones.
3. **Intent explícito** a `pkg + ".FmService"` con las acciones `fmradio.seek.*` (por si alguna ROM lo
   permite).
4. **Teclas multimedia** con `AudioManager.dispatchMediaKeyEvent`.

El modo se puede forzar en Ajustes: Automático, Solo teclas multimedia, Solo notificación.

## Actualización inmediata de la emisora

- **HCN**: al pulsar siguiente/anterior se limpia el nombre y se marca EN VIVO; el evento 100 trae la
  frecuencia nueva y el 103 el RDS. Los sondeos rápidos (100/250/500/900/1500 ms) cubren al servicio
  que no emita callback.
- **Genérico**: `RadioMeta.step()` predice la frecuencia (0,1 MHz FM / 10 kHz AM) y da la vuelta en los
  extremos; se pinta al instante y se reconcilia con MediaSession/notificación.
  Si la notificación es anterior al comando, se ignora (`capturedAt < lastCommandAt`) para no volver a
  pintar la emisora vieja.

## Si la unidad usa otro canal

Añadir el intent/broadcast concreto en `RadioController.tryMtkService()` o elegir la app en Ajustes.
Para diagnosticar:

```bash
adb shell dumpsys notification --noredact | grep -A40 -i radio
adb shell dumpsys media_session | grep -A30 -i radio
adb shell cmd package resolve-activity --brief com.hcn.autoradio
adb logcat -s HernandezHcn HernandezRadio
```

