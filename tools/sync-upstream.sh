#!/usr/bin/env bash
# Revisa/porta mejoras del repo origen (H20Launcher) sin pisar los cambios del
# launcher de coche. Por defecto solo informa; --apply intenta cherry-pick de
# commits que toquen únicamente archivos que también existen aquí.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

UPSTREAM_URL=${UPSTREAM_URL:-https://github.com/hernan840308/H20Launcher.git}
BASELINE_FILE="$ROOT/.upstream-sync"
MODE=${1:---check}

if ! git remote get-url upstream >/dev/null 2>&1; then
    git remote add upstream "$UPSTREAM_URL"
fi
git fetch upstream --prune --quiet

UPSTREAM_REF=upstream/main
if ! git rev-parse --verify "$UPSTREAM_REF" >/dev/null 2>&1; then
    UPSTREAM_REF=upstream/master
fi

if [ "$MODE" = "--update-baseline" ]; then
    git rev-parse "$UPSTREAM_REF" > "$BASELINE_FILE"
    echo "Baseline actualizado a $(cat "$BASELINE_FILE")"
    exit 0
fi

LAST=$(cat "$BASELINE_FILE" 2>/dev/null || true)
if [ -z "$LAST" ] || ! git rev-parse --verify "$LAST" >/dev/null 2>&1; then
    echo "No hay baseline en .upstream-sync. Se usa el commit actual del upstream:"
    LAST=$(git rev-parse "$UPSTREAM_REF")
    echo "  $LAST"
fi

if [ "$LAST" = "$(git rev-parse "$UPSTREAM_REF")" ]; then
    echo "Sin novedades en $UPSTREAM_REF desde $LAST."
    exit 0
fi

echo "Commits nuevos en $UPSTREAM_REF:"
git log --reverse --oneline "$LAST".."$UPSTREAM_REF"

if [ "$MODE" != "--apply" ]; then
    echo
    echo "Revisa cada mejora y pórtala solo si no entra en conflicto con los"
    echo "cambios del launcher de coche. Después:"
    echo "  $0 --update-baseline"
    exit 0
fi

for SHA in $(git rev-list --reverse "$LAST".."$UPSTREAM_REF"); do
    FILES=$(git show --pretty=format: --name-only "$SHA" | sed '/^$/d')
    SHARED=true
    for f in $FILES; do
        if [ ! -e "$ROOT/$f" ]; then
            SHARED=false
            break
        fi
    done
    if [ "$SHARED" != true ]; then
        echo "MANUAL  $(git log -1 --format='%h %s' "$SHA")"
        echo "        archivos que no existen aquí:"
        for f in $FILES; do [ -e "$ROOT/$f" ] || echo "          $f"; done
        continue
    fi
    echo "PORT    $(git log -1 --format='%h %s' "$SHA")"
    if ! git cherry-pick --no-commit "$SHA" >/dev/null 2>&1; then
        echo "CONFLICTO: se aborta el cherry-pick; pórtalo a mano."
        git cherry-pick --abort >/dev/null 2>&1 || true
        exit 2
    fi
    git commit -m "$(git log -1 --format='%s' "$SHA")" \
        -m "Portado desde H20Launcher $(git rev-parse --short "$SHA")." >/dev/null
done

echo
echo "Si ya portaste todo lo pendiente, actualiza el baseline con:"
echo "  $0 --update-baseline"
