#!/usr/bin/env python3
"""Unit tests for SessionWarning (pure Java, desktop JVM)."""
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

public class WarningHarness {
    static void check(boolean v, String msg) { if (!v) throw new AssertionError(msg); }

    public static void main(String[] args) {
        // Stable sessionId generator.
        check(SessionWarning.nextSessionId(0L) == 1L, "0 -> 1");
        check(SessionWarning.nextSessionId(-5L) == 1L, "neg -> 1");
        check(SessionWarning.nextSessionId(1L) == 2L, "1 -> 2");
        check(SessionWarning.nextSessionId(Long.MAX_VALUE) == 1L, "MAX -> wrap 1");

        // Off / invalid returns 0.
        check(SessionWarning.effectiveThresholdMs(15, 0) == 0L, "off=0");
        check(SessionWarning.effectiveThresholdMs(15, -3) == 0L, "neg warn=0");
        check(SessionWarning.effectiveThresholdMs(0, 2) == 0L, "zero quota=0");
        check(SessionWarning.effectiveThresholdMs(-10, 2) == 0L, "neg quota=0");

        // Normal sessions & large quota (no int overflow).
        check(SessionWarning.effectiveThresholdMs(10, 2) == 120_000L, "10m -> 2m exact boundary");
        check(SessionWarning.effectiveThresholdMs(15, 2) == 120_000L, "15m -> 2m");
        check(SessionWarning.effectiveThresholdMs(60, 5) == 300_000L, "60m -> 5m");
        check(SessionWarning.effectiveThresholdMs(10080, 5) == 300_000L, "7-day quota no overflow");

        // Short sessions clamp proportionally: 5m -> 1m (20%), 2m -> 30s floor, 1m -> 30s floor.
        check(SessionWarning.effectiveThresholdMs(5, 2) == 60_000L, "5m -> 1m");
        check(SessionWarning.effectiveThresholdMs(2, 2) == 30_000L, "2m -> 30s floor");
        check(SessionWarning.effectiveThresholdMs(1, 2) == 30_000L, "1m -> 30s floor");

        // normalizeWarningMinutes.
        check(SessionWarning.normalizeWarningMinutes(-1) == 0, "norm -1");
        check(SessionWarning.normalizeWarningMinutes(0) == 0, "norm 0");
        check(SessionWarning.normalizeWarningMinutes(1) == 1, "norm 1");
        check(SessionWarning.normalizeWarningMinutes(2) == 2, "norm 2");
        check(SessionWarning.normalizeWarningMinutes(3) == 5, "norm 3 -> 5");
        check(SessionWarning.normalizeWarningMinutes(10) == 5, "norm 10 -> 5");

        // Stable (sessionId, thresholdMs) prevents double-warn across pause/resume (reproduced audit finding).
        long thr = 120_000L;
        long sid = 1L;
        check(!SessionWarning.shouldFire(120_001L, thr, sid, 0L, 0L), "above threshold");
        check(SessionWarning.shouldFire(120_000L, thr, sid, 0L, 0L), "at threshold fires");
        // Pause & resume keeps sessionId=1 -> MUST NOT fire again!
        check(!SessionWarning.shouldFire(60_000L, thr, sid, sid, thr), "pause/resume same sessionId blocked");
        // Changing warning threshold within same session allows new threshold warning.
        check(SessionWarning.shouldFire(30_000L, 60_000L, sid, sid, thr), "different threshold fires");
        // Genuinely new session (sessionId=2) warns again cleanly.
        long sid2 = SessionWarning.nextSessionId(sid);
        check(SessionWarning.shouldFire(120_000L, thr, sid2, sid, thr), "new session warns again");
        // Expired / invalid inputs.
        check(!SessionWarning.shouldFire(0L, thr, sid2, 0L, 0L), "expired does not warn");
        check(!SessionWarning.shouldFire(-100L, thr, sid2, 0L, 0L), "negative remaining does not warn");
        check(!SessionWarning.shouldFire(60_000L, thr, 0L, 0L, 0L), "invalid sessionId 0");
        check(!SessionWarning.shouldFire(60_000L, 0L, sid2, 0L, 0L), "disabled threshold 0");

        // Pill warning window check.
        check(SessionWarning.isInWarningWindow(30_000L, thr), "inside warning window");
        check(!SessionWarning.isInWarningWindow(0L, thr), "zero not warning window");
        check(!SessionWarning.isInWarningWindow(30_000L, 0L), "disabled not warning window");

        System.out.println("SessionWarning tests OK");
    }
}
'''


class SessionWarningTests(unittest.TestCase):
    def test_session_warning(self):
        home = Path(os.environ.get("JAVA_HOME", ""))
        javac = str(home / "bin/javac") if (home / "bin/javac").exists() else shutil.which("javac")
        java = str(home / "bin/java") if (home / "bin/java").exists() else shutil.which("java")
        if not javac or not java:
            self.fail("JDK javac/java not found")
        with tempfile.TemporaryDirectory() as d:
            p = Path(d) / "WarningHarness.java"
            p.write_text(HARNESS, encoding="utf-8")
            subprocess.run([javac, "-d", d, str(SRC / "SessionWarning.java"), str(p)], check=True, timeout=30)
            subprocess.run([java, "-cp", d, "com.feurstagram.extension.WarningHarness"], check=True, timeout=30)


if __name__ == "__main__":
    unittest.main()
