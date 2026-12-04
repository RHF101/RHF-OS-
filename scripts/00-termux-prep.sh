#!/usr/bin/env bash
# Jalankan di Termux: bash scripts/00-termux-prep.sh
set -euo pipefail
pkg update -y
pkg install -y git gh jq binutils unzip zip openssh
if [ ! -d "$HOME/storage/downloads" ]; then
  echo "Izinkan akses penyimpanan pada dialog yang muncul..."
  termux-setup-storage
fi
echo "Persiapan Termux selesai."
