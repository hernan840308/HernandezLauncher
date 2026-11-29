#!/usr/bin/env bash
# Pruebas de escritorio de la lógica pura (sin Android).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
OUT="$ROOT/build-test"
rm -rf "$OUT"
mkdir -p "$OUT/classes"
javac -source 8 -target 8 -Xlint:-options -d "$OUT/classes" \
    "$ROOT/src/com/hernandez/carlauncher/RadioMeta.java" \
    "$ROOT/src/com/hernandez/carlauncher/Elm327.java" \
    "$ROOT/src/com/hernandez/carlauncher/WazeMeta.java" \
    "$ROOT/tests/LogicTest.java"
java -cp "$OUT/classes" LogicTest
