# Coinbook design

A tear-off day calendar: a black board, white paper, and one very large number per screen. Tokens live in `Theme.kt`, shared parts in `Components.kt`.

- **Colour:** black, white and greys. Red is the only colour, and only for being over or deleting. Light and dark both follow the system or a saved choice.
- **Type:** Anek Latin throughout (OFL, bundled). Condensed heavy weight for amounts.
- **One question at a time:** Check shows a single slip. Counting tears it off.
- **Choices open in bottom sheets,** never dropdowns. Sheets stop short of the status bar.
- **Undo never covers a button.** It sits at the top in Check and above the add button elsewhere.
- **Illustrations** are small ink drawings, used only in empty or finished states.
- **Access:** 48dp targets, 200% text, landscape, and animations that respect the system setting.
