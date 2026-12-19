package net.kdt.pojavlaunch.audio;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import net.kdt.pojavlaunch.VoiceChatProbeActivity;
import net.kdt.pojavlaunch.battlyworlds.BattlyWorldsManager;
import org.junit.Test;
import org.lwjgl.glfw.CallbackBridge;
import static org.junit.Assert.*;

public final class GameMicrophoneDeviceTest {
    @Test public void realAndroidCaptureReservesAndReleasesMicrophone() throws Exception {
        try (ActivityScenario<VoiceChatProbeActivity> activity = ActivityScenario.launch(VoiceChatProbeActivity.class)) {
            activity.onActivity(a -> CallbackBridge.setAndroidAudioContext(a));
            int first = CallbackBridge.openAndroidAudioInput(-1, 48000, 1, 3840);
            assertTrue("Android microphone must open", first >= 0);
            try {
                assertFalse("Opening without recording must not steal voice", BattlyWorldsManager.isGameMicrophoneBusy());
                assertTrue(CallbackBridge.startAndroidAudioInput(first));
                assertTrue(BattlyWorldsManager.isGameMicrophoneBusy());
                assertTrue("Android must return PCM", CallbackBridge.readAndroidAudioInput(first, 1920).length > 0);
                CallbackBridge.stopAndroidAudioInput(first);
                assertTrue("Debounce the mod's initial start/stop/flush", BattlyWorldsManager.isGameMicrophoneBusy());
                assertTrue(CallbackBridge.startAndroidAudioInput(first));
                assertTrue(CallbackBridge.readAndroidAudioInput(first, 1920).length > 0);
                Thread.sleep(650);
                assertTrue("A pending stop must not release a restarted recording", BattlyWorldsManager.isGameMicrophoneBusy());
                CallbackBridge.stopAndroidAudioInput(first);
                awaitRelease();
            } finally { CallbackBridge.closeAndroidAudioInput(first); }
            awaitRelease();
            int invalid = CallbackBridge.openAndroidAudioInput(Integer.MAX_VALUE, 48000, 1, 3840);
            assertEquals(-1, invalid);
            awaitRelease();
        }
    }

    @Test public void overlappingReservationsDoNotResumeVoiceEarly() throws Exception {
        assertTrue(BattlyWorldsManager.acquireGameMicrophone(-100));
        assertTrue(BattlyWorldsManager.acquireGameMicrophone(-101));
        try {
            BattlyWorldsManager.releaseGameMicrophone(-100);
            Thread.sleep(100);
            assertTrue(BattlyWorldsManager.isGameMicrophoneBusy());
        } finally {
            BattlyWorldsManager.releaseGameMicrophone(-100);
            BattlyWorldsManager.releaseGameMicrophone(-101);
        }
        awaitRelease();
    }

    private static void awaitRelease() throws Exception {
        long until = android.os.SystemClock.uptimeMillis() + 5000;
        while (BattlyWorldsManager.isGameMicrophoneBusy() && android.os.SystemClock.uptimeMillis() < until) Thread.sleep(10);
        assertFalse("All microphone reservations must be released", BattlyWorldsManager.isGameMicrophoneBusy());
    }
}
