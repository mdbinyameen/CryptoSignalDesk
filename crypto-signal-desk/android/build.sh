#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK="${SDK:-../android-sdk-lite}"
BT="${BT:-$SDK/android-15}"
PLATFORM="${PLATFORM:-$SDK/android-35/android.jar}"
ECJ="${ECJ:-$SDK/ecj.jar}"
SIGN_DIR="${SIGN_DIR:-.signing}"
mkdir -p build/generated build/classes build/dex build/tests
"$BT/aapt2" compile --dir res -o build/resources.zip
"$BT/aapt2" link -I "$PLATFORM" --manifest AndroidManifest.xml --java build/generated -o build/base.apk build/resources.zip
mapfile -t sources < <(find src build/generated -name '*.java' -print)
java -jar "$ECJ" -1.8 -proc:none -bootclasspath "$PLATFORM:$BT/core-lambda-stubs.jar" -d build/classes "${sources[@]}"
jarbin="$(command -v jar || true)"
if [[ -n "$jarbin" ]]; then "$jarbin" cf build/classes.jar -C build/classes .; else (cd build/classes; zip -qr ../classes.jar .); fi
"$BT/d8" --release --min-api 26 --lib "$PLATFORM" --output build/dex build/classes.jar
cp build/base.apk build/unaligned.apk
(cd build/dex; zip -q -u ../unaligned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/unaligned.apk build/aligned.apk
if [[ ! -f "$SIGN_DIR/widget.p12" ]]; then
  (umask 077; mkdir -p "$SIGN_DIR"; openssl rand -hex 24 > "$SIGN_DIR/password"; keytool -genkeypair -keystore "$SIGN_DIR/widget.p12" -storetype PKCS12 -storepass:file "$SIGN_DIR/password" -alias cryptodesk -keyalg RSA -keysize 2048 -validity 7300 -dname "CN=Crypto Signal Desk Personal Build")
fi
"$BT/apksigner" sign --ks "$SIGN_DIR/widget.p12" --ks-pass "file:$SIGN_DIR/password" --out build/Crypto-Signal-Desk.apk build/aligned.apk
"$BT/apksigner" verify --verbose build/Crypto-Signal-Desk.apk
"$BT/aapt2" dump badging build/Crypto-Signal-Desk.apk | grep -E '^(package:|sdkVersion:|targetSdkVersion:|uses-permission:|launchable-activity:)'
