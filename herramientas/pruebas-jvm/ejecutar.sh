#!/bin/bash
# Ejecuta las pruebas de los módulos Kotlin puros (model, vcard, mmspdu) SIN Android SDK,
# usando el compilador de Kotlin que trae Gradle. Útil en entornos sin acceso a Google Maven.
# Uso: herramientas/pruebas-jvm/ejecutar.sh   (desde la raíz del proyecto)
# Requiere: Java 17+ y Gradle 8.x instalado en /opt/gradle-*/lib (ajusta L si está en otra ruta).
set -e
R=$(cd "$(dirname "$0")/../.." && pwd)
L=$(ls -d /opt/gradle-*/lib | head -1)
K=$(ls $L/kotlin-compiler-embeddable-*.jar); S=$(ls $L/kotlin-stdlib-[0-9]*.jar)
CP=$K:$S:$(ls $L/kotlin-reflect-*.jar):$(ls $L/trove4j-*.jar):$(ls $L/kotlin-script-runtime-*.jar):$(ls $L/kotlin-daemon-embeddable-*.jar):$(ls $L/kotlinx-coroutines-core-jvm-*.jar):$(ls $L/annotations-*.jar | head -1)
OUT=$(mktemp -d)
java -cp $CP org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -nowarn -no-stdlib -cp $S -d $OUT \
  $R/core/model/src $R/core/vcard/src $R/core/mmspdu/src $R/herramientas/pruebas-jvm/Junit.kt $R/herramientas/pruebas-jvm/Runner.kt
java -Dfile.encoding=UTF-8 -cp $OUT:$S:$(ls $L/kotlin-reflect-*.jar) RunnerKt \
  app.vinculo.core.model.ContactSearchTest app.vinculo.core.model.DuplicateFinderTest app.vinculo.core.model.BackupCryptoTest \
  app.vinculo.core.vcard.VCardTest app.vinculo.core.mmspdu.PduTest
