#!/bin/sh
# Сборка без Gradle: javac -> d8 -> aapt2 -> zipalign -> apksigner (отладочный ключ).
set -e
cd "$(dirname "$0")"
SDK=$HOME/Android/Sdk
BT=$SDK/build-tools/36.0.0
JAR=$SDK/platforms/android-36/android.jar
JAVA_HOME=/usr/lib/jvm/java-21-openjdk
rm -rf out && mkdir -p out/classes out/dex
$JAVA_HOME/bin/javac -source 8 -target 8 -encoding UTF-8 -Xlint:-options -bootclasspath "$JAR:$BT/core-lambda-stubs.jar" -cp libs/xposed-api-82.jar \
  -d out/classes $(find src -name '*.java')
$BT/d8 --min-api 34 --lib "$JAR" --classpath libs/xposed-api-82.jar --output out/dex $(find out/classes -name '*.class')
$BT/aapt2 compile --dir res -o out/res.zip
$BT/aapt2 link -I "$JAR" --manifest AndroidManifest.xml -A assets -o out/unsigned.apk out/res.zip
(cd out/dex && zip -q ../unsigned.apk classes.dex)
$BT/zipalign -f -p 4 out/unsigned.apk out/aligned.apk
$BT/apksigner sign --ks $HOME/.android/debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out out/larp-oneplus.apk out/aligned.apk
echo "OK out/larp-oneplus.apk $(stat -c %s out/larp-oneplus.apk)"
