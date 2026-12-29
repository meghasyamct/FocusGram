# Focus gram

**Intentional Instagram for Android** — a free, local-first, open-source fork of [FeurStagram](https://github.com/jean-voila/FeurStagram) (GPLv3) that keeps Instagram useful for messaging, searching, posting, and profiles while reducing automatic scrolling.

> **Important boundary:** Focus gram customizes the Android Instagram client by applying auditable bytecode patches to a user-supplied Instagram APK. It does **not** implement an independent Instagram backend or replace Instagram's login, servers, or transport. It is **not affiliated with or endorsed by Meta, Instagram, FeurStagram, Morphe, or Piko.**

---

## What It Keeps vs. Blocks (Default "Intentional Mode")

| Kept open by default | Blocked / reduced by default |
| --- | --- |
| Direct Messages (including shared posts & Reels) | Endless Home Feed |
| Stories (optional) | Reels surfaces |
| Search & Profiles | Explore |
| Notifications | Suggested content & ads |
| Uploading / posting | Home & Reels bottom navigation tabs |

Defaults apply only to genuinely fresh installations (`PrefsMigration` schema v4) and remain user-customizable. Existing saved preferences are preserved across upgrades.

## Focus gram Additions (On Top of FeurStagram)

- **Intention Gate** (`Settings → Content → Intention Gate`): Calm checkpoint before starting or resuming an unlock session (`Reply to someone`, `Search for something`, `Upload content`, `Entertainment`, `Just checking`, `I'm bored`), with configurable memory window (`Every time`, `5/15/30 min`, `Rest of active session`), optional `3s`/`5s` breathing pause, `Forget remembered intention`, and local prompt count.
- **Personalised Alternatives** (`Settings → Content → Alternatives`): Offline library of 28 short (1–5 min) activities across 7 triggers and 7 interest tags, plus optional personal goal reminder and custom activities (no AI API, no network). Shown when choosing `Just checking` or `I'm bored`.
- **Focus Schedules** (`Settings → Content → Focus schedules`): Recurring quiet-hour rules (same-day and overnight crossing midnight, half-open `[start, end)` supporting `24:00`) that block unlocking during configured windows.
- **Session Warnings & Pill Polish**: Once-per-session pre-expiry warning dialog (`Off`, `1/2/5 min`, keyed on stable `sessionId` so Pause/Resume never double-warns), optional monochrome pill dot, and subtle warning border.
- **Fork Safety & Cleanups**:
  - Upstream auto-updater disabled (`UpdateChecker.UPDATES_ENABLED = false`) and `REQUEST_INSTALL_PACKAGES` excluded from builds.
  - Upstream promo dialog (`NewAccountPage` / `@feurapps`) suppressed and URL cleared.
  - DM shared-post deserialisation fix (`Block.replaceFeedItemType` no longer drops regular `media_or_ad` posts globally when `block_feed` is on).
  - Exact permission parity with stock Instagram (`82 == 82`, zero added permissions).

## Current Status (`v0.1.0-alpha.1` — Experimental Source Alpha)

- **Experimental software:** Focus gram is an early external-testing alpha, **not** a production-ready or guaranteed-safe Instagram client. The 7-day dogfooding period has not started yet.
- **Desktop JVM test suites:** `7/7` suites (`10/10` tests) passing.
- **Android extension compile & patch build:** `18/18` patches applied (`Debug bridge` and `Install-packages permission` skipped).
- **Known gaps & unverified items:** See [docs/KNOWN_LIMITATIONS.md](docs/KNOWN_LIMITATIONS.md) before testing.

## Reporting Bugs & Feedback

If you encounter a bug or unexpected Instagram restriction, open a GitHub issue following [docs/TESTING.md](docs/TESTING.md#reporting-a-bug). Please redact account names, DMs, access tokens, and personal details from screenshots and logs.

## Documentation

- [Testing Guide (`v0.1.0-alpha.1`)](docs/TESTING.md)
- [Known Limitations & Unverified Items](docs/KNOWN_LIMITATIONS.md)
- [Installation Guide](docs/INSTALL.md)
- [Build from Source](docs/BUILD_FROM_SOURCE.md)
- [Privacy](docs/PRIVACY.md)
- [Security Policy](SECURITY.md)
- [How It Works (upstream architecture notes)](docs/HOW_IT_WORKS.md)
- [Design System](docs/DESIGN.md)
- [GPLv3 Notice & Attribution](NOTICE) · [License](LICENSE)

## License & Distribution (GPLv3)

Focus gram is licensed under the **GNU General Public License v3.0** (see [LICENSE](LICENSE) and [NOTICE](NOTICE)).

- **Upstream credits:** Built on [FeurStagram](https://github.com/jean-voila/FeurStagram) (GPLv3), [Morphe](https://morphe.software) (GPLv3, referenced descriptively per Section 7c), and patch approaches adapted from [Piko](https://github.com/crimera/piko) (GPLv3).
- **No proprietary APKs:** This repository does **not** supply or redistribute official Instagram APKs (`*.apk`, `*.apkm`). Users must supply their own compatible, officially obtained copy when building.
- **No prebuilt signing keys:** Never share or reuse someone else's signing key. Build and sign locally with your own keystore kept outside Git.
- **If distributing modified builds:** GPLv3 requires providing the corresponding source code (`public-beta` modifications and build scripts) along with `LICENSE` and `NOTICE`.
- **Internal compatibility:** Package namespace `com.feurstagram.extension` and preference file `feurstagram_prefs` are intentionally retained for upgrade continuity and upstream patch compatibility.
