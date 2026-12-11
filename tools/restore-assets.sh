#!/usr/bin/env bash
# Restores binary files that are stored base64-encoded in .base64-assets/
# (needed because the GitHub API used to publish this repo only accepts text).
set -euo pipefail
cd "$(dirname "$0")/.."

decode() {
  src="$1"
  dst="$2"
  if [ -f "$dst" ]; then
    echo "already present: $dst"
    return 0
  fi
  base64 --decode "$src" > "$dst"
  echo "restored: $dst"
}

decode .base64-assets/Vazirmatn-Bold.ttf.b64 app/src/main/assets/Vazirmatn-Bold.ttf
decode .base64-assets/Vazirmatn-Regular.ttf.b64 app/src/main/assets/Vazirmatn-Regular.ttf
decode .base64-assets/gradle-wrapper.jar.b64 gradle/wrapper/gradle-wrapper.jar
chmod +x gradlew
