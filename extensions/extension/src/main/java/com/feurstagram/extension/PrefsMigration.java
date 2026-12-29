package com.feurstagram.extension;

import java.util.HashMap;
import java.util.Map;

/**
 * Pure-Java versioned preference migration planner for Focus gram.
 * Zero Android imports so every fresh/upgrade/corrupt scenario is unit-tested
 * on desktop JDK 21 before touching a device.
 *
 * <p><b>Schema versions ({@code defaults_version}):</b>
 * <ul>
 *   <li>Missing / empty file: genuinely fresh installation → write Intentional Mode defaults.</li>
 *   <li>Missing marker on non-empty file, or {@code 1..2}: legacy upstream FeurStagram install →
 *       preserve existing saved choices and lock in upstream's implicit defaults for unset keys.</li>
 *   <li>{@code 3}: Phase 2 Focus gram install → preserve every existing saved choice untouched;
 *       only stamp missing Phase 4.1 metadata (e.g. stable {@code timer_session_id} if mid-session).</li>
 *   <li>{@code >= 4}: current schema → no-op.</li>
 * </ul>
 */
final class PrefsMigration {

    static final String DEFAULTS_KEY = "defaults_version";
    static final int CURRENT_VERSION = 4;

    // --- Stable preference key constants (single source of truth) ---
    static final String KEY_INTENTION_ENABLED = "intention_gate_enabled";
    static final String KEY_INTENTION_MEMORY_MIN = "intention_memory_min";
    static final String KEY_INTENTION_PAUSE_SEC = "intention_pause_sec";
    static final String KEY_INTENTION_LAST_CHOICE = "intention_last_choice";
    static final String KEY_INTENTION_VALID_UNTIL = "intention_valid_until";

    static final String KEY_TIMER_SESSION_ID = "timer_session_id";
    static final String KEY_TIMER_WARN_MIN = "timer_warn_min";
    static final String KEY_TIMER_WARNED_SESSION_ID = "timer_warned_session_id";
    static final String KEY_TIMER_WARNED_THRESHOLD_MS = "timer_warned_threshold_ms";
    static final String KEY_TIMER_INTENTION = "timer_intention";
    static final String KEY_PILL_MONOCHROME_DOTS = "pill_monochrome_dots";

    static final String KEY_SCHEDULES = "schedules_v1";

    static final String KEY_ALT_SETUP_DONE = "alt_setup_done";
    static final String KEY_ALT_INTERESTS = "alt_interests";
    static final String KEY_ALT_GOAL = "alt_goal";
    static final String KEY_ALT_CUSTOM = "alt_custom_v1";
    static final String KEY_ALT_LAST_ID = "alt_last_id";

    static final String KEY_STATS_GATE_SHOWN = "local_stats_gate_shown";
    static final String KEY_STATS_ALT_CHOSEN = "local_stats_alt_chosen";

    private static final String STATE_RUNNING = "running";
    private static final String STATE_PAUSED = "paused";

    private PrefsMigration() {}

    /**
     * Compute the exact key writes required to migrate {@code existing} to {@link #CURRENT_VERSION}.
     * Returns an empty map when already current. Never mutates {@code existing}.
     */
    static Map<String, Object> plan(Map<String, ?> existing) {
        Map<String, Object> writes = new HashMap<>();
        boolean isEmpty = existing == null || existing.isEmpty();
        int version = readVersion(existing);

        if (!isEmpty && version >= CURRENT_VERSION) {
            return writes; // Already migrated; preserve everything.
        }

        if (isEmpty) {
            // Genuinely fresh installation: apply explicit Intentional Mode defaults.
            writes.put("block_feed", Boolean.TRUE);
            writes.put("block_explore", Boolean.TRUE);
            writes.put("block_reels", Boolean.TRUE);
            writes.put("block_friends_lane", Boolean.TRUE);
            writes.put("block_stories", Boolean.FALSE);
            writes.put("block_instants", Boolean.TRUE);
            writes.put("block_notes", Boolean.TRUE);
            writes.put("block_suggested", Boolean.TRUE);
            writes.put("block_ads", Boolean.TRUE);
            writes.put("block_comments", Boolean.FALSE);
            writes.put("block_notifications", Boolean.FALSE);
            writes.put("block_threads", Boolean.TRUE);
            writes.put("nav_show_home", Boolean.FALSE);
            writes.put("nav_show_reels", Boolean.FALSE);
            writes.put("landing_page", "direct");

            writes.put(KEY_INTENTION_ENABLED, Boolean.TRUE);
            writes.put(KEY_INTENTION_MEMORY_MIN, IntentionPolicy.DEFAULT_MEMORY_MIN);
            writes.put(KEY_INTENTION_PAUSE_SEC, IntentionPolicy.DEFAULT_PAUSE_SEC);
            writes.put(KEY_TIMER_WARN_MIN, SessionWarning.DEFAULT_WARNING_MIN);
            writes.put(KEY_PILL_MONOCHROME_DOTS, Boolean.FALSE);
            writes.put(KEY_TIMER_SESSION_ID, 0L);
            writes.put(DEFAULTS_KEY, CURRENT_VERSION);
            return writes;
        }

        // Existing installation (never overwrite explicitly stored values).
        if (version <= 2) {
            // Legacy upstream FeurStagram v0/v1/v2: lock in implicit upstream defaults
            // so upgrading to Focus gram does not silently flip saved experience.
            if (!existing.containsKey("block_reels")) {
                writes.put("block_reels", Boolean.TRUE);
            }
            if (!existing.containsKey("nav_show_home")) {
                writes.put("nav_show_home", Boolean.TRUE);
            }
            if (!existing.containsKey("landing_page")) {
                writes.put("landing_page", "home");
            }
        }

        // Phase 2 (v3) and legacy (<=2): initialize missing Phase 4.1 keys safely.
        if (!existing.containsKey(KEY_INTENTION_ENABLED)) {
            writes.put(KEY_INTENTION_ENABLED, Boolean.TRUE);
        }
        if (!existing.containsKey(KEY_INTENTION_MEMORY_MIN)) {
            writes.put(KEY_INTENTION_MEMORY_MIN, IntentionPolicy.DEFAULT_MEMORY_MIN);
        }
        if (!existing.containsKey(KEY_INTENTION_PAUSE_SEC)) {
            writes.put(KEY_INTENTION_PAUSE_SEC, IntentionPolicy.DEFAULT_PAUSE_SEC);
        }
        if (!existing.containsKey(KEY_TIMER_WARN_MIN)) {
            writes.put(KEY_TIMER_WARN_MIN, SessionWarning.DEFAULT_WARNING_MIN);
        }
        if (!existing.containsKey(KEY_PILL_MONOCHROME_DOTS)) {
            writes.put(KEY_PILL_MONOCHROME_DOTS, Boolean.FALSE);
        }

        // Preserve any in-progress timer session across upgrade by assigning a stable ID.
        if (!existing.containsKey(KEY_TIMER_SESSION_ID)) {
            Object stateObj = existing.get("timer_state");
            boolean activeSession = STATE_RUNNING.equals(stateObj) || STATE_PAUSED.equals(stateObj);
            writes.put(KEY_TIMER_SESSION_ID, activeSession ? 1L : 0L);
        }

        writes.put(DEFAULTS_KEY, CURRENT_VERSION);
        return writes;
    }

    /** Safely read integer defaults_version; returns 0 if absent or malformed. */
    static int readVersion(Map<String, ?> existing) {
        if (existing == null) return 0;
        Object raw = existing.get(DEFAULTS_KEY);
        if (raw instanceof Integer) return (Integer) raw;
        if (raw instanceof Long) {
            long v = (Long) raw;
            if (v < 0L) return 0;
            return v > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) v;
        }
        return 0;
    }

    /** True if every rule that was enabled at baseline stays enabled (and present) in {@code next}. */
    static boolean schedulesRespectLock(java.util.List<ScheduleRule> baseline,
                                        java.util.List<ScheduleRule> next) {
        if (baseline == null || baseline.isEmpty()) return true;
        Map<String, ScheduleRule> nextById = new HashMap<>();
        if (next != null) {
            for (ScheduleRule r : next) {
                if (r != null) nextById.put(r.id, r);
            }
        }
        for (ScheduleRule base : baseline) {
            if (base == null || !base.enabled) continue;
            ScheduleRule candidate = nextById.get(base.id);
            if (candidate == null || !candidate.enabled) return false;
            // Start/end/days of a locked active rule cannot be altered to loosen it.
            if (candidate.startMinOfDay != base.startMinOfDay
                    || candidate.endMinOfDay != base.endMinOfDay
                    || (candidate.dayMask & base.dayMask) != base.dayMask) {
                return false;
            }
        }
        return true;
    }
}
