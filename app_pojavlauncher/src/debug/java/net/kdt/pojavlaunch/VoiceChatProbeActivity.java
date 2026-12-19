package net.kdt.pojavlaunch;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import java.io.File;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

/** Debug-only isolated game profile and foreground microphone test host. */
public final class VoiceChatProbeActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (getIntent().getBooleanExtra("restore", false)) {
            String previous = getPreferences(MODE_PRIVATE).getString("previousProfile", null);
            if (previous != null) LauncherPreferences.DEFAULT_PREF.edit()
                    .putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, previous).commit();
            finish();
            return;
        }
        if (!getIntent().getBooleanExtra("launch", false)) return;
        String key = "5cd1faae-e5af-4a22-a18a-d535ee424444";
        String previous = LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "");
        if (!key.equals(previous)) getPreferences(MODE_PRIVATE).edit().putString("previousProfile", previous).commit();
        LauncherProfiles.load();
        MinecraftProfile profile = MinecraftProfile.createTemplate();
        profile.name = "Simple Voice Chat QA";
        profile.battlyInstanceId = key;
        profile.lastVersionId = "fabric-loader-0.19.2-1.21.11";
        profile.javaDir = "battly://jre-21";
        profile.javaArgs = "-Xmx1024M";
        profile.pojavRendererName = "opengles2";
        profile.gameDir = new File(Tools.DIR_GAME_HOME, "voicechat-qa").getAbsolutePath();
        LauncherProfiles.mainProfileJson.profiles.put(key, profile);
        LauncherProfiles.write();
        LauncherPreferences.DEFAULT_PREF.edit().putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, key).commit();
        startActivity(new Intent(this, MainActivity.class)
                .putExtra(MainActivity.INTENT_MINECRAFT_VERSION, profile.lastVersionId));
    }
}
