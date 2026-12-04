#!/usr/bin/env bash
# Pemakaian: bash scripts/set-rootfs.sh <URL_https_rootfs_tar.xz> <SHA256_64_hex>
set -euo pipefail
cd "$(dirname "$0")/.."
URL="${1:?URL rootfs (https) wajib}"
SHA="${2:?SHA256 wajib}"
case "$URL" in https://*) ;; *) echo "URL harus https://"; exit 1;; esac
echo "$SHA" | grep -Eq '^[0-9a-fA-F]{64}$' || { echo "SHA256 harus 64 digit hex"; exit 1; }
CFG=linux/assets/rootfs-config.json
jq --arg u "$URL" --arg s "$(echo "$SHA" | tr 'A-F' 'a-f')" \
  '.rootfs_url=$u | .rootfs_sha256=$s | .rootfs_provenance="diisi manual lewat scripts/set-rootfs.sh"' \
  "$CFG" > "$CFG.new"
mv "$CFG.new" "$CFG"
echo "Tersimpan di $CFG"
