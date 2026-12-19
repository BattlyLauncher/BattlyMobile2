package net.kdt.pojavlaunch.utils;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.test.platform.app.InstrumentationRegistry;

import net.kdt.pojavlaunch.TestStorageActivity;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

public class BattlyAppIconDeviceTest {
    @Test public void iconChoicesMatchInstalledLauncherAliases() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        PackageManager pm = context.getPackageManager();
        Set<String> ids = new HashSet<>();
        Set<String> aliases = new HashSet<>();
        String namespace = TestStorageActivity.class.getPackage().getName();
        for (BattlyAppIconManager.IconOption option : BattlyAppIconManager.getOptions()) {
            assertTrue(ids.add(option.id));
            assertTrue(aliases.add(option.aliasName));
            assertFalse(context.getString(option.titleRes).trim().isEmpty());
            ComponentName name = new ComponentName(context, namespace + "." + option.aliasName);
            ActivityInfo info = pm.getActivityInfo(name, PackageManager.MATCH_DISABLED_COMPONENTS);
            assertEquals(TestStorageActivity.class.getName(), info.targetActivity);
            assertEquals(option.iconRes, info.icon);
            Bitmap icon = BitmapFactory.decodeResource(context.getResources(), option.iconRes);
            assertNotNull(icon);
            assertTrue(option.id, icon.hasAlpha());
            assertEquals(option.id, 0, icon.getPixel(0, 0) >>> 24);
            // Check the open area of the B rather than a single antialiased edge pixel.
            int clear = 0, solid = 0;
            for (int y = 0; y < 20; y++) {
                for (int x = 0; x < 20; x++) {
                    int alpha = icon.getPixel(icon.getWidth() * (20 + x) / 60,
                            icon.getHeight() * (20 + y) / 60) >>> 24;
                    if (alpha == 0) clear++;
                    if (alpha == 255) solid++;
                }
            }
            assertTrue(option.id, clear > 40 && solid > 40);
            icon.recycle();
        }
        Intent launch = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setPackage(context.getPackageName());
        assertEquals(1, pm.queryIntentActivities(launch, 0).size());
    }
}
