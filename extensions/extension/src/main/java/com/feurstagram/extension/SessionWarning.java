package com.feurstagram.extension;

/**
 * Pure-Java logic for the once-per-session pre-expiry warning.
 * Keyed on a stable {@code sessionId} (NOT {@code timer_since}, which resets on
 * Pause/Resume) plus the active {@code thresholdMs}, so pause/resume never
 * creates a second warning opportunity while a genuinely new session warns again.
 */
final class SessionWarning {

    static final int DEFAULT_WARNING_MIN = 2;
    private static final long MIN_CLAMP_MS = 30_000L;

    private SessionWarning() {}

    /** Generate the next stable positive session identifier without overflowing <= 0. */
    static long nextSessionId(long currentId) {
        if (currentId <= 0L) return 1L;
        return currentId == Long.MAX_VALUE ? 1L : currentId + 1L;
    }

    /**
     * Effective warning threshold in milliseconds.
     * Returns 0 when disabled ({@code configuredWarningMinutes <= 0}).
     * For short sessions (&lt; 10 min), clamps to {@code max(30s, quota / 5)} so
     * a 5-minute session warns at 1 minute left instead of immediately at 2 min.
     */
    static long effectiveThresholdMs(int quotaMinutes, int configuredWarningMinutes) {
        if (configuredWarningMinutes <= 0 || quotaMinutes <= 0) return 0L;
        long configuredMs = configuredWarningMinutes * 60_000L;
        long quotaMs = quotaMinutes * 60_000L;
        long proportionalCap = Math.max(MIN_CLAMP_MS, quotaMs / 5L);
        return Math.min(configuredMs, proportionalCap);
    }

    /** Allowed warning choices in minutes (0 = off). */
    static int normalizeWarningMinutes(int minutes) {
        if (minutes <= 0) return 0;
        if (minutes <= 1) return 1;
        if (minutes <= 2) return 2;
        return 5;
    }

    /** Whether the pill should show subtle warning styling right now. */
    static boolean isInWarningWindow(long remainingMs, long thresholdMs) {
        return thresholdMs > 0L && remainingMs > 0L && remainingMs <= thresholdMs;
    }

    /**
     * Whether the pre-expiry warning card should fire right now.
     * Fires at most once per {@code (sessionId, thresholdMs)} pair.
     *
     * @param remainingMs           time left in the running session
     * @param thresholdMs           value from {@link #effectiveThresholdMs}
     * @param sessionId             stable identifier for this session (unchanged across pause/resume)
     * @param lastWarnedSessionId   sessionId of the last warning fired
     * @param lastWarnedThresholdMs thresholdMs of the last warning fired
     */
    static boolean shouldFire(long remainingMs, long thresholdMs, long sessionId,
                              long lastWarnedSessionId, long lastWarnedThresholdMs) {
        if (sessionId <= 0L) return false;
        if (sessionId == lastWarnedSessionId && thresholdMs == lastWarnedThresholdMs) return false;
        return isInWarningWindow(remainingMs, thresholdMs);
    }
}
