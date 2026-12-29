package com.feurstagram.extension;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.InputFilter;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Personalised Alternatives UI (Phase 4.2b): offline, deterministic card shown
 * when the user picks {@code JUST_CHECKING} or {@code BORED} in {@link IntentionGate},
 * plus its Settings page (interests, optional goal reminder, custom activities).
 * Pure code using {@link Settings} monochrome M3 Expressive helpers — zero hue,
 * zero network, zero bundled resources, zero new permissions.
 */
final class AlternativesCard {

    private static final String TAG = "FocusGram";
    private static WeakReference<Dialog> sOpenDialog = new WeakReference<>(null);
    private static int sRotateSeed = 0;

    private AlternativesCard() {}

    /** One-line summary for the Settings overview row. */
    static String summary() {
        Set<String> interests = Config.getAltInterests();
        int custom = Config.getCustomAlternatives().size();
        if (interests.isEmpty() && custom == 0) return "28 built-in ideas";
        StringBuilder sb = new StringBuilder();
        if (!interests.isEmpty()) sb.append(interests.size()).append(interests.size() == 1 ? " interest" : " interests");
        if (custom > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(custom).append(" custom");
        }
        return sb.toString();
    }

    /**
     * Show a calm monochrome alternative suggestion card.
     * Calls {@code onContinue} only if the user explicitly taps "Continue anyway".
     */
    static void show(final Activity activity, final String initialTrigger, final Runnable onContinue) {
        if (!Activities.hasWindow(activity)) {
            if (onContinue != null) onContinue.run();
            return;
        }
        Dialog existing = sOpenDialog.get();
        if (existing != null && existing.isShowing()) return;
        try {
            final String trigger = AlternativeLibrary.isValidTrigger(initialTrigger)
                    ? initialTrigger : AlternativeLibrary.TRIGGER_BORED;
            final Dialog dialog = new Dialog(activity);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

            final FrameLayout frame = Settings.cardFrame(activity);
            final LinearLayout card = Settings.addCard(activity, frame);

            final TextView eyebrow = new TextView(activity);
            eyebrow.setText(AlternativeLibrary.triggerLabel(trigger) + " · Try instead");
            eyebrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            eyebrow.setTextColor(Settings.ON_SURFACE_VARIANT);
            eyebrow.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            card.addView(eyebrow);

            final TextView titleView = new TextView(activity);
            Settings.titleLarge(titleView);
            titleView.setPadding(0, Settings.dp(activity, 6), 0, 0);
            card.addView(titleView);

            final TextView metaView = new TextView(activity);
            metaView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            metaView.setTextColor(Settings.ON_SURFACE_VARIANT);
            metaView.setPadding(0, Settings.dp(activity, 4), 0, 0);
            card.addView(metaView);

            final TextView actionView = new TextView(activity);
            Settings.body(actionView);
            actionView.setPadding(0, Settings.dp(activity, 12), 0, Settings.dp(activity, 10));
            card.addView(actionView);

            String goal = Config.getAltGoal();
            if (goal != null && !goal.isEmpty()) {
                TextView goalView = new TextView(activity);
                goalView.setText("Goal reminder: " + goal);
                goalView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                goalView.setTextColor(Settings.ON_SURFACE);
                goalView.setPadding(Settings.dp(activity, 12), Settings.dp(activity, 8),
                        Settings.dp(activity, 12), Settings.dp(activity, 8));
                goalView.setBackground(Settings.roundedRect(Settings.SURFACE_CONTAINER_HIGH, 14f, activity));
                LinearLayout.LayoutParams goalLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                goalLp.bottomMargin = Settings.dp(activity, 12);
                card.addView(goalView, goalLp);
            }

            final AlternativeLibrary.ActivityItem[] current = {null};
            final Runnable pickNext = () -> {
                sRotateSeed++;
                AlternativeLibrary.ActivityItem item = AlternativePicker.pick(
                        trigger,
                        Config.getAltInterests(),
                        Config.getCustomAlternatives(),
                        Config.getLastAlternativeId(),
                        sRotateSeed
                );
                current[0] = item;
                Config.setLastAlternativeId(item.id);
                titleView.setText(item.title);
                String tagText = item.custom ? "Custom" : AlternativeLibrary.tagLabel(item.tag);
                metaView.setText(item.durationMin + " min · " + tagText);
                actionView.setText(item.action);
            };
            pickNext.run();

            Button another = Settings.makeButton(activity, "Another idea",
                    Settings.SURFACE_CONTAINER_HIGH, Settings.ON_SURFACE, true);
            another.setOnClickListener(v -> pickNext.run());
            LinearLayout.LayoutParams anotherLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            anotherLp.topMargin = Settings.dp(activity, 4);
            anotherLp.bottomMargin = Settings.dp(activity, 10);
            card.addView(another, anotherLp);

            LinearLayout buttons = new LinearLayout(activity);
            buttons.setOrientation(LinearLayout.HORIZONTAL);

            Button proceed = Settings.makeButton(activity, "Continue anyway", 0, Settings.ON_SURFACE, false);
            proceed.setBackground(Settings.outlined(activity, Settings.OUTLINE_VARIANT));
            proceed.setOnClickListener(v -> {
                dialog.dismiss();
                if (onContinue != null) onContinue.run();
            });
            buttons.addView(proceed, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            buttons.addView(new View(activity), new LinearLayout.LayoutParams(Settings.dp(activity, 8), 1));

            Button tryIt = Settings.makeButton(activity, "I'll try this", Settings.PRIMARY, Settings.ON_PRIMARY, true);
            tryIt.setOnClickListener(v -> {
                Config.incrementAltChosenCount();
                dialog.dismiss();
                Toast.makeText(activity, "Staying off blocked surfaces", Toast.LENGTH_SHORT).show();
            });
            buttons.addView(tryIt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            card.addView(buttons, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            dialog.setContentView(frame);
            dialog.setCanceledOnTouchOutside(true);
            IntentionGate.wireOutsideDismiss(frame, card, dialog);
            dialog.setOnDismissListener(d -> {
                if (sOpenDialog.get() == dialog) sOpenDialog.clear();
            });
            Settings.styleWindow(dialog, 0, 0.6f);
            sOpenDialog = new WeakReference<>(dialog);
            dialog.show();
        } catch (Throwable t) {
            Log.e(TAG, "AlternativesCard failed", t);
            Toast.makeText(activity, "Could not open alternatives", Toast.LENGTH_SHORT).show();
        }
    }

    // --- Settings section page ------------------------------------------------

    static void buildSettings(final Context context, final LinearLayout column) {
        column.removeAllViews();
        final Runnable rebuild = () -> buildSettings(context, column);

        // --- Interests ---
        final Set<String> interests = new HashSet<>(Config.getAltInterests());
        LinearLayout tagsGroup = Settings.addSection(context, column, "Interests (used to pick ideas)");
        for (final String tag : AlternativeLibrary.ALL_TAGS) {
            LinearLayout row = Settings.makeRow(context, tagsGroup, AlternativeLibrary.tagLabel(tag), null);
            CheckBox box = new CheckBox(context);
            box.setClickable(false);
            box.setFocusable(false);
            box.setChecked(interests.contains(tag));
            box.setButtonTintList(Settings.buildStateList(Settings.PRIMARY, Settings.OUTLINE));
            row.addView(box);
            row.setOnClickListener(v -> {
                if (interests.contains(tag)) interests.remove(tag);
                else interests.add(tag);
                Config.setAltInterests(interests);
                box.setChecked(interests.contains(tag));
            });
        }
        Settings.sealGroup(context, tagsGroup);

        // --- Optional short goal reminder ---
        LinearLayout goalGroup = Settings.addSection(context, column, "Personal goal reminder");
        String currentGoal = Config.getAltGoal();
        LinearLayout goalRow = Settings.makeRow(
                context,
                goalGroup,
                currentGoal.isEmpty() ? "Add a short reminder" : currentGoal,
                "Shown on alternative cards (max " + AlternativeLibrary.MAX_GOAL_LEN + " chars)."
        );
        goalRow.setOnClickListener(v -> showGoalDialog(context, rebuild));
        Settings.sealGroup(context, goalGroup);

        // --- Custom activities ---
        final List<AlternativeLibrary.ActivityItem> custom = new ArrayList<>(Config.getCustomAlternatives());
        LinearLayout customGroup = Settings.addSection(context, column,
                "Custom activities (" + custom.size() + "/" + AlternativeLibrary.MAX_CUSTOM_ITEMS + ")");
        if (custom.isEmpty()) {
            Settings.makeRow(context, customGroup, "No custom activities yet",
                    "Add short offline ideas you actually enjoy.");
        } else {
            for (final AlternativeLibrary.ActivityItem item : custom) {
                LinearLayout row = Settings.makeRow(
                        context,
                        customGroup,
                        item.title,
                        item.durationMin + " min · " + AlternativeLibrary.triggerLabel(item.trigger)
                );
                TextView remove = new TextView(context);
                remove.setText("Remove");
                remove.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                remove.setTextColor(Settings.ON_SURFACE_VARIANT);
                remove.setPadding(Settings.dp(context, 12), Settings.dp(context, 8), 0, Settings.dp(context, 8));
                remove.setOnClickListener(v -> {
                    custom.remove(item);
                    Config.setCustomAlternatives(custom);
                    rebuild.run();
                });
                row.addView(remove);
            }
        }
        Settings.sealGroup(context, customGroup);

        Button addBtn = Settings.makeButton(context, "Add custom activity",
                Settings.PRIMARY, Settings.ON_PRIMARY, true);
        addBtn.setOnClickListener(v -> {
            if (custom.size() >= AlternativeLibrary.MAX_CUSTOM_ITEMS) {
                Toast.makeText(context, "Maximum " + AlternativeLibrary.MAX_CUSTOM_ITEMS + " custom items reached",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            showAddCustomDialog(context, custom, rebuild);
        });
        column.addView(addBtn, Settings.stackedButtonParams(context, 12));

        // --- Local aggregate stat ---
        LinearLayout statsGroup = Settings.addSection(context, column, "Local summary");
        Settings.makeRow(context, statsGroup,
                "Alternatives chosen: " + Config.getAltChosenCount(),
                "Stored locally on this device only. Zero tracking.");
        Settings.sealGroup(context, statsGroup);
    }

    private static void showGoalDialog(Context context, Runnable rebuild) {
        Activity activity = Activities.forContext(context);
        if (!Activities.hasWindow(activity)) return;
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout frame = Settings.cardFrame(activity);
        LinearLayout card = Settings.addCard(activity, frame);

        TextView title = new TextView(activity);
        title.setText("Personal goal reminder");
        Settings.titleLarge(title);
        card.addView(title);

        EditText input = styledInput(activity, "e.g., Sleep before 11 pm", Config.getAltGoal(),
                AlternativeLibrary.MAX_GOAL_LEN);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inputLp.topMargin = Settings.dp(activity, 12);
        card.addView(input, inputLp);

        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.topMargin = Settings.dp(activity, 20);
        card.addView(buttons, btnLp);

        Button clear = Settings.makeButton(activity, "Clear", 0, Settings.ON_SURFACE, false);
        clear.setBackground(Settings.outlined(activity, Settings.OUTLINE_VARIANT));
        clear.setOnClickListener(v -> {
            Config.setAltGoal("");
            dialog.dismiss();
            rebuild.run();
        });
        buttons.addView(clear, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        buttons.addView(new View(activity), new LinearLayout.LayoutParams(Settings.dp(activity, 8), 1));

        Button save = Settings.makeButton(activity, "Save", Settings.PRIMARY, Settings.ON_PRIMARY, true);
        save.setOnClickListener(v -> {
            Config.setAltGoal(input.getText().toString());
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

    private static void showAddCustomDialog(Context context, List<AlternativeLibrary.ActivityItem> existing,
                                            Runnable rebuild) {
        Activity activity = Activities.forContext(context);
        if (!Activities.hasWindow(activity)) return;
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout frame = Settings.cardFrame(activity);
        LinearLayout card = Settings.addCard(activity, frame);

        TextView title = new TextView(activity);
        title.setText("Add custom activity");
        Settings.titleLarge(title);
        card.addView(title);

        EditText input = styledInput(activity, "e.g., Water the plants", "",
                AlternativeLibrary.MAX_TITLE_LEN);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inputLp.topMargin = Settings.dp(activity, 12);
        card.addView(input, inputLp);

        TextView trigLabel = new TextView(activity);
        trigLabel.setText("Best when feeling");
        Settings.body(trigLabel);
        trigLabel.setPadding(0, Settings.dp(activity, 12), 0, Settings.dp(activity, 6));
        card.addView(trigLabel);

        final String[] pickedTrigger = {AlternativeLibrary.TRIGGER_BORED};
        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout trigList = new LinearLayout(activity);
        trigList.setOrientation(LinearLayout.VERTICAL);
        final List<RadioButton> radios = new ArrayList<>();
        for (final String trig : AlternativeLibrary.ALL_TRIGGERS) {
            LinearLayout row = Settings.makeRow(activity, trigList, AlternativeLibrary.triggerLabel(trig), null);
            row.setMinimumHeight(Settings.dp(activity, 48));
            RadioButton mark = new RadioButton(activity);
            mark.setClickable(false);
            mark.setFocusable(false);
            mark.setChecked(trig.equals(pickedTrigger[0]));
            mark.setButtonTintList(Settings.buildStateList(Settings.PRIMARY, Settings.OUTLINE));
            row.addView(mark);
            radios.add(mark);
            row.setOnClickListener(v -> {
                pickedTrigger[0] = trig;
                for (int i = 0; i < AlternativeLibrary.ALL_TRIGGERS.length; i++) {
                    radios.get(i).setChecked(AlternativeLibrary.ALL_TRIGGERS[i].equals(trig));
                }
            });
        }
        Settings.sealGroup(activity, trigList);
        scroll.addView(trigList);
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Settings.boundToFrame(frame, card, scroll);

        LinearLayout durRow = new LinearLayout(activity);
        durRow.setOrientation(LinearLayout.HORIZONTAL);
        durRow.setGravity(Gravity.CENTER_VERTICAL);
        durRow.setPadding(0, Settings.dp(activity, 10), 0, 0);
        TextView durLabel = new TextView(activity);
        durLabel.setText("Minutes: ");
        Settings.body(durLabel);
        durRow.addView(durLabel);
        NumberPicker picker = new NumberPicker(activity);
        picker.setMinValue(1);
        picker.setMaxValue(15);
        picker.setValue(2);
        picker.setTextColor(Settings.ON_SURFACE);
        durRow.addView(picker);
        card.addView(durRow);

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

        Button save = Settings.makeButton(activity, "Add", Settings.PRIMARY, Settings.ON_PRIMARY, true);
        save.setOnClickListener(v -> {
            AlternativeLibrary.ActivityItem item = AlternativeLibrary.createCustomUnique(
                    existing, input.getText().toString(), pickedTrigger[0], picker.getValue());
            if (item == null) {
                Toast.makeText(activity, "Enter a short activity name", Toast.LENGTH_SHORT).show();
                return;
            }
            existing.add(item);
            Config.setCustomAlternatives(existing);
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

    private static EditText styledInput(Context context, String hint, String value, int maxLen) {
        EditText input = new EditText(context);
        input.setHint(hint);
        input.setText(value);
        input.setSingleLine(true);
        input.setTextColor(Settings.ON_SURFACE);
        input.setHintTextColor(Color.argb(120, 244, 244, 244));
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
        input.setBackground(Settings.roundedRect(Settings.SURFACE_CONTAINER_HIGH, 14f, context));
        int pad = Settings.dp(context, 14);
        input.setPadding(pad, pad, pad, pad);
        return input;
    }
}
