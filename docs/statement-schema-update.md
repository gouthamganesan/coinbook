# Statement schema update · Chit 0.4.3

The importer now establishes column roles before reading table transactions. A bank statement reference or narration number cannot be selected as a transaction amount.

## Workflow

1. Read Excel/CSV cells locally, preserving blank withdrawal/deposit columns, quoted multiline narration and reference text. Locate the header by labels, not a fixed row number or number of transactions.
2. Match built-in Date, Narration/Description, Withdrawal/Debit, Deposit/Credit, Reference, Value Date and Balance labels. The supplied HDFC export matches this schema without calling Nano.
3. For unfamiliar delimited tables, ask Nano once for a JSON map of column indices from a bounded header/sample. Validate distinct indices, amount-heading roles, dates and sample cells. Never execute model-generated code, formulas or expressions. Rejected mappings do not fall through to unconstrained amount extraction.
4. Programmatically read amounts exclusively from mapped withdrawal/deposit cells. Preserve transaction date separately from value date, narration/details, reference and explicit transaction time. Known merchant clues still suggest categories; other categories remain editable.
5. Check running balances and available summary debit/credit totals and counts. Ambiguous/redacted amounts and invalid dates are omitted with compact warnings. Balance/summary mismatches and inferred mappings start unselected. Review remains required, with existing duplicate safeguards and atomic selected saves.

Known tables do not depend on Nano availability or quota. Free-form messages retain source-grounded Nano interpretation. Mapping inference covers unfamiliar delimited tables with separate outflow/inflow columns; unsupported layouts and irrecoverably flattened PDFs ask for a clearer/original export instead of guessing.

## Actual HDFC template

Read-only inspection of the user-supplied XLSX confirmed the seven headers on row 21, an asterisk separator row, 125 dated transaction rows, a summary block, and empty trailing worksheet rows. Narration, references and amounts are replaced by `xxx`. The production XLSX reader and parser recognized the layout, made zero entries, and returned one compact 125-row redaction warning. No personal workbook contents were copied into the source, fixtures or APK. Redaction prevents validation of actual financial totals.

The generic local verification test is opt-in via `CHIT_TEST_HDFC_TEMPLATE`; it is skipped when no path is supplied. Other tests use invented transactions.

## Efficiency and limits

- Header parsing and duplicate checks run off the UI thread. Duplicates are indexed by source identity and amount/direction rather than repeatedly scanning every existing entry.
- Known table extraction has no Nano chunk/row limit. Regression tests cover 1, 125 and 2,500 transactions; controller selection/save tests cover 1,000.
- Retained safety bounds: 20 MB/file, 30 PDF pages/sheets, 10,000 workbook rows, 256 columns, bounded ZIP/XML expansion. Extracted document text now allows 2 million characters; pasted input remains 100,000.
- PDF/OCR geometry preserves empty cells and wrapped narration. Native PDF text with lost column geometry retries OCR. Large PDFs retain native resolution; smaller ones use bounded integer upscaling after fractional enlargement was observed shifting OCR header bounds. Ambiguous bank tables fail closed.
- CSV picker accepts Android's alternative text MIME types.

## Evidence

- 205 JVM/Robolectric tests and Android lint passed, including opt-in verification against the supplied redacted HDFC template.
- 11 isolated Android tests passed on Pixel: real XLS/XLSX/CSV/text/PDF/encrypted-PDF/OCR readers, synthetic HDFC PDF and screenshot column extraction, and selected-save/reimport duplicate pipeline. No real ledger entries were changed.
- Emulator visual review passed: synthetic CSV imports 3 rows, displays the column mapping, exact expenses ₹1,430 and income ₹50,000, and discards safely. Screenshots and logs are under `docs/verification/2026-11-11/statements/`.
- Real Nano schema generation was not re-run during the quota-limited session. Schema validation and failure handling were tested with controlled model responses.
- Initial PDF failures were fixed before delivery; they are not represented as successful first-pass results.

Reference: HDFC's own example distinguishes Withdrawal and Deposit columns, with Date/Narration and Closing Balance: https://www.hdfc.bank.in/terms-and-conditions (Average Monthly Balance, sample statement). The user's supplied export establishes the actual seven-column layout used here.
