package net.kdt.pojavlaunch.utils;

import android.app.Instrumentation;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.TextView;

import androidx.appcompat.view.ContextThemeWrapper;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import com.kdt.mcgui.mcAccountSpinner;

import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.VoiceChatProbeActivity;
import net.kdt.pojavlaunch.value.MinecraftAccount;

import org.json.JSONObject;
import org.junit.Test;

import java.io.File;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class BattlyPlusBadgeDeviceTest {
    @Test
    public void restoredEntitlementUpdatesTheVisibleAccountBadge() throws Exception {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context context = instrumentation.getTargetContext();
        String previousProfile = PojavProfile.getCurrentProfileName(context);
        MinecraftAccount account = new MinecraftAccount();
        account.username = "PlusQA" + Long.toHexString(System.nanoTime() & 0xFFFFFFFFL);
        account.accessToken = "fixture";
        File profile = new File(Tools.DIR_ACCOUNT_NEW, account.username + ".json");
        account.save();
        SharedPreferences prefs = context.getSharedPreferences(BattlyPlusManager.PREFS_NAME, Context.MODE_PRIVATE);
        boolean previousPlus = prefs.getBoolean(BattlyPlusManager.PREF_IS_PREMIUM, false);
        String previousPlusAccount = prefs.getString(BattlyPlusManager.PREF_PREMIUM_ACCOUNT, null);
        String key = BattlyPlusManager.premiumPreferenceKey(account.username);
        PojavProfile.setCurrentProfile(context, account.username);

        try (ActivityScenario<VoiceChatProbeActivity> scenario = ActivityScenario.launch(VoiceChatProbeActivity.class)) {
            mcAccountSpinner[] spinner = new mcAccountSpinner[1];
            scenario.onActivity(activity -> {
                spinner[0] = new mcAccountSpinner(new ContextThemeWrapper(activity,
                        androidx.appcompat.R.style.Theme_AppCompat));
                activity.setContentView(spinner[0]);
            });
            instrumentation.waitForIdleSync();
            scenario.onActivity(activity -> assertBadge(spinner[0], account.username, R.string.launcher_status_battly));

            JSONObject reply = new JSONObject().put("productId", "battly_plus").put("premium", true);
            assertTrue(BattlyPlusManager.updateFromPlayStatus(context, account.username, reply));
            instrumentation.waitForIdleSync();
            scenario.onActivity(activity -> assertBadge(spinner[0], account.username, R.string.launcher_status_battly_plus));
        } finally {
            PojavProfile.setCurrentProfile(context, previousProfile);
            prefs.edit().remove(key).putBoolean(BattlyPlusManager.PREF_IS_PREMIUM, previousPlus)
                    .putString(BattlyPlusManager.PREF_PREMIUM_ACCOUNT, previousPlusAccount).commit();
            assertTrue(profile.delete());
        }
    }

    private static void assertBadge(mcAccountSpinner view, String username, int label) {
        TextView text = view.getSelectedView().findViewById(R.id.account_item);
        assertEquals(username + "\n" + view.getContext().getString(label), text.getText().toString());
    }
}
