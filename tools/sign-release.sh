#!/usr/bin/env bash
# Usage: sign-release.sh <in.apk> <out.apk>
# Signs with the key in SIGNING_KEY_BASE64 (a .pfx file) and SIGNING_KEY_PASSWORD.
set -euo pipefail
signer="$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)apksigner"
key="$(mktemp)"
trap 'rm -f "$key"' EXIT
printf '%s' "$SIGNING_KEY_BASE64" | tr -d '[:space:]' | base64 -d > "$key"
"$signer" sign --ks "$key" --ks-type PKCS12 --ks-pass env:SIGNING_KEY_PASSWORD --in "$1" --out "$2"
"$signer" verify --print-certs "$2"
