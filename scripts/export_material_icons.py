"""Export the bundled Material Symbols as ink-centered 24dp Android vectors.
Run with Python + fonttools from the project root after changing the source font.
"""
from pathlib import Path
from fontTools.ttLib import TTFont
from fontTools.pens.boundsPen import BoundsPen
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen

root=Path(__file__).resolve().parents[1]
pairs=[('category', 'e574'), ('chevron', 'e5cc'), ('messages', 'e625'), ('palette', 'e40a'), ('privacy', 'e32a'), ('budget', 'e850'), ('download', 'e2c4'), ('hide', 'e8f5'), ('notifications', 'e7f4'), ('more', 'e5d4'), ('delete', 'e872'), ('back', 'e5c4'), ('person', 'e7fd'), ('expand', 'e5cf'), ('home', 'ef6e'), ('review', 'e560'), ('settings', 'e8b8'), ('send', 'e5d8'), ('spark', 'e65f'), ('calendar', 'e935'), ('add', 'e145'), ('edit', 'e3c9'), ('close', 'e5cd'), ('check', 'e5ca'), ('eat', 'e56c'), ('groc', 'e8cb'), ('ride', 'e559'), ('fuel', 'e546'), ('park', 'e54f'), ('rent', 'e88a'), ('bill', 'ea0b'), ('fun', 'e02c'), ('shop', 'f1cc'), ('health', 'e1d5'), ('people', 'e7ef'), ('salary', 'ef63'), ('refund', 'e166'), ('income', 'e850'),
 # Extra choices for categories, and the reorder handle
 ('coffee', 'e541'), ('drink', 'e540'), ('cake', 'e7e9'), ('pet', 'e91d'), ('school', 'e80c'), ('book', 'ea19'), ('flight', 'e539'), ('train', 'e570'), ('bike', 'e9f9'), ('hotel', 'e53a'), ('dice', 'eb40'), ('game', 'ea28'), ('music', 'e405'), ('party', 'ea65'), ('gift', 'e8b1'), ('fitness', 'eb43'), ('beauty', 'eb4c'), ('haircut', 'e14e'), ('clothes', 'f19e'), ('child', 'eb41'), ('heart', 'e87d'), ('phone', 'e325'), ('wifi', 'e63e'), ('laptop', 'e31e'), ('subscription', 'e064'), ('water', 'e798'), ('repair', 'e869'), ('cleaning', 'f0ff'), ('art', 'e3ae'), ('savings', 'e2eb'), ('card', 'e870'), ('work', 'e8f9'), ('drag', 'e25d'), ('split', 'e0b6')]
missing=[k for k,c in pairs if int(c,16) not in TTFont(root/'app/src/main/res/font/material_symbols.ttf').getBestCmap()]
assert not missing,missing
f=TTFont(root/'app/src/main/res/font/material_symbols.ttf')
gs=f.getGlyphSet(); cmap=f.getBestCmap();scale=24/f['head'].unitsPerEm
out=root/'app/src/main/res/drawable'
for kind,code in pairs:
 g=gs[cmap[int(code,16)]]
 bounds=BoundsPen(gs);g.draw(bounds)
 x0,y0,x1,y1=bounds.bounds
 tx=12-(x0+x1)*scale/2;ty=12+(y0+y1)*scale/2
 pen=SVGPathPen(gs,ntos=lambda x: f'{x:.5f}'.rstrip('0').rstrip('.'))
 g.draw(TransformPen(pen,(scale,0,0,-scale,tx,ty)))
 path=pen.getCommands()
 (out/f'ic_symbol_{kind}.xml').write_text(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Bundled Material Symbols outline; visible bounds centered in a 24dp viewport. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
    <path android:fillColor="#FFFFFFFF" android:pathData="{path}" />
</vector>
''')
 # Check transformed outline bounds, not merely viewport bounds.
 p=BoundsPen(gs);g.draw(TransformPen(p,(scale,0,0,-scale,tx,ty)))
 a,b,c,d=p.bounds
 assert abs((a+c)/2-12)<1e-6 and abs((b+d)/2-12)<1e-6,kind
 print(kind,'center=(12,12)',f'ink={c-a:.3f}x{d-b:.3f}dp')
