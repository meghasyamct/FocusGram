package com.feurstagram.extension;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure-Java recurring focus / quiet-hours schedule rule.
 *
 * <p><b>Interval semantics:</b> Half-open {@code [start, end)} in local minutes of day.
 * {@code startMinOfDay} is in {@code 0..1439} (inclusive). {@code endMinOfDay} is in
 * {@code 0..1440} (exclusive), where {@code 1440} represents end-of-day midnight
 * ({@code 24:00}) so ranges like {@code 22:00–24:00} and {@code 00:00–24:00} cover
 * minute {@code 1439} ({@code 23:59}) without a one-minute gap.
 * When {@code start == end}, the rule is treated as zero-length (inactive).
 *
 * <p><b>Timezone / DST:</b> This class evaluates abstract {@code (dayMonZero, minuteOfDay)}
 * values. The caller owns local timezone and DST clock mapping (e.g. via {@code Calendar}).
 *
 * <p>Uses simple escaped text serialization so no external JSON library is needed.
 */
final class ScheduleRule {

    static final int MAX_RULES = 10;
    static final int MAX_LABEL_LEN = 40;
    static final int MINUTES_PER_DAY = 1440;
    static final int ALL_DAYS_MASK = 0x7F;
    static final int WEEKDAYS_MASK = 0x1F; // Mon..Fri

    final String id;
    final String label;
    final boolean enabled;
    /** Start minute of day, 0..1439 (inclusive). */
    final int startMinOfDay;
    /** End minute of day, 0..1440 (exclusive; 1440 = 24:00 midnight). Same as start => inactive. */
    final int endMinOfDay;
    /** Bit 0 = Monday .. Bit 6 = Sunday. */
    final int dayMask;

    ScheduleRule(String id, String label, boolean enabled, int startMinOfDay, int endMinOfDay, int dayMask) {
        this.id = sanitizeField(id == null || id.trim().isEmpty() ? "s1" : id.trim(), 24);
        this.label = sanitizeField(label == null ? "" : label.trim(), MAX_LABEL_LEN);
        this.enabled = enabled;
        this.startMinOfDay = clampStart(startMinOfDay);
        this.endMinOfDay = clampEnd(endMinOfDay);
        this.dayMask = dayMask & ALL_DAYS_MASK;
    }

    private static int clampStart(int min) {
        if (min < 0) return 0;
        if (min >= MINUTES_PER_DAY) return MINUTES_PER_DAY - 1;
        return min;
    }

    private static int clampEnd(int min) {
        if (min < 0) return 0;
        if (min > MINUTES_PER_DAY) return MINUTES_PER_DAY;
        return min;
    }

    /** Convert java.util.Calendar.DAY_OF_WEEK (Sun=1..Sat=7) to Mon=0..Sun=6. */
    static int calendarDayToMondayZero(int calendarDayOfWeek) {
        return (calendarDayOfWeek + 5) % 7;
    }

    /** True if this rule blocks unlocking at the given day (Mon=0..Sun=6) and minute (0..1439). */
    boolean isActive(int dayMonZero, int minuteOfDay) {
        if (!enabled || dayMask == 0 || startMinOfDay == endMinOfDay) return false;
        if (dayMonZero < 0 || dayMonZero > 6 || minuteOfDay < 0 || minuteOfDay > 1439) return false;

        if (startMinOfDay < endMinOfDay) {
            // Same-day window: [start, end) on enabled days.
            return hasDay(dayMonZero) && minuteOfDay >= startMinOfDay && minuteOfDay < endMinOfDay;
        }
        // Overnight window crossing midnight:
        //   - evening portion [start, 1440) belongs to today's bit
        //   - morning portion [0, end) belongs to yesterday's bit (wraps Sun->Mon)
        if (minuteOfDay >= startMinOfDay) {
            return hasDay(dayMonZero);
        }
        if (minuteOfDay < endMinOfDay) {
            int prevDay = (dayMonZero + 6) % 7;
            return hasDay(prevDay);
        }
        return false;
    }

    private boolean hasDay(int dayMonZero) {
        return (dayMask & (1 << dayMonZero)) != 0;
    }

    /** Returns the first active rule at the given time, or null if unlocking is allowed. */
    static ScheduleRule activeRule(List<ScheduleRule> rules, int dayMonZero, int minuteOfDay) {
        if (rules == null) return null;
        for (ScheduleRule rule : rules) {
            if (rule != null && rule.isActive(dayMonZero, minuteOfDay)) return rule;
        }
        return null;
    }

    /** "09:00" or "24:00" formatted 24-hour time string. */
    static String formatTime(int minuteOfDay) {
        int m = clampEnd(minuteOfDay);
        int hh = m / 60;
        int mm = m % 60;
        return (hh < 10 ? "0" : "") + hh + ":" + (mm < 10 ? "0" : "") + mm;
    }

    String formatWindow() {
        return formatTime(startMinOfDay) + "–" + formatTime(endMinOfDay);
    }

    String formatDays() {
        if (dayMask == ALL_DAYS_MASK) return "Every day";
        if (dayMask == WEEKDAYS_MASK) return "Weekdays";
        if (dayMask == (0x60)) return "Weekends";
        String[] names = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if ((dayMask & (1 << i)) != 0) {
                if (out.length() > 0) out.append(", ");
                out.append(names[i]);
            }
        }
        return out.length() == 0 ? "No days" : out.toString();
    }

    /**
     * Format: one rule per line, pipe-delimited:
     * id|enabled(0/1)|startMin|endMin|dayMask|label
     */
    static String toStorageString(List<ScheduleRule> rules) {
        if (rules == null || rules.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (ScheduleRule r : rules) {
            if (r == null || count >= MAX_RULES) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(sanitizeField(r.id, 24)).append('|')
                    .append(r.enabled ? '1' : '0').append('|')
                    .append(r.startMinOfDay).append('|')
                    .append(r.endMinOfDay).append('|')
                    .append(r.dayMask).append('|')
                    .append(sanitizeField(r.label, MAX_LABEL_LEN));
            count++;
        }
        return sb.toString();
    }

    /** Defensively parse stored schedule string; skips malformed lines without throwing. */
    static List<ScheduleRule> parseList(String raw) {
        List<ScheduleRule> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) return out;
        String[] lines = raw.split("\n");
        for (String line : lines) {
            if (out.size() >= MAX_RULES) break;
            if (line == null || line.trim().isEmpty()) continue;
            String[] parts = line.split("\\|", 6);
            if (parts.length < 5) continue;
            try {
                String id = parts[0].trim();
                boolean enabled = "1".equals(parts[1].trim());
                int start = Integer.parseInt(parts[2].trim());
                int end = Integer.parseInt(parts[3].trim());
                int mask = Integer.parseInt(parts[4].trim());
                String label = parts.length >= 6 ? parts[5].trim() : "";
                if (id.isEmpty()) continue;
                out.add(new ScheduleRule(id, label, enabled, start, end, mask));
            } catch (NumberFormatException ignored) {
                // Skip malformed entry safely.
            }
        }
        return out;
    }

    /** Strip delimiter/control characters so serialization stays lossless and injection-safe. */
    static String sanitizeField(String value, int maxLen) {
        if (value == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < value.length() && sb.length() < maxLen; i++) {
            char c = value.charAt(i);
            if (c == '|' || c == '\n' || c == '\r' || c < 32) continue;
            sb.append(c);
        }
        return sb.toString().trim();
    }
}
