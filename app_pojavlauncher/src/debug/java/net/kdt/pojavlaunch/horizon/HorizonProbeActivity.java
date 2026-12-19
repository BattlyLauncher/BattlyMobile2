package net.kdt.pojavlaunch.horizon;

import android.app.Activity;
import android.os.Bundle;

/** Fixed, disposable instance for native-surface QA; absent from release builds. */
public final class HorizonProbeActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String id = getIntent().getBooleanExtra("fresh", false)
                ? "c0b8f670-d881-4f00-a842-50a161273054" : "e00b91ca-80ef-49bd-a4ba-90a29ac63537";
        net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile profile =
                net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile.createTemplate();
        profile.name = "Horizon QA";
        profile.lastVersionId = HorizonInstance.VERSION;
        profile.loaderName = HorizonInstance.LOADER;
        profile.battlyInstanceId = id;
        HorizonRuntime.launch(this, profile, "BattlyTest");
    }

}
