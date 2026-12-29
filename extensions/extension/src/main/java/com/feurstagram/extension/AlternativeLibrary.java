package com.feurstagram.extension;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Pure-Java offline library of short (1–5 min), non-addictive alternative activities
 * categorized by trigger/need and interest tag. Zero network, zero AI, zero streaks.
 */
final class AlternativeLibrary {

    static final String TRIGGER_BORED = "bored";
    static final String TRIGGER_STIMULATION = "need_stimulation";
    static final String TRIGGER_STRESSED = "stressed";
    static final String TRIGGER_AVOIDING = "avoiding_work";
    static final String TRIGGER_LONELY = "lonely";
    static final String TRIGGER_TIRED = "tired";
    static final String TRIGGER_HABITUAL = "habitual";

    static final String[] ALL_TRIGGERS = {
            TRIGGER_BORED, TRIGGER_STIMULATION, TRIGGER_STRESSED,
            TRIGGER_AVOIDING, TRIGGER_LONELY, TRIGGER_TIRED, TRIGGER_HABITUAL,
    };

    static final String TAG_TECH = "tech";
    static final String TAG_READING = "reading";
    static final String TAG_MOVEMENT = "movement";
    static final String TAG_CREATIVE = "creative";
    static final String TAG_SOCIAL = "social";
    static final String TAG_REST = "rest";
    static final String TAG_LEARNING = "learning";

    static final String[] ALL_TAGS = {
            TAG_TECH, TAG_READING, TAG_MOVEMENT, TAG_CREATIVE, TAG_SOCIAL, TAG_REST, TAG_LEARNING,
    };

    static final int MAX_CUSTOM_ITEMS = 50;
    static final int MAX_TITLE_LEN = 80;
    static final int MAX_GOAL_LEN = 80;

    static final class ActivityItem {
        final String id;
        final String title;
        final String action;
        final String trigger;
        final String tag;
        final int durationMin;
        final boolean custom;

        ActivityItem(String id, String title, String action, String trigger,
                     String tag, int durationMin, boolean custom) {
            this.id = id;
            this.title = title;
            this.action = action;
            this.trigger = trigger;
            this.tag = tag;
            this.durationMin = Math.max(1, Math.min(15, durationMin));
            this.custom = custom;
        }
    }

    private static final List<ActivityItem> BUILT_IN = Collections.unmodifiableList(Arrays.asList(
            // --- bored (4) ---
            new ActivityItem("b1", "One tiny curiosity", "Think of one thing you wondered about today and write it in a quick note to look up later.", TRIGGER_BORED, TAG_LEARNING, 2, false),
            new ActivityItem("b2", "Two-page read", "Pick up a book or saved long-form article and read just two pages — then stop.", TRIGGER_BORED, TAG_READING, 3, false),
            new ActivityItem("b3", "Quick doodle", "Grab paper and sketch whatever is right in front of you for two minutes.", TRIGGER_BORED, TAG_CREATIVE, 2, false),
            new ActivityItem("b4", "Mini tech tidy", "Delete 5 old screenshots or close unused browser tabs on your phone.", TRIGGER_BORED, TAG_TECH, 2, false),
            // --- need_stimulation (4) ---
            new ActivityItem("s1", "Reset your posture", "Stand up, roll your shoulders 10 times, and do 10 slow squats or calf raises.", TRIGGER_STIMULATION, TAG_MOVEMENT, 2, false),
            new ActivityItem("s2", "Change rooms", "Walk to a window or another room, look at something far away, and drink a glass of water.", TRIGGER_STIMULATION, TAG_MOVEMENT, 2, false),
            new ActivityItem("s3", "Mini logic prompt", "Try mentally listing 5 capital cities or 5 tools in reverse alphabetical order.", TRIGGER_STIMULATION, TAG_LEARNING, 2, false),
            new ActivityItem("s4", "One-minute cleanup", "Clear one small surface near you (desk corner, keyboard, or pocket).", TRIGGER_STIMULATION, TAG_CREATIVE, 1, false),
            // --- stressed (4) ---
            new ActivityItem("r1", "Slow exhale breathing", "Inhale for 4 seconds, exhale for 6 seconds — repeat 6 times with relaxed shoulders.", TRIGGER_STRESSED, TAG_REST, 1, false),
            new ActivityItem("r2", "Step away from screen", "Put the phone face down for 3 minutes and focus on three sounds you can hear.", TRIGGER_STRESSED, TAG_REST, 3, false),
            new ActivityItem("r3", "Brain dump one line", "Write down the single thing weighing on your mind right now in one plain sentence.", TRIGGER_STRESSED, TAG_READING, 2, false),
            new ActivityItem("r4", "Short walk loop", "Walk calmly to the end of the hall or outside for 3 minutes without headphones.", TRIGGER_STRESSED, TAG_MOVEMENT, 3, false),
            // --- avoiding_work (4) ---
            new ActivityItem("a1", "Two-minute starter", "Open the file or notebook you were avoiding and do just the very first tiny step.", TRIGGER_AVOIDING, TAG_LEARNING, 2, false),
            new ActivityItem("a2", "Shrink the task", "Write down the smallest possible piece of your task that takes under 5 minutes.", TRIGGER_AVOIDING, TAG_TECH, 1, false),
            new ActivityItem("a3", "Clear one blocker", "Name what feels stuck about the task — unclear instruction, boredom, or fatigue.", TRIGGER_AVOIDING, TAG_READING, 1, false),
            new ActivityItem("a4", "Sketch the outline", "Jot 3 rough bullet points on paper before worrying about doing it neatly.", TRIGGER_AVOIDING, TAG_CREATIVE, 2, false),
            // --- lonely (4) ---
            new ActivityItem("l1", "Message a real friend", "Send one specific check-in text to someone you actually want to hear from.", TRIGGER_LONELY, TAG_SOCIAL, 2, false),
            new ActivityItem("l2", "Voice note hello", "Record a 20-second voice note for a friend or family member instead of scrolling.", TRIGGER_LONELY, TAG_SOCIAL, 1, false),
            new ActivityItem("l3", "Plan one catch-up", "Pick one person and ask if they're free for coffee or a short call this week.", TRIGGER_LONELY, TAG_SOCIAL, 2, false),
            new ActivityItem("l4", "Say hello nearby", "Take 2 minutes to chat with someone in the same house, office, or hostel.", TRIGGER_LONELY, TAG_SOCIAL, 2, false),
            // --- tired (4) ---
            new ActivityItem("t1", "Eyes off screen", "Close your eyes or look 20 feet away for 60 seconds so your eyes can rest.", TRIGGER_TIRED, TAG_REST, 1, false),
            new ActivityItem("t2", "Water and stretch", "Drink half a glass of water and gently stretch your neck and wrists.", TRIGGER_TIRED, TAG_MOVEMENT, 2, false),
            new ActivityItem("t3", "Dim and wind down", "Lower screen brightness, set the phone down, and take 5 slow breaths.", TRIGGER_TIRED, TAG_REST, 2, false),
            new ActivityItem("t4", "Light offline pause", "Sit comfortably with no screen at all for 3 minutes — rest beats scrolling.", TRIGGER_TIRED, TAG_REST, 3, false),
            // --- habitual (4) ---
            new ActivityItem("h1", "Ten-second pause", "Lock the screen for 10 seconds and ask: did I actually want to open anything?", TRIGGER_HABITUAL, TAG_REST, 1, false),
            new ActivityItem("h2", "Check one goal note", "Glance at your top priority for today, then put the phone back in your pocket.", TRIGGER_HABITUAL, TAG_LEARNING, 1, false),
            new ActivityItem("h3", "Quick posture reset", "Drop your jaw, relax your shoulders, and place the phone face down for 1 minute.", TRIGGER_HABITUAL, TAG_MOVEMENT, 1, false),
            new ActivityItem("h4", "Pick an intentional window", "If you still want a break, decide the exact minute count first before opening.", TRIGGER_HABITUAL, TAG_TECH, 1, false)
    ));

    private AlternativeLibrary() {}

    static List<ActivityItem> builtIn() {
        return BUILT_IN;
    }

    static String triggerLabel(String trigger) {
        if (trigger == null) return "Bored";
        switch (trigger) {
            case TRIGGER_BORED: return "Bored";
            case TRIGGER_STIMULATION: return "Need stimulation";
            case TRIGGER_STRESSED: return "Stressed";
            case TRIGGER_AVOIDING: return "Avoiding a task";
            case TRIGGER_LONELY: return "Want connection";
            case TRIGGER_TIRED: return "Mentally tired";
            case TRIGGER_HABITUAL: return "Opened automatically";
            default: return "Bored";
        }
    }

    static String tagLabel(String tag) {
        if (tag == null) return "General";
        switch (tag) {
            case TAG_TECH: return "Tech";
            case TAG_READING: return "Reading";
            case TAG_MOVEMENT: return "Movement";
            case TAG_CREATIVE: return "Creative";
            case TAG_SOCIAL: return "Social";
            case TAG_REST: return "Rest";
            case TAG_LEARNING: return "Learning";
            default: return "General";
        }
    }

    /**
     * Validate and create a custom activity.
     * Returns {@code null} if {@code id} or {@code title} is blank after sanitizing,
     * or if {@code id} collides with a built-in activity ID.
     */
    static ActivityItem createCustom(String id, String title, String trigger, int durationMin) {
        String cleanTitle = ScheduleRule.sanitizeField(title, MAX_TITLE_LEN);
        if (cleanTitle.isEmpty()) return null;
        String cleanId = ScheduleRule.sanitizeField(id, 24);
        if (cleanId.isEmpty() || isBuiltInId(cleanId)) return null;
        String cleanTrigger = isValidTrigger(trigger) ? trigger : TRIGGER_BORED;
        return new ActivityItem(
                cleanId,
                cleanTitle,
                "Your custom activity — finish it, then decide whether you still need Instagram.",
                cleanTrigger,
                "custom",
                durationMin,
                true
        );
    }

    /** Create a custom activity with a guaranteed-unique ID relative to built-in and existing items. */
    static ActivityItem createCustomUnique(List<ActivityItem> existing, String title, String trigger, int durationMin) {
        java.util.Set<String> used = new java.util.HashSet<>();
        for (ActivityItem b : BUILT_IN) used.add(b.id);
        if (existing != null) {
            for (ActivityItem e : existing) {
                if (e != null && e.id != null) used.add(e.id);
            }
        }
        int seq = 1;
        while (used.contains("c" + seq)) seq++;
        return createCustom("c" + seq, title, trigger, durationMin);
    }

    private static boolean isBuiltInId(String id) {
        for (ActivityItem b : BUILT_IN) {
            if (b.id.equals(id)) return true;
        }
        return false;
    }

    static boolean isValidTrigger(String trigger) {
        for (String t : ALL_TRIGGERS) {
            if (t.equals(trigger)) return true;
        }
        return false;
    }

    /** Format: one custom activity per line: id|trigger|durationMin|title (deduplicated by ID). */
    static String toStorageString(List<ActivityItem> customItems) {
        if (customItems == null || customItems.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        java.util.Set<String> seen = new java.util.HashSet<>();
        int count = 0;
        for (ActivityItem item : customItems) {
            if (item == null || !item.custom || count >= MAX_CUSTOM_ITEMS) continue;
            String cleanId = ScheduleRule.sanitizeField(item.id, 24);
            String title = ScheduleRule.sanitizeField(item.title, MAX_TITLE_LEN);
            if (cleanId.isEmpty() || title.isEmpty() || isBuiltInId(cleanId) || !seen.add(cleanId)) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(cleanId).append('|')
                    .append(isValidTrigger(item.trigger) ? item.trigger : TRIGGER_BORED).append('|')
                    .append(Math.max(1, Math.min(15, item.durationMin))).append('|')
                    .append(title);
            count++;
        }
        return sb.toString();
    }

    /** Defensively parse stored custom activities; skips corrupt, built-in-colliding, or duplicate IDs. */
    static List<ActivityItem> parseCustomList(String raw) {
        List<ActivityItem> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) return out;
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String line : raw.split("\n")) {
            if (out.size() >= MAX_CUSTOM_ITEMS) break;
            if (line == null || line.trim().isEmpty()) continue;
            String[] parts = line.split("\\|", 4);
            if (parts.length < 4) continue;
            try {
                int duration = Integer.parseInt(parts[2].trim());
                ActivityItem item = createCustom(parts[0], parts[3], parts[1].trim(), duration);
                if (item != null && seen.add(item.id)) out.add(item);
            } catch (NumberFormatException ignored) {
                // Skip malformed entry safely.
            }
        }
        return out;
    }
}
