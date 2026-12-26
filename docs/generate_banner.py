"""Rebuild docs/banner.png from the repository root: python3 docs/generate_banner.py (needs Pillow)."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
S = 2  # drawn at twice the size so it stays sharp on dense screens
W, H = 1280, 380
BG, INK, QUIET, LINE = '#111111', '#f2f2f2', '#ababab', '#383838'
DIVIDER, EDGE = 948, 56
ANEK = str(ROOT / 'app/src/main/res/font/anek_latin.ttf')
canvas = Image.new('RGB', (W * S, H * S), BG)
draw = ImageDraw.Draw(canvas)
boxes = []


def reserve(name, box):
    x0, y0, x1, y1 = box
    assert 0 <= x0 < x1 <= W and 0 <= y0 < y1 <= H, (name, box)
    for other, b in boxes:
        assert x1 <= b[0] or x0 >= b[2] or y1 <= b[1] or y0 >= b[3], (name, 'overlaps', other)
    boxes.append((name, box))


def text(name, value, xy, size, right, weight=500, width=100, color=INK):
    font = ImageFont.truetype(ANEK, size * S)
    axes = {'Weight': weight, 'Width': width}
    font.set_variation_by_axes([axes[a['name'].decode() if isinstance(a['name'], bytes) else a['name']] for a in font.get_variation_axes()])
    box = [v / S for v in draw.textbbox((xy[0] * S, xy[1] * S), value, font=font, anchor='ls')]
    assert box[2] <= right, (name, box[2], 'past', right)
    reserve(name, box)
    draw.text((xy[0] * S, xy[1] * S), value, font=font, fill=color, anchor='ls')


def paste(name, file, xy, size, radius=0):
    img = Image.open(ROOT / file).convert('RGBA')
    k = size / max(img.size)
    w, h = round(img.width * k), round(img.height * k)
    x, y = xy[0] + (size - w) // 2, xy[1] + (size - h) // 2
    reserve(name, (x, y, x + w, y + h))
    img = img.resize((w * S, h * S), Image.Resampling.LANCZOS)
    if radius:
        mask = Image.new('L', img.size, 0)
        ImageDraw.Draw(mask).rounded_rectangle((0, 0, img.width - 1, img.height - 1), radius * S, fill=255)
        img.putalpha(mask)
    canvas.paste(img, (x * S, y * S), img)
    if radius:
        draw.rounded_rectangle((x * S, y * S, (x + w) * S, (y + h) * S), radius * S, outline=LINE, width=S)


paste('Icon', 'docs/brand/coinbook-icon.png', (EDGE, 72), 236)
TEXT = 344
text('Name', 'Coinbook', (TEXT, 182), 118, DIVIDER - 26, 800, 78)
text('Tagline', 'Know where your money goes.', (TEXT, 236), 31, DIVIDER - 26, 600)
text('Detail', 'Reads bank messages on the phone. No internet permission.', (TEXT, 277), 20, DIVIDER - 26, 400, color=QUIET)
reserve('Divider', (DIVIDER, 72, DIVIDER + 1, 308))
draw.rectangle((DIVIDER * S, 72 * S, (DIVIDER + 1) * S - 1, 308 * S), fill=LINE)
text('Label', 'Built with', (996, 92), 18, W - EDGE, 500, color=QUIET)
for n, (file, label) in enumerate((('android', 'Android'), ('kotlin', 'Kotlin'), ('gemini', 'Gemini Nano'))):
    top = 122 + n * 66
    paste(label + ' mark', f'docs/brand/{file}.png', (996, top), 40)
    text(label, label, (1056, top + 29), 25, W - EDGE, 600)
canvas.save(ROOT / 'docs/banner.png', optimize=True)
print('Banner written; every text and image boundary checked.')
