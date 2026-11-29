#!/usr/bin/env bash
# Revisa/aplica versiones nuevas del LiteDash original sobre este fork.
# El fork desciende de v1.5.30, así que un merge normal conserva la historia.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
UPSTREAM_URL=${UPSTREAM_URL:-https://github.com/IrvingGuerra/litedash.git}
MODE=${1:---check}

if ! git remote get-url upstream >/dev/null 2>&1; then
    git remote add upstream "$UPSTREAM_URL"
fi
git fetch upstream --tags --prune --quiet
BASE=upstream/main
if ! git rev-parse --verify "$BASE" >/dev/null 2>&1; then BASE=upstream/master; fi

echo "Commits nuevos del original:"
git log --oneline --no-decorate "HEAD..$BASE" | head -50
if [ -z "$(git log --oneline "HEAD..$BASE")" ]; then
    echo "Sin novedades."
    exit 0
fi
if [ "$MODE" != "--apply" ]; then
    echo
    echo "Revisa los cambios de radio/OBD y ejecuta: $0 --apply"
    exit 0
fi

if ! git diff --quiet || ! git diff --cached --quiet; then
    echo "Hay cambios locales sin commit; no se hace merge."
    exit 2
fi
if ! git merge --no-commit --no-ff "$BASE"; then
    echo "CONFLICTO: merge abortado; porta a mano los cambios."
    git merge --abort || true
    exit 3
fi
git commit -m "Actualizar desde LiteDash upstream

Co-Authored-By: Claude Code <noreply@anthropic.com>"
echo "Merge limpio. Compila y revisa radio HCN/VLinker antes de publicar."
