# Installation Guide — Focus gram

Focus gram is built locally from your own legitimate Instagram APK (proprietary Instagram binaries are never bundled). See [Build from source](BUILD_FROM_SOURCE.md) to produce an APK.

## Package Identities

| Build | Package ID | Label | Purpose |
| --- | --- | --- | --- |
| **Focus gram Dev** (`-Dev`) | `com.instagram.android.focusgram.dev` | `Focus gram Dev` | Testing with a dedicated test account alongside other installs |
| **Focus gram** (`-Clone`) | `com.instagram.android.focusgram` | `Focus gram` | Side-by-side daily-driver install alongside stock Instagram |

Both packages stay isolated from official `com.instagram.android`.

## Recommended Installation Flow

1. Build with `-ExcludeInstallPermission` and your persistent signing keystore (kept outside Git).
2. Connect your phone with USB debugging enabled and install in place:
   ```powershell
   adb install -r focusgram-dev.apk
   ```
3. Launch **Focus gram Dev** and sign in with a **dedicated test account** during testing.
4. Open Focus gram settings:
   - Tap the **Focus gram icon** in your own **Profile** header (next to the menu button), **or**
   - **Long-press the first visible icon** on the bottom navigation bar (with Home hidden by default, this is typically Search).
5. Review settings under `Content`:
   - **Blocked surfaces**
   - **Intention Gate**
   - **Alternatives**
   - **Unlock timer**
   - **Focus schedules**

## Updates

Focus gram disables the upstream in-app auto-updater (`UPDATES_ENABLED = false`) and omits `REQUEST_INSTALL_PACKAGES`. To update, rebuild using the **same signing key** and run `adb install -r <apk>` so your settings and session persist.

## Troubleshooting

- **Signature mismatch / data loss:** Android refuses in-place updates signed with a different key. Always reuse your backed-up persistent keystore.
- **Broken patch or missing Profile button:** Future Instagram versions may shift obfuscated fingerprints or view IDs. Check `build/patch-report-dev.json` and use the bottom-bar long-press fallback to open settings.
- **Using a modified client:** Unofficial modified APKs are not endorsed by Meta/Instagram and may violate Instagram's Terms of Service. Use at your own risk.
