#!/bin/bash
# Builds SubtleClock.apk with only the Android command-line build tools (no Android Studio, no Gradle).
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-/usr/local/share/android-commandlinetools}"
BT="$SDK/build-tools/34.0.0"
JAR="$SDK/platforms/android-34/android.jar"
[ -f "$JAR" ] || { echo "android.jar not found at $JAR"; exit 1; }

# CI passes the run number so every build gets a higher version (and installs over the last one).
VERSION_CODE="${VERSION_CODE:-1}"
VERSION_NAME="${VERSION_NAME:-1.0-local}"
echo "Building version $VERSION_NAME (code $VERSION_CODE)"

rm -rf build && mkdir -p build/res build/classes build/dex

"$BT/aapt2" compile --dir res -o build/res/res.zip
"$BT/aapt2" link -o build/unsigned.apk -I "$JAR" \
  --manifest AndroidManifest.xml --java build/gen \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" --replace-version \
  build/res/res.zip

javac -source 8 -target 8 -nowarn -Xlint:-options -bootclasspath "$JAR" \
  -d build/classes build/gen/com/subtleclock/R.java $(find src -name '*.java')

"$BT/d8" --release --min-api 26 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
(cd build/dex && zip -q -j ../unsigned.apk classes.dex)

"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk

# Same key every build, so new versions install over old ones on the TV.
"$BT/apksigner" sign --ks signing.p12 --ks-type PKCS12 --ks-pass pass:android \
  --ks-key-alias clock --out SubtleClock.apk build/aligned.apk
"$BT/apksigner" verify SubtleClock.apk
echo "Built $(pwd)/SubtleClock.apk"
