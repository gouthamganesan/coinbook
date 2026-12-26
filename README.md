# Chit

A native, on-device Android expense ledger. Home shows the budget and feed; + opens an editable entry form; Insights explains confirmed spending. Advanced import reads statements and screenshots locally, then asks what to save. Compose renders the UI, Gemini Nano interprets supported source text, and deterministic Kotlin validates evidence and calculates totals. The app has no Internet permission.

## Run

Open this directory in Android Studio and use JDK 17+:

```sh
JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew assembleDebug testDebugUnitTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Keep package `dev.goutham.chit` and install over the existing app without clearing data. A restricted same-origin WebView performs the one-time legacy ledger/preferences migration transactionally, then destroys itself. It neither renders the old app nor erases its localStorage; failure leaves the original data intact for retry.

## Consumer flows

- **Home:** open monthly budget, confirmed/review feed sorted by date and time, and Settings. Every row shows a transaction time, an explicitly labelled SMS receipt time, or “Time not recorded.” Review entries remain outside totals until confirmed.
- **Add:** natural-language suggestions fill an editable form while preserving user edits. Native date/time pickers, custom categories and optional payment/reference/details support manual correction. Saving is explicit.
- **Insights:** Day/Week/Month/Year, calendar selection, expense/income/net totals, category bars, exact chart values, top payees and editable entries. Comparisons match completed calendar days and exclude the ongoing today.
- **Advanced import:** up to six PDF, image, XLSX, XLS, CSV or text files, plus pasted text. Review selected candidates, source evidence and duplicate warnings before saving. Nothing enters the budget during analysis.

File limits: 20 MB each, 30 PDF pages/workbook sheets and 2 million extracted characters per document (pasted input: 100,000). Excel also limits 10,000 rows, 256 columns and bounded archive/XML expansion. Protected PDFs require Android 15+ and the correct password; older devices need an unlocked copy. Bundled OCR handles screenshots and image-only PDF pages. OCR and interpretation can be wrong, so confirmation remains required. See [consumer workflows](docs/consumer-workflows.md) for exact limits and review behavior.

## Architecture

`LedgerStore` owns integer-paise SQLite entries, durable SMS queue, category IDs and preferences. Batch saves and message completion are transactional. Shared duplicate checks block exact source/reference matches and ask for review when a manual, SMS or statement entry may describe the same payment. “Use existing” rechecks the match before applying it.

`LedgerRules` extracts source money/date evidence. `LocalEngine` serializes Nano access and chooses grounded amounts; `ChitViewModel` manages cancellable drafts, corrections and deterministic queries. `Analytics` computes confirmed-only periods and comparisons. `StatementReader` handles bounded local extraction; `StructuredStatement` matches known bank columns, or validates a one-time Nano column schema, then reads transaction facts programmatically. `StatementImportController` manages background parsing, indexed duplicate review and selected saves; free-form sources retain bounded interpretation. Narration and reference numbers cannot become table amounts.

`ChitScreen`, `AddEntryScreen`, `InsightsScreen` and `StatementImportScreen` use Material 3, Google Sans Flex, native controls and saved appearance/category labels. `MainActivity` coordinates permissions, document pickers, migration and foreground lifecycle; `BankSmsReceiver` queues incoming messages and optional alerts.

## SMS and Nano limits

SMS access is optional. OTP bodies are discarded before persistence. Completed INR transactions can become entries; foreign currencies are not converted. Uncertain transfers, withdrawals and ambiguous payees require review. Refunds count as received money, separate from gross expenses.

Full Nano generation runs only while Chit is foregrounded and requires compatible Android/AICore hardware. Model availability/download is platform-controlled. Pixel 11 Pro has previously run real generation; an emulator can exercise file readers and manual interfaces but cannot prove Nano inference. There is no direct Rambler integration; Android keyboard dictation works normally.

## Verification

Statement schema update 0.4.3: known HDFC exports bypass Nano; unfamiliar table headings use a validated JSON mapping. See [statement schema verification](docs/statement-schema-update.md) and `dist/Chit-0.4.3-debug.apk`.

Motion and floating-navigation update 0.4.2 is installed on the Pixel; see [motion verification](docs/motion-update.md) and `dist/Chit-0.4.2-debug.apk`.

Run unit tests and lint. Coverage includes paise arithmetic, source grounding, Indian dates, SMS filtering/queues/migrations, custom categories, cancellation, batch persistence, period comparisons and real spreadsheet readers with malicious/oversized-input rejection. Physical-device and emulator results must be recorded with their actual scope; successful reader tests are not evidence of model extraction accuracy.

Version 0.4: 163 unit/Robolectric tests, 9 Android instrumentation tests, and Android lint pass. Physical Pixel Nano correctly read synthetic PDF, XLSX and screenshot statements. Emulator duplicate-review actions were exercised and database counts checked. Chit 0.4 is installed on the Pixel without clearing data. See [the verification checkpoint](docs/feature-update-checkpoint.md) and `dist/Chit-0.4-debug.apk`. Successful fixtures do not guarantee complete extraction of every statement.

Synthetic statement fixtures live in `tests/fixtures/statements/`, with expected totals in their README. SMS research and synthetic cases live in `docs/indian-bank-sms.md` and `app/src/test/resources/indian-bank-cases.json`. UI workflow notes live in `docs/consumer-workflows.md`. Earlier browser/icon assets remain references; runtime UI is native. Icon provenance is in `assets/chit-icon`.
