#!/bin/sh
# Renders docs/brand/icon/icon.html into the launcher icon and the banner icon. Needs Google Chrome, and Python with Pillow.
set -e
cd "$(dirname "$0")/.."; T=$(mktemp -d); R=app/src/main/res
shot() { "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new --disable-gpu --hide-scrollbars --no-first-run --user-data-dir="$T/chrome" --allow-file-access-from-files --default-background-color=00000000 --window-size="$2,$2" --screenshot="$T/$3" "file://$PWD/docs/brand/icon/icon.html?$1" >/dev/null 2>&1; }
shot layer=fg 648 fg.png; shot shape=square 768 square.png; shot shape=round 768 round.png
${PYTHON:-python3} - "$T" "$R" <<'P'
import sys
from PIL import Image
T,R=sys.argv[1:]
o=lambda n:Image.open(f'{T}/{n}.png').convert('RGBA')
o('fg').save(R+'/drawable-nodpi/chit_icon_foreground.webp',quality=90,method=6)
for d,s in dict(mdpi=48,hdpi=72,xhdpi=96,xxhdpi=144,xxxhdpi=192).items():
    for n,f in (('square','ic_launcher'),('round','ic_launcher_round')): o(n).resize((s,s),Image.LANCZOS).save(f'{R}/mipmap-{d}/{f}.png',optimize=True)
o('square').resize((512,512),Image.LANCZOS).save('docs/brand/coinbook-icon.png',optimize=True)
P
echo "Icon rendered"
