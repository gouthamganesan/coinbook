# Podhum

A private Android expense ledger that runs entirely on the phone. Bank messages and one typed sentence put money in; the app says what's left and asks only when it is unsure. It has no internet permission.

Formerly Chit. The package is still `dev.goutham.chit`, so updates keep existing data.

## Run

```sh
JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew assembleDebug testDebugUnitTest lintDebug
adb -s <serial> install -r app/build/outputs/apk/debug/app-debug.apk
```

Never uninstall or clear data to update. Read [keeping the data](docs/redesign/workflows.md#keeping-the-data-on-the-phone) first: the database is schema 6 since 0.6.0, and older versions cannot open it.

## Screens

- **Today:** what's left for the day, or how far over the month is, plus that day's entries.
- **Check:** uncertain bank messages one at a time. Count, split, or leave out, each with undo.
- **Month:** a calendar shaded by spending, with categories and payees.
- **Add or ask:** one box for "90 auto and 140 lunch yesterday" and "how much on coffee this month?". Questions it can't add up are refused.

## Code

- `LedgerStore`: SQLite, integer paise, SMS queue, splits, undo and migrations.
- `LocalEngine`: Gemini Nano. Messages wait, without using up attempts, while the model is missing or busy.
- `PlainReader`: rules that read a typed sentence when Nano is unavailable or slow.
- `LedgerRules`: money and date evidence. Every amount, from Nano or rules, must appear in the source text.
- `BankFormats`: known bank wording, read without the model. Trusted only from bank sender IDs.
- `LearnedFormats`: turns a bank message you counted in Check into a pattern for the next one like it.
- `CategorySuggestions`: ranks categories from the message, payee and past choices.
- `PayeeName`: repairs names like "Sent Rs.250.00" for display using the bank's "To NAME" line.
- `Money`: every total and answer. The model never does arithmetic.
- `PodhumApp`, `ChitViewModel`, `Components`, `Theme`: the shell and shared UI.

## Limits

One-time passcodes are dropped before storage. Foreign currency is not converted. Nano needs a supported phone; an emulator shows everything except its reading accuracy.

Older notes in `docs/` describe 0.4.x, including the statement import removed in 0.5.0.
