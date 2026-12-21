#!/usr/bin/env bash
# Equivalente Linux/macOS di build.ps1: compila e firma l'APK con i soli strumenti dell'SDK.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
[ -d "$SDK" ] || { echo "SDK Android non trovato. Imposta ANDROID_HOME" >&2; exit 1; }

BT="$(ls -d "$SDK"/build-tools/*/ | sort -V | tail -1)"; BT="${BT%/}"
PLAT="$(ls -d "$SDK"/platforms/*/ | sort -V | tail -1)"; PLAT="${PLAT%/}"
JAR="$PLAT/android.jar"
OUT="$ROOT/build"
APK="$ROOT/tvlauncher.apk"
echo "SDK: $(basename "$BT") / $(basename "$PLAT")"

rm -rf "$OUT"; mkdir -p "$OUT"/{res,gen,classes,dex}

echo "[1/6] risorse"
"$BT/aapt2" compile --dir "$ROOT/res" -o "$OUT/res/res.zip"
"$BT/aapt2" link -o "$OUT/app-unsigned.apk" -I "$JAR" \
    --manifest "$ROOT/AndroidManifest.xml" --java "$OUT/gen" \
    --min-sdk-version 21 --target-sdk-version 29 "$OUT/res/res.zip"

echo "[2/6] javac"
find "$ROOT/java" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac --release 11 -nowarn -encoding UTF-8 -classpath "$JAR" -d "$OUT/classes" @"$OUT/sources.txt" 2>/dev/null \
  || javac -source 11 -target 11 -nowarn -encoding UTF-8 -classpath "$JAR" -d "$OUT/classes" @"$OUT/sources.txt"

echo "[3/6] d8"
"$BT/d8" --lib "$JAR" --min-api 21 --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')

echo "[4/6] assemblo"
cp "$OUT/app-unsigned.apk" "$OUT/app-with-dex.apk"
# niente dipendenza da 'zip': basta python3, presente quasi ovunque
python3 -I -c 'import sys, zipfile, glob, os
with zipfile.ZipFile(sys.argv[1], "a", zipfile.ZIP_DEFLATED) as z:
    for d in sorted(glob.glob(os.path.join(sys.argv[2], "classes*.dex"))):
        z.write(d, os.path.basename(d))' "$OUT/app-with-dex.apk" "$OUT/dex"
"$BT/zipalign" -f -p 4 "$OUT/app-with-dex.apk" "$OUT/app-aligned.apk"

echo "[5/6] chiave"
if [ -f "$ROOT/launcher.keystore" ]; then
    KS="$ROOT/launcher.keystore"; ALIAS=launcher
elif [ -f "$HOME/.android/debug.keystore" ]; then
    KS="$HOME/.android/debug.keystore"; ALIAS=androiddebugkey
else
    KS="$ROOT/launcher.keystore"; ALIAS=launcher
    keytool -genkeypair -keystore "$KS" -storepass android -keypass android -alias launcher \
        -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=TV Launcher, O=Home, C=IT"
fi

echo "[6/6] firmo"
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
    --ks-key-alias "$ALIAS" --out "$APK" "$OUT/app-aligned.apk"

echo "Fatto: $APK ($(( $(stat -c%s "$APK") / 1024 )) KB)"
