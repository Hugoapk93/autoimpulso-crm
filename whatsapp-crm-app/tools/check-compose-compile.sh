#!/usr/bin/env bash
# check-compose-compile.sh — Verifica que TODOS los .kt del proyecto
# (incluidos MainActivity.kt y AppScreens.kt, que tools/run-tests.sh
# excluye porque necesitan Compose) compilan con el compilador REAL de
# Compose (kotlin 1.7.20 + compose-compiler 1.3.2) contra las clases
# REALES de Compose (BOM 2022.12.00, bajadas de Google Maven con curl y
# extraídas de sus AAR) y de Firebase.
#
# Solo compila (kotlinc en proceso, sin daemon): NO produce dex ni APK.
# La APK con Firebase + Compose solo sale de GitHub Actions (ver NOTAS.md).
# Uso: tools/check-compose-compile.sh
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${ANDROID_HOME:-$HOME/workspace/android-sdk}"
JAVA_HOME_DIR="${JAVA_HOME:-$HOME/workspace/android-sdk/jdk-11}"
export JAVA_HOME="$JAVA_HOME_DIR"
export PATH="$JAVA_HOME_DIR/bin:$PATH"
JAVA="$JAVA_HOME_DIR/bin/java"
AAPT2="$SDK/build-tools/33.0.0/aapt2"
ANDROID_JAR="$SDK/platforms/android-33/android.jar"

DEPS_DIR="${WACRM_DEPS:-$HOME/.cache/wacrm-deps}"
COMPOSE_DIR="$DEPS_DIR/compose"
WORK="$PROJECT_DIR/app/build/compose-compile-check"

echo "== dependencias Compose (caché $COMPOSE_DIR)"
python3 "$PROJECT_DIR/tools/download-compose-deps.py"

echo "== dependencias Firebase (caché $DEPS_DIR)"
mkdir -p "$DEPS_DIR"
dl() {
  if [ ! -s "$DEPS_DIR/$1" ]; then
    echo "descargando $1 ..."
    curl -sSfL -o "$DEPS_DIR/$1" "$2"
  fi
}
dl kotlin-compiler-embeddable-1.7.20.jar "https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-compiler-embeddable/1.7.20/kotlin-compiler-embeddable-1.7.20.jar"
dl kotlin-stdlib-1.7.20.jar "https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/1.7.20/kotlin-stdlib-1.7.20.jar"
dl kotlin-reflect-1.7.20.jar "https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-reflect/1.7.20/kotlin-reflect-1.7.20.jar"
dl trove4j-1.0.20200330.jar "https://repo1.maven.org/maven2/org/jetbrains/intellij/deps/trove4j/1.0.20200330/trove4j-1.0.20200330.jar"
dl annotations-13.0.jar "https://repo1.maven.org/maven2/org/jetbrains/annotations/13.0/annotations-13.0.jar"
dl core-3.5.2.jar "https://repo1.maven.org/maven2/com/google/zxing/core/3.5.2/core-3.5.2.jar"
dl_aar() { # dl_aar <grupo-con-guiones> <artefacto> <version> <jar-destino>
  local aar="$DEPS_DIR/$2-$3.aar"
  if [ ! -s "$aar" ]; then
    echo "descargando $2-$3.aar ..."
    curl -sSfL -o "$aar" "https://dl.google.com/dl/android/maven2/$1/$2/$3/$2-$3.aar"
  fi
  if [ ! -s "$DEPS_DIR/$4" ]; then
    unzip -o -q "$aar" classes.jar -d "$DEPS_DIR/aar-$2-$3"
    mv "$DEPS_DIR/aar-$2-$3/classes.jar" "$DEPS_DIR/$4"
  fi
}
dl_aar com/google/firebase firebase-messaging 24.1.2 firebase-messaging.jar
dl_aar com/google/firebase firebase-common 21.0.0 firebase-common.jar
dl_aar com/google/android/gms play-services-tasks 18.1.0 play-services-tasks.jar
dl_aar com/google/android/gms play-services-basement 18.3.0 play-services-basement.jar
FIREBASE_CP="$DEPS_DIR/firebase-messaging.jar:$DEPS_DIR/firebase-common.jar:$DEPS_DIR/play-services-tasks.jar:$DEPS_DIR/play-services-basement.jar"
KOTLINC_CP="$DEPS_DIR/kotlin-compiler-embeddable-1.7.20.jar:$DEPS_DIR/kotlin-stdlib-1.7.20.jar:$DEPS_DIR/kotlin-reflect-1.7.20.jar:$DEPS_DIR/trove4j-1.0.20200330.jar:$DEPS_DIR/annotations-13.0.jar"

COMPOSE_PLUGIN="$COMPOSE_DIR/compiler-1.3.2.jar"
test -s "$COMPOSE_PLUGIN" || { echo "Falta el plugin del compilador Compose: $COMPOSE_PLUGIN"; exit 1; }
# Classpath solo con los jars del MANIFEST (nunca un glob: un jar viejo de
# una versión que ya no resolvió chocaría con la buena). Se excluyen el
# plugin del compilador y kotlin-stdlib (se usa el 1.7.20 local).
COMPOSE_CP="$(awk -F' -> ' '{print $2}' "$COMPOSE_DIR/MANIFEST.txt" | grep -v 'compiler-1.3.2.jar' | grep -v '^kotlin-stdlib' | sed "s|^|$COMPOSE_DIR/|" | paste -sd: -)"

echo "== aapt2: R.java (recursos + manifiesto v2.1.0)"
rm -rf "$WORK"
mkdir -p "$WORK/gen" "$WORK/classes"
"$AAPT2" compile --dir "$PROJECT_DIR/app/src/main/res" -o "$WORK/compiled.zip"
"$AAPT2" link -o "$WORK/app-unaligned.apk" \
  --manifest "$PROJECT_DIR/app/src/main/AndroidManifest.xml" \
  -I "$ANDROID_JAR" \
  --java "$WORK/gen" \
  --min-sdk-version 24 --target-sdk-version 30 \
  --version-code 6 --version-name 2.1.0 \
  "$WORK/compiled.zip"
find "$WORK/gen" -name 'R.java'

echo "== kotlinc + plugin Compose: todos los .kt + R.java"
# shellcheck disable=SC2207
SRCS=($(find "$PROJECT_DIR/app/src/main/java" -name '*.kt' | sort))
R_JAVA="$(find "$WORK/gen" -name 'R.java')"
"$JAVA" -Xmx1024m -cp "$KOTLINC_CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -jvm-target 1.8 -no-stdlib \
  -Xplugin="$COMPOSE_PLUGIN" \
  -cp "$ANDROID_JAR:$DEPS_DIR/core-3.5.2.jar:$DEPS_DIR/kotlin-stdlib-1.7.20.jar:$DEPS_DIR/json-20230618.jar:$FIREBASE_CP:$COMPOSE_CP" \
  -d "$WORK/classes" \
  "${SRCS[@]}" "$R_JAVA"

echo
echo "OK: todos los .kt (incluido Compose) compilan (sin APK, solo chequeo)."
