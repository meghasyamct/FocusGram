package com.feurstagram.extension;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure-Java deterministic/seeded picker for Personalised Alternatives.
 * Priority:
 *   1. Custom or built-in items matching BOTH trigger and a selected interest tag
 *   2. Custom or built-in items matching the trigger
 *   3. Any built-in item (fallback so the card is never empty)
 * Always avoids repeating {@code lastShownId} when more than one candidate exists.
 */
final class AlternativePicker {

    private AlternativePicker() {}

    static AlternativeLibrary.ActivityItem pick(
            String trigger,
            Set<String> interests,
            List<AlternativeLibrary.ActivityItem> customItems,
            String lastShownId,
            int seedIndex
    ) {
        String targetTrigger = AlternativeLibrary.isValidTrigger(trigger)
                ? trigger : AlternativeLibrary.TRIGGER_BORED;
        Set<String> safeInterests = interests == null ? Collections.<String>emptySet() : interests;

        List<AlternativeLibrary.ActivityItem> pool = new ArrayList<>(AlternativeLibrary.builtIn());
        if (customItems != null) {
            for (AlternativeLibrary.ActivityItem c : customItems) {
                if (c != null) pool.add(c);
            }
        }

        List<AlternativeLibrary.ActivityItem> exact = new ArrayList<>();
        List<AlternativeLibrary.ActivityItem> byTrigger = new ArrayList<>();

        for (AlternativeLibrary.ActivityItem item : pool) {
            if (!targetTrigger.equals(item.trigger)) continue;
            byTrigger.add(item);
            if (item.custom || safeInterests.contains(item.tag)) {
                exact.add(item);
            }
        }

        List<AlternativeLibrary.ActivityItem> chosen =
                !exact.isEmpty() ? exact : (!byTrigger.isEmpty() ? byTrigger : pool);

        List<AlternativeLibrary.ActivityItem> nonRepeating = filterOutLast(chosen, lastShownId);
        if (nonRepeating.isEmpty() && chosen == exact && byTrigger.size() > 1) {
            nonRepeating = filterOutLast(byTrigger, lastShownId);
        }
        List<AlternativeLibrary.ActivityItem> finalPool = nonRepeating.isEmpty() ? chosen : nonRepeating;
        int idx = Math.floorMod(seedIndex, finalPool.size());
        return finalPool.get(idx);
    }

    private static List<AlternativeLibrary.ActivityItem> filterOutLast(
            List<AlternativeLibrary.ActivityItem> items, String lastShownId) {
        List<AlternativeLibrary.ActivityItem> out = new ArrayList<>();
        for (AlternativeLibrary.ActivityItem item : items) {
            if (lastShownId == null || !lastShownId.equals(item.id)) {
                out.add(item);
            }
        }
        return out;
    }

    /** Parse comma-separated interest tags ("tech,reading") into a Set. */
    static Set<String> parseInterests(String raw) {
        Set<String> out = new HashSet<>();
        if (raw == null || raw.trim().isEmpty()) return out;
        for (String part : raw.split(",")) {
            String tag = part.trim();
            for (String allowed : AlternativeLibrary.ALL_TAGS) {
                if (allowed.equals(tag)) {
                    out.add(tag);
                    break;
                }
            }
        }
        return out;
    }

    /** Serialize interest tags deterministically into comma-separated string. */
    static String formatInterests(Set<String> interests) {
        if (interests == null || interests.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String allowed : AlternativeLibrary.ALL_TAGS) {
            if (interests.contains(allowed)) {
                if (sb.length() > 0) sb.append(',');
                sb.append(allowed);
            }
        }
        return sb.toString();
    }
}
