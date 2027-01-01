#!/usr/bin/env bash
# Builds NotionTick.apk with the Android SDK tools directly: no Gradle, no Android Studio.
#
# Needs: a JDK (11 or newer), python3, and two folders of the Android SDK:
#   $ANDROID_HOME/bt/<anything>/      build-tools (aapt2, d8, zipalign, apksigner)
#   $ANDROID_HOME/plat/<anything>/    a platform with android.jar
#
# Signing is optional and comes from the environment, so no key ever sits in this repo:
#   KEYSTORE=/path/to/key.jks KS_PASS=... KEY_ALIAS=... KEY_PASS=... ./build.sh
set -euo pipefail

cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/tmp/sdk}}"
BT="$(ls -d "$SDK"/bt/*/ 2>/dev/null | head -1 || true)"
if [ -z "$BT" ]; then BT="$(ls -d "$SDK"/build-tools/*/ 2>/dev/null | head -1 || true)"; fi
PLATFORM="$(find "$SDK/plat" "$SDK/platforms" -name android.jar 2>/dev/null | head -1 || true)"

if [ -z "$BT" ] || [ -z "$PLATFORM" ]; then
  echo "Android SDK not found under $SDK. Need build-tools and a platform android.jar." >&2
  exit 1
fi

VERSION_NAME="${VERSION_NAME:-1.0.0}"
VERSION_CODE="${VERSION_CODE:-1}"
APK_NAME="${APK_NAME:-NotionTick.apk}"
BUILD=build
OUT=out

rm -rf "$BUILD" "$OUT"
mkdir -p "$BUILD/gen" "$BUILD/obj" "$BUILD/dex" "$OUT"

echo "build-tools: $BT"
echo "platform:    $PLATFORM"

"$BT/aapt2" compile --dir app/res -o "$BUILD/res.zip"

"$BT/aapt2" link \
  -o "$BUILD/base.apk" \
  -I "$PLATFORM" \
  --manifest app/AndroidManifest.xml \
  --java "$BUILD/gen" \
  --min-sdk-version 24 \
  --target-sdk-version 35 \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME" \
  "$BUILD/res.zip"

find app/src "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
javac -source 1.8 -target 1.8 -nowarn \
  -bootclasspath "$PLATFORM" \
  -d "$BUILD/obj" \
  @"$BUILD/sources.txt"

find "$BUILD/obj" -name '*.class' > "$BUILD/classes.txt"
"$BT/d8" --release --min-api 24 --lib "$PLATFORM" --output "$BUILD/dex" @"$BUILD/classes.txt"

python3 - "$BUILD/base.apk" "$BUILD/dex/classes.dex" <<'PY'
import sys, zipfile
apk, dex = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, "a", zipfile.ZIP_DEFLATED) as z:
    z.write(dex, "classes.dex")
PY

"$BT/zipalign" -f 4 "$BUILD/base.apk" "$BUILD/aligned.apk"

if [ -n "${KEYSTORE:-}" ] && [ -f "${KEYSTORE}" ]; then
  "$BT/apksigner" sign \
    --ks "$KEYSTORE" \
    --ks-pass "pass:${KS_PASS:-}" \
    --ks-key-alias "${KEY_ALIAS:-notiontick}" \
    --key-pass "pass:${KEY_PASS:-${KS_PASS:-}}" \
    --out "$OUT/$APK_NAME" \
    "$BUILD/aligned.apk"
  "$BT/apksigner" verify --print-certs "$OUT/$APK_NAME" | head -6
  echo "signed: $OUT/$APK_NAME"
else
  cp "$BUILD/aligned.apk" "$OUT/NotionTick-unsigned.apk"
  echo "No KEYSTORE set, so this APK is unsigned and will not install. Set KEYSTORE to sign it."
  echo "built: $OUT/NotionTick-unsigned.apk"
fi
