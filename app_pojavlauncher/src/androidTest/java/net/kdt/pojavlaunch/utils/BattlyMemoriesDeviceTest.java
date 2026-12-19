package net.kdt.pojavlaunch.utils;

import android.content.Context;
import android.graphics.Bitmap;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.Assert.*;

public class BattlyMemoriesDeviceTest {
    @Test public void recognizesAndroidScreenshotInCustomInstance() throws Exception {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File home = app.getExternalFilesDir(null);
        assertNotNull(home);
        File game = new File(home, "custom_instances/qa-" + UUID.randomUUID());
        File screenshots = new File(game, "screenshots");
        File image = new File(screenshots, "2026-12-15_16.29.23.png");
        assertTrue(screenshots.mkdirs());
        try {
            Bitmap bitmap = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888);
            try (FileOutputStream stream = new FileOutputStream(image)) {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
            }
            assertEquals(image.getCanonicalFile(), image);
            List<BattlyMemoriesIndex.Shot> result = scan(home, app, game);
            assertEquals(1, result.size());
            assertEquals(image, result.get(0).file);
        } finally {
            image.delete();
            screenshots.delete();
            game.delete();
        }
    }

    private List<BattlyMemoriesIndex.Shot> scan(File home, Context app, File game) {
        return BattlyMemoriesIndex.scan(home, app.getFilesDir(), new File(home, ".minecraft"),
                Collections.singletonMap(game, "QA"));
    }

    @Test public void checksOptionalGameFixture() throws Exception {
        String name = InstrumentationRegistry.getArguments().getString("instance");
        if (name == null) return;
        assertTrue(name.matches("[a-z0-9-]+"));
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File home = app.getExternalFilesDir(null);
        File game = new File(home, "./custom_instances/" + name);
        File shots = new File(game, "screenshots");
        assertEquals(shots.getCanonicalFile(), new File(home, "custom_instances/" + name + "/screenshots"));
        File[] files = shots.listFiles();
        assertNotNull(files);
        assertTrue(files.length > 0);
        List<BattlyMemoriesIndex.Shot> result = scan(home, app, game);
        assertFalse("Unreadable screenshot. Files: " + files.length + ", size=" + files[0].length(), result.isEmpty());
    }
}
