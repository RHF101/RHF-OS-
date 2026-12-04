#!/usr/bin/env bash
# Push ke GitHub, tunggu build, unduh APK ke folder Download HP.
# Token tidak pernah ditulis ke repository: login lewat `gh auth login` (disimpan oleh gh di luar repo).
set -euo pipefail
cd "$(dirname "$0")/.."

OWNER="${OWNER:-RHF101}"
REPO="${REPO:-RHF-OS-}"
VISIBILITY="${VISIBILITY:-private}"   # ubah: VISIBILITY=public bash scripts/publish.sh

gh auth status >/dev/null 2>&1 || gh auth login

git config user.name  >/dev/null || git config user.name  "$OWNER"
git config user.email >/dev/null || git config user.email "$OWNER@users.noreply.github.com"

[ -d .git ] || git init -b main
git add -A
git commit -m "RHF-OS: update" || echo "(tidak ada perubahan untuk di-commit)"
git branch -M main

if git remote get-url origin >/dev/null 2>&1; then
  git push -u origin main
else
  gh repo create "$OWNER/$REPO" "--$VISIBILITY" --source=. --remote=origin --push
fi

echo "Menunggu workflow dimulai..."
sleep 12
RUN_ID="$(gh run list --workflow build.yml --limit 1 --json databaseId --jq '.[0].databaseId')"
gh run watch "$RUN_ID" --exit-status || { echo "BUILD GAGAL. Lihat: gh run view $RUN_ID --log-failed"; exit 1; }

OUT="$HOME/storage/downloads/RHF-OS"
[ -d "$HOME/storage/downloads" ] || OUT="$HOME/RHF-OS-out"
mkdir -p "$OUT"
gh run download "$RUN_ID" -n rhf-os-debug-apk -D "$OUT"
echo "APK debug ada di: $OUT/app-debug.apk"
echo "Pasang lewat file manager HP (izinkan 'install dari sumber ini')."
