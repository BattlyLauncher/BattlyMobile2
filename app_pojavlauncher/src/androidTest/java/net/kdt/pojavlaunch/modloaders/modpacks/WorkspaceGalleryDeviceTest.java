package net.kdt.pojavlaunch.modloaders.modpacks;

import android.os.SystemClock;
import android.view.View;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.filters.SdkSuppress;

import net.kdt.pojavlaunch.VoiceChatProbeActivity;

import org.junit.Test;

import static org.junit.Assert.*;

@SdkSuppress(minSdkVersion = 30)
public class WorkspaceGalleryDeviceTest {
    @Test public void galleryHidesBarsOnItsOwnWindow() {
        WorkspaceInstallDialog[] gallery = new WorkspaceInstallDialog[1];
        try (ActivityScenario<VoiceChatProbeActivity> scenario = ActivityScenario.launch(VoiceChatProbeActivity.class)) {
            for (boolean multiple : new boolean[]{true, false}) {
                scenario.onActivity(activity -> {
                    gallery[0] = WorkspaceInstallDialog.gallery(activity, multiple);
                    gallery[0].show();
                });
                SystemClock.sleep(800);
                scenario.onActivity(activity -> {
                    try {
                        View decor = gallery[0].getWindow().getDecorView();
                        assertTrue(decor.hasWindowFocus());
                        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(decor);
                        assertNotNull(insets);
                        assertFalse(insets.isVisible(WindowInsetsCompat.Type.navigationBars()));
                        assertFalse(insets.isVisible(WindowInsetsCompat.Type.statusBars()));
                    } finally {
                        gallery[0].dismiss();
                    }
                });
            }
        }
    }
}
