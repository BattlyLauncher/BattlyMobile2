package net.kdt.pojavlaunch.fragments;

import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;

import androidx.test.platform.app.InstrumentationRegistry;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.views.SkinPortrait;
import net.kdt.pojavlaunch.views.StudioPhoto;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

public class StudioPlusDeviceTest {
    private final Instrumentation device = InstrumentationRegistry.getInstrumentation();
    private final Context app = device.getTargetContext();

    @Test public void duoAndEffectsAreReversibleInEveryFormat() throws Exception {
        float[][][] rig;
        try (InputStreamReader input = new InputStreamReader(
                app.getAssets().open("skinview3d/portrait.json"), StandardCharsets.UTF_8)) {
            rig = Tools.GLOBAL_GSON.fromJson(input, float[][][].class);
        }
        device.runOnMainSync(() -> {
            Bitmap blue = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
            Bitmap red = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
            blue.eraseColor(Color.BLUE);
            red.eraseColor(Color.RED);
            SkinPortrait owner = new SkinPortrait(app, null);
            owner.setSkin(blue, false, rig);
            StudioPhoto photo = new StudioPhoto(app, null);
            int[] pose = {-32, -2, 6, 9, 9};
            photo.setPose(owner, pose);
            for (int[] size : new int[][]{{1080,1080}, {1920,1080}, {1080,1920}}) {
                int w = size[0], h = size[1];
                photo.setFormat(w, h);
                Bitmap solo = photo.snapshot();
                photo.setGuest(red, true, pose);
                Bitmap pair = photo.snapshot();
                for (StudioPhoto.Shot shot : StudioPhoto.Shot.values()) {
                    if (shot == StudioPhoto.Shot.FREE) continue;
                    photo.setShot(shot);
                    Bitmap close = photo.snapshot();
                    assertEquals(w, close.getWidth());
                    assertEquals(h, close.getHeight());
                    assertFalse(close.sameAs(pair));
                    int bluePixels = 0, redPixels = 0;
                    for (int y = 0; y < h; y += 16) {
                        for (int x = 0; x < w; x += 16) {
                            int pixel = close.getPixel(x, y);
                            if (Color.blue(pixel) > 80) bluePixels++;
                            if (Color.red(pixel) > 80) redPixels++;
                        }
                    }
                    assertTrue(shot.name(), bluePixels > 60 && redPixels > 60);
                    photo.setDistance(100);
                    Bitmap far = photo.snapshot();
                    assertFalse(close.sameAs(far));
                    far.recycle();
                    close.recycle();
                }
                photo.setShot(StudioPhoto.Shot.FREE);
                assertTrue(Color.blue(pair.getPixel(w / 4, h - 220)) > 0);
                assertTrue(Color.red(pair.getPixel(3 * w / 4, h - 220)) > 0);
                photo.setExpression(true, SkinPortrait.Expression.HEARTS);
                Bitmap expression = photo.snapshot();
                assertFalse(pair.sameAs(expression));
                pair.recycle();
                photo.setItem(false, R.drawable.minecraft_book);
                Bitmap prop = photo.snapshot();
                assertFalse(expression.sameAs(prop));
                expression.recycle();
                photo.setLight(StudioPhoto.Light.SUNSET);
                Bitmap lit = photo.snapshot();
                assertFalse(prop.sameAs(lit));
                assertEquals(0, Color.alpha(lit.getPixel(0, 0)));
                prop.recycle();
                lit.recycle();
                photo.clearGuest();
                photo.setItem(false, 0);
                photo.setLight(StudioPhoto.Light.NATURAL);
                Bitmap restored = photo.snapshot();
                assertTrue(solo.sameAs(restored));
                restored.recycle();
                solo.recycle();
            }
        });
    }

    @Test public void legacySleeveIsMirrored() throws Exception {
        Bitmap skin = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888);
        skin.setPixel(44, 20, Color.GREEN);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        skin.compress(Bitmap.CompressFormat.PNG, 100, png);
        Bitmap expanded = StudioPanel.decodeSkin(png.toByteArray());
        int unit = expanded.getWidth() / 64;
        assertEquals(expanded.getWidth(), expanded.getHeight());
        assertEquals(Color.GREEN, expanded.getPixel(39 * unit, 52 * unit));
    }

    @Test(expected = IOException.class) public void invalidImageIsRejected() throws IOException {
        StudioPanel.decodeSkin(new byte[]{1, 2, 3});
    }
}
