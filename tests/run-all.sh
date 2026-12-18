#!/usr/bin/env bash
# run-all.sh — Corre toda la verificacion del lote v2.5.8 sin Gradle:
#   1. tests/verificar-recursos.sh (aapt2 + referencias + archivos v1)
#   2. tools/run-tests.sh (suite unitaria Kotlin)
#   3. tools/check-compose-compile.sh (compilacion Compose real)
# Uso: tests/run-all.sh
set -u
LOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
APP="$LOT_DIR/whatsapp-crm-app"
bash "$LOT_DIR/tests/verificar-recursos.sh" "$APP" || exit 1
(cd "$APP" && bash tools/run-tests.sh) || exit 1
(cd "$APP" && bash tools/check-compose-compile.sh) || exit 1
echo "RUN-ALL v2.5.8: TODO OK"
