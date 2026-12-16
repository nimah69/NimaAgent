#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

REPO_URL="https://github.com/nimah69/NimaAgent.git"
PROJECT_DIR="${HOME}/NimaAgent"

pkg update -y
pkg install -y git python curl

if [ -d "$PROJECT_DIR/.git" ]; then
    git -C "$PROJECT_DIR" pull --ff-only
else
    git clone "$REPO_URL" "$PROJECT_DIR"
fi

cd "$PROJECT_DIR/apps/brazilnumbers"

curl -fL \
  "https://raw.githubusercontent.com/google/fonts/main/ofl/notonaskharabic/NotoNaskhArabic%5Bwght%5D.ttf" \
  -o NotoNaskhArabic-Regular.ttf

echo
echo "Brazil Numbers source is ready at:"
echo "$PROJECT_DIR/apps/brazilnumbers"
echo
echo "APK builds automatically through GitHub Actions after changes are pushed."
echo "Open: https://github.com/nimah69/NimaAgent/actions"
