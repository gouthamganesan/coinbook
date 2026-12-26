#!/bin/sh
# Renders docs/message-flow.html to docs/message-flow.png at twice the size. Needs Google Chrome.
set -e
cd "$(dirname "$0")/.."
"/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new --disable-gpu --hide-scrollbars --no-first-run --user-data-dir="$(mktemp -d)" --allow-file-access-from-files --force-device-scale-factor=2 --window-size=1280,460 --screenshot="$PWD/docs/message-flow.png" "file://$PWD/docs/message-flow.html" >/dev/null 2>&1
echo "Rendered docs/message-flow.png"
