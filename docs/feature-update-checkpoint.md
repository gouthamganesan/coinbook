# Chit 0.4 verification · 11 November 2026

Build: `dist/Chit-0.4-debug.apk`, versionCode 4, package `dev.goutham.chit`. Installed on the physical Pixel with its ledger and preferences preserved. SHA-256: `89501de0494ddb2c682c8c8836b56476a0907b9bf92d44fdf19bd952146ba600`.

## Included

- Home feed sorted by transaction date and time. Same-day SMS receipt time can break ties and is labelled “Received”; delayed receipts retain their own displayed date without moving the transaction to another day. Missing time is explicitly “Time not recorded.”
- Shared duplicate protection across manual entry, SMS and statement import: exact source/reference matches are blocked; likely cross-source matches require review. “Use existing” revalidates the match before changing anything.
- Statement interpretation uses row-bound amount evidence. A discovered global amount-index bug assigned the ₹1,000 income amount to coffee and ₹100 to groceries; the corrected path validates each row against its own source evidence.
- Home / diamond Add / Insights navigation, live editable entry suggestions, custom categories, native date/time controls, safe keyboard/sheet layouts, and confirmed-only spending analytics.
- Local PDF/image/XLS/XLSX/CSV/text import with bounded readers, selectable review, extracted-text disclosure, cancellation and atomic selected saves. Only detected entries are shown; users must check them against the source.

## Verified

- 163 JVM/Robolectric tests pass with zero failures, errors or skips. Final app/test builds and Android lint pass.
- Nine Android instrumentation tests pass on current source: bundled image OCR, native PDF rows, encrypted PDF, wrong-password cleanup, XLS, XLSX, CSV, TXT, and PDF → review selection → SQLite bulk save → duplicate detection on reimport.
- The emulator pipeline test substitutes a model fixture at the inference boundary. Readers and SQLite operations are real; isolated test files/databases do not touch the ordinary ledger. Emulator success does not prove real Nano interpretation.
- **Physical Pixel, real Nano:** PDF, XLSX and screenshot fixtures each produced three rows with the expected ₹300 expense total and ₹1,000 income total. PDF source evidence and visible dates/categories were checked after the row-evidence fix. No synthetic entries were saved. The final installed APK passed a further PDF extraction and discard check, returning to Home. Temporary phone settings were restored from their saved original value and synthetic Downloads files removed.
- **Physical Pixel, home feed:** received 7:40 pm appears before received 9:55 am within Yesterday. Receipt labels remain distinct from transaction times.
- Existing emulator Maestro captures cover normal/1.3 text scale, keyboard, editor sheet, calendar, Insights and file picking. Earlier captures live in `docs/verification/2026-11-10/` and contain synthetic emulator data.
- The final merged manifest has no INTERNET permission. Model/provider fixtures belong only to the test APK.

- Emulator Maestro exercised the shared duplicate dialog: Use existing returned without adding a row; Save as separate payment explicitly added one. An independent database check found exactly two ₹42.17 synthetic payments after three save attempts. The dialog was visually inspected. Current screenshots are in `docs/verification/2026-11-11/`.
## Limits

- OCR and model extraction can omit or misinterpret rows. The successful synthetic fixtures do not establish accuracy across real banks and statement layouts; review remains required before saving.
- Nano generation requires compatible Android/AICore hardware and a foreground app. Protected PDFs require Android 15+ and the correct password. File limits and supported workflows are documented in [consumer workflows](consumer-workflows.md).

Reusable emulator flows live in `tests/maestro/`; synthetic sources and expected totals are in `tests/fixtures/statements/README.txt`. Emulator flows may create synthetic manual entries and must not be run against the user's ledger unchanged. AVD `Chit_Pixel_Test` is retained for future checks.
