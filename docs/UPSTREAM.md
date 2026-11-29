# Mejoras desde el repo origen

- **origin**: <https://github.com/hernan840308/HernandezLauncher>
- **upstream**: <https://github.com/hernan840308/H20Launcher>
- Baseline actual: ver `.upstream-sync`.
- Última revisión: 2026-11-29 (creación del proyecto, upstream `9085866`).

## Política

H20Launcher es un launcher de TV Android 7.1.2, con paquete `com.h20.tvlauncher` y una sola Activity.
Hernandez Launcher es un launcher de coche Android 15 con radio, Waze y OBD. No comparten código, así
que un merge automático no es seguro. El flujo es:

1. `./tools/sync-upstream.sh --check` lista commits nuevos.
2. Revisar el diff de cada commit.
3. Portar a mano solo lo que aporte y no choque con los cambios del usuario (por ejemplo: recarga de
   apps al instalar/desinstalar, foco más visible, gestión de memoria, robustez de iconos).
4. No portar nombres, paquetes, pantallas ni funciones exclusivas de TV.
5. `./tools/sync-upstream.sh --update-baseline` cuando esté revisado.

`--apply` existe para commits que solo toquen archivos compartidos (por ejemplo documentación o
herramientas); aborta ante cualquier conflicto y nunca hace `reset --hard`.

## Registro

| Fecha | Upstream | Qué se hizo |
|---|---|---|
| 2026-11-29 | `9085866` | Creación. Se reutilizan ideas de carga de apps, iconos, foco y bajo consumo; no se copia el código de TV. |
