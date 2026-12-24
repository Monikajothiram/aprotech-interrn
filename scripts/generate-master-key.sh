#!/usr/bin/env sh
# Generates a cryptographically secure 256-bit (32-byte) AES master key encoded in Base64.
set -eu
if command -v openssl >/dev/null 2>&1; then
    KEY="$(openssl rand -base64 32)"
else
    KEY="$(head -c 32 /dev/urandom | base64 | tr -d '\n')"
fi
echo "SMARTVAULT_MASTER_KEY=${KEY}"
echo "Keep this key strictly secret and back it up separately from the database and storage volumes."
