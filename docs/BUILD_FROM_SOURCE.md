# Build from Source — Focus gram

Building from source lets you inspect every patch and sign with your own persistent key. Never bundle or redistribute proprietary Instagram APKs.

## Requirements

- **JDK 21** (`JAVA_HOME` configured)
- **Android SDK** (`ANDROID_HOME` set, `platform-tools`, `platforms`, `build-tools`)
- **Git** and **Python 3** (for desktop JVM tests & patch report summary)
- **GitHub token (`read:packages`)** to fetch the Morphe registry dependency, placed in `~/.gradle/gradle.properties`:
  ```properties
  gpr.user=<your-github-username>
  gpr.key=<token-with-read:packages>
  ```
- **Local CLI tools** under gitignored `tools/`:
  - `morphe-desktop-*.jar` (patcher CLI)
  - `APKEditor-*.jar` (if merging split `.apkm`/`.xapk`/`.apks` bundles)
- **Compatible Instagram APK** (`arm64-v8a`, currently tested against `458.0.0.58.163`) supplied by you from a trusted source.

## Windows Build (Recommended — `scripts/build-win.ps1`)

`scripts/build-win.ps1` handles Windows `.bat`/`.exe` SDK tools, cached APKEditor merges, and `-Xmx3g` memory limits suitable for 8 GB RAM laptops.

### Development build (`Focus gram Dev`)
```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\build-win.ps1 custominsta.apkm -Dev -ExcludeInstallPermission -NoDaemon
```
- Output: `focusgram-dev.apk`
- Package ID: `com.instagram.android.focusgram.dev`
- App label: `Focus gram Dev`
- Excludes `REQUEST_INSTALL_PACKAGES` (matches disabled in-app updater).

### Clone build (`Focus gram`)
```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\build-win.ps1 custominsta.apkm -Clone -ExcludeInstallPermission -NoDaemon
```
- Output: `focusgram.apk`
- Package ID: `com.instagram.android.focusgram` (defaulted explicitly by `build-win.ps1`; override with `-PackageName` / `-AppName` if desired)
- App label: `Focus gram`

Add `-Install` to run `adb install -r` automatically after signing. Never pass `-DebugBridge` for daily-driver or release builds.

## Persistent Signing Key

- Store your keystore **outside Git** (never commit `*.keystore`, `*.jks`, `*.p12`, `*.pfx`, or `*.pass`).
- `scripts/build-win.ps1` automatically detects `~/.focusgram/focusgram-dev.keystore` + `~/.focusgram/focusgram-dev.pass` (or explicit `FOCUSGRAM_KEYSTORE`, `FOCUSGRAM_KEYSTORE_PASS`, `FOCUSGRAM_KEY_ALIAS`, `FOCUSGRAM_KEY_PASS` env vars).
- Passwords are handed to `apksigner.bat` via temporary environment variables cleared in `finally`, never on the command line.
- Keep the same signing key across builds so `adb install -r` updates in place without wiping app data.

## Desktop Verification Tests

Run all pure-Java / JVM test suites before building:
```powershell
python -m unittest discover -s tests -p "test_*.py" -v
```

## Linux / macOS Build

Upstream `build.sh` remains available for reference; pass `--clone` (or `--dev`) with explicit package/app-name flags and `-d "Install-packages permission"` to match Focus gram V1.

## Upstream Attribution

Build tooling is adapted from [FeurStagram](https://github.com/jean-voila/FeurStagram) (GPLv3) and [Morphe](https://morphe.software) (GPLv3). See [NOTICE](../NOTICE) and [LICENSE](../LICENSE).
