#!/bin/bash
# Builds out/metro.apk with the Android SDK tools alone (no Gradle, no downloads).
# ./build.sh release makes out/metro-release.apk, leaving out any SegoeUI-*.ttf of your own (not ours to share).
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"; BT="$SDK/build-tools/36.0.0"; JAR="$SDK/platforms/android-36/android.jar"
OUT=out/metro.apk; [ "${1:-}" = release ] && OUT=out/metro-release.apk
rm -rf out/tmp; mkdir -p out/tmp/{gen,classes,dex} keys
[ -f keys/metro.jks ] || keytool -genkeypair -keystore keys/metro.jks -storepass metro-local -alias metro -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=metro" 2>/dev/null
cp -R assets out/tmp/assets; [ "${1:-}" = release ] && rm -f out/tmp/assets/fonts/SegoeUI-*.ttf
"$BT/aapt2" compile --dir res -o out/tmp/res.zip
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml -A out/tmp/assets --java out/tmp/gen -o out/tmp/base.apk out/tmp/res.zip
javac -nowarn -Xlint:-options --release 11 -classpath "$JAR" -d out/tmp/classes $(find src out/tmp/gen -name '*.java')
"$BT/d8" --release --min-api 28 --lib "$JAR" --output out/tmp/dex $(find out/tmp/classes -name '*.class')
(cd out/tmp/dex && zip -q -j ../base.apk classes.dex)
"$BT/zipalign" -f 4 out/tmp/base.apk out/tmp/aligned.apk
"$BT/apksigner" sign --ks keys/metro.jks --ks-pass pass:metro-local --out $OUT out/tmp/aligned.apk
ls -lh $OUT
