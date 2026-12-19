package net.kdt.pojavlaunch.customcontrols.gamepad;

import android.view.MotionEvent;
import android.view.View;

import androidx.test.platform.app.InstrumentationRegistry;
import net.kdt.pojavlaunch.Tools;

import net.kdt.pojavlaunch.customcontrols.gamepad.direct.DirectGamepad;
import net.kdt.pojavlaunch.customcontrols.gamepad.direct.GamepadKeycodes;

import org.junit.Test;
import org.lwjgl.glfw.CallbackBridge;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class GamepadCameraDeviceTest {
    private static class Input implements CallbackBridge.NativeInputBackend {
        boolean captured = true;
        float dx, dy;
        int moves;
        public boolean grabbed() { return captured; }
        public void cursor(float x, float y, boolean relative) {
            if (relative) { dx += x; dy += y; moves++; }
        }
        public void key(int key, boolean down) {}
        public void text(String text) {}
        public void mouse(int button, boolean down) {}
        public void scroll(double x, double y) {}
        public void keyboard() {}
        public void toggleMouse() {}
    }

    @Test public void xboxCameraUsesRelativeMotionOnlyInGame() {
        android.app.Instrumentation inst = InstrumentationRegistry.getInstrumentation();
        inst.runOnMainSync(() -> {
            Input input = new Input();
            CallbackBridge.setNativeInputBackend(input);
            Gamepad pad = null;
            float oldX = CallbackBridge.mouseX, oldY = CallbackBridge.mouseY;
            android.util.DisplayMetrics oldMetrics = Tools.currentDisplayMetrics;
            try {
                Tools.currentDisplayMetrics = inst.getTargetContext().getResources().getDisplayMetrics();
                pad = new Gamepad(new View(inst.getTargetContext()), null,
                        DefaultDataProvider.INSTANCE, false, ControllerTypeResolver.Style.XBOX);
                pad.handleGamepadInput(MotionEvent.AXIS_Z, .8f);
                pad.handleGamepadInput(MotionEvent.AXIS_RZ, -.8f);
                assertTrue(input.dx > 0 && input.dy < 0);
                pad.handleGamepadInput(MotionEvent.AXIS_Z, 0);
                pad.handleGamepadInput(MotionEvent.AXIS_RZ, 0);
                int stopped = input.moves;
                pad.handleGamepadInput(MotionEvent.AXIS_Z, .01f);
                assertEquals(stopped, input.moves);
                input.captured = false;
                pad.onGrabState(false);
                pad.handleGamepadInput(MotionEvent.AXIS_Z, 1);
                assertEquals(stopped, input.moves);
            } finally {
                if (pad != null) pad.removeSelf();
                CallbackBridge.setNativeInputBackend(null);
                CallbackBridge.mouseX = oldX;
                CallbackBridge.mouseY = oldY;
                Tools.currentDisplayMetrics = oldMetrics;
            }
        });
    }

    @Test public void directModeReceivesBothAndroidStickLayouts() {
        DirectGamepad pad = new DirectGamepad(null, ControllerTypeResolver.Style.XBOX);
        int[] canonical = {MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ};
        int x = GamepadKeycodes.GLFW_GAMEPAD_AXIS_RIGHT_X;
        int y = GamepadKeycodes.GLFW_GAMEPAD_AXIS_RIGHT_Y;
        for (int[] axes : new int[][]{canonical, {MotionEvent.AXIS_RX, MotionEvent.AXIS_RY}}) {
            Map<Integer, Integer> map = new HashMap<>();
            ControllerRemapperBridge.mergeMotionMap(map, axes, canonical);
            pad.handleGamepadInput(map.get(axes[0]), .75f);
            pad.handleGamepadInput(map.get(axes[1]), -.5f);
            assertEquals(.75f, CallbackBridge.sGamepadAxisBuffer.get(x), 0);
            assertEquals(-.5f, CallbackBridge.sGamepadAxisBuffer.get(y), 0);
            pad.handleGamepadInput(map.get(axes[0]), 0);
            pad.handleGamepadInput(map.get(axes[1]), 0);
            assertEquals(0f, CallbackBridge.sGamepadAxisBuffer.get(x), 0);
            assertEquals(0f, CallbackBridge.sGamepadAxisBuffer.get(y), 0);
        }
    }
}
