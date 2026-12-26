#!/bin/sh
# Renders docs/how-it-works.html to docs/how-it-works.png at twice the size. Needs Google Chrome.
set -e
cd "$(dirname "$0")/.."
"/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new --disable-gpu --hide-scrollbars --no-first-run --user-data-dir="$(mktemp -d)" --allow-file-access-from-files --force-device-scale-factor=2 --window-size=1280,460 --screenshot="$PWD/docs/how-it-works.png" "file://$PWD/docs/how-it-works.html" >/dev/null 2>&1
echo "Rendered docs/how-it-works.png"
