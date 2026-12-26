# Redesign: workflows and scope

Prototype: `design/prototype/`. Working name **Podhum**; the name and the green day-calendar look are proposals until Goutham approves them.

**The idea:** bank messages and one typed sentence put money in. The app answers "what's left for today?" and asks only when it is unsure.

## Workflows

| Job | Today in Chit | In the redesign |
|---|---|---|
| Know where I stand | Monthly balance; daily figure in small text | Today's remaining amount is the largest thing on screen |
| Add spending | + opens a form, with the sentence box below Save | Sentence box is on Today; the form is the fallback |
| Add several | One sentence can hold several, reviewed in the form | "90 auto and 140 lunch yesterday" shows two editable entries |
| Ask a question | Engine supports it, but the UI buries it | Same box answers it |
| Clear unsure messages | Mixed into the feed, each opens an edit sheet | Check tab: one at a time, three outcomes, undo |
| Handle a repeat | Dialog with three stacked text buttons | Shown inline while adding, or side by side in Check |
| Split one payment in two | Not possible | From any entry, or while checking a bank message. Two amounts and categories that always add up |
| Look back | Day, Week, Month, Year with bars and caveats | Month calendar is the chart; tap a day to open it |
| Fix an entry | Bottom sheet | Bottom sheet, with undo for leaving out and deleting |

## Scope

- **Removed at Goutham's request:** statement, PDF, image and spreadsheet import.
- **Proposed cuts, not yet approved:** Week and Year insights, the diamond Add button, wallpaper, Peony and Obsidian palettes.
- **Kept:** SMS capture, Gemini Nano with code-checked amounts, duplicate rules, custom categories, dark mode, CSV export, no internet permission.

## How a split is stored

- Both parts are saved as their own entries, so category totals work without special cases. The first part keeps the original row and its `source_id`; that column is unique, so the second part needs its own.
- A shared split ID and the original total, title and category are stored too. That allows changing the split or joining it back.
- Amounts are whole paise and must equal the original. Both parts save in one transaction.
- Repeat checks compare the **original total**. Otherwise a later bank message for the full amount would be counted again.
- One part can be left out of the budget, for example a friend's share. Deleting one part alone is not offered.
- Needs schema 5: new nullable columns only, so existing entries are untouched.

## Keeping the data on the phone

The name people see can change. These must not:

- Application ID `dev.goutham.chit`. A different ID installs as a separate, empty app.
- Signing key. `dist/Chit-0.4.3-debug.apk` and this Mac's debug key have the same certificate (checked 26 Dec 2026). Back the key up.
- Database `chit.db`, currently schema 4. Add a tested migration for any change; never recreate it.
- Entry IDs, category IDs, `sms:` source IDs and any `import:` entries. Removing the import feature must not remove its entries.

Before installing: copy the database (with its `-wal` and `-shm` files) off the phone, rehearse the update on that copy, then compare entry counts and totals before and after. Update in place; never uninstall or clear data.

## What the prototype does not prove

A script stands in for Gemini Nano, so it says nothing about real reading accuracy or speed. Ledger, messages and merchants are samples. It runs in a browser, so Android back, keyboard and large-text behaviour still need checking on the Pixel.
