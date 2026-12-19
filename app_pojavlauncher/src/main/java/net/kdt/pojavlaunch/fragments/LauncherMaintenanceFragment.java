package net.kdt.pojavlaunch.fragments;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.Preference;

import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceFragment;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.LauncherUi;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.utils.BattlyComponentUpdater;
import net.kdt.pojavlaunch.utils.BattlyRepairManager;
import net.kdt.pojavlaunch.utils.GraphicsAdvisor;
import net.kdt.pojavlaunch.views.TouchCalibrationView;

import java.util.List;

public class LauncherMaintenanceFragment extends LauncherPreferenceFragment {
    private static final String GRAPHICS = "maintenance_graphics";
    private static final String REPAIR = "maintenance_repair";
    private static final String COMPONENTS = "maintenance_components";
    private static final String TOUCH = "maintenance_touch";

    // Switching sections replaces the fragment. Keep a running check with its launcher.
    public static final class Checks extends ViewModel {
        final MutableLiveData<String> progress = new MutableLiveData<>();
        String running;
        String graphicsProfile;
        GraphicsAdvisor.Result graphics;
        BattlyRepairManager.Result repair;
        BattlyComponentUpdater.Result components;
        Throwable failure;

        static String currentProfile() {
            return LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "");
        }

        void start(Context context, String key) {
            if (running != null) return;
            running = key;
            if (GRAPHICS.equals(key)) graphicsProfile = currentProfile();
            progress.setValue(context.getString(GRAPHICS.equals(key) ? R.string.maintenance_testing
                    : REPAIR.equals(key) ? R.string.maintenance_repairing : R.string.maintenance_components_checking));
            PojavApplication.sExecutorService.execute(() -> {
                try {
                    if (GRAPHICS.equals(key)) {
                        graphics = GraphicsAdvisor.run(context);
                    } else if (REPAIR.equals(key)) {
                        repair = BattlyRepairManager.repair(context,
                                (percent, stage) -> progress.postValue(percent + "% · " + stage));
                    } else {
                        components = BattlyComponentUpdater.updateAll(context, (current, total, component) ->
                                progress.postValue(context.getString(R.string.maintenance_components_progress,
                                        current, Math.max(total, 1))));
                    }
                } catch (Throwable throwable) {
                    failure = throwable;
                } finally {
                    progress.postValue(null);
                }
            });
        }
    }

    private Checks checks;
    private Dialog calibration;

    @Override public void onCreatePreferences(Bundle state, String rootKey) {
        setPreferencesFromResource(R.xml.pref_maintenance, rootKey);
        checks = new ViewModelProvider(requireActivity()).get(Checks.class);
        bind(GRAPHICS, () -> runCheck(GRAPHICS));
        bind(REPAIR, this::confirmRepair);
        bind(TOUCH, this::showTouchCalibration);
        bind(COMPONENTS, () -> runCheck(COMPONENTS));
        updateTouchStatus();
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        checks.progress.observe(getViewLifecycleOwner(), status -> {
            String key = checks.running;
            if (key == null) return;
            requirePreference(GRAPHICS).setEnabled(status == null);
            requirePreference(REPAIR).setEnabled(status == null);
            requirePreference(COMPONENTS).setEnabled(status == null);
            Preference row = requirePreference(key);
            if (status != null) {
                row.setSummary(status);
                return;
            }
            checks.running = null;
            showResult(row);
        });
    }

    private void bind(String key, Runnable action) {
        requirePreference(key).setOnPreferenceClickListener(pref -> {
            action.run();
            return true;
        });
    }

    private void runCheck(String key) {
        if (getView() != null) checks.start(requireContext().getApplicationContext(), key);
    }

    private void confirmRepair() {
        Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.maintenance_repair_title)
                .setMessage(R.string.maintenance_repair_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.maintenance_repair_action, (dialog, which) -> runCheck(REPAIR)));
    }

    private void showResult(Preference row) {
        if (checks.failure != null) {
            Throwable failure = checks.failure;
            checks.failure = null;
            row.setSummary(R.string.maintenance_failed);
            Tools.showError(requireContext(), failure);
        } else if (checks.graphics != null) {
            GraphicsAdvisor.Result result = checks.graphics;
            checks.graphics = null;
            String profile = checks.graphicsProfile;
            if (!profile.equals(Checks.currentProfile())) {
                row.setSummary(R.string.maintenance_graphics_summary);
                return;
            }
            String name = friendlyRenderer(result.recommendedRenderer);
            row.setSummary(getString(R.string.maintenance_graphics_ready, name));
            Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                    .setTitle(R.string.maintenance_graphics_title)
                    .setMessage(getString(R.string.maintenance_graphics_result,
                            result.versionId, name, result.deviceSummary(), result.benchmarkMs))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.maintenance_apply, (dialog, which) -> {
                        if (getView() == null || !profile.equals(Checks.currentProfile())) return;
                        GraphicsAdvisor.apply(result.recommendedRenderer);
                        Toast.makeText(requireContext(), R.string.maintenance_applied, Toast.LENGTH_LONG).show();
                    }));
        } else if (checks.repair != null) {
            BattlyRepairManager.Result result = checks.repair;
            checks.repair = null;
            row.setSummary(result.isSuccessful() ? R.string.maintenance_repair_complete
                    : R.string.maintenance_repair_warning);
            Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                    .setTitle(R.string.maintenance_repair_result_title)
                    .setMessage(buildRepairResult(result))
                    .setPositiveButton(android.R.string.ok, null));
        } else if (checks.components != null) {
            BattlyComponentUpdater.Result result = checks.components;
            checks.components = null;
            row.setSummary(getString(R.string.maintenance_components_result,
                    result.updated.size(), result.current.size()));
            Toast.makeText(requireContext(), row.getSummary(), Toast.LENGTH_LONG).show();
        }
    }

    private String buildRepairResult(BattlyRepairManager.Result result) {
        StringBuilder builder = new StringBuilder();
        builder.append(getString(R.string.maintenance_repair_result_summary,
                result.actions.size(), result.temporaryFilesRemoved + result.corruptFilesRemoved));
        appendLines(builder, result.actions);
        if (!result.warnings.isEmpty()) {
            builder.append("\n\n").append(getString(R.string.maintenance_warnings));
            appendLines(builder, result.warnings);
        }
        return builder.toString();
    }

    private void showTouchCalibration() {
        LauncherPreferences.loadPreferences(requireContext());
        final int original = Math.round(LauncherPreferences.PREF_TOUCHSCREEN_SENSITIVITY * 100f);
        Dialog dialog = new Dialog(requireContext());
        calibration = dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackground(LauncherUi.shape(requireContext(), 0xff10191f, 0x28ffffff, 8));

        TextView title = text(getString(R.string.maintenance_touch_title), 17, Color.WHITE, true);
        LauncherUi.title(title);
        root.addView(title);
        TextView description = text(getString(R.string.maintenance_touch_instruction), 12,
                Color.rgb(199, 212, 223), false);
        LinearLayout.LayoutParams descriptionParams = matchWrap();
        descriptionParams.topMargin = dp(4);
        root.addView(description, descriptionParams);

        TouchCalibrationView test = new TouchCalibrationView(requireContext());
        LinearLayout.LayoutParams testParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        testParams.topMargin = dp(8);
        root.addView(test, testParams);

        TextView feedback = text(getString(R.string.maintenance_touch_waiting), 12,
                0xff92efd2, true);
        LinearLayout.LayoutParams feedbackParams = matchWrap();
        feedbackParams.topMargin = dp(8);
        LinearLayout readings = new LinearLayout(requireContext());
        readings.setGravity(Gravity.CENTER_VERTICAL);
        readings.addView(feedback, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        TextView value = text(original + "%", 14, Color.WHITE, true);
        readings.addView(value);
        root.addView(readings, feedbackParams);

        SeekBar sensitivity = new SeekBar(requireContext());
        sensitivity.setMax(390);
        sensitivity.setProgress(Math.max(0, Math.min(390, original - 10)));
        sensitivity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                value.setText((progress + 10) + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        root.addView(sensitivity, matchWrap());
        test.setListener((samples, distancePx) -> feedback.setText(samples < 8
                ? getString(R.string.maintenance_touch_waiting)
                : getString(R.string.maintenance_touch_samples, samples, Math.round(distancePx))));

        LinearLayout actions = new LinearLayout(requireContext());
        actions.setGravity(Gravity.END);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button reset = dialogButton(R.string.maintenance_reset);
        reset.setOnClickListener(v -> {
            sensitivity.setProgress(90);
            test.reset();
        });
        Button cancel = dialogButton(android.R.string.cancel);
        cancel.setOnClickListener(v -> dialog.dismiss());
        Button save = dialogButton(R.string.maintenance_save);
        save.setBackground(LauncherUi.shape(requireContext(), 0xff92efd2, 0, 6));
        save.setTextColor(0xff09241e);
        save.setOnClickListener(v -> {
            int selected = sensitivity.getProgress() + 10;
            LauncherPreferences.DEFAULT_PREF.edit().putInt("touchscreenSensitivity", selected).apply();
            LauncherPreferences.loadPreferences(requireContext());
            updateTouchStatus();
            dialog.dismiss();
        });
        for (Button button : new Button[]{reset, cancel, save}) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
            if (button != reset) params.setMarginStart(dp(8));
            actions.addView(button, params);
        }
        LinearLayout.LayoutParams actionsParams = matchWrap();
        actionsParams.topMargin = dp(10);
        root.addView(actions, actionsParams);

        dialog.setContentView(root);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = Math.min(dp(660), (int) (getResources().getDisplayMetrics().widthPixels * 0.9f));
            params.height = Math.min(dp(480), (int) (getResources().getDisplayMetrics().heightPixels * 0.92f));
            params.gravity = Gravity.CENTER;
            window.setAttributes(params);
        }
    }

    @Override public void onDestroyView() {
        if (calibration != null) calibration.dismiss();
        calibration = null;
        super.onDestroyView();
    }

    private void updateTouchStatus() {
        LauncherPreferences.loadPreferences(requireContext());
        requirePreference(TOUCH).setSummary(getString(R.string.maintenance_touch_current,
                Math.round(LauncherPreferences.PREF_TOUCHSCREEN_SENSITIVITY * 100f)));
    }

    private String friendlyRenderer(String id) {
        if ("opengles_mobileglues".equals(id)) return "MobileGlues";
        if ("opengles2".equals(id)) return "Holy GL4ES";
        if ("opengles3_desktopgl_freedreno".equals(id)) return "Freedreno";
        if ("opengles3_desktopgl_zink_kopper".equals(id)) return "Kopper Zink";
        return id == null ? getString(R.string.preference_renderer_auto) : id;
    }

    private void appendLines(StringBuilder builder, List<String> lines) {
        for (String line : lines) builder.append("\n• ").append(line);
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(requireContext());
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
        return view;
    }

    private Button dialogButton(int textResource) {
        Button button = new Button(requireContext());
        button.setText(textResource);
        button.setTransformationMethod(null);
        button.setTextColor(Color.WHITE);
        button.setMinHeight(dp(40));
        button.setMinimumHeight(dp(40));
        button.setTextSize(13);
        button.setPadding(dp(6), dp(4), dp(6), dp(4));
        button.setBackground(LauncherUi.shape(requireContext(), 0xff1a282e, 0x28ffffff, 6));
        LauncherMotion.press(button);
        return button;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
