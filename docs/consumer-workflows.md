# Consumer workflows

Home, + Add and Insights replace the earlier Home composer and no-tabs layout. The original budget composition, tonal feed and pink rupee launcher icon remain.

## Add and review

Tap + to open the editable entry form. A short description can prefill it after a pause; subsequent suggestions preserve fields already changed by the user. Date/time use native pickers. Nothing is saved until the explicit save action. Manual entry works without SMS permission or available Nano.

Home sorts by transaction date and time, newest first. SMS receipt time is labelled “Received” when transaction time is unavailable; entries with no time say “Time not recorded.”

SMS-derived review entries stay in Home and outside totals until confirmed. Choose a category, check any duplicate/direction warning, and save. Receipt time is labeled separately from transaction date. Original source is expandable; exclude/delete are under More. Custom categories can be created during correction and renamed in Settings without losing associations.

Manual entry and review confirmation check for existing payments. Exact matches cannot be added twice. For likely matches, compare the two records and choose Use existing or Save as separate payment. Using an existing payment excludes a redundant saved review entry while preserving its original evidence; an unsaved duplicate is simply not added.

## Insights

Choose Day, Week, Month or Year, move between periods, or choose a date. Weeks start Monday. Totals use confirmed entries only and separate gross expenses, received money and net flow. Refunds are received money; they do not silently reduce gross expenses.

Daily/monthly chart bars expose exact amounts. Category breakdowns and top payees use expenses only; selecting a category narrows its editable expense list. Current totals include today. Comparisons exclude today and match equal counts of completed calendar days with the previous period; visible dates explain shortened month/year comparisons. Missing records can affect comparisons. No forecast is generated.

## Advanced import

Choose up to six files or paste transaction text. Supported sources are PDF, screenshots/images, XLSX, legacy XLS, CSV and TXT/TSV. Bundled on-device OCR reads images and PDF pages without usable native text. Android 15+ can open password-protected PDFs with the supplied password; older versions require an unlocked copy.

Limits are explicit: 20 MB per file, 30 PDF pages or workbook sheets, 2 million extracted characters per document and 100,000 pasted characters. Excel additionally limits 10,000 rows, 256 columns, 2,000 archive parts, 8 MB per XML part and 32 MB total XML reads. XML document declarations are rejected; archive entries are never extracted to paths. Cached source copies are deleted even on failure or cancellation.

Review the selectable candidate batch, extracted evidence, OCR warnings and date/debit/credit interpretation before saving. Exact source or transaction-reference matches are blocked; possible duplicates against manual, SMS and imported entries start deselected. Explicitly select a possible duplicate only when it is a separate payment. Detection is conservative, so matching transactions from different sources still need judgment. Stopping or a failed part can leave a clearly labeled partial batch. Unsaved candidates do not affect the budget.

## Messages and privacy

SMS access is optional. Incoming messages queue durably. Known bank wording is read as soon as it arrives, without Nano; anything else waits for the app, because Nano runs only in the foreground.

What a new message does, when alerts are on:

- **Known payee, card bill or certain repeat:** filed or left out by the same rules as in the app. No alert.
- **New payee:** "₹480 to KAVERI STORES. What was this for?", with the two likeliest categories and More. More opens only the category sheet, over the app in front.
- **Unclear date, own-money transfer or possible repeat:** shows the payment but offers no categories. Tap it to settle it in Check.
- **Wording the rules can't read:** the plain "New payment" alert.

Counting from a notification saves exactly as Check does. It then says "Counted as Groceries" with Undo for 30 seconds. Each waiting payment has its own notification, grouped, and it goes when that payment is settled. Opening one without settling it leaves it there. After a restart of the phone the notifications are gone, but the payments still wait in Check.

Category and Undo buttons need the phone unlocked, and notifications are not copied to a watch. The lock screen shows generic words only if the phone is set to hide sensitive notification content; otherwise Android shows the amount and payee there too. With alerts off, new payees wait for Nano in the app as before. Closing the app cancels unfinished inference while preserving committed work. OTP bodies are discarded before persistence. Privacy/export and excluded entries remain in Settings.

The app has no Internet permission or cloud inference. Android/AICore model download and availability are platform requirements. Gemini Nano generation requires supported hardware; an emulator cannot validate it.

## Verification scope

Unit tests cover ledger arithmetic, category persistence, source grounding, draft cancellation, period comparisons, statement readers and resource limits. Synthetic import fixtures are in `tests/fixtures/statements/`; they contain only Codex Test Bank/Store data. Expected fixture totals are INR 300 expenses and INR 1,000 received. The protected PDF password is `chit-test-password`.

Earlier physical Pixel checks established the prior home/review/settings layout, icon alignment, keyboard safety and live Nano typing. They do not establish the newer Add, Insights and statement-import flows. Emulator tests can verify readers, selection, manual correction and persistence; real Nano interpretation and incoming-message notification delivery require compatible physical-device checks. Record new results separately when completed.
