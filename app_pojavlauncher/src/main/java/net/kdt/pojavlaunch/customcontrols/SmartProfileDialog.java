package net.kdt.pojavlaunch.customcontrols;

import android.content.Context;
import android.content.res.ColorStateList;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;
import androidx.preference.Preference;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.customcontrols.SmartInputPolicy.Type;
import net.kdt.pojavlaunch.utils.LauncherUi;

import org.json.JSONException;

import java.io.File;
import java.io.IOException;

public final class SmartProfileDialog {
    private SmartProfileDialog() {}

    public static void bind(Preference row) {
        summary(row, SmartProfileSettings.read(row.getContext()).enabled);
        row.setOnPreferenceClickListener(preference -> {
            show(preference);
            return true;
        });
    }

    private static void summary(Preference row, boolean enabled) {
        row.setSummary(enabled ? R.string.smart_input_profiles_on : R.string.smart_input_profiles_off);
    }

    private static void show(Preference row) {
        Context context = row.getContext();
        SmartProfileSettings draft = SmartProfileSettings.read(context);
        ScrollView scroll = new ScrollView(context);
        LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        int inset = LauncherUi.dp(context, 22);
        form.setPadding(inset, 0, inset, inset);
        scroll.addView(form);

        SwitchCompat enabled = new SwitchCompat(context);
        enabled.setText(R.string.smart_input_profiles_switch);
        enabled.setTextColor(0xffffffff);
        enabled.setMinHeight(LauncherUi.dp(context, 48));
        enabled.setChecked(draft.enabled);
        form.addView(enabled);

        File[] files = ControlProfiles.list(new File(Tools.CTRLMAP_PATH));
        section(form, draft, files, Type.TOUCH, R.string.smart_input_profiles_touch);
        section(form, draft, files, Type.DESKTOP, R.string.smart_input_profiles_desktop);
        section(form, draft, files, Type.GAMEPAD, R.string.smart_input_profiles_pad);

        AlertDialog dialog = Tools.showStyledDialog(Tools.createStyledDialogBuilder(context)
                .setTitle(R.string.smart_input_profiles_title).setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.global_save, null));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            draft.enabled = enabled.isChecked();
            try {
                draft.save(context);
                summary(row, draft.enabled);
                dialog.dismiss();
            } catch (IOException | JSONException error) {
                Tools.showError(context, error);
            }
        });
    }

    private static void section(LinearLayout form, SmartProfileSettings draft, File[] files,
                                Type type, int title) {
        Context context = form.getContext();
        int gap = LauncherUi.dp(context, 10);
        TextView heading = LauncherUi.label(context, context.getString(title), 14, LauncherUi.MINT);
        heading.setPadding(0, gap, 0, gap);
        form.addView(heading);

        String[] names = new String[files.length + 1];
        names[0] = context.getString(R.string.smart_input_profiles_session);
        String selected = draft.layouts.get(type);
        int current = selected == null ? 0 : -1;
        for (int i = 0; i < files.length; i++) {
            String name = files[i].getName();
            names[i + 1] = name.substring(0, name.length() - 5);
            if (name.equals(selected)) current = i + 1;
        }
        TextView picker = LauncherUi.label(context, current < 0
                ? context.getString(R.string.smart_input_profiles_missing, selected)
                : names[current], 14, 0xffffffff);
        picker.setMinHeight(LauncherUi.dp(context, 44));
        picker.setBackground(LauncherUi.shape(context, 0xff172328, 0x35ffffff, 6));
        picker.setPadding(gap, 0, gap, 0);
        picker.setCompoundDrawablesRelative(null, null,
                LauncherUi.icon(context, R.drawable.bui_chevron_down, 16, LauncherUi.MUTED), null);
        picker.setFocusable(true);
        picker.setTag(current);
        picker.setOnClickListener(v -> Tools.showStyledDialog(Tools.createStyledDialogBuilder(context)
                .setTitle(title).setSingleChoiceItems(names, (Integer) picker.getTag(), (dialog, index) -> {
                    if (index == 0) draft.layouts.remove(type);
                    else draft.layouts.put(type, files[index - 1].getName());
                    picker.setTag(index);
                    picker.setText(names[index]);
                    dialog.dismiss();
                }).setNegativeButton(android.R.string.cancel, null)));
        form.addView(picker);

        TextView value = LauncherUi.label(context, "", 13, LauncherUi.MUTED);
        value.setPadding(0, gap, 0, 0);
        form.addView(value);
        SeekBar bar = new SeekBar(context);
        bar.setMax(56);
        bar.setProgressTintList(ColorStateList.valueOf(LauncherUi.MINT));
        bar.setThumbTintList(ColorStateList.valueOf(LauncherUi.MINT));
        int percent = draft.percent(type);
        bar.setProgress(percent == 0 ? 0 : (percent - 20) / 5);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int gain = progress == 0 ? 0 : 20 + progress * 5;
                draft.sensitivity.put(type, gain);
                updateValue(value, bar, title, gain);
            }
        });
        updateValue(value, bar, title, percent);
        form.addView(bar, LinearLayout.LayoutParams.MATCH_PARENT, LauncherUi.dp(context, 44));
    }

    private static void updateValue(TextView value, SeekBar bar, int title, int gain) {
        Context context = bar.getContext();
        value.setText(gain == 0 ? context.getString(R.string.smart_input_profiles_default_gain)
                : context.getString(R.string.smart_input_profiles_gain, gain));
        bar.setContentDescription(context.getString(title) + ": " + value.getText());
    }
}
