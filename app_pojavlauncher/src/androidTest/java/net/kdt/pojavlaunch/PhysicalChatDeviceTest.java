package net.kdt.pojavlaunch;

import android.view.KeyEvent;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.lwjgl.glfw.CallbackBridge;
import static org.junit.Assert.*;

public class PhysicalChatDeviceTest {
    @Test public void physicalChatTextDoesNotRequireSoftKeyboard() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            StringBuilder typed = new StringBuilder();
            StringBuilder keys = new StringBuilder();
            boolean previous = MinecraftGLSurface.isSdlInputBridgeEnabled();
            CallbackBridge.setNativeInputBackend(new CallbackBridge.NativeInputBackend() {
                public void key(int key, boolean down) { keys.append(down ? '+' : '-'); }
                public void text(String text) { typed.append(text); }
                public void cursor(float x, float y, boolean relative) {}
                public void mouse(int button, boolean down) {}
                public void scroll(double x, double y) {}
                public boolean grabbed() { return false; }
                public void keyboard() { fail(); }
                public void toggleMouse() {}
            });
            try {
                for (boolean sdl : new boolean[]{true, false}) {
                    MinecraftGLSurface.setSdlInputBridgeEnabled(sdl);
                    typed.setLength(0);
                    keys.setLength(0);
                    press(KeyEvent.KEYCODE_H, KeyEvent.META_SHIFT_ON);
                    press(KeyEvent.KEYCODE_I, 0);
                    press(KeyEvent.KEYCODE_SPACE, 0);
                    press(KeyEvent.KEYCODE_C, KeyEvent.META_CTRL_ON);
                    press(KeyEvent.KEYCODE_DEL, 0);
                    press(KeyEvent.KEYCODE_ENTER, 0);
                    EfficientAndroidLWJGLKeycode.execKey(new KeyEvent(1, 2,
                            KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_I, 1), -1);
                    assertEquals("Hi i", typed.toString());
                    assertEquals("+-+-+-+-+-+-", keys.toString());
                }
            } finally {
                CallbackBridge.setNativeInputBackend(null);
                MinecraftGLSurface.setSdlInputBridgeEnabled(previous);
            }
        });
    }

    private static void press(int key, int meta) {
        int index = EfficientAndroidLWJGLKeycode.getIndexByKey(key);
        EfficientAndroidLWJGLKeycode.execKey(new KeyEvent(1, 2, KeyEvent.ACTION_DOWN, key, 0, meta), index);
        EfficientAndroidLWJGLKeycode.execKey(new KeyEvent(1, 3, KeyEvent.ACTION_UP, key, 0, meta), index);
    }
}
