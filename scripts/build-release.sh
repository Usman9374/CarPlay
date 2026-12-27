#!/usr/bin/env bash
# Builds the signed release APKs into dist/: one for every stereo, and a smaller one per CPU type.
# The signing key stays outside the repository (docs/RELEASING.md):
#   ~/.carplay-signing/release.p12 and ~/.carplay-signing/password, or set CARPLAY_SIGNING_DIR.
set -euo pipefail
cd "$(dirname "$0")/.."

KEYS="${CARPLAY_SIGNING_DIR:-$HOME/.carplay-signing}"
[ -f "$KEYS/release.p12" ] && [ -f "$KEYS/password" ] || { echo "No signing key in $KEYS; see docs/RELEASING.md" >&2; exit 1; }
: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK}"
VERSION=$(sed -n 's/^ *versionName = "\(.*\)"$/\1/p' app/build.gradle.kts)
PASSWORD=$(cat "$KEYS/password")

python3 scripts/check_no_keys.py
rm -rf app/build/outputs/apk/release dist
ANDROID_KEYSTORE_PATH="$KEYS/release.p12" ANDROID_KEYSTORE_PASSWORD="$PASSWORD" ANDROID_KEY_ALIAS=carplay ANDROID_KEY_PASSWORD="$PASSWORD" \
  ./gradlew --console=plain :app:assembleRelease -Pcarlink.abiSplits=true "$@"

mkdir -p dist
cp app/build/outputs/apk/release/app-universal-release.apk "dist/CarPlay-$VERSION.apk"
for abi in arm64-v8a armeabi-v7a x86; do cp "app/build/outputs/apk/release/app-$abi-release.apk" "dist/CarPlay-$VERSION-$abi.apk"; done

python3 scripts/check_no_keys.py dist/*.apk
# The in-app updater only accepts this certificate: a build signed with another key could never be updated.
WANT=$(sed -n 's/.*CERT_SHA256 = "\(.*\)"/\1/p' app/src/main/java/com/carlink/app/update/UpdateVerifier.kt | tr -d ':' | tr 'A-F' 'a-f')
APKSIGNER=$(ls "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)
for apk in dist/*.apk; do
  "$APKSIGNER" verify --print-certs "$apk" | grep -qi "SHA-256 digest: $WANT" || { echo "$apk is not signed with the release key" >&2; exit 1; }
done
(cd dist && for apk in *.apk; do shasum -a 256 "$apk" > "$apk.sha256"; done)
ls -l dist
