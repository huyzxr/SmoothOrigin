#!/usr/bin/env bash
# Builds and signs SmoothOrigin-v<version>.apk with the SDK's own tools, no Gradle needed.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_SDK_ROOT:-/opt/antigem/android-sdk}"
TOOLS="$SDK/build-tools/36.0.0"
ANDROID="$SDK/platforms/android-36/android.jar"
# aapt2 from the distribution cannot read the resource table of newer platforms; nothing newer is needed here.
ANDROID_RES="$SDK/platforms/android-28/android.jar"
LIB="$ROOT/lib"
OUT="$ROOT/build/out"
# Keep this file: Android only installs an update that is signed with the same key.
KEYSTORE="$ROOT/build/module.keystore"
LIBXPOSED=102.0.0

manifest() { sed -n "s/.*android:$1=\"\([^\"]*\)\".*/\1/p" "$ROOT/AndroidManifest.xml" | head -1; }
VERSION="$(manifest versionName)"
CODE="$(manifest versionCode)"
grep -q "VERSION = $CODE;" "$ROOT/src/com/huyzxr/smoothorigin/Config.java" ||
  { echo "Config.VERSION is not $CODE" >&2; exit 1; }

fetch() {
  local jar="$LIB/libxposed-$1-102.jar" aar="$LIB/$1-$LIBXPOSED.aar"
  [[ -f "$jar" ]] && return
  mkdir -p "$LIB"
  curl -fsSL -o "$aar" "https://repo1.maven.org/maven2/io/github/libxposed/$1/$LIBXPOSED/$1-$LIBXPOSED.aar"
  unzip -p "$aar" classes.jar > "$jar"
}
for part in api service interface; do fetch "$part"; done

rm -rf "${OUT:?}"
mkdir -p "$OUT/classes" "$OUT/dex"

echo "[1/4] resources"
/usr/bin/aapt2 compile --dir "$ROOT/res" -o "$OUT/res.zip"
/usr/bin/aapt2 link -o "$OUT/base.apk" --java "$OUT/gen" -I "$ANDROID_RES" --manifest "$ROOT/AndroidManifest.xml" "$OUT/res.zip"

echo "[2/4] classes"
find "$ROOT/src" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -Xlint:all,-options,-processing,-serial,-classfile,-deprecation -source 17 -target 17 -encoding UTF-8 \
  -classpath "$ANDROID:$LIB/libxposed-api-102.jar:$LIB/libxposed-service-102.jar:$LIB/libxposed-interface-102.jar" \
  -d "$OUT/classes" @"$OUT/sources.txt"
# LSPosed brings the api classes itself; service and interface belong in the APK.
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
"$TOOLS/d8" --release --min-api 28 --lib "$ANDROID" --classpath "$LIB/libxposed-api-102.jar" --output "$OUT/dex" \
  @"$OUT/classes.txt" "$LIB/libxposed-service-102.jar" "$LIB/libxposed-interface-102.jar"

echo "[3/4] package"
python3 "$ROOT/pack.py" "$OUT/base.apk" "$OUT/dex/classes.dex" "$ROOT/resources" "$OUT/unsigned.apk"

echo "[4/4] signature"
if [[ ! -f "$KEYSTORE" ]]; then
  keytool -genkeypair -keystore "$KEYSTORE" -storepass android -keypass android -alias smoothorigin \
    -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=SmoothOrigin' 2>/dev/null
fi
APK="$ROOT/SmoothOrigin-v$VERSION.apk"
"$TOOLS/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android --v4-signing-enabled false --out "$APK" "$OUT/unsigned.apk"
"$TOOLS/apksigner" verify --verbose "$APK" | grep -E 'Verifies|v[23] scheme'
ls -l "$APK"
