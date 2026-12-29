#!/usr/bin/env python3
"""Unit tests for IntentionPolicy (pure Java, desktop JVM)."""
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

public class IntentionHarness {
    static void check(boolean v, String msg) { if (!v) throw new AssertionError(msg); }

    public static void main(String[] args) {
        // Every supported purpose.
        for (String c : IntentionPolicy.ALL_CHOICES) {
            check(IntentionPolicy.isValidChoice(c), "valid: " + c);
            check(!IntentionPolicy.displayLabel(c).isEmpty(), "label: " + c);
            check(!IntentionPolicy.supportingText(c).isEmpty(), "support: " + c);
            check(AlternativeLibrary.isValidTrigger(IntentionPolicy.toAlternativeTrigger(c)), "trigger: " + c);
        }
        // Invalid and null values.
        check(!IntentionPolicy.isValidChoice(null), "null invalid");
        check(!IntentionPolicy.isValidChoice("UNKNOWN"), "unknown invalid");
        check(!IntentionPolicy.isSafePurpose(null), "null not safe");
        check(!IntentionPolicy.isSafePurpose("UNKNOWN"), "unknown not safe");
        check(!IntentionPolicy.suggestsAlternative(null), "null no alt");
        check("".equals(IntentionPolicy.displayLabel(null)), "null label empty");
        check("".equals(IntentionPolicy.displayLabel("UNKNOWN")), "unknown label empty");
        check("".equals(IntentionPolicy.supportingText("UNKNOWN")), "unknown support empty");
        check(AlternativeLibrary.TRIGGER_BORED.equals(IntentionPolicy.toAlternativeTrigger(null)), "null trigger fallback");
        check(AlternativeLibrary.TRIGGER_HABITUAL.equals(IntentionPolicy.toAlternativeTrigger(IntentionPolicy.JUST_CHECKING)), "checking trigger");

        // Disabled gate never prompts.
        check(!IntentionPolicy.shouldPrompt(false, 15, 1000L, 0L, false), "disabled");

        // Always-ask (0) always prompts when enabled.
        check(IntentionPolicy.shouldPrompt(true, 0, 1000L, 999999L, true), "always ask");
        check(IntentionPolicy.computeValidUntil(1000L, 0, 60000L) == 0L, "always ask validUntil=0");

        // Memory window (15 min) respects expiry timestamp.
        long until = IntentionPolicy.computeValidUntil(10_000L, 15, 0L);
        check(until == 10_000L + 15 * 60_000L, "15m expiry");
        check(!IntentionPolicy.shouldPrompt(true, 15, 10_000L + 60_000L, until, false), "within window");
        check(IntentionPolicy.shouldPrompt(true, 15, until, until, false), "at exact expiry");
        check(IntentionPolicy.shouldPrompt(true, 15, until + 1, until, false), "after expiry");

        // Active-session memory.
        check(!IntentionPolicy.shouldPrompt(true, -1, 5000L, 0L, true), "active session running");
        check(IntentionPolicy.shouldPrompt(true, -1, 5000L, 0L, false), "active session idle expired");
        check(!IntentionPolicy.shouldPrompt(true, -1, 5000L, 9000L, false), "active session idle within validUntil");
        check(IntentionPolicy.computeValidUntil(1000L, -1, 120_000L) == 121_000L, "active session expiry");
        check(IntentionPolicy.computeValidUntil(1000L, -1, 0L) == 1000L + 15 * 60_000L, "active session fallback");

        // Saturating arithmetic near Long.MAX_VALUE (reproduced audit finding).
        check(IntentionPolicy.computeValidUntil(Long.MAX_VALUE - 10L, 15, 0L) == Long.MAX_VALUE, "saturates 15m");
        check(IntentionPolicy.computeValidUntil(Long.MAX_VALUE - 10L, -1, 1000L) == Long.MAX_VALUE, "saturates session");
        check(IntentionPolicy.computeValidUntil(Long.MAX_VALUE, -1, Long.MAX_VALUE) == Long.MAX_VALUE, "saturates max+max");

        // Normalizers (including non-boundary inputs).
        check(IntentionPolicy.normalizeMemoryMinutes(-1) == -1, "norm -1");
        check(IntentionPolicy.normalizeMemoryMinutes(-5) == 0, "norm -5");
        check(IntentionPolicy.normalizeMemoryMinutes(0) == 0, "norm 0");
        check(IntentionPolicy.normalizeMemoryMinutes(1) == 5, "norm 1");
        check(IntentionPolicy.normalizeMemoryMinutes(6) == 15, "norm 6");
        check(IntentionPolicy.normalizeMemoryMinutes(16) == 30, "norm 16");
        check(IntentionPolicy.normalizeMemoryMinutes(60) == 30, "norm 60");
        check(IntentionPolicy.normalizePauseSeconds(-1) == 0, "pause -1");
        check(IntentionPolicy.normalizePauseSeconds(0) == 0, "pause 0");
        check(IntentionPolicy.normalizePauseSeconds(1) == 3, "pause 1");
        check(IntentionPolicy.normalizePauseSeconds(3) == 3, "pause 3");
        check(IntentionPolicy.normalizePauseSeconds(4) == 5, "pause 4");
        check(IntentionPolicy.normalizePauseSeconds(10) == 5, "pause 10");

        // Classifications.
        check(IntentionPolicy.isSafePurpose(IntentionPolicy.REPLY), "reply safe");
        check(IntentionPolicy.isSafePurpose(IntentionPolicy.SEARCH), "search safe");
        check(IntentionPolicy.isSafePurpose(IntentionPolicy.UPLOAD), "upload safe");
        check(!IntentionPolicy.isSafePurpose(IntentionPolicy.ENTERTAINMENT), "ent not safe");
        check(IntentionPolicy.suggestsAlternative(IntentionPolicy.BORED), "bored suggests alt");
        check(IntentionPolicy.suggestsAlternative(IntentionPolicy.JUST_CHECKING), "checking suggests alt");
        check(!IntentionPolicy.suggestsAlternative(IntentionPolicy.REPLY), "reply no alt");

        // Permanent Lock tightening rules.
        check(IntentionPolicy.isMemoryTighterOrEqual(-1, 30), "active -> 30 tighter");
        check(IntentionPolicy.isMemoryTighterOrEqual(15, 5), "15 -> 5 tighter");
        check(IntentionPolicy.isMemoryTighterOrEqual(15, 0), "15 -> always tighter");
        check(IntentionPolicy.isMemoryTighterOrEqual(15, 15), "15 -> 15 equal");
        check(!IntentionPolicy.isMemoryTighterOrEqual(5, 15), "5 -> 15 looser rejected");
        check(!IntentionPolicy.isMemoryTighterOrEqual(30, -1), "30 -> active looser rejected");

        System.out.println("IntentionPolicy tests OK");
    }
}
'''


class IntentionPolicyTests(unittest.TestCase):
    def test_intention_policy(self):
        home = Path(os.environ.get("JAVA_HOME", ""))
        javac = str(home / "bin/javac") if (home / "bin/javac").exists() else shutil.which("javac")
        java = str(home / "bin/java") if (home / "bin/java").exists() else shutil.which("java")
        if not javac or not java:
            self.fail("JDK javac/java not found")
        with tempfile.TemporaryDirectory() as d:
            p = Path(d) / "IntentionHarness.java"
            p.write_text(HARNESS, encoding="utf-8")
            subprocess.run([javac, "-d", d, str(SRC / "IntentionPolicy.java"),
                            str(SRC / "ScheduleRule.java"),
                            str(SRC / "AlternativeLibrary.java"), str(p)], check=True, timeout=30)
            subprocess.run([java, "-cp", d, "com.feurstagram.extension.IntentionHarness"], check=True, timeout=30)


if __name__ == "__main__":
    unittest.main()
