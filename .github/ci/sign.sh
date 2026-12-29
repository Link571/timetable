#!/usr/bin/env bash
set -euo pipefail
umask 077
: "${ANDROID_KEYSTORE_BASE64:?Missing ANDROID_KEYSTORE_BASE64}"
: "${ANDROID_STORE_PASSWORD:?Missing ANDROID_STORE_PASSWORD}"
: "${ANDROID_KEY_ALIAS:?Missing ANDROID_KEY_ALIAS}"
: "${ANDROID_KEY_PASSWORD:?Missing ANDROID_KEY_PASSWORD}"

key=$(mktemp "$RUNNER_TEMP/timetable.XXXXXXXX")
trap 'rm -f -- "$key"' EXIT
printf '%s' "$ANDROID_KEYSTORE_BASE64" | base64 --decode > "$key"
unset ANDROID_KEYSTORE_BASE64
tools="$ANDROID_HOME/build-tools/35.0.0"
mkdir -p signed
for abi in arm64-v8a universal; do
  "$tools/apksigner" sign --ks "$key" --ks-key-alias "$ANDROID_KEY_ALIAS" \
    --ks-pass env:ANDROID_STORE_PASSWORD --key-pass env:ANDROID_KEY_PASSWORD \
    --v4-signing-enabled false --out "signed/timetable-$abi.apk" \
    "unsigned/app-$abi-release-unsigned.apk"
done
