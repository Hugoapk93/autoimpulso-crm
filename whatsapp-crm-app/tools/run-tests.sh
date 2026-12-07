#!/usr/bin/env bash
# run-tests.sh — Compila y corre las pruebas unitarias SIN Gradle:
# kotlinc en proceso + JUnitCore. Equivale a ./gradlew testDebugUnitTest.
#
# Las pruebas de socket (HttpTransportSocketTest) se saltan solas con
# Assume cuando el loopback TCP está bloqueado (como en esta VM).
# Uso: tools/run-tests.sh
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${ANDROID_HOME:-$HOME/workspace/android-sdk}"
JAVA_HOME_DIR="${JAVA_HOME:-$HOME/workspace/android-sdk/jdk-11}"
export JAVA_HOME="$JAVA_HOME_DIR"
JAVA="$JAVA_HOME_DIR/bin/java"
ANDROID_JAR="$SDK/platforms/android-30/android-11/android.jar"

DEPS_DIR="${WACRM_DEPS:-$HOME/.cache/wacrm-deps}"
WORK="$PROJECT_DIR/app/build/manual-tests"

echo "== dependencias de pruebas"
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
dl junit-4.13.2.jar "https://repo1.maven.org/maven2/junit/junit/4.13.2/junit-4.13.2.jar"
dl hamcrest-core-1.3.jar "https://repo1.maven.org/maven2/org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar"
dl json-20230618.jar "https://repo1.maven.org/maven2/org/json/json/20230618/json-20230618.jar"
# Firebase (solo para compilar MyFirebaseMessagingService / FcmTokenProvider):
# se baja el AAR y se extrae su classes.jar. No se produce APK con esto;
# la APK con Firebase sale de GitHub Actions (ver NOTAS.md).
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

echo "== compilar fuentes de la app (sin MainActivity, AppScreens, ChatCamera, CrmTheme, BottomBarIcons ni WaIcons: necesitan Compose; los cubre tools/check-compose-compile.sh; sin el servicio/receptor FCM: necesitan R + runtime Android; los cubre check-compose-compile.sh)"
rm -rf "$WORK"
mkdir -p "$WORK/main-classes" "$WORK/test-classes"
# shellcheck disable=SC2207
MAIN_SRCS=($(find "$PROJECT_DIR/app/src/main/java" -name '*.kt' ! -name 'MainActivity.kt' ! -name 'AppScreens.kt' ! -name 'ChatCamera.kt' ! -name 'CrmTheme.kt' ! -name 'BottomBarIcons.kt' ! -name 'WaIcons.kt' ! -name 'MyFirebaseMessagingService.kt' ! -name 'FilterActionReceiver.kt' | sort))
"$JAVA" -Xmx768m -cp "$KOTLINC_CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -jvm-target 1.8 -no-stdlib \
  -cp "$ANDROID_JAR:$DEPS_DIR/core-3.5.2.jar:$DEPS_DIR/kotlin-stdlib-1.7.20.jar:$FIREBASE_CP" \
  -d "$WORK/main-classes" \
  "${MAIN_SRCS[@]}"

echo "== compilar pruebas"
# shellcheck disable=SC2207
TEST_SRCS=($(find "$PROJECT_DIR/app/src/test/java" -name '*.kt' | sort))
TEST_CP="$WORK/main-classes:$DEPS_DIR/json-20230618.jar:$ANDROID_JAR:$DEPS_DIR/core-3.5.2.jar:$DEPS_DIR/kotlin-stdlib-1.7.20.jar:$DEPS_DIR/junit-4.13.2.jar:$DEPS_DIR/hamcrest-core-1.3.jar"
"$JAVA" -Xmx768m -cp "$KOTLINC_CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -jvm-target 1.8 -no-stdlib \
  -cp "$TEST_CP" \
  -d "$WORK/test-classes" \
  "${TEST_SRCS[@]}"

echo "== correr JUnit"
# org.json REAL antes que android.jar (que solo trae stubs que lanzan).
RUN_CP="$WORK/test-classes:$WORK/main-classes:$DEPS_DIR/json-20230618.jar:$DEPS_DIR/junit-4.13.2.jar:$DEPS_DIR/hamcrest-core-1.3.jar:$DEPS_DIR/kotlin-stdlib-1.7.20.jar:$DEPS_DIR/core-3.5.2.jar:$ANDROID_JAR"
# shellcheck disable=SC2207
CLASSES=($(cd "$WORK/test-classes" && find . -name '*Test.class' | sed 's|^\./||; s|/|.|g; s|\.class$||' | grep -v '\$' | sort))
echo "clases de prueba: ${CLASSES[*]}"
"$JAVA" -cp "$RUN_CP" org.junit.runner.JUnitCore "${CLASSES[@]}"
