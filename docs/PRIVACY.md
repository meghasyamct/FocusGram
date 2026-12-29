# Privacy — Focus gram

Focus gram is a free, local-first fork of [FeurStagram](https://github.com/jean-voila/FeurStagram) (GPLv3). It adds **no** backend, **no** AI API, **no** analytics SDK, and **no** outbound update checks.

## Data Stored Locally by Focus gram

All Focus gram state lives locally on the device in `SharedPreferences` (`feurstagram_prefs`, retained for upgrade compatibility):

- Feature toggles (`block_*`, `nav_show_*`, `landing_page`, `ghost_*`, `block_telemetry`, `grayscale`, `force_sdr`, `hide_toasts`)
- Intention Gate config & memory (`intention_gate_enabled`, `intention_memory_min`, `intention_pause_sec`, enum choice `intention_last_choice`, expiry timestamp `intention_valid_until`)
- Unlock timer & session warning state (`timer_*`, stable `timer_session_id`, last warned `(sessionId, thresholdMs)`, bound intention enum)
- Focus schedules (up to 10 sanitized rules: ID, enabled flag, start/end minutes, day bitmask, label ≤ 40 chars)
- Alternatives preferences (selected interest tags, optional goal reminder ≤ 80 chars, up to 50 custom activities ≤ 80 chars each, `lastAlternativeId`)
- Two local aggregate counters only (`stats_gate_shown`, `stats_alt_chosen`) — resettable from settings, zero timestamps or free-text history

## Network Behavior

- **No Focus gram server traffic:** Focus gram makes zero background requests. The upstream auto-updater is disabled (`UPDATES_ENABLED = false`, URLs cleared), and the upstream `@feurapps` promo dialog is suppressed with its URL cleared.
- **One optional user-clicked link:** **About & Licenses → View upstream FeurStagram on GitHub** opens the upstream repository in your browser only if you explicitly tap it.
- **Inherited Instagram transport:** Login, messaging, uploads, stories, and content fetching still use Instagram's official servers directly (Focus gram does not proxy or intercept credentials).
- **Inherited content/telemetry filtering:** Successful blocked-surface responses are filtered locally after reception; with **Block telemetry** enabled (Settings → Privacy, default on), Instagram analytics uploads are cancelled on-device without affecting sign-in, security checks, uploads, or messages. Ghost mode toggles remain off by default.

## Recommendations

- Inspect the source code and build Focus gram locally from your own legitimate Instagram APK.
- Focus gram is not affiliated with Meta, Instagram, Facebook, FeurStagram, Morphe, or Piko.
- Using a modified client does not guarantee acceptance by Instagram or prevent account restrictions.
