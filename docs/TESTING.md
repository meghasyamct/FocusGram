# Testing Guide — Focus gram (`v0.1.0-alpha.1`)

Thank you for helping test **Focus gram**, an experimental source-only fork of [FeurStagram](https://github.com/jean-voila/FeurStagram) (GPLv3).

> **Important:** Focus gram is experimental software — **not** production-ready and **not** affiliated with or endorsed by Meta or Instagram. This repository does **not** distribute official Instagram APKs or prebuilt patched binaries. You must supply your own compatible, officially obtained Instagram APK and build locally with your own signing key.

---

## 1. Requirements & Supported Platform

- **Target Android device:** Android 9+ (`minSdk=28`), **`arm64-v8a`** (verified during alpha testing on Android 13 / API 33; `targetSdk=37` inherited from Instagram `458.0.0.58.163`)
- **Compatible Instagram input APK:** `com.instagram.android` **`458.0.0.58.163`** (`arm64-v8a`, supplied by you from a trusted official source — never commit or redistribute it)
- **Host build tools:**
  - **JDK 21** (`JAVA_HOME` configured)
  - **Android SDK** (`ANDROID_HOME` set, `platform-tools`, `platforms`, `build-tools`)
  - **Git** and **Python 3** (desktop JVM tests & patch report summary)
  - **GitHub token (`read:packages` scope)** in `~/.gradle/gradle.properties`:
    ```properties
    gpr.user=<your-github-username>
    gpr.key=<token-with-read:packages>
    ```
  - **Local CLI jars** placed under gitignored `tools/`:
    - `morphe-desktop-*.jar` (patcher CLI)
    - `APKEditor-*.jar` (only needed if merging split `.apkm` / `.xapk` / `.apks` bundles)

---

## 2. Building Locally

### Windows (`scripts/build-win.ps1`)
```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\build-win.ps1 <path-to-instagram.apkm> -Dev -ExcludeInstallPermission -NoDaemon
```
- Produces `focusgram-dev.apk` (`com.instagram.android.focusgram.dev`, label `Focus gram Dev`).
- Uses `-Xmx3g` (safe on 8 GB RAM laptops) and excludes `REQUEST_INSTALL_PACKAGES` (upstream auto-updater is disabled).
- For a separate side-by-side install outside dev testing, replace `-Dev` with `-Clone` (`com.instagram.android.focusgram`, label `Focus gram`).
- Never pass `-DebugBridge` for daily-driver use.

### Linux / macOS (`build.sh`)
Upstream `build.sh` is included for reference. Pass `--dev` (or `--clone`) with explicit package/app-name options and disable `Install-packages permission` (`-d "Install-packages permission"`) to match Focus gram's V1 configuration.

### Desktop Verification Tests (Optional Before Building)
```powershell
python -m unittest discover -s tests -p "test_*.py" -v
```
Expected: `7` suites / `10` tests passing.

---

## 3. Install, Update, Backup & Uninstall Precautions

- **Dedicated test account:** Use a dedicated test account during alpha testing. Unofficial modified clients may violate Instagram's Terms of Service.
- **Keep your own signing key outside Git:** Generate and back up your own keystore (`*.keystore` / `*.jks` / `*.p12`). Never share your keystore or password, and never commit it.
  - Windows `scripts/build-win.ps1` reads `FOCUSGRAM_KEYSTORE`, `FOCUSGRAM_KEYSTORE_PASS`, `FOCUSGRAM_KEY_ALIAS`, `FOCUSGRAM_KEY_PASS` (or `~/.focusgram/focusgram-dev.keystore` + `~/.focusgram/focusgram-dev.pass`).
- **Updating in place:** Always rebuild and sign with the **same keystore**, then run `adb install -r focusgram-dev.apk`. Switching signing keys forces an uninstall and wipes local settings/sessions.
- **Permanent Lock:** Do **not** enable **Permanent lock** unless you intend to test irreversible locking on disposable app data (clearing app data or reinstalling is required to undo it).
- **Backup & Uninstall:** Focus gram stores settings locally in `SharedPreferences` (`feurstagram_prefs`). Uninstalling deletes local settings, schedules, custom alternatives, and counters. Official Instagram account data stays on Instagram's servers.

---

## 4. What to Test

Open Focus gram settings by tapping the **Focus gram icon** in your own **Profile** header (next to the menu button), or by **long-pressing the first visible icon** on the bottom navigation bar.

Focus areas for `v0.1.0-alpha.1` (especially items listed in [KNOWN_LIMITATIONS.md](KNOWN_LIMITATIONS.md)):
1. **Intention Gate:** All 6 choices, cancel paths (**Never mind**, Back, outside tap), `3s`/`5s` pauses, memory-window expiry (`Every time`, `5/15/30 min`, `Rest of active session`), **Forget remembered intention**, and **Reset local count**.
2. **Alternatives:** Trigger via **I'm bored** / **Just checking**, **Another idea** rotation, **I'll try this** vs **Continue anyway**, custom activity add/remove, and goal reminder CRUD.
3. **Focus schedules:** Create, toggle, remove, overnight boundaries (`22:00–07:00`, `24:00`), and `"Focus schedule active"` blocking.
4. **Unlock timer & pill:** Start, pause, resume, skip, expiry, `U-1` exhausted message (`0 min left`), pre-expiry warning once-per-session behavior, and **Monochrome pill dot**.
5. **Instagram regressions:** DMs, shared image/video posts & Reels inside DMs (with Home Feed blocked), Search, Profiles, Notifications, and side-by-side coexistence with official Instagram.

---

## 5. Reporting a Bug

Open an issue on GitHub with:
1. **Build details:** Focus gram commit/tag (e.g., `v0.1.0-alpha.1`), Instagram input version (`458.0.0.58.163`), Android version, and device model.
2. **Steps to reproduce:** Exact starting screen, settings enabled, and taps performed.
3. **Expected vs. actual behavior.**
4. **Logs (if available):** Focused `adb logcat` snippet matching `FocusGram`, `AndroidRuntime`, or `FATAL`.

> [!WARNING]
> **Privacy & redaction warning:** Before attaching **any** screenshot, screen recording, or `logcat` excerpt, **redact account names, profile photos, DMs, email addresses, device serial numbers, access tokens, and any personal information.** Never post passwords, 2FA codes, keystores, or raw preference dumps.
