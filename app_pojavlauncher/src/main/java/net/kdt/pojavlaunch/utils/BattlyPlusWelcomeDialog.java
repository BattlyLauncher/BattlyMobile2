package net.kdt.pojavlaunch.utils;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.fragment.app.FragmentActivity;

import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import net.kdt.pojavlaunch.fragments.BattlyPlusWelcomeFragment;

public final class BattlyPlusWelcomeDialog {
    private static final String PREF_WELCOME_SEEN = "battly_plus_welcome_seen_v1";

    private BattlyPlusWelcomeDialog() {
    }

    public static void showIfNeeded(Activity activity) {
        showIfNeeded(activity, null);
    }

    public static void showIfNeeded(Activity activity, Runnable afterDismiss) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            runAfterDismiss(afterDismiss);
            return;
        }
        activity.runOnUiThread(() -> {
            MinecraftAccount account = PojavProfile.serviceProfile(activity);
            if (activity.isFinishing() || activity.isDestroyed() || account == null
                    || !BattlyPlusManager.isPlus(activity, account)) {
                runAfterDismiss(afterDismiss);
                return;
            }
            SharedPreferences prefs = activity.getSharedPreferences(BattlyPlusManager.PREFS_NAME, Context.MODE_PRIVATE);
            BattlyPlusCelebration.show(activity.findViewById(android.R.id.content), account.username, false, () -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (!(activity instanceof FragmentActivity)
                        || ((FragmentActivity) activity).getSupportFragmentManager().isStateSaved()
                        || prefs.getBoolean(PREF_WELCOME_SEEN, false)
                        || !BattlyPlusManager.sameAccount(PojavProfile.serviceProfile(activity), account.username)
                        || !BattlyPlusManager.isPlus(activity)) {
                    runAfterDismiss(afterDismiss);
                    return;
                }
                BattlyPlusWelcomeFragment.prepare(afterDismiss);
                Tools.swapFragment((FragmentActivity) activity, BattlyPlusWelcomeFragment.class,
                        BattlyPlusWelcomeFragment.TAG, null);
            });
        });
    }

    public static void celebrateAccountSwitch(Activity activity) {
        MinecraftAccount account = PojavProfile.serviceProfile(activity);
        if (!activity.isFinishing() && !activity.isDestroyed() && account != null
                && BattlyPlusManager.isPlus(activity, account)) {
            BattlyPlusCelebration.show(activity.findViewById(android.R.id.content), account.username, false, null);
        }
    }

    private static void runAfterDismiss(Runnable afterDismiss) {
        if (afterDismiss != null) {
            afterDismiss.run();
        }
    }
}
