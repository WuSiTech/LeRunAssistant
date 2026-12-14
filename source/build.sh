#!/bin/bash
set -e
cd "$(dirname "$0")"

SDK=/root/workspace/sdk33/android-33-ext4/android.jar
BT=/usr/lib/android-sdk/build-tools/29.0.3
R8=/root/workspace/toolchain/r8.jar
OUT=/root/workspace/lerun

rm -rf build gen
mkdir -p build gen build/dex

echo "==> 1/6 aapt2 compile"
$BT/aapt2 compile --dir res -o build/res.zip

echo "==> 2/6 aapt2 link"
$BT/aapt2 link -o build/base.apk \
  -I "$SDK" \
  --manifest AndroidManifest.xml \
  -A assets \
  --java gen \
  --min-sdk-version 24 \
  --target-sdk-version 32 \
  --auto-add-overlay \
  build/res.zip

echo "==> 3/6 javac"
find java gen -name "*.java" > build/srcs.txt
javac -encoding UTF-8 -source 8 -target 8 -nowarn \
  -bootclasspath "$SDK" -classpath "$SDK:libs/shizuku.jar" \
  -d build/classes @build/srcs.txt

echo "==> 4/6 d8"
find build/classes -name "*.class" > build/classes.txt
java -cp "$R8" com.android.tools.r8.D8 --release --min-api 24 \
  --lib "$SDK" --output build/dex @build/classes.txt libs/shizuku.jar

echo "==> 5/6 package"
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q -X ../unsigned.apk classes.dex)

echo "==> 6/6 align + sign"
$BT/zipalign -f -p 4 build/unsigned.apk build/aligned.apk

if [ ! -f lerun.keystore ]; then
  keytool -genkeypair -v -keystore lerun.keystore -alias lerun \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "${LERUN_KS_PASS:-change_me}" -keypass "${LERUN_KS_PASS:-change_me}" \
    -dname "CN=LeRun, OU=Dev, O=LeRun, L=CN, ST=CN, C=CN" >/dev/null 2>&1
fi

$BT/apksigner sign --ks lerun.keystore --ks-pass env:LERUN_KS_PASS \
  --key-pass env:LERUN_KS_PASS --ks-key-alias lerun \
  --out LeRunAssistant.apk build/aligned.apk

$BT/apksigner verify --print-certs LeRunAssistant.apk | head -5
ls -la LeRunAssistant.apk
echo "DONE"
