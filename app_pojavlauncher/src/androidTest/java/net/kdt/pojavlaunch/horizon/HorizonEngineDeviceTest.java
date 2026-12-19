package net.kdt.pojavlaunch.horizon;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Build;
import androidx.test.platform.app.InstrumentationRegistry;
import net.kdt.pojavlaunch.BuildConfig;
import org.junit.Test;
import org.junit.Assume;
import java.io.File;
import java.io.FileOutputStream;
import static org.junit.Assert.*;

/** Startup/rendering test only; use the debug probe for persistent gameplay QA. */
public class HorizonEngineDeviceTest {
    public static final String ID = "e00b91ca-80ef-49bd-a4ba-90a29ac63537";

    @Test public void bundledEngineStartsInsideBattlyAndDrawsItsOwnSurface() throws Exception {
        Assume.assumeTrue(BuildConfig.HORIZON_ENABLED);
        boolean supported = false;
        for (String abi : Build.SUPPORTED_ABIS) supported |= HorizonInstance.supports(abi, Build.VERSION.SDK_INT);
        Assume.assumeTrue(supported);
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Native engine must be bundled for the process ABI", HorizonRuntime.isAvailable(context));
        File home = HorizonInstance.directory(context.getFilesDir(), ID);
        assertTrue(home.isDirectory() || home.mkdirs());
        context.startActivity(new Intent(context, HorizonProbeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        long until = android.os.SystemClock.uptimeMillis() + 360000;
        while (!new File(home, ".local/horizon-client/26.3/audio-complete.json").isFile()
                && android.os.SystemClock.uptimeMillis() < until) Thread.sleep(250);
        assertTrue("Native entry must receive this instance's private directory",
                new File(home, "engine-data.zip").length() > 100000);
        Thread.sleep(90000);
        assertFalse("Native startup must not report an error", new File(home, "android-error.txt").exists());
        assertTrue("The default controls must exist before Horizon opens",
                new File(net.kdt.pojavlaunch.Tools.CTRLDEF_FILE).length() > 0);
        try (android.os.ParcelFileDescriptor descriptor = InstrumentationRegistry.getInstrumentation()
                .getUiAutomation().executeShellCommand("dumpsys window");
             java.io.InputStream input = new android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            String windows = net.kdt.pojavlaunch.Tools.read(input);
            assertTrue("A different application's surface must not satisfy this test",
                    java.util.regex.Pattern.compile("(?m)^\\s*mCurrentFocus=.*dev\\.horizon\\.android\\.HorizonActivity.*$")
                            .matcher(windows).find());
        }
        Bitmap screenshot = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        assertNotNull(screenshot);
        try {
            java.util.Set<Integer> colors = new java.util.HashSet<>();
            int darkest = 255, brightest = 0;
            for (int y = screenshot.getHeight() / 5; y < screenshot.getHeight() * 4 / 5; y += 7) {
                for (int x = screenshot.getWidth() / 5; x < screenshot.getWidth() * 4 / 5; x += 7) {
                    int color = screenshot.getPixel(x, y);
                    colors.add(color);
                    int light = (android.graphics.Color.red(color) + android.graphics.Color.green(color)
                            + android.graphics.Color.blue(color)) / 3;
                    darkest = Math.min(darkest, light);
                    brightest = Math.max(brightest, light);
                }
            }
            try (FileOutputStream output = new FileOutputStream(new File(home, "battly-engine-smoke.png"))) {
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output));
            }
            // Check the game surface independently of the Android controls.
            assertTrue("Native surface needs foreground content, not a black frame",
                    colors.size() > 5 && brightest - darkest > 100);
        } finally {
            screenshot.recycle();
        }
    }
}
