package com.feurstagram.extension;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.text.InputFilter;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Focus Schedules UI (Phase 4.2b): recurring quiet-hour rules backed by
 * {@link ScheduleRule} and {@link Config#setSchedules}. Pure code monochrome
 * M3 Expressive via {@link Settings} helpers — zero hue, zero bundled resources,
 * zero new permissions, honors Permanent Lock.
 */
final class ScheduleSettings {

    private ScheduleSettings() {}

    /** One-line summary for the Settings overview row. */
    static String summary() {
        List<ScheduleRule> rules = Config.getSchedules();
        if (rules.isEmpty()) return "None";
        int enabled = 0;
        for (ScheduleRule r : rules) {
            if (r != null && r.enabled) enabled++;
        }
        ScheduleRule active = Timer.activeScheduleNow();
        if (active != null) {
            String name = active.label.isEmpty() ? active.formatWindow() : active.label;
            return "Active now · " + name;
        }
        return enabled + " of " + rules.size() + " enabled";
    }

    static void build(final Context context, final LinearLayout column) {
        column.removeAllViews();
        final Runnable rebuild = () -> build(context, column);

        if (Config.isHardcoreMode()) {
            TextView note = new TextView(context);
            note.setText("Permanent lock is on: active focus schedules cannot be disabled, shortened, or deleted.");
            Settings.body(note);
            note.setPadding(Settings.dp(context, 4), Settings.dp(context, 12), Settings.dp(context, 4), 0);
            column.addView(note);
        }

        ScheduleRule active = Timer.activeScheduleNow();
        if (active != null) {
            LinearLayout banner = Settings.addSection(context, column, "Active right now");
            String name = active.label.isEmpty() ? "Focus schedule" : active.label;
            Settings.makeRow(context, banner, name, active.formatWindow() + " · " + active.formatDays());
            Settings.sealGroup(context, banner);
        }

        final List<ScheduleRule> rules = new ArrayList<>(Config.getSchedules());
        LinearLayout list = Settings.addSection(context, column,
                "Schedules (" + rules.size() + "/" + ScheduleRule.MAX_RULES + ")");
        if (rules.isEmpty()) {
            Settings.makeRow(context, list, "No schedules set",
                    "Block unlock sessions during sleep, study, or work hours.");
        } else {
            for (int i = 0; i < rules.size(); i++) {
                final int index = i;
                final ScheduleRule rule = rules.get(i);
                String title = rule.label.isEmpty() ? rule.formatWindow() : rule.label;
                String support = rule.formatWindow() + " · " + rule.formatDays();
                LinearLayout row = Settings.makeRow(context, list, title, support);

                TextView remove = new TextView(context);
                remove.setText("Remove");
                remove.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                remove.setTextColor(Settings.ON_SURFACE_VARIANT);
                remove.setPadding(Settings.dp(context, 8), Settings.dp(context, 8),
                        Settings.dp(context, 10), Settings.dp(context, 8));
                remove.setOnClickListener(v -> {
                    List<ScheduleRule> next = new ArrayList<>(rules);
                    next.remove(index);
                    if (!Config.setSchedules(next)) {
                        Toast.makeText(context, "Permanent lock: cannot remove baseline schedule",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    rebuild.run();
                });
                row.addView(remove);

                ExpressiveSwitch toggle = new ExpressiveSwitch(context);
                toggle.setChecked(rule.enabled);
                toggle.setContentDescription(title);
                toggle.setOnCheckedChangeListener((button, on) -> {
                    if (on == rule.enabled) return;
                    List<ScheduleRule> next = new ArrayList<>(rules);
                    next.set(index, new ScheduleRule(rule.id, rule.label, on,
                            rule.startMinOfDay, rule.endMinOfDay, rule.dayMask));
                    if (!Config.setSchedules(next)) {
                        Toast.makeText(context, "Permanent lock: cannot disable baseline schedule",
                                Toast.LENGTH_SHORT).show();
                        rebuild.run();
                        return;
                    }
                    rebuild.run();
                });
                row.addView(toggle);
            }
        }
        Settings.sealGroup(context, list);

        Button add = Settings.makeButton(context, "Add schedule", Settings.PRIMARY, Settings.ON_PRIMARY, true);
        add.setOnClickListener(v -> {
            if (rules.size() >= ScheduleRule.MAX_RULES) {
                Toast.makeText(context, "Maximum " + ScheduleRule.MAX_RULES + " schedules reached",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            showAddDialog(context, rules, rebuild);
        });
        column.addView(add, Settings.stackedButtonParams(context, 12));
    }

    private static void showAddDialog(Context context, final List<ScheduleRule> existing, final Runnable rebuild) {
        Activity activity = Activities.forContext(context);
        if (!Activities.hasWindow(activity)) return;
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout frame = Settings.cardFrame(activity);
        LinearLayout card = Settings.addCard(activity, frame);

        TextView title = new TextView(activity);
        title.setText("Add focus schedule");
        Settings.titleLarge(title);
        card.addView(title);

        android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setScrollbarFadingEnabled(false);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);

        EditText labelInput = new EditText(activity);
        labelInput.setHint("Label (e.g., Sleep, Study)");
        labelInput.setSingleLine(true);
        labelInput.setTextColor(Settings.ON_SURFACE);
        labelInput.setHintTextColor(Color.argb(120, 244, 244, 244));
        labelInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(ScheduleRule.MAX_LABEL_LEN)});
        labelInput.setBackground(Settings.roundedRect(Settings.SURFACE_CONTAINER_HIGH, 14f, activity));
        int pad = Settings.dp(activity, 12);
        labelInput.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inputLp.topMargin = Settings.dp(activity, 12);
        form.addView(labelInput, inputLp);

        // --- Start time ---
        TextView startLbl = new TextView(activity);
        startLbl.setText("Start (24h, inclusive)");
        Settings.body(startLbl);
        startLbl.setPadding(0, Settings.dp(activity, 12), 0, 0);
        form.addView(startLbl);
        LinearLayout startPick = new LinearLayout(activity);
        startPick.setOrientation(LinearLayout.HORIZONTAL);
        startPick.setGravity(Gravity.CENTER);
        final NumberPicker startH = hourPicker(activity, 23, 22);
        final NumberPicker startM = minutePicker(activity, 0);
        startPick.addView(startH);
        startPick.addView(colon(activity));
        startPick.addView(startM);
        form.addView(startPick);

        // --- End time ---
        TextView endLbl = new TextView(activity);
        endLbl.setText("End (24h, exclusive; 24 = midnight)");
        Settings.body(endLbl);
        endLbl.setPadding(0, Settings.dp(activity, 8), 0, 0);
        form.addView(endLbl);
        LinearLayout endPick = new LinearLayout(activity);
        endPick.setOrientation(LinearLayout.HORIZONTAL);
        endPick.setGravity(Gravity.CENTER);
        final NumberPicker endH = hourPicker(activity, 24, 7);
        final NumberPicker endM = minutePicker(activity, 0);
        endPick.addView(endH);
        endPick.addView(colon(activity));
        endPick.addView(endM);
        form.addView(endPick);

        // --- Day preset ---
        final int[] masks = {ScheduleRule.ALL_DAYS_MASK, ScheduleRule.WEEKDAYS_MASK, 0x60};
        final String[] maskNames = {"Every day", "Weekdays (Mon–Fri)", "Weekends (Sat–Sun)"};
        final int[] pickedMask = {ScheduleRule.ALL_DAYS_MASK};
        LinearLayout maskGroup = new LinearLayout(activity);
        maskGroup.setOrientation(LinearLayout.VERTICAL);
        final List<RadioButton> radios = new ArrayList<>();
        for (int i = 0; i < masks.length; i++) {
            final int mask = masks[i];
            LinearLayout row = Settings.makeRow(activity, maskGroup, maskNames[i], null);
            row.setMinimumHeight(Settings.dp(activity, 46));
            RadioButton mark = new RadioButton(activity);
            mark.setClickable(false);
            mark.setFocusable(false);
            mark.setChecked(mask == pickedMask[0]);
            mark.setButtonTintList(Settings.buildStateList(Settings.PRIMARY, Settings.OUTLINE));
            row.addView(mark);
            radios.add(mark);
            row.setOnClickListener(v -> {
                pickedMask[0] = mask;
                for (int j = 0; j < masks.length; j++) radios.get(j).setChecked(masks[j] == mask);
            });
        }
        Settings.sealGroup(activity, maskGroup);
        LinearLayout.LayoutParams maskLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        maskLp.topMargin = Settings.dp(activity, 8);
        form.addView(maskGroup, maskLp);

        scroll.addView(form);
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Settings.boundToFrame(frame, card, scroll);

        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.topMargin = Settings.dp(activity, 16);
        card.addView(buttons, btnLp);

        Button cancel = Settings.makeButton(activity, "Cancel", 0, Settings.ON_SURFACE, false);
        cancel.setBackground(Settings.outlined(activity, Settings.OUTLINE_VARIANT));
        cancel.setOnClickListener(v -> dialog.dismiss());
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        buttons.addView(new View(activity), new LinearLayout.LayoutParams(Settings.dp(activity, 8), 1));

        Button save = Settings.makeButton(activity, "Save", Settings.PRIMARY, Settings.ON_PRIMARY, true);
        save.setOnClickListener(v -> {
            int startMin = startH.getValue() * 60 + startM.getValue() * 5;
            int endMin = endH.getValue() == 24 ? ScheduleRule.MINUTES_PER_DAY
                    : endH.getValue() * 60 + endM.getValue() * 5;
            if (startMin == endMin) {
                Toast.makeText(activity, "Start and end times must differ", Toast.LENGTH_SHORT).show();
                return;
            }
            Set<String> used = new HashSet<>();
            for (ScheduleRule r : existing) {
                if (r != null && r.id != null) used.add(r.id);
            }
            int seq = 1;
            while (used.contains("s" + seq)) seq++;
            ScheduleRule added = new ScheduleRule(
                    "s" + seq,
                    labelInput.getText().toString(),
                    true,
                    startMin,
                    endMin,
                    pickedMask[0]
            );
            List<ScheduleRule> next = new ArrayList<>(existing);
            next.add(added);
            if (!Config.setSchedules(next)) {
                Toast.makeText(activity, "Could not save schedule", Toast.LENGTH_SHORT).show();
                return;
            }
            dialog.dismiss();
            rebuild.run();
        });
        buttons.addView(save, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        dialog.setContentView(frame);
        dialog.setCanceledOnTouchOutside(true);
        IntentionGate.wireOutsideDismiss(frame, card, dialog);
        Settings.styleWindow(dialog, 0, 0.6f);
        dialog.show();
    }

    private static NumberPicker picker(Context context, int min, int max, int value) {
        NumberPicker picker = new NumberPicker(context);
        picker.setMinValue(min);
        picker.setMaxValue(max);
        picker.setValue(Math.max(min, Math.min(max, value)));
        picker.setTextColor(Settings.ON_SURFACE);
        return picker;
    }

    private static NumberPicker hourPicker(Context context, int max, int value) {
        NumberPicker picker = picker(context, 0, max, value);
        String[] labels = new String[max + 1];
        for (int i = 0; i <= max; i++) labels[i] = (i < 10 ? "0" : "") + i;
        picker.setDisplayedValues(labels);
        return picker;
    }

    private static NumberPicker minutePicker(Context context, int value) {
        NumberPicker picker = picker(context, 0, 11, Math.max(0, Math.min(11, value)));
        String[] labels = new String[12];
        for (int i = 0; i < 12; i++) labels[i] = (i * 5 < 10 ? "0" : "") + (i * 5);
        picker.setDisplayedValues(labels);
        return picker;
    }

    private static TextView colon(Context context) {
        TextView view = new TextView(context);
        view.setText(":");
        Settings.body(view);
        view.setPadding(Settings.dp(context, 6), 0, Settings.dp(context, 6), 0);
        return view;
    }
}
