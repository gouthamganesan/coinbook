# Chit · Material You

Native Compose Material 3, preserving the original prototype's open balance, wavy progress, tonal ledger, sculpted category icons and pink rupee launcher icon. This is an everyday finance tool: spending, evidence and the next action stay clear.

## Color, type and icons

All UI uses Material color roles. Wallpaper derives light/dark colors from Android; Peony and Obsidian provide saved alternatives. Appearance independently follows System, Light or Dark.

Peony light: primary #984266, primary container #FFD8E6, on-container #5E1D3C, surface #FFF8FA, on-surface #282127. Peony dark: primary #FFB0CE, container #71304F, surface #191317, on-surface #F1E0E7. Obsidian uses graphite and neutral lavender, including dark on-container #E9E4EB.

Google Sans Flex supplies the Material type scale. Home balance uses 58sp normal weight and -2sp tracking. Category symbols are centered vector drawables in 24dp viewports, independent of text scaling. Their 48dp containers use rounded, asymmetric or scalloped shapes. No emoji substitutes.

## Navigation and entry

Home and Insights are the bottom destinations, with a prominent central + action and an advanced-import shortcut. The bottom bar is a continuous soft tonal dock with rounded outer corners; the raised diamond Add button overlaps its top edge without a cut-out, border or gap. Home and Insights content scrolls behind the dock without a surrounding scrim; bottom list padding keeps the final item reachable. The solid dock intercepts taps so hidden rows cannot open through it. The reference image supplies geometry only: keep the saved Material You palette. Active destinations use a compact primary-colour icon indicator and semibold label, never a high-contrast full-tab block. This supersedes the former no-tabs layout and persistent Home composer. Home retains the month chip, circular Settings gear, open budget and grouped feed; no model-status label appears there.

+ opens a dedicated Add entry screen. A natural-language description can prefill an editable form after a pause. User-edited fields remain authoritative. Amount, description, category, expense/income, date, optional time, payment method, reference and details can be corrected before the explicit save action. Native calendars and time pickers avoid raw date-entry syntax. The keyboard leaves the save action reachable; cancel/discard protects unsaved work.

Advanced import accepts up to six PDF, image, Excel, CSV or text files, plus pasted text. Source extraction, interpretation progress, warnings and the selectable candidate batch remain visible in one flow. Duplicate candidates are flagged and initially deselected; exact prior imports cannot be selected again. Only selected, confirmed entries reach the ledger. Partial failures are identified, and extracted source remains inspectable during review.

## Home, review and settings

The feed groups confirmed and review entries by day. Review rows explain that they are not counted; pending-only days say “Not counted yet,” and mixed days label confirmed totals. A compact category-first sheet shows the amount, payee, readable date and one Save expense/income action. Duplicate and uncertain-direction warnings appear before confirmation. Source evidence expands on demand; payment fields are editable; exclude/delete live under More.

SMS receipt time is labeled separately from transaction date/time. Custom category labels are shared across entry, import, review and Insights. Categories can be created during correction and renamed later without changing stable IDs.

Settings uses grouped preference rows for budget, appearance, categories, messages, privacy/export and local intelligence. Detail pages have fixed back navigation. Native sheets keep headers and actions within the status/camera and keyboard insets. System-bar contrast follows the selected appearance.

## Insights

Day, Monday-start Week, Month and Year share native segmented controls, previous/next navigation and a calendar anchor. Main totals include today; expenses, received money and net flow remain distinct. Category bars and top payees describe expenses only. Tapping a bar exposes its exact date/month and amount; category selection narrows the editable entry list.

Comparisons use equal numbers of completed calendar days in consecutive periods, explicitly display both date ranges, and exclude the ongoing today. Different-length months/years use the shorter matched window. A zero baseline never produces a percentage. No forecast or savings claim is inferred from sparse records. Charts expose textual summaries; empty and pending-only periods explain what is missing.

## Motion and verification

Material ripple, sheets and native controls supply feedback. Home/Insights crossfade in 180 ms; entry/import opens with a short 32dp vertical transition (260 ms), and nested pages use a 32dp directional transition (240 ms). Exits finish faster than entrances. Page size stays fixed; a stable themed backdrop prevents flashes. Screen scroll/filter/draft state survives navigation, and outgoing pages cannot receive input or Back. Editor dismissal awaits the native sheet hide animation after successful saves; dirty sheets require a discard decision. Animation follows Android duration scale, including zero. Controls maintain 48dp targets; type uses sp, icons use dp, and contrast uses on-role pairs.

Validate native captures in light/dark, portrait/landscape, large text and keyboard states. Emulator reader/manual-flow tests are useful but do not prove Nano generation or physical-device performance. Current verification evidence belongs in the workflow notes; this design document does not assert unperformed checks.
