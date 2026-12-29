#!/usr/bin/env python3
"""Unit tests for ScheduleRule (pure Java, desktop JVM)."""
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

public class ScheduleHarness {
    static void check(boolean v, String msg) { if (!v) throw new AssertionError(msg); }

    public static void main(String[] args) {
        // Same-day half-open [start, end): Weekdays 09:00-17:00 (540..1020)
        ScheduleRule work = new ScheduleRule("w1", "Study", true, 540, 1020, ScheduleRule.WEEKDAYS_MASK);
        check(!work.isActive(0, 539), "Mon 08:59 inactive");
        check(work.isActive(0, 540), "Mon 09:00 active (inclusive)");
        check(work.isActive(4, 1019), "Fri 16:59 active");
        check(!work.isActive(4, 1020), "Fri 17:00 inactive (exclusive)");
        check(!work.isActive(5, 600), "Sat 10:00 inactive");

        // End-of-day midnight (1440 = 24:00) boundary fix (reproduced audit finding).
        ScheduleRule fullDay = new ScheduleRule("f1", "FullDay", true, 0, 1440, ScheduleRule.ALL_DAYS_MASK);
        check(fullDay.endMinOfDay == 1440, "end 1440 preserved");
        check(fullDay.isActive(0, 0), "active at 00:00");
        check(fullDay.isActive(0, 1439), "active at 23:59 (no 1-min gap)");
        check(fullDay.formatWindow().equals("00:00\u201324:00"), "format 24:00");

        ScheduleRule lateNight = new ScheduleRule("ln1", "Late", true, 1320, 1440, 1 << 0);
        check(!lateNight.isActive(0, 1319), "Mon 21:59 inactive");
        check(lateNight.isActive(0, 1320), "Mon 22:00 active");
        check(lateNight.isActive(0, 1439), "Mon 23:59 active");
        check(!lateNight.isActive(1, 0), "Tue 00:00 inactive");

        // Out-of-range clamping.
        ScheduleRule clamped = new ScheduleRule("cl", "Clamp", true, 1500, 2000, 0xFF);
        check(clamped.startMinOfDay == 1439, "start clamped to 1439");
        check(clamped.endMinOfDay == 1440, "end clamped to 1440");
        check(clamped.dayMask == 0x7F, "mask masked to 7 bits");

        // Out-of-range query arguments.
        check(!fullDay.isActive(-1, 600), "day -1 inactive");
        check(!fullDay.isActive(7, 600), "day 7 inactive");
        check(!fullDay.isActive(0, -1), "min -1 inactive");
        check(!fullDay.isActive(0, 1440), "min 1440 inactive");

        // Overnight window: Sleep 22:30-07:00 (1350..420) on Sun (bit 6 = 64) only.
        ScheduleRule sunNight = new ScheduleRule("n1", "Sleep", true, 1350, 420, 1 << 6);
        check(!sunNight.isActive(6, 1349), "Sun 22:29 inactive");
        check(sunNight.isActive(6, 1350), "Sun 22:30 active");
        check(sunNight.isActive(6, 1439), "Sun 23:59 active");
        check(sunNight.isActive(0, 0), "Mon 00:00 active (Sun->Mon wrap)");
        check(sunNight.isActive(0, 419), "Mon 06:59 active (Sun->Mon wrap)");
        check(!sunNight.isActive(0, 420), "Mon 07:00 inactive");
        check(!sunNight.isActive(1, 100), "Tue 01:40 inactive");

        // Disabled, zero-day mask & start==end edge cases.
        ScheduleRule off = new ScheduleRule("o1", "Off", false, 540, 1020, ScheduleRule.ALL_DAYS_MASK);
        check(!off.isActive(0, 600), "disabled inactive");
        ScheduleRule noDays = new ScheduleRule("nd", "None", true, 540, 1020, 0);
        check(!noDays.isActive(0, 600), "zero dayMask inactive");
        check("No days".equals(noDays.formatDays()), "formatDays No days");
        ScheduleRule zero = new ScheduleRule("z1", "Zero", true, 600, 600, ScheduleRule.ALL_DAYS_MASK);
        check(!zero.isActive(0, 600), "start==end inactive");

        // formatDays labels.
        check("Every day".equals(fullDay.formatDays()), "Every day");
        check("Weekdays".equals(work.formatDays()), "Weekdays");
        check("Weekends".equals(new ScheduleRule("wk", "W", true, 600, 700, 0x60).formatDays()), "Weekends");
        check("Mon, Wed".equals(new ScheduleRule("mw", "MW", true, 600, 700, (1 << 0) | (1 << 2)).formatDays()), "Mon, Wed");

        // Overlapping schedules: activeRule returns first matching rule in order.
        ScheduleRule overlap = new ScheduleRule("ov1", "Overlap", true, 540, 600, ScheduleRule.ALL_DAYS_MASK);
        ScheduleRule hit = ScheduleRule.activeRule(Arrays.asList(off, work, overlap), 0, 560);
        check(hit == work, "first matching enabled rule wins");
        check(ScheduleRule.activeRule(Arrays.asList(off, noDays), 0, 560) == null, "no match returns null");

        // Calendar.DAY_OF_WEEK mapping (Sun=1..Sat=7 -> Mon=0..Sun=6).
        check(ScheduleRule.calendarDayToMondayZero(Calendar.MONDAY) == 0, "Mon");
        check(ScheduleRule.calendarDayToMondayZero(Calendar.SATURDAY) == 5, "Sat");
        check(ScheduleRule.calendarDayToMondayZero(Calendar.SUNDAY) == 6, "Sun");

        // Serialization round-trip (incl. 1440, 5-part line, sanitization, corrupt-line tolerance).
        ScheduleRule pipe = new ScheduleRule("p|1", "A|B\nC", true, 1350, 1440, ScheduleRule.ALL_DAYS_MASK);
        String encoded = ScheduleRule.toStorageString(Arrays.asList(work, pipe));
        String withGarbage = "bad|line\n" + encoded + "\nnoLabel|1|600|660|1\nnot|valid|int|0|0|x\n";
        List<ScheduleRule> parsed = ScheduleRule.parseList(withGarbage);
        check(parsed.size() == 3, "parsed 3 valid rules (got " + parsed.size() + ")");
        check(parsed.get(0).formatWindow().equals("09:00\u201317:00"), "formatWindow");
        check(parsed.get(1).id.equals("p1"), "sanitized id");
        check(parsed.get(1).label.equals("ABC"), "sanitized label");
        check(parsed.get(1).endMinOfDay == 1440, "round-trip 1440");
        check(parsed.get(2).label.equals(""), "5-part empty label");
        check(ScheduleRule.parseList(null).isEmpty(), "null raw");
        check(ScheduleRule.parseList("").isEmpty(), "empty raw");

        // MAX_RULES truncation (>10 rules).
        List<ScheduleRule> many = new ArrayList<>();
        for (int i = 0; i < 15; i++) many.add(new ScheduleRule("s" + i, "R" + i, true, 540, 600, 0x7F));
        check(ScheduleRule.parseList(ScheduleRule.toStorageString(many)).size() == ScheduleRule.MAX_RULES, "MAX_RULES=10");

        System.out.println("ScheduleRule tests OK");
    }
}
'''


class ScheduleRuleTests(unittest.TestCase):
    def test_schedule_rule(self):
        home = Path(os.environ.get("JAVA_HOME", ""))
        javac = str(home / "bin/javac") if (home / "bin/javac").exists() else shutil.which("javac")
        java = str(home / "bin/java") if (home / "bin/java").exists() else shutil.which("java")
        if not javac or not java:
            self.fail("JDK javac/java not found")
        with tempfile.TemporaryDirectory() as d:
            p = Path(d) / "ScheduleHarness.java"
            p.write_text(HARNESS, encoding="utf-8")
            subprocess.run([javac, "-d", d, str(SRC / "ScheduleRule.java"), str(p)], check=True, timeout=30)
            subprocess.run([java, "-cp", d, "com.feurstagram.extension.ScheduleHarness"], check=True, timeout=30)


if __name__ == "__main__":
    unittest.main()
