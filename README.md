<div align="center">
  <img src="docs/banner.png" alt="Coinbook: know where your money goes. Built with Android, Kotlin and Gemini Nano" width="100%">
  <br><br>

[![Android](https://img.shields.io/badge/Android-12%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](build.gradle.kts)
[![On-device AI](https://img.shields.io/badge/On--device_AI-Gemini_Nano-141414?style=flat-square&logo=googlegemini&logoColor=white)](app/src/main/java/dev/goutham/chit/LocalEngine.kt)
[![Internet permission: none](https://img.shields.io/badge/Internet_permission-none-0B6B48?style=flat-square)](app/src/main/AndroidManifest.xml)
[![License: MIT](https://img.shields.io/badge/License-MIT-383E39?style=flat-square)](LICENSE)

**Your bank already texts you every payment. Coinbook turns those messages into a spending record, without them leaving your phone.**
</div>

<table>
  <tr>
    <td width="25%"><img src="docs/screens/today.webp" alt="Today: ₹550 spent, with the day's payments listed below"></td>
    <td width="25%"><img src="docs/screens/check.webp" alt="Check: a bank message, suggested categories and a button to count it"></td>
    <td width="25%"><img src="docs/screens/month.webp" alt="Month: a calendar shaded by how much was spent each day"></td>
    <td width="25%"><img src="docs/screens/ask.webp" alt="Ask: where did my money go last week, answered with a total and a breakdown"></td>
  </tr>
  <tr>
    <td align="center"><b>Today</b><br>What you spent, day by day</td>
    <td align="center"><b>Check</b><br>Only what it's unsure of</td>
    <td align="center"><b>Month</b><br>Where it all went</td>
    <td align="center"><b>Ask</b><br>Plain questions, real totals</td>
  </tr>
</table>

<p align="center"><sub>Screenshots use made-up data.</sub></p>

## Why

Expense apps usually ask for one of two things: your patience, to type in every payment, or your bank messages, sent to someone's server. Coinbook asks for neither. It reads the messages on the phone, and the app has no internet permission, so it cannot send them anywhere itself.

## What it does

- **Fills itself in.** Reads bank SMS as they arrive and adds the payment, payee and time.
- **Asks only when unsure.** Anything unclear waits in Check, next to the original message. It isn't counted until you say so.
- **Skips double counting.** Credit card bills are left out, and a duplicate links back to its original.
- **Takes a sentence.** "90 auto and 140 lunch yesterday" becomes two entries.
- **Answers questions.** "Where did my money go last week?" gets a total and a breakdown.
- **Learns your bank's wording.** Count a new kind of message once and the next one like it is recognised.
- **Fits how you spend.** An overall budget and one per category, your own categories, icons and order, splits, four accent colours, dark mode and CSV export.

## How it works

<img src="docs/how-it-works.png" alt="Flowchart. Bank SMS: passcodes are dropped, then known wording is read by regex and anything else by Gemini Nano. If the date and category are sure it goes to the ledger; if not, it waits in the Check tab for you. Typed sentences are read by Gemini Nano, or plain rules, and you review them before saving. The ledger is SQLite on the phone, and code adds up every total." width="100%">

**The model reads; it never does the maths.** Gemini Nano handles wording. Code does every sum, and an amount is accepted only if it appears in the message or sentence it came from.

## Run it

You need Android Studio and a phone on Android 12 or later. Nano works only on phones that support it. Without it, known bank messages and typed sentences still work.

```sh
export JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home'
./gradlew assembleDebug testDebugUnitTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

To update, install over the top. Uninstalling deletes your data, and there is no cloud copy. [Keeping the data](docs/redesign/workflows.md#keeping-the-data-on-the-phone) covers what must not change between versions.

## Limits

- Built around Indian banks and rupees. Foreign currency is not converted.
- One-time passcodes are dropped before anything is stored.
- Your data is only as safe as your phone. Exported CSV files are plain text and go wherever you save them.

<details>
<summary><b>Finding your way around the code</b></summary>
<br>

Everything is in [`app/src/main/java/dev/goutham/chit`](app/src/main/java/dev/goutham/chit).

| File | Job |
| --- | --- |
| [`LedgerStore`](app/src/main/java/dev/goutham/chit/LedgerStore.kt) | SQLite, whole-paise amounts, the message queue, splits, undo and migrations |
| [`BankFormats`](app/src/main/java/dev/goutham/chit/BankFormats.kt) | Known bank wording, trusted only from bank sender IDs |
| [`LearnedFormats`](app/src/main/java/dev/goutham/chit/LearnedFormats.kt) | Turns a message you counted into a pattern for the next one |
| [`LocalEngine`](app/src/main/java/dev/goutham/chit/LocalEngine.kt) | Gemini Nano. Messages wait while the model is missing or busy |
| [`LedgerRules`](app/src/main/java/dev/goutham/chit/LedgerRules.kt) | Checks amounts and dates against the source text |
| [`PlainReader`](app/src/main/java/dev/goutham/chit/PlainReader.kt) | Reads a typed sentence when Nano is unavailable or slow |
| [`Ask`](app/src/main/java/dev/goutham/chit/Ask.kt) | Questions. Drops any sentence from Nano that has a number it wasn't given |
| [`CategorySuggestions`](app/src/main/java/dev/goutham/chit/CategorySuggestions.kt) | Ranks categories from the message, payee and past choices |
| [`Money`](app/src/main/java/dev/goutham/chit/Money.kt) | Daily and monthly totals |

The app was called Chit, then Podhum. The package is still `dev.goutham.chit`, because changing it would install a separate, empty app. Older notes in `docs/` describe 0.4.x, including the statement import removed in 0.5.0.

To redraw the icon, run `scripts/render_icon.sh`; for the banner, `python3 docs/generate_banner.py`; for the how-it-works picture, `scripts/render_how_it_works.sh`.

</details>

## Licence

[MIT](LICENSE) for Coinbook's own code. Fonts, icons and brand marks keep their own terms, listed in the [third-party notices](THIRD_PARTY_NOTICES.md). Coinbook is not affiliated with Google, JetBrains or any bank.
