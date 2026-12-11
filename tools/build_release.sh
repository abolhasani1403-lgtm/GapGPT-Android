#!/usr/bin/env bash
# Builds the signed release APK.
#
#   tools/build_release.sh            # release APK without a baked API key
#   tools/build_release.sh <api-key>  # release APK with the key inside the APK
#
# The keystore (keystore/ead-release.jks) and keystore.properties must stay out
# of git; keep a private copy of both.
set -euo pipefail
cd "$(dirname "$0")/.."

if [ ! -f keystore.properties ]; then
    echo "keystore.properties is missing; copy keystore.properties.example and fill it in." >&2
    exit 1
fi

GRADLE="${GRADLE:-gradle}"
if [ -x ./gradlew ]; then GRADLE=./gradlew; fi

KEY="${1:-}"
if [ -n "$KEY" ]; then
    "$GRADLE" assembleRelease -PgapgptApiKey="$KEY"
else
    "$GRADLE" assembleRelease
fi

echo "APK: app/build/outputs/apk/release/app-release.apk"
