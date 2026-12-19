package net.kdt.pojavlaunch.fragments;

import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;

import androidx.core.content.FileProvider;
import androidx.test.platform.app.InstrumentationRegistry;

import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.views.SkinPortrait;
import net.kdt.pojavlaunch.views.StudioPhoto;

import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

public class StudioDeviceTest {
    private final Instrumentation device = InstrumentationRegistry.getInstrumentation();
    private final Context app = device.getTargetContext();

    @Test public void exportHasExactDimensionsAndNoCheckerboard() throws Exception {
        float[][][] rig;
        try (InputStreamReader input = new InputStreamReader(
                app.getAssets().open("skinview3d/portrait.json"), StandardCharsets.UTF_8)) {
            rig = Tools.GLOBAL_GSON.fromJson(input, float[][][].class);
        }
        device.runOnMainSync(() -> {
            SkinPortrait portrait = new SkinPortrait(app, null);
            Bitmap skin = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
            skin.eraseColor(Color.BLUE);
            portrait.setSkin(skin, true, rig);
            StudioPhoto photo = new StudioPhoto(app, null);
            photo.setPose(portrait, new int[]{-22, 8, 9, 146, 6});
            Bitmap clear = photo.snapshot();
            assertEquals(1080, clear.getWidth());
            assertEquals(1080, clear.getHeight());
            assertEquals(0, Color.alpha(clear.getPixel(0, 0)));
            assertEquals(255, Color.alpha(clear.getPixel(540, 540)));
            clear.recycle();

            Bitmap scene = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888);
            scene.eraseColor(Color.GREEN);
            photo.setScene(scene);
            photo.setName("BattlyQA");
            for (int[] size : new int[][]{{1920,1080}, {1080,1920}}) {
                photo.setFormat(size[0], size[1]);
                Bitmap framed = photo.snapshot();
                assertEquals(size[0], framed.getWidth());
                assertEquals(size[1], framed.getHeight());
                assertEquals(Color.GREEN, framed.getPixel(size[0] - 1, 0));
                framed.recycle();
            }
            skin.recycle();
            scene.recycle();
        });
    }

    @Test public void sharedPngCanBeReopenedThroughTheStudioProvider() throws Exception {
        Bitmap pixels = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        pixels.setPixel(10, 10, Color.GREEN);
        File file = StudioExport.write(new File(app.getCacheDir(), "studio/test"), pixels);
        try {
            Uri uri = FileProvider.getUriForFile(app, app.getPackageName() + ".studio", file);
            assertEquals("image/png", app.getContentResolver().getType(uri));
            try (InputStream input = app.getContentResolver().openInputStream(uri)) {
                Bitmap png = BitmapFactory.decodeStream(input);
                assertNotNull(png);
                assertEquals(0, Color.alpha(png.getPixel(0, 0)));
                assertEquals(Color.GREEN, png.getPixel(10, 10));
                png.recycle();
            }
        } finally {
            pixels.recycle();
            file.delete();
        }
    }
}
