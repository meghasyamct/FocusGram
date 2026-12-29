#!/usr/bin/env python3
"""Unit tests for AlternativeLibrary & AlternativePicker (pure Java, desktop JVM)."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "extensions/extension/src/main/java/com/feurstagram/extension"

HARNESS = r'''
package com.feurstagram.extension;

import java.util.*;

public class AlternativeHarness {
    static void check(boolean v, String msg) { if (!v) throw new AssertionError(msg); }

    public static void main(String[] args) {
        // Every trigger has 4 built-in short activities (1..5 min).
        check(AlternativeLibrary.builtIn().size() == 28, "28 built-in activities");
        for (String trigger : AlternativeLibrary.ALL_TRIGGERS) {
            check(!AlternativeLibrary.triggerLabel(trigger).isEmpty(), "triggerLabel " + trigger);
            AlternativeLibrary.ActivityItem picked = AlternativePicker.pick(trigger, null, null, null, 0);
            check(picked != null, "non-null for " + trigger);
            check(trigger.equals(picked.trigger), "matching trigger for " + trigger);
            check(picked.durationMin >= 1 && picked.durationMin <= 5, "short duration for " + picked.id);
        }
        for (String tag : AlternativeLibrary.ALL_TAGS) {
            check(!AlternativeLibrary.tagLabel(tag).isEmpty(), "tagLabel " + tag);
        }
        check("Bored".equals(AlternativeLibrary.triggerLabel(null)), "null triggerLabel");
        check("General".equals(AlternativeLibrary.tagLabel("unknown")), "unknown tagLabel");

        // Reproduced audit bug: Math.abs(Integer.MIN_VALUE) with pool size 3!
        AlternativeLibrary.ActivityItem minSeed = AlternativePicker.pick("bored", null, null, "b1", Integer.MIN_VALUE);
        check(minSeed != null && !"b1".equals(minSeed.id), "Integer.MIN_VALUE safe with size=3");
        AlternativeLibrary.ActivityItem negSeed = AlternativePicker.pick("bored", null, null, "b1", -1);
        check(negSeed != null && !"b1".equals(negSeed.id), "-1 seed safe");

        // Determinism check.
        AlternativeLibrary.ActivityItem d1 = AlternativePicker.pick("stressed", null, null, "r1", 7);
        AlternativeLibrary.ActivityItem d2 = AlternativePicker.pick("stressed", null, null, "r1", 7);
        check(d1.id.equals(d2.id), "deterministic selection");

        // Invalid/null trigger falls back to bored.
        check("bored".equals(AlternativePicker.pick(null, null, null, null, 0).trigger), "null trigger fallback");
        check("bored".equals(AlternativePicker.pick("INVALID", null, null, null, 0).trigger), "invalid trigger fallback");

        // Prefers matching interest tag; handles duplicates & case.
        Set<String> tech = AlternativePicker.parseInterests("tech, tech, TECH, unknown");
        check(tech.size() == 1 && tech.contains("tech"), "filters unknown/duplicate tags");
        AlternativeLibrary.ActivityItem b = AlternativePicker.pick("bored", tech, null, null, 0);
        check("b4".equals(b.id), "prefers tech activity for bored (got " + b.id + ")");
        AlternativeLibrary.ActivityItem b2 = AlternativePicker.pick("bored", tech, null, "b4", 0);
        check(!"b4".equals(b2.id), "rotates out of single exact match to trigger pool");

        // Custom item prioritized over built-in; single custom rotates back to built-in on repeat.
        AlternativeLibrary.ActivityItem custom1 = AlternativeLibrary.createCustomUnique(null, "Call mom", "lonely", 3);
        check("c1".equals(custom1.id), "first unique id is c1");
        AlternativeLibrary.ActivityItem custom2 = AlternativeLibrary.createCustomUnique(
                Collections.singletonList(custom1), "Write journal", "bored", 2);
        check("c2".equals(custom2.id), "second unique id is c2");
        AlternativeLibrary.ActivityItem pickedCustom = AlternativePicker.pick(
                "lonely", null, Collections.singletonList(custom1), null, 0);
        check("c1".equals(pickedCustom.id), "custom item prioritized");
        AlternativeLibrary.ActivityItem rotated = AlternativePicker.pick(
                "lonely", null, Collections.singletonList(custom1), "c1", 0);
        check(!"c1".equals(rotated.id) && "lonely".equals(rotated.trigger), "single custom rotates to built-in");

        // ID & input validation (rejects blank ID, blank title, built-in ID collision).
        check(AlternativeLibrary.createCustom(null, "Valid", "bored", 3) == null, "rejects null id");
        check(AlternativeLibrary.createCustom("   ", "Valid", "bored", 3) == null, "rejects blank id");
        check(AlternativeLibrary.createCustom("b1", "Collide", "bored", 3) == null, "rejects built-in collision");
        check(AlternativeLibrary.createCustom("c1", "   ", "bored", 3) == null, "rejects blank title");

        // Title & duration clamping + invalid trigger coercion.
        StringBuilder longTitle = new StringBuilder();
        for (int i = 0; i < 120; i++) longTitle.append('x');
        AlternativeLibrary.ActivityItem longItem = AlternativeLibrary.createCustom("c9", longTitle.toString(), "tired", 99);
        check(longItem != null && longItem.title.length() == 80, "caps title to 80 chars");
        check(longItem.durationMin == 15, "caps duration to 15 min");
        AlternativeLibrary.ActivityItem zeroDur = AlternativeLibrary.createCustom("c10", "Stretch", "NOPE", -5);
        check(zeroDur.durationMin == 1 && "bored".equals(zeroDur.trigger), "clamps <=0 duration & invalid trigger");

        // Serialization deduplication, sanitization & corrupt-line skipping.
        AlternativeLibrary.ActivityItem cDupA = AlternativeLibrary.createCustom("c|3", "Water|plants", "stressed", 2);
        AlternativeLibrary.ActivityItem cDupB = AlternativeLibrary.createCustom("c3", "Duplicate", "stressed", 2);
        String raw = AlternativeLibrary.toStorageString(Arrays.asList(cDupA, cDupB));
        List<AlternativeLibrary.ActivityItem> parsed = AlternativeLibrary.parseCustomList(
                "corrupt\nb1|bored|2|BuiltInCollide\nc3|stressed|NaN|BadDur\n" + raw + "\nc3|stressed|2|DupInRaw\n");
        check(parsed.size() == 1, "skips corrupt, colliding & duplicate IDs (got " + parsed.size() + ")");
        check("c3".equals(parsed.get(0).id) && "Waterplants".equals(parsed.get(0).title), "sanitized round-trip");
        check(AlternativeLibrary.parseCustomList(null).isEmpty(), "null custom raw");
        check(AlternativeLibrary.parseCustomList("").isEmpty(), "empty custom raw");

        // MAX_CUSTOM_ITEMS truncation (50).
        List<AlternativeLibrary.ActivityItem> many = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            many.add(AlternativeLibrary.createCustom("id" + i, "Task " + i, "bored", 2));
        }
        check(AlternativeLibrary.parseCustomList(AlternativeLibrary.toStorageString(many)).size() == 50, "MAX_CUSTOM=50");

        // Interest formatting round-trip.
        check("".equals(AlternativePicker.formatInterests(null)), "null interests empty");
        check("".equals(AlternativePicker.formatInterests(Collections.<String>emptySet())), "empty interests");
        check("tech,movement".equals(AlternativePicker.formatInterests(AlternativePicker.parseInterests("movement,tech"))),
              "deterministic tag order");

        System.out.println("AlternativeLibrary & AlternativePicker tests OK");
    }
}
'''


class AlternativePickerTests(unittest.TestCase):
    def test_alternatives(self):
        home = Path(os.environ.get("JAVA_HOME", ""))
        javac = str(home / "bin/javac") if (home / "bin/javac").exists() else shutil.which("javac")
        java = str(home / "bin/java") if (home / "bin/java").exists() else shutil.which("java")
        if not javac or not java:
            self.fail("JDK javac/java not found")
        with tempfile.TemporaryDirectory() as d:
            p = Path(d) / "AlternativeHarness.java"
            p.write_text(HARNESS, encoding="utf-8")
            subprocess.run([javac, "-d", d,
                            str(SRC / "ScheduleRule.java"),
                            str(SRC / "AlternativeLibrary.java"),
                            str(SRC / "AlternativePicker.java"), str(p)], check=True, timeout=30)
            subprocess.run([java, "-cp", d, "com.feurstagram.extension.AlternativeHarness"], check=True, timeout=30)


if __name__ == "__main__":
    unittest.main()
