#!/usr/bin/env bash
set -euo pipefail
sdk=${ANDROID_HOME:?Set ANDROID_HOME}
export PATH="$sdk/build-tools/35.0.0:$PATH"
jar="$sdk/platforms/android-35/android.jar"
mkdir -p build
out=$(mktemp -d build/tmp.XXXXXXXX)
trap 'rm -rf "$out"' EXIT
mkdir "$out/classes"
aapt2 compile --dir res -o "$out/res.zip"
aapt2 link -I "$jar" --manifest AndroidManifest.xml -o "$out/base.apk" "$out/res.zip"
javac --release 11 -cp "$jar" -d "$out/classes" src/*.java
d8 --min-api 29 --lib "$jar" --output "$out" "$out"/classes/io/github/agent5638/wormholeshare/*.class
zip -qj "$out/base.apk" "$out/classes.dex"
zipalign -f 4 "$out/base.apk" "$out/aligned.apk"
if [[ ! -f build/test.jks ]]; then
    keytool -genkeypair -keystore build/test.jks -storepass android -keypass android \
        -alias test -keyalg RSA -keysize 3072 -validity 3650 -dname "CN=Wormhole Share Test"
fi
apk=build/SendViaWormhole.apk
apksigner sign --ks build/test.jks --ks-pass pass:android --out "$apk" "$out/aligned.apk"
apksigner verify --verbose "$apk"
aapt dump badging "$apk" | head -n 10 || true
