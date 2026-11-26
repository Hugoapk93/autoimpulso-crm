#!/usr/bin/env bash
# check-fcm-compile.sh — Verifica que TODOS los .kt del proyecto (incluido
# MainActivity.kt, que tools/run-tests.sh excluye porque necesita R.java)
# compilan contra las clases REALES de Firebase (firebase-messaging,
# firebase-common, play-services-tasks/basement, bajados de Google Maven
# con curl y extraídos de su AAR).
#
# Solo compila (kotlinc en proceso, sin daemon): NO produce dex ni APK.
# La APK con Firebase solo sale de GitHub Actions (ver NOTAS.md).
# Uso: tools/check-fcm-compile.sh
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${ANDROID_HOME:-$HOME/workspace/android-sdk}"
JAVA_HOME_DIR="${JAVA_HOME:-$HOME/workspace/android-sdk/jdk-11}"
export JAVA_HOME="$JAVA_HOME_DIR"
export PATH="$JAVA_HOME_DIR/bin:$PATH"
JAVA="$JAVA_HOME_DIR/bin/java"
AAPT2="$SDK/build-tools/30.0.3/android-11/aapt2"
ANDROID_JAR="$SDK/platforms/android-30/android-11/android.jar"

DEPS_DIR="${WACRM_DEPS:-$HOME/.cache/wacrm-deps}"
WORK="$PROJECT_DIR/app/build/fcm-compile-check"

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
dl_aar() { # dl_aar <grupo> <artefacto> <version> <jar-destino>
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

echo "== aapt2: R.java (recursos + manifiesto v1.1.0)"
rm -rf "$WORK"
mkdir -p "$WORK/gen" "$WORK/classes"
"$AAPT2" compile --dir "$PROJECT_DIR/app/src/main/res" -o "$WORK/compiled.zip"
"$AAPT2" link -o "$WORK/app-unaligned.apk" \
  --manifest "$PROJECT_DIR/app/src/main/AndroidManifest.xml" \
  -I "$ANDROID_JAR" \
  --java "$WORK/gen" \
  --min-sdk-version 24 --target-sdk-version 30 \
  --version-code 4 --version-name 1.1.0 \
  "$WORK/compiled.zip"
find "$WORK/gen" -name 'R.java'

echo "== kotlinc: todos los .kt + R.java contra android.jar + Firebase"
# shellcheck disable=SC2207
SRCS=($(find "$PROJECT_DIR/app/src/main/java" -name '*.kt' | sort))
R_JAVA="$(find "$WORK/gen" -name 'R.java')"
"$JAVA" -Xmx768m -cp "$KOTLINC_CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -jvm-target 1.8 -no-stdlib \
  -cp "$ANDROID_JAR:$DEPS_DIR/core-3.5.2.jar:$DEPS_DIR/kotlin-stdlib-1.7.20.jar:$FIREBASE_CP" \
  -d "$WORK/classes" \
  "${SRCS[@]}" "$R_JAVA"

echo
echo "OK: todos los .kt compilan contra Firebase (sin APK, solo chequeo)."
