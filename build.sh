#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_SDK_ROOT:-/opt/antigem/android-sdk}"
ANDROID_RES_JAR="$SDK/platforms/android-28/android.jar"
ANDROID_COMPILE_JAR="$SDK/platforms/android-36/android.jar"
TOOLS="$SDK/build-tools/36.0.0"
LIB_DIR="$ROOT/lib"
BUILD="$ROOT/build"

LIBXPOSED_VER="102.0.0"
API_JAR="$LIB_DIR/libxposed-api-102.jar"
SERVICE_JAR="$LIB_DIR/libxposed-service-102.jar"
INTERFACE_JAR="$LIB_DIR/libxposed-interface-102.jar"

mkdir -p "$BUILD/classes" "$BUILD/dex" "$BUILD/res_compiled" "$LIB_DIR"
rm -rf "$BUILD/classes"/* "$BUILD/dex"/* "$BUILD/res_compiled"/* "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

fetch_aar_jar() {
  local artifact="$1"
  local out_jar="$2"
  if [[ ! -f "$out_jar" ]]; then
    echo "Downloading io.github.libxposed:${artifact}:${LIBXPOSED_VER}..."
    local tmp_aar="$LIB_DIR/${artifact}-${LIBXPOSED_VER}.aar"
    curl -fsSL -o "$tmp_aar" "https://repo1.maven.org/maven2/io/github/libxposed/${artifact}/${LIBXPOSED_VER}/${artifact}-${LIBXPOSED_VER}.aar"
    unzip -o -p "$tmp_aar" classes.jar > "$out_jar"
  fi
}

fetch_aar_jar "api" "$API_JAR"
fetch_aar_jar "service" "$SERVICE_JAR"
fetch_aar_jar "interface" "$INTERFACE_JAR"

echo "[1/5] Compiling resources with aapt2..."
/usr/bin/aapt2 compile --dir "$ROOT/res" -o "$BUILD/res_compiled/res.zip"
/usr/bin/aapt2 link \
  -o "$BUILD/unsigned.apk" \
  -I "$ANDROID_RES_JAR" \
  --manifest "$ROOT/AndroidManifest.xml" \
  "$BUILD/res_compiled/res.zip" \
  --auto-add-overlay

echo "[2/5] Compiling Java 17 sources (libxposed API 102)..."
javac -source 17 -target 17 -encoding UTF-8 \
  -classpath "$ANDROID_COMPILE_JAR:$API_JAR:$SERVICE_JAR:$INTERFACE_JAR" \
  -d "$BUILD/classes" \
  "$ROOT/src/com/huyzxr/smoothorigin/AppStrings.java" \
  "$ROOT/src/com/huyzxr/smoothorigin/SmoothOriginConfig.java" \
  "$ROOT/src/com/huyzxr/smoothorigin/SmoothOriginHook.java" \
  "$ROOT/src/com/huyzxr/smoothorigin/MainActivity.java"

echo "[3/5] Converting bytecode + libxposed:service to DEX with d8..."
CLASS_FILES=()
while IFS= read -r -d '' f; do
  CLASS_FILES+=("$f")
done < <(find "$BUILD/classes" -name '*.class' -print0)

# Note: libxposed:api is compileOnly (provided by LSPosed); service + interface are bundled
"$TOOLS/d8" \
  --min-api 28 \
  --lib "$ANDROID_COMPILE_JAR" \
  --classpath "$API_JAR" \
  --output "$BUILD/dex" \
  "${CLASS_FILES[@]}" \
  "$SERVICE_JAR" \
  "$INTERFACE_JAR"

echo "[4/5] Packaging META-INF/xposed/* & 4-byte aligning APK..."
python3 - "$BUILD/unsigned.apk" "$BUILD/dex/classes.dex" "$ROOT/resources" "$BUILD/aligned.apk" <<'PY'
import os, sys, zipfile, struct, zlib

src_apk, dex_path, res_root, dst_apk = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4]
entries = []
with zipfile.ZipFile(src_apk, 'r') as zin:
    for info in zin.infolist():
        data = zin.read(info.filename)
        comp = zipfile.ZIP_STORED if info.filename == "resources.arsc" else zipfile.ZIP_DEFLATED
        entries.append((info.filename, data, comp))

with open(dex_path, 'rb') as f:
    entries.append(("classes.dex", f.read(), zipfile.ZIP_DEFLATED))

for dirpath, _, filenames in os.walk(res_root):
    for fn in sorted(filenames):
        full = os.path.join(dirpath, fn)
        rel = os.path.relpath(full, res_root).replace(os.sep, "/")
        with open(full, 'rb') as f:
            entries.append((rel, f.read(), zipfile.ZIP_DEFLATED))

cd_records = []
with open(dst_apk, 'wb') as out:
    for name, raw, comp in entries:
        name_b = name.encode('utf-8')
        crc = zlib.crc32(raw) & 0xffffffff
        if comp == zipfile.ZIP_DEFLATED:
            cobj = zlib.compressobj(9, zlib.DEFLATED, -zlib.MAX_WBITS)
            comp_data = cobj.compress(raw) + cobj.flush()
        else:
            comp_data = raw

        extra = b''
        if comp == zipfile.ZIP_STORED:
            cur_off = out.tell()
            data_off = cur_off + 30 + len(name_b)
            pad = (4 - (data_off % 4)) % 4
            extra = b'\x00' * pad

        local_off = out.tell()
        out.write(struct.pack('<IHHHHHIIIHH',
            0x04034b50, 20, 0, comp, 0, 0, crc, len(comp_data), len(raw), len(name_b), len(extra)))
        out.write(name_b)
        out.write(extra)
        out.write(comp_data)

        cd_records.append(struct.pack('<IHHHHHHIIIHHHHHII',
            0x02014b50, 20, 20, 0, comp, 0, 0, crc, len(comp_data), len(raw),
            len(name_b), 0, 0, 0, 0, 0, local_off) + name_b)

    cd_off = out.tell()
    for rec in cd_records:
        out.write(rec)
    cd_size = out.tell() - cd_off
    out.write(struct.pack('<IHHHHIIH',
        0x06054b50, 0, 0, len(cd_records), len(cd_records), cd_size, cd_off, 0))
PY

echo "[5/5] Signing APK..."
if [[ ! -f "$BUILD/module.keystore" ]]; then
  keytool -genkeypair \
    -keystore "$BUILD/module.keystore" \
    -storepass android -keypass android \
    -alias smoothorigin \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname 'CN=SmoothOrigin, O=huyzxr, C=VN' >/dev/null 2>&1
fi

OUT_APK="$ROOT/SmoothOrigin-v2.0.0.apk"
"$TOOLS/apksigner" sign \
  --ks "$BUILD/module.keystore" \
  --ks-pass pass:android \
  --key-pass pass:android \
  --out "$OUT_APK" \
  "$BUILD/aligned.apk"

"$TOOLS/apksigner" verify -v "$OUT_APK"
ls -lh "$OUT_APK"
echo "BUILD SUCCESS: $OUT_APK"
