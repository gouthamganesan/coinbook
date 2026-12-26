# Chit 0.4.2 motion and floating navigation

Installed over the existing Pixel app with ledger data preserved. Artifact: `dist/Chit-0.4.2-debug.apk`. SHA-256: `f1340cd4cb4af10213f0804563b8136f0c3879aa5044140d57a825ce37b39b3a`.

## Behaviour

- Home/Insights crossfade in 180 ms. Add/import arrive with a short vertical transition; nested settings use directional horizontal motion. Exits are quicker than entrances. No bounce, blur or layout-size animation.
- A stable themed backdrop prevents window flashes. Compose handles animation interruption and Android duration scale, including zero.
- Saveable screen state preserves Home scroll, Insights filters and unfinished Add forms across Import/Back. Outgoing screens lose accessibility/input and Back ownership immediately.
- Editor close/save/discard awaits native sheet dismissal. Successful persistence precedes dismissal; dirty sheets remain open for a discard decision.
- The continuous tonal dock floats over Home and Insights with no surrounding scrim. Bottom content padding lets the last row scroll fully above it. The solid dock consumes touches instead of opening covered rows.

## Verification

Build and Android lint pass. The 163 existing unit/Robolectric tests passed after transition integration. Pixel Maestro covered repeated tab changes, nested Settings/Back, Add/Back and hold-to-import/Back. Emulator checks preserved an unsaved manual draft across Import/Back, kept dirty editor text after Keep editing, saved a synthetic edit, and dismissed its sheet. An initial exact-text selector failed because input was inserted before part of the old text; inspecting the screen confirmed the text was retained, and the corrected test completed. No real Pixel ledger entries were changed.

The same navigation checks pass with animator_duration_scale=0 on the emulator. The emulator setting was restored afterward. Final floating-bar navigation was checked separately; business logic was unchanged by that layout adjustment.

Pixel debug-build frame sample: 752 rendered frames after warm-up; median 5 ms, p90 10 ms, p95 17 ms, p99 77 ms. Android reported 33 janky frames (4.39%). This confirms responsive typical frames but does not establish jank-free 120 Hz performance; cold composition, JIT and debug/automation overhead remain in scope. This is a manual development measurement, not a release Macrobenchmark. Source reports: `verification/2026-11-11/motion/`.

## References

[Android Compose animation guidance](https://developer.android.com/develop/ui/compose/animation/quick-guide) recommends native APIs and draw/placement work rather than repeatedly recomposing or remeasuring whole layouts. [AnimatedContent guidance](https://developer.android.com/develop/ui/compose/animation/composables-modifiers) supplies state-driven transitions and outgoing-content lifetime. Native Material sheets retain their built-in animation behaviour.
