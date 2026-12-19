package net.kdt.pojavlaunch;

import static net.kdt.pojavlaunch.utils.LauncherUi.dp;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.FragmentActivity;

import net.kdt.pojavlaunch.fragments.CrashDependencySearchFragment;
import net.kdt.pojavlaunch.fragments.LogViewerFragment;
import net.kdt.pojavlaunch.fragments.ModCompatibilityFragment;
import net.kdt.pojavlaunch.utils.CrashAnalysisEngine;
import net.kdt.pojavlaunch.utils.CrashModDiagnosis;
import net.kdt.pojavlaunch.utils.CrashModTrial;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.io.IOException;
import java.util.Map;

final class CrashReportDialog {
    private CrashReportDialog() {}

    static boolean showModRecovery(FragmentActivity activity, MinecraftProfile profile,
                                   CrashAnalysisEngine.Report report) {
        CrashModDiagnosis diagnosis = report.modDiagnosis;
        if (diagnosis == null || profile == null || LauncherProfiles.mainProfileJson == null) return false;
        String key = null;
        for (Map.Entry<String, MinecraftProfile> entry : LauncherProfiles.mainProfileJson.profiles.entrySet()) {
            if (entry.getValue() == profile) key = entry.getKey();
        }
        if (key == null) return false;
        final String profileKey = key;
        File game = Tools.getGameDirPath(profile);
        AlertDialog.Builder builder = Tools.createStyledDialogBuilder(activity)
                .setPositiveButton(R.string.minecraft_crash_view_logs, (d, w) ->
                        Tools.swapFragment(activity, LogViewerFragment.class, LogViewerFragment.TAG, null))
                .setNegativeButton(android.R.string.cancel, null);
        if (report.modCompatibility.detected) {
            builder.setNeutralButton(R.string.crash_mod_details, (d, w) ->
                    Tools.swapFragment(activity, ModCompatibilityFragment.class, ModCompatibilityFragment.TAG,
                            ModCompatibilityFragment.createArguments(report.modCompatibility)));
        }
        String dependency = diagnosis.missingDependency;
        String message = dependency == null
                ? activity.getString(R.string.crash_mod_named, diagnosis.modId)
                : activity.getString(R.string.crash_mod_missing, diagnosis.modId, dependency, diagnosis.requirement);
        LinearLayout actions = new LinearLayout(builder.getContext());
        actions.setOrientation(LinearLayout.VERTICAL);
        AlertDialog dialog = show(builder, R.string.minecraft_crash_title, message, null, actions);
        if (dependency != null) {
            Button search = action(actions, R.drawable.bui_search,
                    activity.getString(R.string.crash_mod_search, dependency));
            search.setOnClickListener(v -> {
                if (!sameInstance(profileKey, game)) {
                    search.setText(R.string.crash_mod_changed);
                    search.setEnabled(false);
                    return;
                }
                dialog.dismiss();
                Tools.swapFragment(activity, CrashDependencySearchFragment.class,
                        CrashDependencySearchFragment.class.getSimpleName(),
                        CrashDependencySearchFragment.arguments(profileKey, dependency));
            });
        }
        TextView status = LauncherUi.label(actions.getContext(), activity.getString(R.string.crash_mod_scanning),
                13, LauncherUi.MUTED);
        status.setMaxLines(Integer.MAX_VALUE);
        actions.addView(status);
        PojavApplication.sExecutorService.execute(() -> {
            CrashModTrial match;
            try {
                match = CrashModTrial.resolve(game, diagnosis.modId);
            } catch (IOException | SecurityException unavailable) {
                match = null;
            }
            CrashModTrial trial = match;
            activity.runOnUiThread(() -> {
                if (!dialog.isShowing() || activity.isDestroyed() || activity.isFinishing()) return;
                if (trial == null) {
                    status.setText(R.string.crash_mod_unconfirmed);
                    return;
                }
                status.setText(trial.fileName());
                Button toggle = action(actions, R.drawable.bui_wrench, activity.getString(R.string.crash_mod_try));
                toggle.setOnClickListener(v -> Tools.showStyledDialog(Tools.createStyledDialogBuilder(activity)
                        .setTitle(R.string.crash_mod_try)
                        .setMessage(activity.getString(R.string.crash_mod_confirm, trial.fileName(), profile.name))
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.crash_mod_disable, (d, w) ->
                                change(activity, profileKey, game, trial, toggle, status, true))));
            });
        });
        return true;
    }

    private static boolean sameInstance(String key, File game) {
        MinecraftProfile current = LauncherProfiles.mainProfileJson.profiles.get(key);
        return current != null && game.equals(Tools.getGameDirPath(current));
    }

    private static void change(FragmentActivity activity, String key, File game, CrashModTrial trial,
                               Button button, TextView status, boolean disable) {
        button.setEnabled(false);
        if (!sameInstance(key, game)) {
            status.setText(R.string.crash_mod_changed);
            return;
        }
        String label = activity.getString(disable ? R.string.crash_mod_disable : R.string.crash_mod_undo);
        PojavApplication.sExecutorService.execute(() -> {
            boolean changed;
            try {
                changed = trial.change(disable, label);
            } catch (IOException | SecurityException failure) {
                changed = false;
            }
            boolean success = changed;
            activity.runOnUiThread(() -> {
                if (!button.isAttachedToWindow()) return;
                if (!success) {
                    status.setText(R.string.crash_mod_changed);
                    return;
                }
                status.setText(activity.getString(disable ? R.string.crash_mod_disabled : R.string.crash_mod_restored,
                        trial.fileName()));
                if (disable) {
                    button.setText(R.string.crash_mod_undo);
                    button.setOnClickListener(v -> change(activity, key, game, trial, button, status, false));
                    button.setEnabled(true);
                } else button.setVisibility(View.GONE);
            });
        });
    }

    private static Button action(LinearLayout parent, int icon, String text) {
        Context context = parent.getContext();
        Button button = new Button(context);
        button.setAllCaps(false);
        button.setSingleLine(false);
        button.setText(text);
        button.setTextColor(LauncherUi.MINT);
        button.setTextSize(14);
        button.setBackground(LauncherUi.shape(context, 0x2280f0ca, 0, 7));
        button.setCompoundDrawablesRelative(LauncherUi.icon(context, icon, 18, LauncherUi.MINT), null, null, null);
        button.setCompoundDrawablePadding(dp(context, 8));
        button.setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8));
        LauncherMotion.press(button);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(context, 6), 0, dp(context, 6));
        parent.addView(button, params);
        return button;
    }

    static void show(AlertDialog.Builder builder, int titleRes, String message, @Nullable String trace) {
        show(builder, titleRes, message, trace, null);
    }

    private static AlertDialog show(AlertDialog.Builder builder, int titleRes, String message,
                                    @Nullable String trace, @Nullable LinearLayout actions) {
        Context context = builder.getContext();
        int inset = dp(context, 16);
        ScrollView scroll = new ScrollView(context);
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(inset, inset, inset, dp(context, 8));
        scroll.addView(body);

        TextView title = new TextView(context);
        title.setText(titleRes);
        title.setTextColor(Color.WHITE);
        title.setTextSize(17);
        LauncherUi.title(title);
        title.setCompoundDrawablesRelative(
                LauncherUi.icon(context, R.drawable.bui_wrench, 20, 0xffffb68e), null, null, null);
        title.setCompoundDrawablePadding(dp(context, 8));
        ViewCompat.setAccessibilityHeading(title, true);
        body.addView(title);

        TextView summary = new TextView(context);
        summary.setText(message);
        summary.setTextColor(LauncherUi.MUTED);
        summary.setTextSize(13);
        summary.setPadding(0, dp(context, 6), 0, dp(context, 6));
        body.addView(summary);
        if (actions != null) body.addView(actions);

        if (trace != null) {
            TextView details = new TextView(context);
            details.setText(trace);
            details.setTextColor(0xffe1e9ed);
            details.setTypeface(Typeface.MONOSPACE);
            details.setTextSize(12);
            details.setTextDirection(View.TEXT_DIRECTION_LTR);
            details.setTextIsSelectable(true);
            details.setBackgroundResource(R.drawable.bui_field);
            int pad = dp(context, 10);
            details.setPadding(pad, pad, pad, pad);
            body.addView(details);
        }

        // Keep the system dialog actions outside the scrolling report.
        AlertDialog dialog = builder.setView(scroll).show();
        Button primary = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (primary != null && primary.getParent() instanceof View) {
            View bar = (View) primary.getParent();
            bar.setPaddingRelative(bar.getPaddingStart(), bar.getPaddingTop(),
                    bar.getPaddingEnd(), dp(context, 14));
        }
        for (int action : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE,
                AlertDialog.BUTTON_NEUTRAL}) {
            Button button = dialog.getButton(action);
            if (button != null && button.getVisibility() == View.VISIBLE) {
                button.setSingleLine(false);
                LauncherMotion.press(button);
            }
        }
        return dialog;
    }
}
