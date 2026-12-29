# Security Policy — Focus gram

Focus gram is an unofficial, local-first, open-source patch fork of FeurStagram (GPLv3) for the Instagram Android app.

Because this project produces a modified APK that runs Instagram's own login and transport, security and supply-chain integrity are treated seriously.

## Trust Model & Security Posture

- **No credentials collected:** Focus gram does not collect, proxy, store, or transmit Instagram usernames, passwords, or session tokens. Authentication is handled directly by Instagram.
- **No backend or third-party analytics:** All Focus gram settings, schedules, alternatives, and aggregate counters stay local on the device (`SharedPreferences` file `feurstagram_prefs`).
- **No in-app auto-updater:** `UpdateChecker.UPDATES_ENABLED` is `false`, upstream release URLs are cleared, `showLatestNotes()` is guarded, and `REQUEST_INSTALL_PACKAGES` is excluded from Focus gram builds.
- **Debug bridge disabled by default:** `DebugBridgePatch` has `default = false` and is not applied in standard builds.
- **Permission parity:** Verified Focus gram builds match stock Instagram (`82 == 82` permissions; zero added capabilities).
- **Signing hygiene:** Keystores (`*.keystore`, `*.jks`, `*.p12`, `*.pfx`) and password files (`*.pass`) are excluded from Git. `scripts/build-win.ps1` passes signing passwords via temporary environment variables cleared in `finally`.

## What to Report

- Credential or token leakage
- Unexpected outbound network requests
- Suspicious or broken patch behavior
- Permission additions or signature/build integrity issues
- Vulnerabilities in build or patching scripts

## What Not to Report

General Instagram server/account issues unrelated to Focus gram patches.

## How to Report

Please avoid opening a public issue with sensitive details, account credentials, session tokens, keystores, or unredacted logs.

Open a minimal GitHub issue asking for a private communication channel (or use GitHub Private Vulnerability Reporting if enabled on the repository).

This project is experimental open-source software, not a guaranteed-safe or Meta-affiliated Instagram client. Users are strongly encouraged to inspect the source and build the APK themselves using a compatible, officially obtained Instagram APK they supply.
