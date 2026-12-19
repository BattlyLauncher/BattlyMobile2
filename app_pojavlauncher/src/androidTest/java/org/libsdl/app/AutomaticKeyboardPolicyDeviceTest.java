package org.libsdl.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.FrameLayout;
import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;
import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.customcontrols.keyboard.GameKeyboardPreferences;
import org.junit.Test;
import static org.junit.Assert.*;

public class AutomaticKeyboardPolicyDeviceTest {
    @org.junit.Test public void blockedSdlDoesNotBlockImeOrReorderSubmit() throws Exception {
        android.app.Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch started = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
        java.util.List<String> delivered = new java.util.ArrayList<>();
        boolean old = net.kdt.pojavlaunch.MinecraftGLSurface.isSdlInputBridgeEnabled();
        net.kdt.pojavlaunch.MinecraftGLSurface.setSdlInputBridgeEnabled(true);
        try {
            instrumentation.runOnMainSync(() -> SDLActivity.dispatchKeyboardEvent(() -> {
                started.countDown();
                try {
                    if (release.await(5, java.util.concurrent.TimeUnit.SECONDS)) delivered.add("text");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }));
            assertTrue(started.await(2, java.util.concurrent.TimeUnit.SECONDS));
            instrumentation.runOnMainSync(() -> {
                SDLActivity.dispatchKeyboardEvent(() -> delivered.add("enter"));
                SDLActivity.dispatchKeyboardEvent(done::countDown);
            });
            assertTrue(delivered.isEmpty());
            release.countDown();
            assertTrue(done.await(2, java.util.concurrent.TimeUnit.SECONDS));
            org.junit.Assert.assertEquals(java.util.Arrays.asList("text", "enter"), delivered);
        } finally {
            release.countDown();
            net.kdt.pojavlaunch.MinecraftGLSurface.setSdlInputBridgeEnabled(old);
        }
    }

    @Test public void physicalTypingRemainsActiveWhenAutomaticKeyboardIsOff() {
        android.app.Instrumentation i = InstrumentationRegistry.getInstrumentation();
        Activity activity = i.startActivitySync(new Intent(i.getTargetContext(), LauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        boolean existed = prefs.contains(GameKeyboardPreferences.AUTO_OPEN);
        boolean previous = prefs.getBoolean(GameKeyboardPreferences.AUTO_OPEN, true);
        net.kdt.pojavlaunch.customcontrols.keyboard.TouchCharInput previousInput = net.kdt.pojavlaunch.MainActivity.touchCharInput;
        boolean previousBridge = net.kdt.pojavlaunch.MinecraftGLSurface.isSdlInputBridgeEnabled();
        try {
            i.runOnMainSync(() -> {
                prefs.edit().putBoolean(GameKeyboardPreferences.AUTO_OPEN, false).commit();
                SDLActivity.bindExternalHost(activity, new FrameLayout(activity));
                net.kdt.pojavlaunch.MainActivity.touchCharInput =
                        new net.kdt.pojavlaunch.customcontrols.keyboard.TouchCharInput(activity);
                activity.addContentView(net.kdt.pojavlaunch.MainActivity.touchCharInput,
                        new android.view.ViewGroup.LayoutParams(1, 1));
                net.kdt.pojavlaunch.MinecraftGLSurface.setSdlInputBridgeEnabled(true);
                net.kdt.pojavlaunch.MainActivity.setGameTextInputActive(true);
            });
            i.waitForIdleSync();
            assertTrue(SDLActivity.isSDLTextInputActive());
            assertFalse(SDLActivity.isSDLEditKeyboardActive());
        } finally {
            i.runOnMainSync(() -> {
                SdlImeController.reset();
                net.kdt.pojavlaunch.MainActivity.touchCharInput = previousInput;
                net.kdt.pojavlaunch.MinecraftGLSurface.setSdlInputBridgeEnabled(previousBridge);
                SharedPreferences.Editor editor = prefs.edit();
                if (existed) editor.putBoolean(GameKeyboardPreferences.AUTO_OPEN, previous);
                else editor.remove(GameKeyboardPreferences.AUTO_OPEN);
                editor.commit();
            });
        }
    }

    @Test public void queuedOldHideCannotCloseNewlyFocusedInput() {
        android.app.Instrumentation i = InstrumentationRegistry.getInstrumentation();
        Activity activity = i.startActivitySync(new Intent(i.getTargetContext(), LauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            i.runOnMainSync(() -> {
                SDLActivity.bindExternalHost(activity, new FrameLayout(activity));
                Thread oldHide = new Thread(() -> SdlImeController.requestHide(SdlImeController.Source.GAME));
                oldHide.start();
                try { oldHide.join(1000); } catch (InterruptedException e) { throw new AssertionError(e); }
                assertFalse(oldHide.isAlive());
                SdlImeController.requestShow(SdlImeController.Source.LAUNCHER);
            });
            i.waitForIdleSync();
            i.runOnMainSync(() -> assertTrue(SdlImeController.isKeyboardActive()));
        } finally { i.runOnMainSync(SdlImeController::reset); }
    }

    @Test public void disablingAutomaticOpeningStillAllowsManualOpening() {
        android.app.Instrumentation i = InstrumentationRegistry.getInstrumentation();
        Activity activity = i.startActivitySync(new Intent(i.getTargetContext(), LauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        boolean existed = prefs.contains(GameKeyboardPreferences.AUTO_OPEN);
        boolean previous = prefs.getBoolean(GameKeyboardPreferences.AUTO_OPEN, true);
        i.runOnMainSync(() -> {
            try {
                prefs.edit().putBoolean(GameKeyboardPreferences.AUTO_OPEN, false).commit();
                SDLActivity.bindExternalHost(activity, new FrameLayout(activity));
                assertTrue(SdlImeController.requestShow(SdlImeController.Source.GAME));
                assertFalse(SdlImeController.isKeyboardActive());
                assertTrue(SdlImeController.isTextInputAccepted());
                assertTrue(SdlImeController.requestShow(SdlImeController.Source.LAUNCHER));
                assertTrue(SdlImeController.isKeyboardActive());
            } finally {
                SdlImeController.reset();
                SharedPreferences.Editor editor = prefs.edit();
                if (existed) editor.putBoolean(GameKeyboardPreferences.AUTO_OPEN, previous);
                else editor.remove(GameKeyboardPreferences.AUTO_OPEN);
                editor.commit();
            }
        });
    }
}
