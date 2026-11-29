#!/usr/bin/env bash
# Instala Hernandez Launcher en la unidad, lo fija como HOME y concede permisos.
set -euo pipefail

ADB=${ADB:-/opt/android-sdk/platform-tools/adb}
SERIAL=${1:-}
ROOT="$(cd "$(dirname "$0")" && pwd)"
APK="$ROOT/HernandezLauncher.apk"
PKG=com.hernandez.carlauncher
LISTENER="$PKG/$PKG.WazeNotificationService"

[ -f "$APK" ] || { echo "Falta $APK (ejecuta ./build.sh)"; exit 1; }

ADB_ARGS=()
if [ -n "$SERIAL" ]; then
    ADB_ARGS=(-s "$SERIAL")
    echo "[0/6] connect $SERIAL"
    "$ADB" connect "$SERIAL" >/dev/null 2>&1 || true
fi

run() {
    "$ADB" "${ADB_ARGS[@]}" "$@" || true
}

echo "[1/6] install"
"$ADB" "${ADB_ARGS[@]}" install -r "$APK"

echo "[2/6] permisos de ejecución"
run shell pm grant "$PKG" android.permission.BLUETOOTH_CONNECT
run shell pm grant "$PKG" android.permission.BLUETOOTH_SCAN
run shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
run shell pm grant "$PKG" hcn.permission.FM_PLUG_SERVICE
run shell appops set "$PKG" GET_USAGE_STATS allow

echo "[3/6] acceso a notificaciones"
# Android 13+ / 15
if ! run shell cmd notification allow_listener "$LISTENER" >/dev/null 2>&1; then
    CURRENT=$(run shell settings get secure enabled_notification_listeners | tr -d '\r')
    case "$CURRENT" in
        *"$LISTENER"*) : ;;
        *null*|"") run shell settings put secure enabled_notification_listeners "$LISTENER" ;;
        *) run shell settings put secure enabled_notification_listeners "$CURRENT:$LISTENER" ;;
    esac
fi

echo "[4/6] batería (evitar que mate el OBD en segundo plano)"
run shell dumpsys deviceidle whitelist "+$PKG" >/dev/null 2>&1
run shell cmd deviceidle whitelist "+$PKG" >/dev/null 2>&1

echo "[5/6] fijar HOME"
run shell cmd package set-home-activity --user 0 "$PKG/.MainActivity"
run shell cmd package set-home-activity "$PKG/.MainActivity"

echo "[6/6] abrir el launcher"
run shell am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null

echo "OK: Hernandez Launcher instalado."
echo "Si la radio nativa no responde: Ajustes → Radio → elegir la app y probar anterior/siguiente."
echo "Para capturas de demostración:"
echo "  adb shell am start -n $PKG/.MainActivity --ez demo true"
