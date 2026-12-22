#!/bin/bash
# Construieste AygoDashboard.apk doar cu Java 8, Python si uneltele locale (fara Android Studio).
# aapt2, r8, ecj, apksig si cheia sunt cele din ../radio-vintage/unelte
set -e
export MSYS_NO_PATHCONV=1 MSYS2_ARG_CONV_EXCL="*"
cd "$(dirname "$0")"
U=../radio-vintage/unelte; K=unelte/kotlinc/lib
J="/c/Program Files/Java/jre1.8.0_511/bin/java"; RT="C:/Program Files/Java/jre1.8.0_511/lib/rt.jar"
A=$U/android-all-8.1.0-robolectric-4611349.jar; STD=$K/kotlin-stdlib.jar
rm -rf build/gen build/cls build/dex build/uns; mkdir -p build/gen build/cls build/dex build/uns
$U/aapt2.exe compile --dir app/src/main/res -o build/app.zip
$U/aapt2.exe compile --dir core-audio/src/main/res -o build/audio.zip
$U/aapt2.exe link -I $A --manifest app/src/main/AndroidManifest.xml -A core-audio/src/main/assets --java build/gen --extra-packages ro.radiovintage --auto-add-overlay -o build/a.apk build/audio.zip build/app.zip
SURSE="core-obd/src/main/java core-data/src/main/java core-audio/src/main/java feature-analytics/src/main/java app/src/main/java"
"$J" -Xmx2g -cp $K/kotlin-compiler.jar org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -nowarn -no-reflect -no-jdk -no-stdlib -jvm-target 1.8 -cp "$A;$RT;$STD" -d build/cls $SURSE build/gen
"$J" -jar $U/ecj-4.6.1.jar -1.8 -encoding UTF-8 -nowarn -proc:none -bootclasspath "$A;$RT" -cp "build/cls;$STD" -d build/cls core-audio/src/main/java build/gen
"$J" -jar $U/ecj-4.6.1.jar -1.8 -nowarn -proc:none -cp $U/apksig-4.2.2.jar -d build/uns $U/Semneaza.java
python -I -c "
import zipfile,os
z=zipfile.ZipFile('build/cls.jar','w')
for d,_,f in os.walk('build/cls'):
    for x in f:
        if x.endswith('.class'): p=os.path.join(d,x); z.write(p,os.path.relpath(p,'build/cls'))
z.close()"
"$J" -Xmx2g -cp $U/r8-3.3.75.jar com.android.tools.r8.R8 --release --lib $A --lib "$RT" --min-api 27 --pg-conf unelte/pastreaza.pro --output build/dex build/cls.jar $STD 2>&1 | grep -vE "^(Warning|Info|  |$)" | head -20 || true
python -I -c "import zipfile;z=zipfile.ZipFile('build/a.apk','a',zipfile.ZIP_DEFLATED);z.write('build/dex/classes.dex','classes.dex');z.close()"
"$J" -cp "$U/apksig-4.2.2.jar;build/uns" Semneaza $U/cheie.jks build/a.apk AygoDashboard.apk
ls -l AygoDashboard.apk build/dex/classes.dex
