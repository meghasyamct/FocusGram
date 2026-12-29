# Known Limitations & Unverified Items (`v0.1.0-alpha.1`)

**Focus gram `v0.1.0-alpha.1` is an experimental, source-only external-testing alpha.** The 7-day personal dogfooding period has **not started**, and this build is **not** production-ready or guaranteed safe.

Please read the items below honestly before testing or reporting duplicates.

---

## 1. Currently Unverified / Open Items (NOT Marked Passed)

The following behaviors are implemented (and covered by desktop JVM unit tests where pure Java) but have **not** been verified end-to-end on the current alpha build:

1. **Intention memory-window expiry (`Every time`, `5/15/30 min`, `Rest of active session`):** Wall-clock expiry timing has not been verified end-to-end on device. Note: `Rest of active session` currently computes `nowMs + sessionRemainingMs`, so pausing and resuming before that wall-clock timestamp elapses skips re-prompting.
2. **Forget remembered intention:** Button action and immediate re-prompt behavior after clearing memory are not yet live-verified. Also note: by current design, clearing memory resets expiry (`valid_until = 0`) while keeping the last choice label visible in the subtitle.
3. **Custom activity removal & goal-reminder CRUD:** Adding custom activities, persisting them across force-stop, seeing them rotate on the Alternatives card, removing them, and setting/clearing a personal goal reminder are not yet live-verified.
4. **`TimerPill` pre-expiry warning & monochrome dot indicator:** The once-per-session warning card (`Pause & exit` / `Keep going`), Pause/Resume non-double-warn behavior, subtle white warning stroke, and the **Monochrome pill dot** toggle have not yet been verified live on a running session pill.
5. **`Continue anyway` behavior on Alternatives Card:** Only **Another idea** rotation and **I'll try this** have been verified live; tapping **Continue anyway** through to optional pause/unlock has not yet been re-verified on the current build.
6. **DM shared-post regression on the current candidate:** Earlier builds fixed regular DM shared posts being dropped when `block_feed = true`, but DM shared posts and Reels have not yet been re-opened on the current `v0.1.0-alpha.1` build.
7. **Stock Instagram coexistence:** Side-by-side coexistence with official `com.instagram.android` was verified on the upstream baseline, not on the current `v0.1.0-alpha.1` candidate (official Instagram was not installed on the test device during the latest run).
8. **`U-1` exhausted-timer status message:** `TimerSettings` was updated to show `"Used up until the next refill"` when `remainingMs() <= 0`, but this message has not yet been observed live on device at `0 min left`.
9. **`U-3` button text wrapping (cosmetic):** On the Alternatives Card, the outlined **`Continue anyway`** button wraps onto two lines (`Continue` / `anyway`) and slightly crowds its rounded pill border on `1080x2408`. Readable and tappable; queued for a small polish pass.

---

## 2. Architectural & Platform Limitations

- **Client modification, not an independent backend:** Focus gram patches the official Android Instagram client. Instagram continues to handle login, authentication, servers, and normal account traffic directly.
- **No cross-app / Android-wide interception:** Because Focus gram runs strictly inside the Instagram app process (no `SYSTEM_ALERT_WINDOW`, `UsageStatsManager`, or Accessibility Service), it cannot detect or block launches of other apps or intercept system-level unlocks.
- **Pinned Instagram version:** Patches currently target Instagram **`458.0.0.58.163` (`arm64-v8a`)**. Newer Instagram releases may break Morphe bytecode fingerprints, view IDs (such as the Profile header shortcut), or response parsing.
- **Active focus schedule scope:** Active schedules block **starting or resuming** unlock sessions through the Intention Gate; they do not automatically terminate an already-running session mid-window.
- **No in-app updater:** Upstream auto-updates are intentionally disabled (`UPDATES_ENABLED = false`) and `REQUEST_INSTALL_PACKAGES` is excluded. Updates require rebuilding with the same signing key and running `adb install -r`.
- **Internal naming compatibility:** Package namespace `com.feurstagram.extension` and `SharedPreferences` file `feurstagram_prefs` are intentionally retained for upgrade continuity and upstream patch compatibility.
- **Non-official client risks:** Unofficial modified APKs are not affiliated with or endorsed by Meta/Instagram and may violate Instagram's Terms of Service. Use a dedicated test account during alpha testing.
- **Local-only privacy boundary:** Focus gram adds no backend, AI API, or analytics SDK of its own; however, it does not guarantee Instagram itself will accept a modified client or prevent server-side account flags.
- **7-day dogfooding status:** Not started.
