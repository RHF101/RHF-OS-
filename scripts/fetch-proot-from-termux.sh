#!/usr/bin/env bash
# Menyalin proot milik Termux (arsitektur sama dengan HP ini) ke linux/assets/proot.
# Belum diverifikasi: apakah proot hasil salinan jalan di luar prefix Termux. Cek lewat terminal di aplikasi.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${PREFIX:?skrip ini harus dijalankan di Termux}"

pkg install -y proot binutils

DEST=linux/assets/proot
PROOT="$PREFIX/bin/proot"
LOADER="$PREFIX/libexec/proot/loader"

[ -f "$PROOT" ]  || { echo "proot tidak ditemukan di $PROOT"; exit 1; }

rm -rf "$DEST"
mkdir -p "$DEST"
cp -L "$PROOT" "$DEST/proot"
if [ -f "$LOADER" ]; then
  cp -L "$LOADER" "$DEST/loader"
  echo "loader dibundel"
else
  echo "loader terpisah tidak ada di $LOADER (proot baru biasanya membawa loader di dalam dirinya; dilanjutkan tanpa loader)"
fi

readelf -d "$PROOT" | sed -n 's/.*(NEEDED).*\[\(.*\)\]/\1/p' | while read -r lib; do
  if [ -e "$PREFIX/lib/$lib" ]; then
    cp -L "$PREFIX/lib/$lib" "$DEST/$lib"
    echo "dibundel : $lib"
  else
    echo "dari sistem Android: $lib"
  fi
done

echo "Selesai. Isi $DEST:"
ls -l "$DEST"
