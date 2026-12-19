package net.kdt.pojavlaunch.prefs.screens;

import android.content.SharedPreferences;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.view.ViewCompat;
import androidx.preference.ListPreference;
import androidx.preference.SwitchPreference;
import androidx.preference.SwitchPreferenceCompat;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.CustomSeekBarPreference;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.utils.RendererPluginRegistry;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Fragment for any settings video related
 */
public class LauncherPreferenceVideoFragment extends LauncherPreferenceFragment {
    @Override
    public void onCreatePreferences(Bundle b, String str) {
        addPreferencesFromResource(R.xml.pref_video);
        int resolution = (int) (LauncherPreferences.PREF_SCALE_FACTOR * 100);

        //Disable notch checking behavior on android 8.1 and below.
        requirePreference("ignoreNotch").setVisible(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && LauncherPreferences.PREF_NOTCH_SIZE > 0);

        configureRendererPreference();

        CustomSeekBarPreference resolutionSeekbar = requirePreference("resolutionRatio",
                CustomSeekBarPreference.class);
        resolutionSeekbar.setSuffix(" %");

        // #724 bug fix
        if (resolution < 25) {
            resolutionSeekbar.setValue(100);
        } else {
            resolutionSeekbar.setValue(resolution);
        }

        // Sustained performance is only available since Nougat
        SwitchPreference sustainedPerfSwitch = requirePreference("sustainedPerformance",
                SwitchPreference.class);
        sustainedPerfSwitch.setVisible(Build.VERSION.SDK_INT >= Build.VERSION_CODES.N);
        sustainedPerfSwitch.setChecked(LauncherPreferences.PREF_SUSTAINED_PERFORMANCE);

        requirePreference("alternate_surface", SwitchPreferenceCompat.class).setChecked(LauncherPreferences.PREF_USE_ALTERNATE_SURFACE);
        requirePreference("force_vsync", SwitchPreferenceCompat.class).setChecked(LauncherPreferences.PREF_FORCE_VSYNC);

        if (inHub()) {
            requirePreference("graphicsProfile").setOrder(-5);
            requirePreference("renderer").setOrder(-4);
            requirePreference("renderer").setTitle(R.string.bui_renderer);
            requirePreference("renderer").setIcon(R.drawable.bui_box);
            resolutionSeekbar.setOrder(-3);
            resolutionSeekbar.setTitle(R.string.bui_resolution);
            resolutionSeekbar.setIcon(R.drawable.bui_scaling);
            sustainedPerfSwitch.setOrder(-2);
            sustainedPerfSwitch.setTitle(R.string.bui_sustained);
            sustainedPerfSwitch.setIcon(R.drawable.bui_thermometer);
            requirePreference("ignoreNotch").setOrder(-1);
            requirePreference("ignoreNotch").setIcon(R.drawable.bui_scan);
        }
        computeVisibility();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String s) {
        super.onSharedPreferenceChanged(p, s);
        computeVisibility();
    }

    void bindProfiles(LinearLayout row, ListPreference pref) {
        int[] art = {R.drawable.bg_battly_custom_03, R.drawable.bg_battly_custom_02,
                R.drawable.battly_valley, R.drawable.bg_battly_custom_04};
        int[] icons = {R.drawable.bui_wand_sparkles, R.drawable.bui_zap,
                R.drawable.bui_scale, R.drawable.bui_sparkles};
        row.removeAllViews();
        row.setBackground(null);
        int gap = LauncherUi.dp(requireContext(), 4);
        for (int i = 0; i < art.length; i++) {
            String value = pref.getEntryValues()[i].toString();
            boolean active = value.equals(pref.getValue());
            android.widget.FrameLayout tile = new android.widget.FrameLayout(requireContext());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            lp.setMargins(gap, 0, gap, 0);
            row.addView(tile, lp);
            tile.setBackgroundResource(R.drawable.bui_surface);
            tile.setClipToOutline(true);
            tile.setSelected(active);
            android.widget.ImageView image = new android.widget.ImageView(requireContext());
            image.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            tile.addView(image, -1, -1);
            com.bumptech.glide.Glide.with(this).load(art[i]).into(image);
            int color = active ? LauncherUi.MINT : Color.WHITE;
            TextView label = LauncherUi.label(requireContext(),
                    i == 0 ? getString(R.string.preference_renderer_auto) : pref.getEntries()[i], 13, color);
            label.setGravity(Gravity.BOTTOM | Gravity.START);
            label.setPadding(gap * 2, 0, gap, gap * 2);
            label.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            label.setBackgroundResource(R.drawable.bui_fade);
            androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                    label, 9, 13, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            tile.addView(label, -1, -1);
            android.widget.ImageView mark = new android.widget.ImageView(requireContext());
            mark.setImageResource(active ? R.drawable.bui_check : icons[i]);
            mark.setColorFilter(active ? 0xff0a2322 : Color.WHITE);
            mark.setBackground(LauncherUi.shape(requireContext(), active ? LauncherUi.MINT : 0x81000c10, 0, 12));
            mark.setPadding(gap, gap, gap, gap);
            android.widget.FrameLayout.LayoutParams ml = new android.widget.FrameLayout.LayoutParams(
                    gap * 5, gap * 5, Gravity.END | Gravity.TOP);
            ml.setMargins(gap * 2, gap * 2, gap * 2, 0);
            tile.addView(mark, ml);
            android.graphics.drawable.GradientDrawable border = new android.graphics.drawable.GradientDrawable();
            border.setCornerRadius(gap * 2);
            border.setStroke(active ? gap / 2 : 1, active ? LauncherUi.MINT : 0x55ffffff);
            tile.setForeground(border);
            tile.setOnClickListener(v -> {
                if (pref.callChangeListener(value)) pref.setValue(value);
            });
        }
    }

    private void computeVisibility(){
        requirePreference("force_vsync", SwitchPreferenceCompat.class)
                .setVisible(true);
    }

    private void configureRendererPreference() {
        ListPreference rendererPreference = requirePreference("renderer", ListPreference.class);
        List<CharSequence> entries = new ArrayList<>();
        List<CharSequence> values = new ArrayList<>();

        entries.add(getString(R.string.preference_renderer_auto));
        values.add("auto");

        Set<String> compatibleRenderers = new HashSet<>(Tools.getCompatibleRenderers(requireContext()).rendererIds);
        String[] rendererDisplayNames = getResources().getStringArray(R.array.renderer);
        String[] rendererValues = getResources().getStringArray(R.array.renderer_values);
        for (int i = 0; i < rendererValues.length && i < rendererDisplayNames.length; i++) {
            String rendererValue = rendererValues[i];
            String rendererDisplayName = rendererDisplayNames[i];
            if (!compatibleRenderers.contains(rendererValue)) {
                rendererDisplayName = getString(R.string.renderer_unavailable_entry, rendererDisplayName);
            }
            entries.add(rendererDisplayName);
            values.add(rendererValue);
        }
        for (RendererPluginRegistry.Entry entry : RendererPluginRegistry.load(requireContext())) {
            if (values.contains(entry.id) || values.contains(entry.runtimeRenderer)) {
                continue;
            }
            String rendererDisplayName = entry.name;
            if (!compatibleRenderers.contains(entry.id)) {
                rendererDisplayName = getString(R.string.renderer_unavailable_entry, rendererDisplayName);
            }
            entries.add(rendererDisplayName);
            values.add(entry.id);
        }

        rendererPreference.setEntries(entries.toArray(new CharSequence[0]));
        rendererPreference.setEntryValues(values.toArray(new CharSequence[0]));
        rendererPreference.setOnPreferenceClickListener(preference -> {
            showRendererDialog(rendererPreference, entries, values, compatibleRenderers);
            return true;
        });

        String currentValue = rendererPreference.getValue();
        if (currentValue == null || !values.contains(currentValue)) {
            rendererPreference.setValue("auto");
        }
    }

    private void showRendererDialog(ListPreference rendererPreference,
                                    List<CharSequence> entries,
                                    List<CharSequence> values,
                                    Set<String> compatibleRenderers) {
        String currentValue = rendererPreference.getValue();
        int checkedIndex = Math.max(0, values.indexOf(currentValue));

        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(8));
        root.setBackground(LauncherUi.shape(requireContext(), 0xff10191f, 0x28ffffff, 8));

        TextView title = rendererLabel(rendererPreference.getTitle(), 17, Color.WHITE);
        LauncherUi.title(title);
        title.setCompoundDrawablesRelative(
                LauncherUi.icon(requireContext(), R.drawable.bui_box, 19, LauncherUi.MINT), null, null, null);
        ViewCompat.setAccessibilityHeading(title, true);
        root.addView(title);

        ScrollView scrollView = new ScrollView(requireContext());
        scrollView.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(requireContext());
        list.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(list);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f);
        scrollParams.topMargin = dp(4);
        root.addView(scrollView, scrollParams);

        TextView subtitle = rendererLabel(getString(R.string.renderer_dialog_subtitle), 12, LauncherUi.MUTED);
        subtitle.setPadding(0, 0, 0, dp(4));
        list.addView(subtitle);

        for (int i = 0; i < entries.size(); i++) {
            final int index = i;
            String selectedValue = values.get(index).toString();
            boolean isAvailable = "auto".equals(selectedValue) || compatibleRenderers.contains(selectedValue);
            RadioButton row = rendererRow(entries.get(index), index == checkedIndex, isAvailable);
            row.setOnClickListener(v -> {
                String value = values.get(index).toString();
                if (!"auto".equals(value) && !compatibleRenderers.contains(value)) {
                    Toast.makeText(requireContext(), R.string.renderer_unavailable_selected, Toast.LENGTH_LONG).show();
                    return;
                }
                rendererPreference.setValue(value);
                dialog.dismiss();
            });

            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            rowParams.topMargin = dp(6);
            list.addView(row, rowParams);
        }

        Button cancel = new Button(requireContext());
        cancel.setText(android.R.string.cancel);
        cancel.setAllCaps(false);
        cancel.setTextColor(Color.WHITE);
        cancel.setTextSize(13);
        cancel.setMinWidth(dp(104));
        cancel.setMinHeight(dp(48));
        cancel.setBackgroundTintList(null);
        cancel.setBackground(new InsetDrawable(
                LauncherUi.shape(requireContext(), 0xff203038, 0x28ffffff, 6), 0, dp(4), 0, dp(4)));
        cancel.setPadding(dp(16), dp(6), dp(16), dp(6));
        LauncherMotion.press(cancel);
        cancel.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cancelParams.topMargin = dp(6);
        cancelParams.gravity = Gravity.END;
        root.addView(cancel, cancelParams);

        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        }
        dialog.setOnShowListener(d -> {
            Window shownWindow = dialog.getWindow();
            if (shownWindow != null) {
                WindowManager.LayoutParams params = new WindowManager.LayoutParams();
                params.copyFrom(shownWindow.getAttributes());
                params.width = Math.min(dp(580), (int) (getResources().getDisplayMetrics().widthPixels * 0.9f));
                params.height = Math.min(dp(560), (int) (getResources().getDisplayMetrics().heightPixels * 0.9f));
                params.gravity = Gravity.CENTER;
                shownWindow.setAttributes(params);
                shownWindow.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            }
        });
        dialog.show();
    }

    private TextView rendererLabel(CharSequence text, int size, int color) {
        TextView label = LauncherUi.label(requireContext(), text, size, color);
        label.setMaxLines(Integer.MAX_VALUE);
        label.setEllipsize(null);
        return label;
    }

    private RadioButton rendererRow(CharSequence entry, boolean checked, boolean available) {
        RadioButton row = new androidx.appcompat.widget.AppCompatRadioButton(requireContext()) {
            @Override public void toggle() {
                // RadioButton toggles before onClick, when compatibility is still unchecked.
                if (available) super.toggle();
            }
        };
        int ink = 0xff09241e;
        int muted = available ? LauncherUi.MUTED : 0xff9eafb8;
        row.setChecked(checked);
        row.setButtonTintList(ColorStateList.valueOf(checked ? ink : muted));
        row.setText(entry);
        row.setTextSize(13);
        row.setTextColor(checked ? ink : available ? Color.WHITE : muted);
        row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        row.setMinHeight(dp(48));
        row.setBackground(LauncherUi.shape(requireContext(), checked ? LauncherUi.MINT : 0xff1a262e,
                checked ? 0 : 0x20ffffff, 6));
        row.setPaddingRelative(dp(4), dp(7), dp(12), dp(7));
        LauncherMotion.press(row);
        return row;
    }

    private int dp(int value) {
        return LauncherUi.dp(requireContext(), value);
    }
}
