#!/bin/bash
# Testele modulului core-obd, pe calculator. Legaturi.kt foloseste Android, de aceea android-all e in classpath.
set -e
export MSYS_NO_PATHCONV=1 MSYS2_ARG_CONV_EXCL="*"
cd "$(dirname "$0")"
K=unelte/kotlinc/lib; A=../radio-vintage/unelte/android-all-8.1.0-robolectric-4611349.jar
J="/c/Program Files/Java/jre1.8.0_511/bin/java"
rm -rf build/teste; mkdir -p build/teste
"$J" -cp $K/kotlin-compiler.jar org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -nowarn -no-reflect -no-stdlib -jvm-target 1.8 -cp "$K/kotlin-stdlib.jar;$A" -d build/teste core-obd/src
"$J" -cp "build/teste;$K/kotlin-stdlib.jar" ro.aygo.obd.TesteKt
