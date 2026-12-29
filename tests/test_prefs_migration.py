#!/usr/bin/env python3
"""Unit tests for PrefsMigration + real Config/Timer persistence & lock semantics."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "extensions/extension/src/main/java/com/feurstagram/extension"

# Minimal in-memory Android SharedPreferences + Context stubs for desktop JVM tests.
ANDROID_STUBS = {
    "android/content/SharedPreferences.java": r"""
package android.content;
import java.util.*;
public interface SharedPreferences {
    interface Editor {
        Editor putBoolean(String key, boolean value);
        Editor putInt(String key, int value);
        Editor putLong(String key, long value);
        Editor putString(String key, String value);
        Editor remove(String key);
        Editor clear();
        void apply();
        boolean commit();
    }
    Map<String, ?> getAll();
    boolean contains(String key);
    boolean getBoolean(String key, boolean def);
    int getInt(String key, int def);
    long getLong(String key, long def);
    String getString(String key, String def);
    Editor edit();
}
""",
    "android/content/Context.java": r"""
package android.content;
public class Context {
    public static final int MODE_PRIVATE = 0;
    public SharedPreferences getSharedPreferences(String name, int mode) { return null; }
}
""",
    "android/app/ActivityThread.java": r"""
package android.app;
import android.content.*;
import java.util.*;
public class ActivityThread {
    public static final Map<String, Object> STORE = new HashMap<>();
    public static int COMMIT_COUNT = 0;
    public static int APPLY_COUNT = 0;
    public static boolean FAIL_NEXT_COMMIT = false;
    private static final SharedPreferences PREFS = new SharedPreferences() {
        @Override public Map<String, ?> getAll() { return new HashMap<>(STORE); }
        @Override public boolean contains(String k) { return STORE.containsKey(k); }
        @Override public boolean getBoolean(String k, boolean d) {
            if (!STORE.containsKey(k)) return d;
            Object v = STORE.get(k);
            if (!(v instanceof Boolean)) throw new ClassCastException("not bool: " + k);
            return (Boolean) v;
        }
        @Override public int getInt(String k, int d) {
            if (!STORE.containsKey(k)) return d;
            Object v = STORE.get(k);
            if (!(v instanceof Integer)) throw new ClassCastException("not int: " + k);
            return (Integer) v;
        }
        @Override public long getLong(String k, long d) {
            if (!STORE.containsKey(k)) return d;
            Object v = STORE.get(k);
            if (!(v instanceof Long)) throw new ClassCastException("not long: " + k);
            return (Long) v;
        }
        @Override public String getString(String k, String d) {
            if (!STORE.containsKey(k)) return d;
            Object v = STORE.get(k);
            if (v == null) return null;
            if (!(v instanceof String)) throw new ClassCastException("not string: " + k);
            return (String) v;
        }
        @Override public Editor edit() {
            final Map<String, Object> pending = new HashMap<>();
            final Set<String> removes = new HashSet<>();
            final boolean[] cleared = {false};
            return new Editor() {
                @Override public Editor putBoolean(String k, boolean v) { removes.remove(k); pending.put(k, v); return this; }
                @Override public Editor putInt(String k, int v) { removes.remove(k); pending.put(k, v); return this; }
                @Override public Editor putLong(String k, long v) { removes.remove(k); pending.put(k, v); return this; }
                @Override public Editor putString(String k, String v) { removes.remove(k); pending.put(k, v); return this; }
                @Override public Editor remove(String k) { pending.remove(k); removes.add(k); return this; }
                @Override public Editor clear() { pending.clear(); removes.clear(); cleared[0] = true; return this; }
                private void flush() {
                    if (cleared[0]) STORE.clear();
                    for (String r : removes) STORE.remove(r);
                    STORE.putAll(pending);
                }
                @Override public void apply() { APPLY_COUNT++; flush(); }
                @Override public boolean commit() {
                    COMMIT_COUNT++;
                    if (FAIL_NEXT_COMMIT) { FAIL_NEXT_COMMIT = false; return false; }
                    flush();
                    return true;
                }
            };
        }
    };
    private static final Context APP = new Context() {
        @Override public SharedPreferences getSharedPreferences(String name, int mode) { return PREFS; }
    };
    public static Context currentApplication() { return APP; }
}
""",
}

HARNESS = r'''
package com.feurstagram.extension;

import android.app.ActivityThread;
import java.lang.reflect.Field;
import java.util.*;

public class MigrationHarness {
    static void check(boolean v, String msg) { if (!v) throw new AssertionError(msg); }

    static void resetProcess() throws Exception {
        // Simulate cold process restart: clear Config's static flags, keep STORE intact!
        Field settled = Config.class.getDeclaredField("sDefaultsSettled");
        settled.setAccessible(true);
        settled.setBoolean(null, false);
        Field baseline = Config.class.getDeclaredField("sBaseline");
        baseline.setAccessible(true);
        baseline.set(null, null);
    }

    static void applyPlan(Map<String, Object> store, Map<String, Object> writes) {
        store.putAll(writes);
    }

    public static void main(String[] args) throws Exception {
        // 1. Fresh installation (empty store) -> explicit Intentional Mode defaults.
        ActivityThread.STORE.clear();
        ActivityThread.COMMIT_COUNT = 0;
        resetProcess();
        check(Config.isReelsBlocked(), "fresh: block_reels=true");
        check(!Config.isHomeTabShown(), "fresh: nav_show_home=false");
        check(!Config.isReelsTabShown(), "fresh: nav_show_reels=false");
        check("direct".equals(Config.getLandingPage()), "fresh: landing=direct");
        check(Config.isIntentionGateEnabled(), "fresh: intention gate enabled");
        check(Config.getIntentionMemoryMinutes() == 15, "fresh: memory=15");
        check(Config.getIntentionPauseSeconds() == 0, "fresh: pause=0");
        check(Timer.warningMinutes() == 2, "fresh: warn=2");
        check(!Config.isPillMonochromeDots(), "fresh: pill dots color");
        check(Integer.valueOf(4).equals(ActivityThread.STORE.get("defaults_version")), "fresh: version=4");
        check(ActivityThread.COMMIT_COUNT >= 1, "fresh: migrated synchronously with commit()");

        // Restart preserves fresh defaults and migration is a no-op.
        resetProcess();
        Map<String, Object> noop = PrefsMigration.plan(ActivityThread.STORE);
        check(noop.isEmpty(), "v4 restart is no-op");

        // 2. Legacy upstream FeurStagram v2 install -> preserves saved choices & implicit defaults.
        ActivityThread.STORE.clear();
        ActivityThread.STORE.put("defaults_version", 2);
        ActivityThread.STORE.put("block_stories", Boolean.TRUE);
        ActivityThread.STORE.put("block_reels", Boolean.FALSE);
        ActivityThread.STORE.put("hardcore_mode", Boolean.TRUE);
        resetProcess();
        check(Config.isStoriesBlocked(), "legacy v2: saved block_stories preserved");
        check(!Config.isReelsBlocked(), "legacy v2: saved block_reels=false preserved");
        check(Config.isHomeTabShown(), "legacy v2: implicit nav_show_home=true preserved");
        check("home".equals(Config.getLandingPage()), "legacy v2: implicit landing=home preserved");
        check(Config.isHardcoreMode(), "legacy v2: hardcore_mode preserved");
        check(Integer.valueOf(4).equals(ActivityThread.STORE.get("defaults_version")), "legacy v2: bumped to 4");

        // 3. Phase 2 Focus gram v3 install with RUNNING timer -> preserves settings & assigns stable sessionId=1.
        ActivityThread.STORE.clear();
        ActivityThread.STORE.put("defaults_version", 3);
        ActivityThread.STORE.put("nav_show_home", Boolean.FALSE);
        ActivityThread.STORE.put("landing_page", "search");
        ActivityThread.STORE.put("nav_show_search", Boolean.TRUE);
        ActivityThread.STORE.put("timer_enabled", Boolean.TRUE);
        ActivityThread.STORE.put("timer_state", Timer.RUNNING);
        ActivityThread.STORE.put("timer_quota_min", 15L);
        ActivityThread.STORE.put("timer_since", System.currentTimeMillis());
        resetProcess();
        check("search".equals(Config.getLandingPage()), "phase2 v3: saved landing=search preserved");
        check(Timer.currentSessionId() == 1L, "phase2 v3: active session assigned stable id=1");

        // 4. Malformed / wrong-type preference values never crash.
        ActivityThread.STORE.clear();
        ActivityThread.STORE.put("defaults_version", "corrupt");
        ActivityThread.STORE.put("block_feed", "not-a-boolean");
        ActivityThread.STORE.put("intention_memory_min", "not-an-int");
        ActivityThread.STORE.put("intention_pause_sec", Boolean.TRUE);
        ActivityThread.STORE.put("intention_last_choice", "INVALID_ENUM");
        ActivityThread.STORE.put("intention_valid_until", "bad-long");
        ActivityThread.STORE.put("schedules_v1", "broken|entry\n");
        ActivityThread.STORE.put("alt_custom_v1", "broken\n");
        ActivityThread.STORE.put("local_stats_gate_shown", "oops");
        resetProcess();
        check(Config.isFeedBlocked(), "malformed bool falls back to default true");
        check(Config.getIntentionMemoryMinutes() == 15, "malformed int falls back to 15");
        check(Config.getIntentionPauseSeconds() == 0, "malformed pause falls back to 0");
        check(Config.getLastIntentionChoice() == null, "invalid choice returns null");
        check(Config.getIntentionValidUntil() == 0L, "malformed validUntil returns 0");
        check(Config.getSchedules().isEmpty(), "corrupt schedule list returns empty");
        check(Config.getCustomAlternatives().isEmpty(), "corrupt custom list returns empty");
        check(Config.getGateShownCount() == 0, "malformed counter returns 0");
        // Corrupt defaults_version on non-empty store treated as existing install (never wipes saved keys).
        check("not-a-boolean".equals(ActivityThread.STORE.get("block_feed")), "does not wipe unrelated keys");

        // 5. Timer lifecycle across restart + Pause/Resume + Warning strictly once per sessionId.
        ActivityThread.STORE.clear();
        resetProcess();
        Config.putBooleanSync("timer_enabled", true);
        Config.putLongSync("timer_quota_min", 15L);
        Config.putIntSync(PrefsMigration.KEY_TIMER_WARN_MIN, 2);
        ActivityThread.COMMIT_COUNT = 0;
        check(Timer.startWithIntention(IntentionPolicy.ENTERTAINMENT), "timer IDLE->RUNNING");
        check(ActivityThread.COMMIT_COUNT >= 1, "timer start uses sync commit()");
        long sid1 = Timer.currentSessionId();
        check(sid1 == 1L, "first sessionId=1");
        check(IntentionPolicy.ENTERTAINMENT.equals(Timer.activeIntention()), "intention bound to session");
        // Simulate entering final warning window (90s left) and marking shown.
        ActivityThread.STORE.put("timer_used", 13L * 60_000L + 30_000L);
        ActivityThread.STORE.put("timer_since", System.currentTimeMillis());
        check(Timer.shouldShowWarningNow(), "warning fires once in session 1");
        check(Timer.markWarningShown(), "warning persisted sync");
        check(!Timer.shouldShowWarningNow(), "warning suppressed after mark");
        // Pause & process restart & Resume -> sessionId MUST stay 1, warning MUST NOT fire again!
        check(Timer.pause(), "pause ok");
        resetProcess();
        check(Timer.start(), "resume ok");
        check(Timer.currentSessionId() == sid1, "resume preserves sessionId");
        check(IntentionPolicy.ENTERTAINMENT.equals(Timer.activeIntention()), "resume preserves intention");
        check(!Timer.shouldShowWarningNow(), "resume MUST NOT double-warn");
        // Skip -> new session gets sessionId=2 and clears intention.
        check(Timer.skip(), "skip ok");
        check(Timer.activeIntention() == null, "skip clears intention");
        ActivityThread.STORE.put("timer_state", Timer.IDLE);
        ActivityThread.STORE.put("timer_used", 0L);
        check(Timer.startWithIntention(IntentionPolicy.BORED), "second session starts");
        check(Timer.currentSessionId() == 2L, "second sessionId=2");
        ActivityThread.STORE.put("timer_used", 13L * 60_000L + 30_000L);
        ActivityThread.STORE.put("timer_since", System.currentTimeMillis());
        check(Timer.shouldShowWarningNow(), "second session warns cleanly");

        // 6. Permanent Lock semantics on new Phase 4.1 settings.
        ActivityThread.STORE.clear();
        resetProcess();
        ScheduleRule study = new ScheduleRule("s1", "Study", true, 540, 1020, ScheduleRule.WEEKDAYS_MASK);
        check(Config.setSchedules(Collections.singletonList(study)), "set study schedule");
        check(Config.setIntentionMemoryMinutes(15), "set memory=15");
        check(Config.setIntentionPauseSeconds(3), "set pause=3");
        Config.enableHardcoreMode();
        Config.captureBaseline();
        // Simulate process restart with hardcore_mode still enabled (no captureBaseline yet!).
        resetProcess();
        check(Config.isHardcoreMode(), "hardcore persists across restart");
        check(!Config.setIntentionGateEnabled(false), "lock blocks disabling gate");
        check(!Config.setIntentionMemoryMinutes(30), "lock blocks loosening memory");
        check(Config.setIntentionMemoryMinutes(5), "lock allows tightening memory");
        check(!Config.setIntentionPauseSeconds(0), "lock blocks shortening pause");
        check(Config.setIntentionPauseSeconds(5), "lock allows lengthening pause");
        // Schedules: cannot remove, disable, or shrink day mask; CAN add a new schedule.
        check(!Config.setSchedules(Collections.<ScheduleRule>emptyList()), "lock blocks deleting active schedule");
        ScheduleRule disabled = new ScheduleRule("s1", "Study", false, 540, 1020, ScheduleRule.WEEKDAYS_MASK);
        check(!Config.setSchedules(Collections.singletonList(disabled)), "lock blocks disabling active schedule");
        ScheduleRule fewerDays = new ScheduleRule("s1", "Study", true, 540, 1020, 0x07);
        check(!Config.setSchedules(Collections.singletonList(fewerDays)), "lock blocks shrinking days");
        ScheduleRule extra = new ScheduleRule("s2", "Sleep", true, 1350, 420, ScheduleRule.ALL_DAYS_MASK);
        check(Config.setSchedules(Arrays.asList(study, extra)), "lock allows adding stricter schedule");

        // 7. Privacy & intention record: rejects invalid choices, stores no free text, stats resettable.
        check(!Config.recordIntention("free text secret", 1000L, 60_000L), "rejects non-enum intention");
        check(Config.recordIntention(IntentionPolicy.REPLY, 1000L, 60_000L), "stores enum intention");
        Config.incrementGateShownCount();
        Config.incrementAltChosenCount();
        check(Config.getGateShownCount() == 1 && Config.getAltChosenCount() == 1, "local counts increment");
        Config.resetLocalStats();
        check(Config.getGateShownCount() == 0 && Config.getAltChosenCount() == 0, "local counts reset");

        // 8. Existing Settings.SURFACE_KEYS defaults untouched where expected.
        check(Config.isFeedBlocked() && Config.isExploreBlocked() && Config.isAdsBlocked()
                && Config.isSuggestedBlocked() && Config.isTelemetryBlocked(), "core blocks preserved");

        // 9. Failure injection: failed migration does NOT advance version and retries cleanly!
        ActivityThread.STORE.clear();
        ActivityThread.FAIL_NEXT_COMMIT = true;
        resetProcess();
        // Trigger exactly ONE prefs() read while commit fails (storedBlocked avoids Timer.unlocks retry).
        check(Config.storedBlocked("block_feed"), "read still returns safe default when migration commit fails");
        check(Config.isMigrationFailed(), "migration failure flag recorded");
        check(!ActivityThread.STORE.containsKey("defaults_version"), "version MUST NOT advance on failed commit");
        // Next access retries idempotently and succeeds!
        check(Config.storedBlocked("block_reels"), "retry runs cleanly");
        check(!Config.isMigrationFailed(), "failure flag cleared after successful retry");
        check(Integer.valueOf(4).equals(ActivityThread.STORE.get("defaults_version")), "version=4 after retry");
        // Verify repeated reads stay idempotent (no redundant commits).
        int commitsBefore = ActivityThread.COMMIT_COUNT;
        check("direct".equals(Config.getLandingPage()), "post-migration read");
        check(ActivityThread.COMMIT_COUNT == commitsBefore, "idempotent: no extra migration commits");

        // 10. Failure injection on Config.recordIntention, Config.resetLocalStats, Timer transitions & refreshPeriod.
        ActivityThread.STORE.put("timer_enabled", Boolean.TRUE);
        ActivityThread.STORE.put("timer_quota_min", 15L);
        ActivityThread.STORE.put("timer_state", Timer.IDLE);
        ActivityThread.STORE.put("timer_used", 0L);
        ActivityThread.STORE.put("timer_period", "old-period");
        ActivityThread.STORE.put("timer_intention", IntentionPolicy.ENTERTAINMENT);
        ActivityThread.FAIL_NEXT_COMMIT = true;
        check(!Timer.refreshPeriod(), "refreshPeriod returns false on commit failure");
        check("old-period".equals(ActivityThread.STORE.get("timer_period")), "refreshPeriod failed leaves store unchanged");
        check(Timer.refreshPeriod(), "refreshPeriod succeeds on retry");
        check(!"old-period".equals(ActivityThread.STORE.get("timer_period")), "refreshPeriod updates period");
        check(!ActivityThread.STORE.containsKey("timer_intention"), "refreshPeriod clears stale intention");

        ActivityThread.FAIL_NEXT_COMMIT = true;
        check(!Config.recordIntention(IntentionPolicy.SEARCH, 2000L, 60_000L), "recordIntention returns false on fail");
        check(!IntentionPolicy.SEARCH.equals(ActivityThread.STORE.get(PrefsMigration.KEY_INTENTION_LAST_CHOICE)),
              "failed recordIntention leaves store unchanged");

        ActivityThread.STORE.put(PrefsMigration.KEY_STATS_GATE_SHOWN, 7);
        ActivityThread.FAIL_NEXT_COMMIT = true;
        check(!Config.resetLocalStats(), "resetLocalStats returns false on fail");
        check(Integer.valueOf(7).equals(ActivityThread.STORE.get(PrefsMigration.KEY_STATS_GATE_SHOWN)),
              "failed resetLocalStats leaves store unchanged");
        check(Config.resetLocalStats(), "resetLocalStats succeeds on retry");
        check(Integer.valueOf(0).equals(ActivityThread.STORE.get(PrefsMigration.KEY_STATS_GATE_SHOWN)), "stats reset to 0");

        ActivityThread.FAIL_NEXT_COMMIT = true;
        check(!Timer.startWithIntention(IntentionPolicy.ENTERTAINMENT), "start fails cleanly on commit failure");
        check(Timer.IDLE.equals(ActivityThread.STORE.get("timer_state")), "failed start stays IDLE");
        check(Timer.startWithIntention(IntentionPolicy.ENTERTAINMENT), "start retry succeeds");
        long sidAfterFail = Timer.currentSessionId();

        ActivityThread.FAIL_NEXT_COMMIT = true;
        check(!Timer.markWarningShown(), "markWarningShown returns false on fail");
        ActivityThread.FAIL_NEXT_COMMIT = true;
        check(!Timer.pause(), "pause returns false on fail");
        check(Timer.RUNNING.equals(ActivityThread.STORE.get("timer_state")), "failed pause stays RUNNING");
        ActivityThread.FAIL_NEXT_COMMIT = true;
        check(!Timer.skip(), "skip returns false on fail");
        check(Timer.RUNNING.equals(ActivityThread.STORE.get("timer_state")), "failed skip stays RUNNING");

        // 11. Timer.expireIfDone() success & failure + refreshPeriod skipped while RUNNING.
        ActivityThread.STORE.put("timer_used", 15L * 60_000L);
        ActivityThread.STORE.put("timer_since", System.currentTimeMillis());
        ActivityThread.STORE.put("timer_period", "stale-while-running");
        check(Timer.refreshPeriod(), "refreshPeriod skips while RUNNING");
        check("stale-while-running".equals(ActivityThread.STORE.get("timer_period")), "RUNNING blocks period refill");
        ActivityThread.FAIL_NEXT_COMMIT = true;
        check(!Timer.expireIfDone(), "expireIfDone returns false on fail");
        check(Timer.RUNNING.equals(ActivityThread.STORE.get("timer_state")), "failed expire stays RUNNING");
        check(Timer.expireIfDone(), "expireIfDone succeeds");
        check(Timer.IDLE.equals(ActivityThread.STORE.get("timer_state")), "expire sets IDLE");
        check(Timer.activeIntention() == null, "expire clears intention");
        check(Timer.currentSessionId() == sidAfterFail, "expire keeps monotonic sessionId");

        // 12. Extra migration versions: missing/v0, v1, Integer(2), Long(2), v5, negative -5.
        Map<String, Object> v0 = new HashMap<>();
        v0.put("block_stories", Boolean.TRUE);
        Map<String, Object> p0 = PrefsMigration.plan(v0);
        check(Boolean.TRUE.equals(p0.get("nav_show_home")) && "home".equals(p0.get("landing_page")), "v0 preserves implicit home");
        check(Integer.valueOf(4).equals(p0.get("defaults_version")), "v0 -> 4");

        Map<String, Object> v1 = new HashMap<>();
        v1.put("defaults_version", 1);
        v1.put("block_reels", Boolean.FALSE);
        Map<String, Object> p1 = PrefsMigration.plan(v1);
        check(!p1.containsKey("block_reels"), "v1 preserves saved block_reels");
        check(Boolean.TRUE.equals(p1.get("nav_show_home")), "v1 locks implicit home");

        Map<String, Object> v2Long = new HashMap<>();
        v2Long.put("defaults_version", 2L);
        Map<String, Object> p2L = PrefsMigration.plan(v2Long);
        check(Boolean.TRUE.equals(p2L.get("nav_show_home")) && Integer.valueOf(4).equals(p2L.get("defaults_version")), "Long(2) -> 4");

        Map<String, Object> v5 = new HashMap<>();
        v5.put("defaults_version", 5);
        check(PrefsMigration.plan(v5).isEmpty(), "v5 future schema is no-op");

        Map<String, Object> vNeg = new HashMap<>();
        vNeg.put("defaults_version", -5);
        Map<String, Object> pNeg = PrefsMigration.plan(vNeg);
        check(Boolean.TRUE.equals(pNeg.get("nav_show_home")) && Integer.valueOf(4).equals(pNeg.get("defaults_version")), "neg version treated safely as legacy");

        // 13. Permanent Lock with missing intention_gate_enabled key and sBaseline==null (no bypass!).
        ActivityThread.STORE.clear();
        ActivityThread.STORE.put("defaults_version", 4);
        ActivityThread.STORE.put("hardcore_mode", Boolean.TRUE);
        // Intentionally omit KEY_INTENTION_ENABLED from STORE.
        resetProcess();
        check(!Config.setIntentionGateEnabled(false), "lock blocks disabling gate even when key missing & sBaseline==null");

        // 14. Real-app access path: Config.isFeedBlocked() retries migration automatically on second prefs() read!
        ActivityThread.STORE.clear();
        ActivityThread.FAIL_NEXT_COMMIT = true;
        resetProcess();
        check(Config.isFeedBlocked(), "isFeedBlocked returns safe true while recovering");
        check(!Config.isMigrationFailed(), "isFeedBlocked auto-retried migration via Timer.unlocks()");
        check(Integer.valueOf(4).equals(ActivityThread.STORE.get("defaults_version")), "auto-retry persisted version=4");

        // 15. Intention Gate memory & clear lifecycle (no silent unlock on dismissal/clear).
        ActivityThread.STORE.clear();
        resetProcess();
        check(IntentionPolicy.shouldPrompt(Config.isIntentionGateEnabled(), Config.getIntentionMemoryMinutes(),
                1000L, Config.getIntentionValidUntil(), false), "fresh gate prompts");
        check(Config.recordIntention(IntentionPolicy.ENTERTAINMENT, 1000L, 15 * 60_000L), "records intention");
        check(!IntentionPolicy.shouldPrompt(Config.isIntentionGateEnabled(), Config.getIntentionMemoryMinutes(),
                2000L, Config.getIntentionValidUntil(), false), "remembers within 15m window");
        check(Config.clearIntentionMemory(), "clears remembered intention");
        check(IntentionPolicy.shouldPrompt(Config.isIntentionGateEnabled(), Config.getIntentionMemoryMinutes(),
                2000L, Config.getIntentionValidUntil(), false), "prompts again after clear");

        System.out.println("PrefsMigration, Config & Timer integration tests OK");
    }
}
'''


class PrefsMigrationTests(unittest.TestCase):
    def test_migration_and_persistence(self):
        home = Path(os.environ.get("JAVA_HOME", ""))
        javac = str(home / "bin/javac") if (home / "bin/javac").exists() else shutil.which("javac")
        java = str(home / "bin/java") if (home / "bin/java").exists() else shutil.which("java")
        if not javac or not java:
            self.fail("JDK javac/java not found")
        with tempfile.TemporaryDirectory() as d:
            tmp = Path(d)
            for rel, code in ANDROID_STUBS.items():
                target = tmp / rel
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_text(code, encoding="utf-8")
            # Tiny Settings.SURFACE_KEYS stub required only by Timer.hasPickedSurface().
            settings_stub = tmp / "Settings.java"
            settings_stub.write_text("package com.feurstagram.extension; class Settings { static final String[] SURFACE_KEYS = {\"block_feed\"}; }", encoding="utf-8")
            harness = tmp / "MigrationHarness.java"
            harness.write_text(HARNESS, encoding="utf-8")
            java_files = [
                *map(str, tmp.rglob("*.java")),
                str(SRC / "PrefsMigration.java"),
                str(SRC / "IntentionPolicy.java"),
                str(SRC / "ScheduleRule.java"),
                str(SRC / "SessionWarning.java"),
                str(SRC / "AlternativeLibrary.java"),
                str(SRC / "AlternativePicker.java"),
                str(SRC / "Config.java"),
                str(SRC / "Timer.java"),
            ]
            subprocess.run([javac, "-d", d, *java_files], check=True, timeout=30)
            subprocess.run([java, "-cp", d, "com.feurstagram.extension.MigrationHarness"], check=True, timeout=30)


if __name__ == "__main__":
    unittest.main()
