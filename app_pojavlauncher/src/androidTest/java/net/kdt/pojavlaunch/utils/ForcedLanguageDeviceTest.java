package net.kdt.pojavlaunch.utils;

import static org.junit.Assert.assertEquals;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

import org.junit.Test;

public class ForcedLanguageDeviceTest {
    @Test public void settingsDialogAndApplicationAgreeAfterLaunch() {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context app = instrumentation.getTargetContext().getApplicationContext();
        boolean forceEnglish = LauncherPreferences.PREF_FORCE_ENGLISH;
        if (forceEnglish) assertEnglish(app);
        Intent intent = new Intent(app, LauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try (ActivityScenario<LauncherActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                Context dialog = Tools.createStyledDialogBuilder(activity).getContext();
                if (forceEnglish) {
                    assertEnglish(activity);
                    assertEnglish(dialog);
                }
                for (int id : new int[]{R.string.bui_settings, R.string.preference_video_title,
                        R.string.bui_controls, R.string.preference_misc_title, R.string.global_restart}) {
                    assertEquals(activity.getString(id), app.getString(id));
                    assertEquals(activity.getString(id), dialog.getString(id));
                }
            });
        }
    }

    private static void assertEnglish(Context context) {
        assertEquals(context.getClass().getName() + ": " + context.getResources().getConfiguration(),
                "Settings", context.getString(R.string.bui_settings));
        assertEquals("Force English", context.getString(R.string.preference_force_english_title));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            assertEquals("en", context.getResources().getConfiguration().getLocales().toLanguageTags());
        }
    }
}
