#!/bin/sh
# Сборка без Gradle: javac -> d8 -> aapt2 -> zipalign -> apksigner (отладочный ключ).
set -e
cd "$(dirname "$0")"
SDK=$HOME/Android/Sdk
BT=$SDK/build-tools/36.0.0
JAR=$SDK/platforms/android-36/android.jar
JAVA_HOME=/usr/lib/jvm/java-21-openjdk
# API даёт сам LSPosed во время работы, в APK входят только service и interface.
API=libs/libxposed-api-102.0.0.jar
SVC="libs/libxposed-service-102.0.0.jar libs/libxposed-interface-102.0.0.jar"
rm -rf out && mkdir -p out/classes out/dex
$JAVA_HOME/bin/javac -source 8 -target 8 -encoding UTF-8 -Xlint:-options -bootclasspath "$JAR:$BT/core-lambda-stubs.jar" -cp "$API:$(echo $SVC | tr ' ' :)" \
  -d out/classes $(find src -name '*.java')
$BT/d8 --min-api 34 --lib "$JAR" --classpath $API --output out/dex $(find out/classes -name '*.class') $SVC
$BT/aapt2 compile --dir res -o out/res.zip
$BT/aapt2 link -I "$JAR" --manifest AndroidManifest.xml -o out/unsigned.apk out/res.zip
(cd out/dex && zip -q ../unsigned.apk classes.dex)
zip -q -r out/unsigned.apk META-INF/xposed
$BT/zipalign -f -p 4 out/unsigned.apk out/aligned.apk
$BT/apksigner sign --ks $HOME/.android/debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out out/larp-oneplus.apk out/aligned.apk
echo "OK out/larp-oneplus.apk $(stat -c %s out/larp-oneplus.apk)"
