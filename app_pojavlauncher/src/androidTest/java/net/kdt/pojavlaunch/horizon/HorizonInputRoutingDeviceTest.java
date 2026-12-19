package net.kdt.pojavlaunch.horizon;

import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.lwjgl.glfw.CallbackBridge;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class HorizonInputRoutingDeviceTest {
    @Test public void battlyControlsRouteToTheSelectedNativeEngine() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            List<String> events = new ArrayList<>();
            CallbackBridge.NativeInputBackend backend = new CallbackBridge.NativeInputBackend() {
                public void key(int key, boolean down) { events.add("key:" + key + ":" + down); }
                public void text(String text) { events.add("text:" + text); }
                public void cursor(float x, float y, boolean relative) { events.add("cursor:" + relative); }
                public void mouse(int button, boolean down) { events.add("mouse:" + button + ":" + down); }
                public void scroll(double x, double y) { events.add("scroll:" + y); }
                public boolean grabbed() { return true; }
                public void keyboard() { events.add("keyboard"); }
                public void toggleMouse() { events.add("toggle-mouse"); }
            };
            float x = CallbackBridge.mouseX, y = CallbackBridge.mouseY;
            try {
                CallbackBridge.setNativeInputBackend(backend);
                assertTrue(CallbackBridge.isGrabbing());
                CallbackBridge.sendKeyPress(87, 0, true);
                CallbackBridge.sendKeyPress(87, 0, false);
                CallbackBridge.sendChar('x', 0);
                CallbackBridge.sendCursorPos(20, 30);
                CallbackBridge.sendCursorDelta(2, -3);
                CallbackBridge.sendMouseButton(1, true);
                CallbackBridge.sendMouseButton(1, false);
                CallbackBridge.sendScroll(0, -1);
                assertTrue(CallbackBridge.requestNativeKeyboard());
                assertTrue(CallbackBridge.toggleNativeMouse());
                assertEquals(java.util.Arrays.asList("key:87:true", "key:87:false", "text:x",
                        "cursor:false", "cursor:true", "mouse:1:true", "mouse:1:false",
                        "scroll:-1.0", "keyboard", "toggle-mouse"), events);
            } finally {
                CallbackBridge.setNativeInputBackend(null);
                CallbackBridge.mouseX = x; CallbackBridge.mouseY = y;
            }
            assertFalse(CallbackBridge.requestNativeKeyboard());
            assertFalse(CallbackBridge.toggleNativeMouse());
        });
    }
}
