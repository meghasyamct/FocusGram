package com.feurstagram.extension;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;

/**
 * Intention Gate UI (Phase 4.2a): monochrome Material 3 Expressive checkpoint
 * shown before unlocking blocked surfaces via {@link TimerSettings} or
 * {@link TimerPill}. Built purely in code using {@link Settings} helpers —
 * zero bundled resources, zero new Android permissions, zero hue.
 *
 * <p>Uses {@link IntentionPolicy} for all prompt/memory/pause/lock rules and
 * {@link Config} for synchronous persistence.
 */
final class IntentionGate {

    interface Callback {
        /** Called only when the user intentionally proceeds; {@code choice} may be null if gate disabled. */
        void proceed(String choice);
    }

    private static final int[] MEMORY_OPTIONS = {
            IntentionPolicy.MEMORY_ALWAYS_ASK,
            5,
            15,
            30,
            IntentionPolicy.MEMORY_ACTIVE_SESSION,
    };

    private static final int[] PAUSE_OPTIONS = {0, 3, 5};

    private static WeakReference<Dialog> sOpenDialog = new WeakReference<>(null);

    private IntentionGate() {}

    /** One-line summary for the Settings overview row. */
    static String summary() {
        if (!Config.isIntentionGateEnabled()) return "Off";
        int mem = Config.getIntentionMemoryMinutes();
        int pause = Config.getIntentionPauseSeconds();
        String memLabel = memoryShortLabel(mem);
        return pause > 0 ? "On · " + memLabel + " · " + pause + "s pause" : "On · " + memLabel;
    }

    /**
     * Evaluate {@link IntentionPolicy} before starting or resuming an unlock session.
     * If no prompt is needed, calls {@code onProceed} synchronously; otherwise opens
     * the checkpoint card over the live Activity.
     */
    static void checkOrProceed(Context context, String subtitle, long sessionRemainingMs, Callback onProceed) {
        if (onProceed == null) return;
        try {
            ScheduleRule activeSchedule = Timer.activeScheduleNow();
            if (activeSchedule != null) {
                Activity activity = Activities.forContext(context);
                if (Activities.hasWindow(activity)) {
                    showScheduleBlockedCard(activity, activeSchedule);
                } else {
                    String name = activeSchedule.label.isEmpty() ? activeSchedule.formatWindow() : activeSchedule.label;
                    Toast.makeText(context, "Focus schedule active: " + name, Toast.LENGTH_SHORT).show();
                }
                return;
            }
            boolean shouldPrompt = IntentionPolicy.shouldPrompt(
                    Config.isIntentionGateEnabled(),
                    Config.getIntentionMemoryMinutes(),
                    System.currentTimeMillis(),
                    Config.getIntentionValidUntil(),
                    Timer.isRunning()
            );
            if (!shouldPrompt) {
                onProceed.proceed(Config.getLastIntentionChoice());
                return;
            }
            Activity activity = Activities.forContext(context);
            if (!Activities.hasWindow(activity)) {
                Toast.makeText(context, "Open the screen fully and try again", Toast.LENGTH_SHORT).show();
                return;
            }
            Dialog existing = sOpenDialog.get();
            if (existing != null && existing.isShowing()) return;
            showChoiceCard(activity, subtitle, sessionRemainingMs, onProceed);
        } catch (Throwable t) {
            android.util.Log.e("FocusGram", "IntentionGate failed", t);
            Toast.makeText(context, "Intention check unavailable", Toast.LENGTH_SHORT).show();
        }
    }

    private static void showChoiceCard(final Activity activity, final String subtitle,
                                       final long sessionRemainingMs, final Callback onProceed) {
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout frame = Settings.cardFrame(activity);
        LinearLayout card = Settings.addCard(activity, frame);

        TextView title = new TextView(activity);
        title.setText("What's your intention?");
        Settings.titleLarge(title);
        card.addView(title);

        TextView sub = new TextView(activity);
        sub.setText(subtitle != null ? subtitle : "Take a second before unlocking blocked surfaces.");
        Settings.body(sub);
        sub.setPadding(0, Settings.dp(activity, 4), 0, Settings.dp(activity, 12));
        card.addView(sub);

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout group = new LinearLayout(activity);
        group.setOrientation(LinearLayout.VERTICAL);
        for (final String choice : IntentionPolicy.ALL_CHOICES) {
            LinearLayout row = Settings.makeRow(
                    activity,
                    group,
                    IntentionPolicy.displayLabel(choice),
                    IntentionPolicy.supportingText(choice)
            );
            row.setMinimumHeight(Settings.dp(activity, 56));
            row.setOnClickListener(v -> {
                dialog.dismiss();
                handleChoice(activity, choice, sessionRemainingMs, onProceed);
            });
        }
        Settings.sealGroup(activity, group);
        scroll.addView(group);
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Settings.boundToFrame(frame, card, scroll);

        Button cancel = Settings.makeButton(activity, "Never mind", 0, Settings.ON_SURFACE, false);
        cancel.setBackground(Settings.outlined(activity, Settings.OUTLINE_VARIANT));
        cancel.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cancelLp.topMargin = Settings.dp(activity, 16);
        card.addView(cancel, cancelLp);

        dialog.setContentView(frame);
        dialog.setCanceledOnTouchOutside(true);
        wireOutsideDismiss(frame, card, dialog);
        dialog.setOnDismissListener(d -> {
            if (sOpenDialog.get() == dialog) sOpenDialog.clear();
        });
        Settings.styleWindow(dialog, 0, 0.6f);
        sOpenDialog = new WeakReference<>(dialog);
        dialog.show();
        Config.incrementGateShownCount();
    }

    private static void handleChoice(final Activity activity, final String choice,
                                     final long sessionRemainingMs, final Callback onProceed) {
        if (IntentionPolicy.isSafePurpose(choice)) {
            // Friendly reminder: messaging, search, and posting already work without unlocking feeds.
            showConfirmationCard(
                    activity,
                    "Already open",
                    IntentionPolicy.displayLabel(choice) + " works without unlocking blocked surfaces. "
                            + "Keep them blocked for now?",
                    "Keep blocked",
                    "Unlock anyway",
                    choice,
                    sessionRemainingMs,
                    onProceed
            );
            return;
        }
        if (IntentionPolicy.suggestsAlternative(choice)) {
            AlternativesCard.show(
                    activity,
                    IntentionPolicy.toAlternativeTrigger(choice),
                    () -> proceedWithOptionalPause(activity, choice, sessionRemainingMs, onProceed)
            );
            return;
        }
        proceedWithOptionalPause(activity, choice, sessionRemainingMs, onProceed);
    }

    /** Calm monochrome notice shown when a recurring focus schedule blocks unlocking right now. */
    private static void showScheduleBlockedCard(final Activity activity, ScheduleRule rule) {
        Dialog existing = sOpenDialog.get();
        if (existing != null && existing.isShowing()) return;
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout frame = Settings.cardFrame(activity);
        LinearLayout card = Settings.addCard(activity, frame);

        TextView title = new TextView(activity);
        title.setText("Focus schedule active");
        Settings.titleLarge(title);
        card.addView(title);

        String name = rule.label.isEmpty() ? "Quiet hours" : rule.label;
        TextView body = new TextView(activity);
        body.setText(name + " (" + rule.formatWindow() + " · " + rule.formatDays() + ") "
                + "keeps blocked surfaces off right now. Messages, Search, and Profiles still work.");
        Settings.body(body);
        body.setPadding(0, Settings.dp(activity, 8), 0, Settings.dp(activity, 20));
        card.addView(body);

        Button ok = Settings.makeButton(activity, "Got it", Settings.PRIMARY, Settings.ON_PRIMARY, true);
        ok.setOnClickListener(v -> dialog.dismiss());
        card.addView(ok, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dialog.setContentView(frame);
        dialog.setCanceledOnTouchOutside(true);
        wireOutsideDismiss(frame, card, dialog);
        dialog.setOnDismissListener(d -> {
            if (sOpenDialog.get() == dialog) sOpenDialog.clear();
        });
        Settings.styleWindow(dialog, 0, 0.6f);
        sOpenDialog = new WeakReference<>(dialog);
        dialog.show();
    }

    /** Calm monochrome two-button card where the safe option is the single filled accent. */
    private static void showConfirmationCard(final Activity activity, String titleText, String bodyText,
                                             String stayLabel, String continueLabel,
                                             final String choice, final long sessionRemainingMs,
                                             final Callback onProceed) {
        if (!Activities.hasWindow(activity)) return;
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout frame = Settings.cardFrame(activity);
        LinearLayout card = Settings.addCard(activity, frame);

        TextView title = new TextView(activity);
        title.setText(titleText);
        Settings.titleLarge(title);
        card.addView(title);

        TextView body = new TextView(activity);
        body.setText(bodyText);
        Settings.body(body);
        body.setPadding(0, Settings.dp(activity, 8), 0, Settings.dp(activity, 20));
        card.addView(body);

        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);

        Button proceed = Settings.makeButton(activity, continueLabel, 0, Settings.ON_SURFACE, false);
        proceed.setBackground(Settings.outlined(activity, Settings.OUTLINE_VARIANT));
        proceed.setOnClickListener(v -> {
            dialog.dismiss();
            proceedWithOptionalPause(activity, choice, sessionRemainingMs, onProceed);
        });
        buttons.addView(proceed, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        buttons.addView(new View(activity), new LinearLayout.LayoutParams(Settings.dp(activity, 8), 1));

        Button stay = Settings.makeButton(activity, stayLabel, Settings.PRIMARY, Settings.ON_PRIMARY, true);
        stay.setOnClickListener(v -> dialog.dismiss());
        buttons.addView(stay, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        card.addView(buttons, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dialog.setContentView(frame);
        dialog.setCanceledOnTouchOutside(true);
        wireOutsideDismiss(frame, card, dialog);
        dialog.setOnDismissListener(d -> {
            if (sOpenDialog.get() == dialog) sOpenDialog.clear();
        });
        Settings.styleWindow(dialog, 0, 0.6f);
        sOpenDialog = new WeakReference<>(dialog);
        dialog.show();
    }

    private static void proceedWithOptionalPause(final Activity activity, final String choice,
                                                 final long sessionRemainingMs, final Callback onProceed) {
        final int pauseSec = Config.getIntentionPauseSeconds();
        if (pauseSec <= 0) {
            commitAndProceed(activity, choice, sessionRemainingMs, onProceed);
            return;
        }
        if (!Activities.hasWindow(activity)) return;

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] cancelled = {false};

        FrameLayout frame = Settings.cardFrame(activity);
        LinearLayout card = Settings.addCard(activity, frame);

        TextView title = new TextView(activity);
        title.setText("Take a brief breath");
        Settings.titleLarge(title);
        card.addView(title);

        final TextView countdown = new TextView(activity);
        countdown.setText("Starting in " + pauseSec + " s…");
        Settings.body(countdown);
        countdown.setPadding(0, Settings.dp(activity, 8), 0, Settings.dp(activity, 16));
        card.addView(countdown);

        // Minimal monochrome progress track (pure code, zero resources).
        FrameLayout track = new FrameLayout(activity);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setColor(Settings.SURFACE_CONTAINER_HIGH);
        trackBg.setCornerRadius(Settings.dp(activity, 4));
        track.setBackground(trackBg);
        final View fill = new View(activity);
        GradientDrawable fillBg = new GradientDrawable();
        fillBg.setColor(Settings.PRIMARY);
        fillBg.setCornerRadius(Settings.dp(activity, 4));
        fill.setBackground(fillBg);
        track.addView(fill, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Settings.dp(activity, 6)));
        fill.setPivotX(0f);
        fill.setScaleX(0f);
        card.addView(track, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Settings.dp(activity, 6)));

        Button cancel = Settings.makeButton(activity, "Cancel", 0, Settings.ON_SURFACE, false);
        cancel.setBackground(Settings.outlined(activity, Settings.OUTLINE_VARIANT));
        cancel.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cancelLp.topMargin = Settings.dp(activity, 20);
        card.addView(cancel, cancelLp);

        final int[] remaining = {pauseSec};
        final Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (cancelled[0] || !dialog.isShowing()) return;
                float done = (float) (pauseSec - remaining[0]) / (float) pauseSec;
                fill.setScaleX(Math.min(1f, Math.max(0f, done)));
                if (remaining[0] <= 0) {
                    cancelled[0] = true;
                    dialog.dismiss();
                    commitAndProceed(activity, choice, sessionRemainingMs, onProceed);
                    return;
                }
                countdown.setText("Starting in " + remaining[0] + " s…");
                remaining[0]--;
                handler.postDelayed(this, 1000L);
            }
        };

        dialog.setContentView(frame);
        dialog.setCanceledOnTouchOutside(true);
        wireOutsideDismiss(frame, card, dialog);
        dialog.setOnDismissListener(d -> {
            cancelled[0] = true;
            handler.removeCallbacksAndMessages(null);
            if (sOpenDialog.get() == dialog) sOpenDialog.clear();
        });
        Settings.styleWindow(dialog, 0, 0.6f);
        sOpenDialog = new WeakReference<>(dialog);
        dialog.show();
        handler.post(tick);
    }

    /** Persist intention synchronously ONLY once the user actually proceeds (no bypass on cancel). */
    private static void commitAndProceed(Activity activity, String choice,
                                         long sessionRemainingMs, Callback onProceed) {
        if (!Config.recordIntention(choice, System.currentTimeMillis(), sessionRemainingMs)) {
            Toast.makeText(activity, "Could not save intention", Toast.LENGTH_SHORT).show();
            return;
        }
        onProceed.proceed(choice);
    }

    // --- Settings section page ------------------------------------------------

    static void buildSettings(Context context, LinearLayout column) {
        column.removeAllViews();
        Runnable rebuild = () -> buildSettings(context, column);

        if (Config.isHardcoreMode()) {
            TextView note = new TextView(context);
            note.setText("Permanent lock is on: the gate can only be tightened (shorter memory, longer pause).");
            Settings.body(note);
            note.setPadding(Settings.dp(context, 4), Settings.dp(context, 12), Settings.dp(context, 4), 0);
            column.addView(note);
        }

        LinearLayout main = Settings.addGroup(context, column);
        LinearLayout row = Settings.makeRow(context, main, "Ask before unlocking",
                "Show a quick intention check before starting or resuming an unlock session.");
        ExpressiveSwitch toggle = new ExpressiveSwitch(context);
        boolean enabled = Config.isIntentionGateEnabled();
        toggle.setChecked(enabled);
        toggle.setContentDescription("Ask before unlocking");
        toggle.setOnCheckedChangeListener((button, on) -> {
            if (!Config.setIntentionGateEnabled(on)) {
                Toast.makeText(context, "Permanent lock: cannot disable Intention Gate", Toast.LENGTH_SHORT).show();
                button.setChecked(!on);
                return;
            }
            rebuild.run();
        });
        row.addView(toggle);
        row.setOnClickListener(v -> {
            if (toggle.isEnabled()) toggle.toggle();
        });
        Settings.sealGroup(context, main);

        if (!enabled) return;

        // --- Memory window ---
        LinearLayout memGroup = Settings.addSection(context, column, "Don't re-ask for");
        int currentMem = Config.getIntentionMemoryMinutes();
        for (final int option : MEMORY_OPTIONS) {
            radioRow(context, memGroup, memoryLabel(option), null, currentMem == option, () -> {
                if (!Config.setIntentionMemoryMinutes(option)) {
                    Toast.makeText(context, "Permanent lock: memory can only be shortened", Toast.LENGTH_SHORT).show();
                    return;
                }
                rebuild.run();
            });
        }
        Settings.sealGroup(context, memGroup);

        // --- Brief pause cooldown ---
        LinearLayout pauseGroup = Settings.addSection(context, column, "Brief pause before continuing");
        int currentPause = Config.getIntentionPauseSeconds();
        for (final int sec : PAUSE_OPTIONS) {
            String label = sec == 0 ? "Off" : sec + " seconds";
            radioRow(context, pauseGroup, label, null, currentPause == sec, () -> {
                if (!Config.setIntentionPauseSeconds(sec)) {
                    Toast.makeText(context, "Permanent lock: pause can only be lengthened", Toast.LENGTH_SHORT).show();
                    return;
                }
                rebuild.run();
            });
        }
        Settings.sealGroup(context, pauseGroup);

        // --- Actions / aggregate local count ---
        LinearLayout actions = Settings.addSection(context, column, "Session memory & local count");
        String lastChoice = Config.getLastIntentionChoice();
        String lastLabel = lastChoice == null ? "None remembered" : "Last choice: " + IntentionPolicy.displayLabel(lastChoice);
        Settings.makeRow(context, actions, "Prompts shown: " + Config.getGateShownCount(), lastLabel);
        Settings.sealGroup(context, actions);

        Button forget = Settings.makeButton(context, "Forget remembered intention",
                Settings.SURFACE_CONTAINER_HIGH, Settings.ON_SURFACE, true);
        forget.setOnClickListener(v -> {
            if (Config.clearIntentionMemory()) {
                Toast.makeText(context, "Remembered intention cleared", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(context, "Could not clear intention memory", Toast.LENGTH_SHORT).show();
            }
            rebuild.run();
        });
        column.addView(forget, Settings.stackedButtonParams(context, 12));

        Button reset = Settings.makeButton(context, "Reset local count", 0, Settings.ON_SURFACE, false);
        reset.setBackground(Settings.outlined(context, Settings.OUTLINE_VARIANT));
        reset.setOnClickListener(v -> {
            if (Config.resetLocalStats()) {
                Toast.makeText(context, "Local count reset", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(context, "Could not reset count", Toast.LENGTH_SHORT).show();
            }
            rebuild.run();
        });
        column.addView(reset, Settings.stackedButtonParams(context, 8));
    }

    private static void radioRow(Context context, LinearLayout parent, String label, String support,
                                 boolean checked, Runnable onTap) {
        LinearLayout row = Settings.makeRow(context, parent, label, support);
        RadioButton mark = new RadioButton(context);
        mark.setClickable(false);
        mark.setFocusable(false);
        mark.setChecked(checked);
        mark.setButtonTintList(Settings.buildStateList(Settings.PRIMARY, Settings.OUTLINE));
        row.addView(mark);
        row.setOnClickListener(v -> { if (!checked) onTap.run(); });
    }

    private static String memoryShortLabel(int mem) {
        if (mem == IntentionPolicy.MEMORY_ALWAYS_ASK) return "always ask";
        if (mem == IntentionPolicy.MEMORY_ACTIVE_SESSION) return "session";
        return mem + " min memory";
    }

    /**
     * Settings.styleWindow uses MATCH_PARENT, so Android's setCanceledOnTouchOutside
     * never fires on dimmed-backdrop taps. Wire the backdrop click explicitly while
     * marking the card clickable so inside taps don't dismiss.
     */
    static void wireOutsideDismiss(FrameLayout frame, View card, final Dialog dialog) {
        card.setClickable(true);
        frame.setOnClickListener(v -> dialog.dismiss());
    }

    private static String memoryLabel(int mem) {
        if (mem == IntentionPolicy.MEMORY_ALWAYS_ASK) return "Every time";
        if (mem == IntentionPolicy.MEMORY_ACTIVE_SESSION) return "Rest of active session";
        return mem + " minutes";
    }
}
