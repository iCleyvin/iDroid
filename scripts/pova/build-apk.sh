#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-or-later

# Builds the app (app/) from this tree on Linux, without the macOS-only pieces: the Java
# and the resources are compiled here, and the native libraries and assets (ikernel, the
# GPU's host, the Metal bundle, the guest's plugins) are taken from an upstream APK of the
# same commit. Mesa's PanVK (docs/gpu/mali-panvk.md) is added beside them, since the
# upstream APK is published without it and a Mali-G57 (Helio G99) cannot draw without.
#
#   UPSTREAM_APK   the upstream build whose lib/ and assets/ are reused (required)
#   PANVK          libvulkan_panfrost.so, e.g. JimVulkan/mali-panvk (required)
#   PANVK_NOTICES  its NOTICE.txt (required)
#   KS             keystore (alias pova, password android); made if missing
set -e
cd "$(dirname "$0")/../.."
: "${UPSTREAM_APK:?UPSTREAM_APK=the upstream iDroid APK of this commit}"
: "${PANVK:?PANVK=libvulkan_panfrost.so}"
[ -s "${PANVK_NOTICES:-}" ] || { echo "PANVK_NOTICES=the driver's NOTICE.txt" >&2; exit 1; }
SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
BT="$SDK/build-tools/$(ls "$SDK/build-tools" | sort -V | tail -1)"
JAR="$SDK/platforms/android-37.0/android.jar"
[ -f "$JAR" ] || JAR="$SDK/platforms/android-37/android.jar"
[ -f "$JAR" ] || { echo "Install Android SDK Platform 37" >&2; exit 1; }
O=build/apk-pova
VERSION_NAME="${VERSION_NAME:-$(git describe --tags --match 'v[0-9]*' --dirty 2>/dev/null | sed 's/^v//')}"
VERSION_NAME="${VERSION_NAME:-0.0-pova}"
VERSION_CODE="${VERSION_CODE:-$(git rev-list --count HEAD 2>/dev/null || echo 1)}"
rm -rf "$O" && mkdir -p "$O/classes" "$O/dex" "$O/gen" "$O/up"
"$BT/aapt2" compile --dir app/res -o "$O/res.zip"
"$BT/aapt2" link --debug-mode -o "$O/base.apk" -I "$JAR" --manifest app/AndroidManifest.xml --java "$O/gen" \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" "$O/res.zip"
javac --release 8 -Xlint:-options -cp "$JAR" -d "$O/classes" $(find app/src "$O/gen" -name '*.java')
find "$O/classes" -name '*.class' > "$O/dex-args.txt"
"$BT/d8" --lib "$JAR" --min-api 26 --output "$O/dex" "@$O/dex-args.txt"
(cd "$O/dex" && zip -q -j ../base.apk classes.dex)
# What this tree does not build: the upstream APK's native libraries and assets, as they are.
unzip -q -o "$UPSTREAM_APK" 'lib/*' 'assets/*' -d "$O/up"
# ikernel is built on Linux as it is anywhere (scripts/build.sh): this tree's, where it is built.
if [ -f build/android/ikernel ]; then
  NDK="${ANDROID_NDK:-$SDK/ndk/$(ls "$SDK/ndk" | sort -V | tail -1)}"
  "$NDK/toolchains/llvm/prebuilt/$(ls "$NDK/toolchains/llvm/prebuilt" | head -1)/bin/llvm-strip" \
    --strip-debug -o "$O/up/lib/arm64-v8a/libikernel.so" build/android/ikernel
  echo "ikernel: this tree's"
fi
cp "$PANVK" "$O/up/lib/arm64-v8a/libvulkan_panfrost.so"
{
  echo
  echo "== PanVK (libvulkan_panfrost.so), built elsewhere"
  cat "$PANVK_NOTICES"
} >> "$O/up/assets/NOTICES.txt"
(cd "$O/up" && zip -q -r ../base.apk lib assets)
"$BT/zipalign" -f -p 4 "$O/base.apk" "$O/aligned.apk"
KS="${KS:-build/pova.keystore}"
[ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -storepass android -keypass android -alias pova -keyalg RSA \
  -keysize 2048 -validity 10000 -dname "CN=pova-local"
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android --out "$O/idroid-pova.apk" "$O/aligned.apk"
echo "built $O/idroid-pova.apk ($VERSION_NAME, $VERSION_CODE)"
