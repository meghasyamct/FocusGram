package com.feurstagram.extension;

/**
 * Pure-Java policy rules for the Focus gram Intention Gate.
 * No Android imports so it compiles and tests quickly on desktop JDK 21.
 */
final class IntentionPolicy {

    static final String REPLY = "REPLY";
    static final String SEARCH = "SEARCH";
    static final String UPLOAD = "UPLOAD";
    static final String ENTERTAINMENT = "ENTERTAINMENT";
    static final String JUST_CHECKING = "JUST_CHECKING";
    static final String BORED = "BORED";

    /** Memory window meaning "do not re-prompt for the rest of the active session". */
    static final int MEMORY_ACTIVE_SESSION = -1;
    /** Memory window meaning "ask on every gated action". */
    static final int MEMORY_ALWAYS_ASK = 0;
    static final int DEFAULT_MEMORY_MIN = 15;
    static final int DEFAULT_PAUSE_SEC = 0;

    static final String[] ALL_CHOICES = {
            REPLY, SEARCH, UPLOAD, ENTERTAINMENT, JUST_CHECKING, BORED,
    };

    private IntentionPolicy() {}

    static boolean isValidChoice(String choice) {
        if (choice == null) return false;
        for (String c : ALL_CHOICES) {
            if (c.equals(choice)) return true;
        }
        return false;
    }

    /** Whether this intention represents a focused utility action (vs. leisure/habit). */
    static boolean isSafePurpose(String choice) {
        return REPLY.equals(choice) || SEARCH.equals(choice) || UPLOAD.equals(choice);
    }

    /** Whether selecting this choice should route to the Personalised Alternatives card. */
    static boolean suggestsAlternative(String choice) {
        return JUST_CHECKING.equals(choice) || BORED.equals(choice);
    }

    /** Human-readable sentence-case label for UI cards and expanded TimerPill. */
    static String displayLabel(String choice) {
        if (choice == null) return "";
        switch (choice) {
            case REPLY: return "Reply to someone";
            case SEARCH: return "Search for something";
            case UPLOAD: return "Upload content";
            case ENTERTAINMENT: return "Entertainment";
            case JUST_CHECKING: return "Just checking";
            case BORED: return "I'm bored";
            default: return "";
        }
    }

    /** Short supporting description shown in the Intention Gate card. */
    static String supportingText(String choice) {
        if (choice == null) return "";
        switch (choice) {
            case REPLY: return "Messages are already open";
            case SEARCH: return "Find an account or post";
            case UPLOAD: return "Post a photo or story";
            case ENTERTAINMENT: return "Intentional break";
            case JUST_CHECKING: return "No specific reason";
            case BORED: return "Suggest an alternative";
            default: return "";
        }
    }

    /** Maps an Intention Gate choice to the best default Alternatives trigger category. */
    static String toAlternativeTrigger(String choice) {
        if (BORED.equals(choice)) return AlternativeLibrary.TRIGGER_BORED;
        if (JUST_CHECKING.equals(choice)) return AlternativeLibrary.TRIGGER_HABITUAL;
        return AlternativeLibrary.TRIGGER_BORED;
    }

    /** Allowed memory values: -1 (active session), 0 (always ask), 5, 15, 30. */
    static int normalizeMemoryMinutes(int minutes) {
        if (minutes == MEMORY_ACTIVE_SESSION) return MEMORY_ACTIVE_SESSION;
        if (minutes <= 0) return MEMORY_ALWAYS_ASK;
        if (minutes <= 5) return 5;
        if (minutes <= 15) return 15;
        return 30;
    }

    /** Allowed brief pause values: 0, 3, or 5 seconds. */
    static int normalizePauseSeconds(int seconds) {
        if (seconds <= 0) return 0;
        if (seconds <= 3) return 3;
        return 5;
    }

    /**
     * Whether a gated action should display the Intention Gate prompt right now.
     *
     * @param enabled        whether the Intention Gate toggle is on
     * @param memoryMinutes  configured memory window (-1 = active session, 0 = always, >0 = mins)
     * @param nowMs          current wall-clock epoch millis
     * @param validUntilMs   stored expiry epoch millis of the last answered intention
     * @param sessionRunning whether an Unlock timer session is currently running
     */
    static boolean shouldPrompt(boolean enabled, int memoryMinutes, long nowMs,
                                long validUntilMs, boolean sessionRunning) {
        if (!enabled) return false;
        int mem = normalizeMemoryMinutes(memoryMinutes);
        if (mem == MEMORY_ALWAYS_ASK) return true;
        if (mem == MEMORY_ACTIVE_SESSION && sessionRunning) return false;
        return validUntilMs <= nowMs;
    }

    /**
     * Compute the expiry timestamp for a newly chosen intention using saturating
     * arithmetic so extreme inputs never wrap negative.
     *
     * @param nowMs              current wall-clock epoch millis
     * @param memoryMinutes      configured memory window
     * @param sessionRemainingMs remaining ms in the session being started/resumed (0 if none)
     */
    static long computeValidUntil(long nowMs, int memoryMinutes, long sessionRemainingMs) {
        int mem = normalizeMemoryMinutes(memoryMinutes);
        if (mem == MEMORY_ALWAYS_ASK) return 0L;
        long delta = (mem == MEMORY_ACTIVE_SESSION)
                ? (sessionRemainingMs > 0L ? sessionRemainingMs : DEFAULT_MEMORY_MIN * 60_000L)
                : mem * 60_000L;
        return saturatingAdd(nowMs, delta);
    }

    /** Adds non-negative {@code delta} to {@code base}, clamping at {@link Long#MAX_VALUE}. */
    private static long saturatingAdd(long base, long delta) {
        if (delta <= 0L) return base;
        if (base > Long.MAX_VALUE - delta) return Long.MAX_VALUE;
        return base + delta;
    }

    /**
     * Permanent Lock rule for memory duration: may only become stricter (shorter
     * memory window / asking more often). ACTIVE_SESSION (-1) is treated as the
     * loosest option.
     */
    static boolean isMemoryTighterOrEqual(int currentMinutes, int nextMinutes) {
        int cur = normalizeMemoryMinutes(currentMinutes);
        int nxt = normalizeMemoryMinutes(nextMinutes);
        int curRank = cur == MEMORY_ACTIVE_SESSION ? Integer.MAX_VALUE : cur;
        int nxtRank = nxt == MEMORY_ACTIVE_SESSION ? Integer.MAX_VALUE : nxt;
        return nxtRank <= curRank;
    }
}
