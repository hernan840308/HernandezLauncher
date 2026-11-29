# Waze en la tarjeta de navegación

Waze no expone una API pública de navegación para terceros. La vía estable es su notificación de
navegación, leída con `NotificationListenerService`.

## Qué se lee

- `EXTRA_TITLE`, `EXTRA_TEXT`, `EXTRA_BIG_TEXT`, `EXTRA_SUB_TEXT`.
- Categoría (`navigation`) y si es `ongoing`.
- Acciones (por si en el futuro se añade “detener navegación”).

`WazeMeta` elige la frase con más letras como **maniobra** y extrae:

- distancia: `500 m`, `1.2 km`, `0.8 mi`, `ft`…
- duración: `17 min`, `1 h`…
- ETA: `18:42`, `7:25 PM`, o el campo tras `ETA`.

Se descartan frases que solo son una medida. Funciona en español e inglés y no depende de textos
literales de Waze.

## Segundo plano

El botón **2º PLANO**:

1. abre Waze con su `launchIntent`;
2. guarda `wazeBackgroundUntil` durante 5 minutos;
3. tras 2,5 s (configurable) intenta volver al launcher con un intent HOME.

En Android 10+ el inicio de actividades desde segundo plano está restringido. Algunas ROM de coche
permiten volver al HOME por ser el launcher actual; otras lo bloquean. Si no vuelve, pulsar **Inicio**
deja Waze navegando en segundo plano y la tarjeta se actualiza igual.

## Limitaciones

- El texto cambia entre versiones/idiomas; el parser es heurístico.
- No hay mapa real: la tarjeta es información + un mapa decorativo.
- Android 16 “Live Updates” puede cambiar el formato de la notificación.
- Si Waze no publica notificación (raro), no hay datos que mostrar.
