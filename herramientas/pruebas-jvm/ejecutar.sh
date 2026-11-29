#!/bin/bash
# Ejecuta las pruebas de los módulos Kotlin puros (model, vcard, mmspdu) SIN Android SDK,
# usando el compilador de Kotlin que trae Gradle. Útil en entornos sin acceso a Google Maven.
# NO compila la app Android ni genera APK.
# Uso: herramientas/pruebas-jvm/ejecutar.sh   (desde cualquier carpeta)
# Requiere: Java 17+ y una distribución de Gradle 8.x con su carpeta lib/
#   (por defecto /opt/gradle-*/lib; se puede indicar otra con GRADLE_LIB=/ruta/a/gradle/lib).
# Descubre solas las clases *Test compiladas: no hace falta registrar pruebas nuevas aquí.
set -e
R=$(cd "$(dirname "$0")/../.." && pwd)
L=${GRADLE_LIB:-$(ls -d /opt/gradle-*/lib 2>/dev/null | head -1)}
if [ -z "$L" ] || [ ! -d "$L" ]; then
  echo "No se encontró la carpeta lib/ de Gradle. Indica GRADLE_LIB=/ruta/a/gradle/lib" >&2
  exit 2
fi
K=$(ls $L/kotlin-compiler-embeddable-*.jar); S=$(ls $L/kotlin-stdlib-[0-9]*.jar)
CP=$K:$S:$(ls $L/kotlin-reflect-*.jar):$(ls $L/trove4j-*.jar):$(ls $L/kotlin-script-runtime-*.jar):$(ls $L/kotlin-daemon-embeddable-*.jar):$(ls $L/kotlinx-coroutines-core-jvm-*.jar):$(ls $L/annotations-*.jar | head -1)
# libphonenumber (Apache 2.0): el JAR descargado por Gradle, o el indicado en LIBPHONENUMBER_JAR.
LPN=${LIBPHONENUMBER_JAR:-$(find ~/.gradle/caches/modules-2 -name 'libphonenumber-*.jar' ! -name '*sources*' 2>/dev/null | sort -V | tail -1)}
if [ -z "$LPN" ] || [ ! -f "$LPN" ]; then
  echo "Falta el JAR de libphonenumber. Indica LIBPHONENUMBER_JAR=/ruta/libphonenumber.jar" >&2
  exit 2
fi
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
echo "Compilador: $(basename $K) · Java: $(java -version 2>&1 | grep -v "^Picked up" | head -1)"
java -cp $CP org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -nowarn -no-stdlib -cp $S:$LPN -d $OUT \
  $R/core/model/src $R/core/vcard/src $R/core/mmspdu/src $R/herramientas/pruebas-jvm/Junit.kt $R/herramientas/pruebas-jvm/Runner.kt
CLASES=$(cd $OUT && find app -name '*Test.class' | sed 's#\.class$##; s#/#.#g' | sort)
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp $OUT:$S:$LPN:$(ls $L/kotlin-reflect-*.jar) RunnerKt $CLASES
