#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
mode=${1:-release}
case "$mode" in qa|release) ;; *) exit 2 ;; esac
: "${OUT:?Use an absolute output folder}" "${ANDROID_HOME:?SDK required}" "${STORE:?PKCS12 path required}" "${PASSFILE:?Password file required}"
bt="$ANDROID_HOME/build-tools/36.0.0"
jar="$ANDROID_HOME/platforms/android-36/android.jar"
if [ ! -f "$OUT/lib/arm64-v8a/libyun.so" ]; then bash native/build.sh; fi
dir=$(mktemp -d)
trap 'rm -r "$dir"' EXIT
mkdir -p "$dir"/{gen,classes,dex}
manifest=AndroidManifest.xml
if [ "$mode" = qa ]; then
 sed 's/android:label="云笺"/android:debuggable="true" android:label="云笺 QA"/' "$manifest" > "$dir/AndroidManifest.xml"
 manifest="$dir/AndroidManifest.xml"
fi
"$bt/aapt2" compile --dir res -o "$dir/resources.zip"
"$bt/aapt2" link --java "$dir/gen" -A licenses -I "$jar" --manifest "$manifest" --min-sdk-version 26 --target-sdk-version 36 -o "$dir/base.apk" "$dir/resources.zip"
javac -encoding UTF-8 -source 8 -target 8 -Xlint:-options -bootclasspath "$jar:$bt/core-lambda-stubs.jar" -d "$dir/classes" "$dir/gen/cn/yunjian/notes/R.java" main/cn/yunjian/notes/*.java "$mode"/*.java
(cd "$dir/classes"; "$JAVA_HOME/bin/jar" cf "$dir/input.jar" .)
"$bt/d8" --release --min-api 26 --lib "$jar" --output "$dir/dex" "$dir/input.jar"
(cd "$dir/dex"; zip -q -X "$dir/base.apk" classes.dex)
(cd "$OUT"; zip -q -X "$dir/base.apk" lib/arm64-v8a/libyun.so)
"$bt/zipalign" -P 16 -f 4 "$dir/base.apk" "$dir/aligned.apk"
"$bt/apksigner" sign --ks "$STORE" --ks-pass "file:$PASSFILE" --ks-key-alias yunjian --v4-signing-enabled false --out "$OUT/$mode.apk" "$dir/aligned.apk"
"$bt/apksigner" verify "$OUT/$mode.apk"
