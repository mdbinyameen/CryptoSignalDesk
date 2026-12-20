#!/usr/bin/env bash
# Build a test-signed APK with a conventional Android SDK and JDK.
# CI signing keys are intentionally ephemeral; do not use this for upgrades.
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
mapfile -t sources < <(find src "$work/generated" -name '*.java' -print)
javac -source 8 -target 8 -bootclasspath "$PLATFORM" -d "$work/classes" "${sources[@]}"
jar --create --file "$work/classes.jar" -C "$work/classes" .
"$BT/d8" --release --min-api 26 --lib "$PLATFORM" --output "$work/dex" "$work/classes.jar"
cp "$work/base.apk" "$work/unaligned.apk"
(cd "$work/dex"; zip -q "$work/unaligned.apk" classes*.dex)
"$BT/zipalign" -f 4 "$work/unaligned.apk" "$work/aligned.apk"
# A new key is generated on each run, never uploaded or persisted as an artifact.
export APK_TEST_PASSWORD="$(openssl rand -hex 24)"
keytool -genkeypair -keystore "$work/test.p12" -storetype PKCS12 \
  -storepass:env APK_TEST_PASSWORD -keypass:env APK_TEST_PASSWORD \
  -alias test -keyalg RSA -keysize 2048 -validity 3650 -dname "CN=Crypto Signal Desk Test Build"
"$BT/apksigner" sign --ks "$work/test.p12" --ks-key-alias test \
  --ks-pass env:APK_TEST_PASSWORD --out build/Crypto-Signal-Desk.apk "$work/aligned.apk"
"$BT/apksigner" verify --verbose build/Crypto-Signal-Desk.apk
"$BT/aapt2" dump badging build/Crypto-Signal-Desk.apk | grep -E '^(package:|sdkVersion:|targetSdkVersion:|uses-permission:|launchable-activity:)'
sha256sum build/Crypto-Signal-Desk.apk > build/Crypto-Signal-Desk.apk.sha256
