package org.libsdl.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.SurfaceTexture;
import android.os.Build;
import android.os.SystemClock;
import android.view.Surface;

import androidx.test.platform.app.InstrumentationRegistry;
import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.MinecraftGLSurface;
import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class SdlSurfaceDeviceTest {
    @Test public void sdlReleasesOldTexturesAndAcceptsQueuedEnter() throws Exception {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O);
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Activity activity = instrumentation.startActivitySync(new Intent(
                instrumentation.getTargetContext(), LauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        boolean old = MinecraftGLSurface.isSdlInputBridgeEnabled();
        SurfaceTexture[] textures = new SurfaceTexture[8];
        Surface[] surfaces = new Surface[textures.length];
        CountDownLatch submitted = new CountDownLatch(1);
        try {
            instrumentation.runOnMainSync(() -> {
                SDL.loadLibrary("SDL3", activity);
                SDL.setupJNI();
                SDL.initialize();
                SDL.setContext(activity);
                MinecraftGLSurface.setSdlInputBridgeEnabled(true);
                for (int i = 0; i < surfaces.length; i++) {
                    if (i > 0) SDLActivity.detachExternalTexture(surfaces[i - 1], textures[i - 1]);
                    textures[i] = new SurfaceTexture(false);
                    surfaces[i] = new Surface(textures[i]);
                    SDLActivity.attachExternalSurface(surfaces[i], 800, 480, i > 0);
                    SDLActivity.resizeExternalSurface(640, 384, i == 0);
                }
                SDLActivity.submitSoftReturnKey();
                SDLActivity.dispatchKeyboardEvent(submitted::countDown);
            });
            assertTrue(submitted.await(3, TimeUnit.SECONDS));
            int last = surfaces.length - 1;
            long deadline = SystemClock.uptimeMillis() + 3000;
            while (SDLActivity.getNativeSurface() != surfaces[last] && SystemClock.uptimeMillis() < deadline) {
                Thread.sleep(10);
            }
            assertSame(surfaces[last], SDLActivity.getNativeSurface());
            for (int i = 0; i < last; i++) assertTrue(textures[i].isReleased());
            assertFalse(textures[last].isReleased());
            instrumentation.runOnMainSync(() -> SDLActivity.detachExternalTexture(surfaces[last], textures[last]));
            deadline = SystemClock.uptimeMillis() + 3000;
            while (!textures[last].isReleased() && SystemClock.uptimeMillis() < deadline) Thread.sleep(10);
            assertTrue(textures[last].isReleased());
            assertNull(SDLActivity.getNativeSurface());
        } finally {
            MinecraftGLSurface.setSdlInputBridgeEnabled(old);
            instrumentation.runOnMainSync(() -> {
                SDL.setContext(null);
                activity.finish();
            });
        }
    }
}
