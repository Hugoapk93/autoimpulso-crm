#!/usr/bin/env bash
# build-apk.sh — YA NO COMPILA LA APK v2.0.0.
#
# Desde v1.1.0 la app lleva Firebase (FCM), que es un AAR con recursos y
# necesita Gradle (plugin google-services + google-services.json). En v2.0.0
# se suma Jetpack Compose, que también necesita Gradle. En esta VM Gradle
# no corre (el sandbox bloquea la red de la JVM) y el camino manual
# (aapt2+kotlinc+d8) no puede meter un AAR con recursos. La APK sale de
# GitHub Actions: .github/workflows/build_whatsapp_crm.yml en el repo
# Hugoapk93/autoimpulso-crm. Ver NOTAS.md.
#
# Este script queda solo como referencia histórica; falla a propósito para
# no producir una APK sin Firebase ni Compose que parecería la v2.0.0 y no
# avisaría.
echo "ERROR: la APK v2.0.0 con Firebase y Compose no se compila aquí." >&2
echo "Compílala en GitHub Actions (workflow build_whatsapp_crm.yml)." >&2
exit 1
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${ANDROID_HOME:-$HOME/workspace/android-sdk}"
JAVA_HOME_DIR="${JAVA_HOME:-$HOME/workspace/android-sdk/jdk-11}"
export JAVA_HOME="$JAVA_HOME_DIR"
export PATH="$JAVA_HOME_DIR/bin:$PATH"
JAVA="$JAVA_HOME_DIR/bin/java"
KEYTOOL="$JAVA_HOME_DIR/bin/keytool"
# OJO: en este SDK los build-tools 30.0.3 traen los binarios un nivel
# más adentro (build-tools/30.0.3/android-11/), igual que la plataforma.
AAPT2="$SDK/build-tools/30.0.3/android-11/aapt2"
D8="$SDK/build-tools/30.0.3/android-11/d8"
ZIPALIGN="$SDK/build-tools/30.0.3/android-11/zipalign"
APKSIGNER="$SDK/build-tools/30.0.3/android-11/apksigner"
ANDROID_JAR="$SDK/platforms/android-30/android-11/android.jar"

DEPS_DIR="${WACRM_DEPS:-$HOME/.cache/wacrm-deps}"
WORK="$PROJECT_DIR/app/build/manual"
OUT_APK="$PROJECT_DIR/app/build/outputs/apk/debug/app-debug.apk"

echo "== 1/8 dependencias (caché $DEPS_DIR)"
mkdir -p "$DEPS_DIR"
dl() { # dl <archivo> <url>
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
KOTLINC_CP="$DEPS_DIR/kotlin-compiler-embeddable-1.7.20.jar:$DEPS_DIR/kotlin-stdlib-1.7.20.jar:$DEPS_DIR/kotlin-reflect-1.7.20.jar:$DEPS_DIR/trove4j-1.0.20200330.jar:$DEPS_DIR/annotations-13.0.jar"
APP_CP="$ANDROID_JAR:$DEPS_DIR/core-3.5.2.jar:$DEPS_DIR/kotlin-stdlib-1.7.20.jar"

echo "== 2/8 limpieza"
rm -rf "$WORK" "$OUT_APK"
mkdir -p "$WORK/gen" "$WORK/classes" "$WORK/dex" "$(dirname "$OUT_APK")"

echo "== 3/8 aapt2 compile (recursos)"
"$AAPT2" compile --dir "$PROJECT_DIR/app/src/main/res" -o "$WORK/compiled.zip"

echo "== 4/8 aapt2 link (APK sin dex + R.java)"
"$AAPT2" link -o "$WORK/app-unaligned.apk" \
  --manifest "$PROJECT_DIR/app/src/main/AndroidManifest.xml" \
  -I "$ANDROID_JAR" \
  --java "$WORK/gen" \
  --min-sdk-version 24 --target-sdk-version 30 \
  --version-code 5 --version-name 2.0.0 \
  "$WORK/compiled.zip"
find "$WORK/gen" -name 'R.java'

echo "== 5/8 kotlinc en proceso (sin daemon)"
# shellcheck disable=SC2207
SRCS=($(find "$PROJECT_DIR/app/src/main/java" -name '*.kt' | sort))
R_JAVA="$(find "$WORK/gen" -name 'R.java')"
"$JAVA" -Xmx768m -cp "$KOTLINC_CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -jvm-target 1.8 -no-stdlib \
  -cp "$APP_CP:$WORK/classes" \
  -d "$WORK/classes" \
  "${SRCS[@]}" "$R_JAVA"

echo "== 6/8 d8 (dex)"
"$JAVA_HOME_DIR/bin/jar" --create --file "$WORK/classes.jar" -C "$WORK/classes" .
"$D8" --lib "$ANDROID_JAR" --output "$WORK/dex" \
  "$WORK/classes.jar" "$DEPS_DIR/kotlin-stdlib-1.7.20.jar" "$DEPS_DIR/core-3.5.2.jar"
ls -la "$WORK/dex"

echo "== 7/8 empaquetar dex + zipalign"
python3 - "$WORK/app-unaligned.apk" "$WORK/dex/classes.dex" <<'EOF'
import sys, zipfile
apk, dex = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, 'a', zipfile.ZIP_DEFLATED) as z:
    z.write(dex, 'classes.dex')
print('classes.dex añadido')
EOF
"$ZIPALIGN" -f 4 "$WORK/app-unaligned.apk" "$WORK/app-aligned.apk"

echo "== 8/8 firmar (debug keystore)"
KS="$WORK/debug.keystore"
if [ ! -f "$KS" ]; then
  "$KEYTOOL" -genkeypair -keystore "$KS" -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" -noprompt
fi
"$APKSIGNER" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --out "$OUT_APK" "$WORK/app-aligned.apk"
"$APKSIGNER" verify --verbose "$OUT_APK"

echo
echo "APK: $OUT_APK"
ls -la "$OUT_APK"
"$AAPT2" dump badging "$OUT_APK" | grep -E "package:|uses-permission:|sdkVersion|targetSdkVersion" | head -12
