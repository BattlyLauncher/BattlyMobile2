package net.kdt.pojavlaunch.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import net.kdt.pojavlaunch.VoiceChatProbeActivity;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public class BattlyPlusCelebrationDeviceTest {
    @Test public void oncePerAccountAndAgainOnRepurchase() throws Exception {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs = app.getSharedPreferences("battly_plus_intro", Context.MODE_PRIVATE);
        String id = "qa-" + System.nanoTime();
        AtomicInteger completed = new AtomicInteger();
        CountDownLatch ended = new CountDownLatch(1);
        try (ActivityScenario<VoiceChatProbeActivity> scenario = ActivityScenario.launch(VoiceChatProbeActivity.class)) {
            scenario.onActivity(activity -> {
                FrameLayout host = new FrameLayout(activity);
                activity.setContentView(host);
                BattlyPlusCelebration.show(host, id, false, ended::countDown);
            });
            assertTrue(ended.await(12, TimeUnit.SECONDS));
            scenario.onActivity(activity -> {
                FrameLayout host = new FrameLayout(activity);
                activity.setContentView(host);
                BattlyPlusCelebration.show(host, id.toUpperCase(java.util.Locale.ROOT), false, completed::incrementAndGet);
                assertEquals(1, completed.get());
                assertEquals(0, host.getChildCount());
                for (boolean purchase : new boolean[]{true, false}) {
                    BattlyPlusCelebration.show(host, purchase ? id : id + "-2", purchase, completed::incrementAndGet);
                    if (LauncherMotion.motionAllowed(activity)) {
                        assertTrue(host.getChildAt(0) instanceof BattlyPlusCelebration);
                        host.getChildAt(0).performClick();
                    }
                    assertEquals(0, host.getChildCount());
                }
                assertEquals(3, completed.get());
                assertTrue(prefs.getBoolean(id, false));
                assertTrue(prefs.getBoolean(id + "-2", false));
            });
        } finally {
            prefs.edit().remove(id).remove(id + "-2").apply();
        }
    }
}
