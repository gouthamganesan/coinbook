# Icon alignment verification

Verified on the connected Pixel 11 Pro at 1280 × 2856, 10 November 2026.

The font renderer placed the settings gear 6.5 physical pixels below its button center. All 39 Material Symbols now use native vector drawables exported from the existing bundled font. Each outline retains its original scale and is centered by its visible bounds within a 24dp viewport. This removes text-baseline and font-scale effects while preserving icon designs and accessible labels.

Measured solid-color pixel bounds in fresh on-device screenshots:

| Element | Container center | Icon center | Difference |
| --- | --- | --- | --- |
| Settings before | (1147.5, 311.5) | (1147.5, 318) | 6.5px down |
| Settings after | (1147.5, 311.5) | (1147.5, 311.5) | 0px |
| Composer arrow after | (1147.5, 2603.5) | (1147.5, 2603.5) | 0px |
| Transport after | (173.5, 1358.5) | (173.5, 1358.5) | 0px |

The month chip also centers at y=311.5. Calendar and edit icon centers both sit at y=2157; more and close centers both sit at y=989.5. Visually inspected settings rows, all 16 category icons, the entry editor, and overflow actions. Export-time bounds assertions check all 39 vector outlines center at (12,12).

Screenshots: `~/.maestro/tests/2026-11-10_220329/chit-icons-audit/takeScreenshot/alignment/` and `~/.maestro/tests/2026-11-10_220453/chit-icons-finish/takeScreenshot/alignment/`. The first flow stopped at a stale review-only selector because that entry had already been confirmed; its editor was captured and the remaining checks completed in the second flow. No entries were edited or saved during this pass.

Regenerate assets with `python scripts/export_material_icons.py` in an environment containing fonttools. No new runtime dependency. Debug build and installation succeeded.
