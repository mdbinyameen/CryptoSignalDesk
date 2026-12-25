#!/usr/bin/env bash
# Build a signed APK with a conventional Android SDK and JDK.
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
: "${SDK:?Set ANDROID_SDK_ROOT or ANDROID_HOME}"
BT="${BT:-$SDK/build-tools/35.0.0}"
PLATFORM="${PLATFORM:-$SDK/platforms/android-35/android.jar}"
[[ -f "$PLATFORM" ]] || { echo "Missing Android platform 35" >&2; exit 1; }
for tool in aapt2 d8 zipalign apksigner; do
  [[ -x "$BT/$tool" ]] || { echo "Missing build tool: $BT/$tool" >&2; exit 1; }
done
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
mkdir -p build "$work"/{generated,classes,dex}
"$BT/aapt2" compile --dir res -o "$work/resources.zip"
"$BT/aapt2" link -I "$PLATFORM" --manifest AndroidManifest.xml --java "$work/generated" -o "$work/base.apk" "$work/resources.zip"
find src "$work/generated" -name '*.java' -print > "$work/sources"
javac --release 8 -encoding UTF-8 -classpath "$PLATFORM" -d "$work/classes" "@$work/sources"
jar --create --file "$work/classes.jar" -C "$work/classes" .
"$BT/d8" --release --min-api 26 --lib "$PLATFORM" --output "$work/dex" "$work/classes.jar"
cp "$work/base.apk" "$work/unaligned.apk"
(cd "$work/dex"; zip -q "$work/unaligned.apk" classes*.dex)
"$BT/zipalign" -f 4 "$work/unaligned.apk" "$work/aligned.apk"
# CI signs with a throwaway key. Local builds keep one so updates install over the old app and retain holdings.
SIGN_DIR="${SIGN_DIR:-.signing}"
[[ -z "${CI:-}" ]] || SIGN_DIR="$work/signing"
if [[ ! -f "$SIGN_DIR/widget.p12" ]]; then
  (umask 077; mkdir -p "$SIGN_DIR"; openssl rand -hex 24 > "$SIGN_DIR/password"
   keytool -genkeypair -keystore "$SIGN_DIR/widget.p12" -storetype PKCS12 -storepass:file "$SIGN_DIR/password" \
     -alias cryptodesk -keyalg RSA -keysize 2048 -validity 7300 -dname "CN=Quant Signal Desk Personal Build")
fi
"$BT/apksigner" sign --ks "$SIGN_DIR/widget.p12" --ks-pass "file:$SIGN_DIR/password" \
  --out build/Quant-Signal-Desk.apk "$work/aligned.apk"
"$BT/apksigner" verify --verbose build/Quant-Signal-Desk.apk
"$BT/aapt2" dump badging build/Quant-Signal-Desk.apk | grep -E '^(package:|sdkVersion:|targetSdkVersion:|uses-permission:|launchable-activity:)'
sha256sum build/Quant-Signal-Desk.apk > build/Quant-Signal-Desk.apk.sha256
