package net.kdt.pojavlaunch.utils;

import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import androidx.test.platform.app.InstrumentationRegistry;
import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.MinecraftGLSurface;
import net.kdt.pojavlaunch.customcontrols.gamepad.Gamepad;
import net.kdt.pojavlaunch.customcontrols.mouse.PhysicalMouseInput;
import net.kdt.pojavlaunch.customcontrols.mouse.Touchpad;
import org.junit.Test;
import static org.junit.Assert.*;

public class PhysicalMouseInputDeviceTest {
    @Test public void cursorRedrawsOncePerFrameWithoutDroppingCoordinates() {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.runOnMainSync(() -> {
            class CountingPad extends Touchpad {
                int requests;
                CountingPad() { super(instrumentation.getTargetContext()); }
                @Override public void postInvalidateOnAnimation() { requests++; }
                void drawCursor() { onDraw(new android.graphics.Canvas()); }
            }
            java.util.List<String> events = new java.util.ArrayList<>();
            CountingPad pad = new CountingPad();
            pad.layout(0, 0, 1000, 500);
            org.lwjgl.glfw.CallbackBridge.setNativeInputBackend(new CallbackBackend(events));
            try {
                pad.enable(false);
                pad.drawCursor();
                pad.requests = 0;
                events.clear();
                for (int i = 0; i < 1000; i++) pad.placeMouseAt(i, 100);
                assertEquals(1000, events.size());
                assertEquals(1, pad.requests);
                pad.drawCursor();
                pad.placeMouseAt(12, 45);
                assertEquals(2, pad.requests);
                pad.disable();
                pad.placeMouseAt(9, 8);
                assertEquals(2, pad.requests);
            } finally {
                org.lwjgl.glfw.CallbackBridge.setNativeInputBackend(null);
            }
        });
    }

    @Test public void menuClickPublishesItsOwnPositionBeforeTheButton() {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Activity activity = instrumentation.startActivitySync(new Intent(
                instrumentation.getTargetContext(), LauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.runOnMainSync(() -> {
            java.util.List<String> events = new java.util.ArrayList<>();
            CallbackBackend backend = new CallbackBackend(events);
            int oldWidth = org.lwjgl.glfw.CallbackBridge.windowWidth;
            int oldHeight = org.lwjgl.glfw.CallbackBridge.windowHeight;
            float oldX = org.lwjgl.glfw.CallbackBridge.mouseX;
            float oldY = org.lwjgl.glfw.CallbackBridge.mouseY;
            MotionEvent event = mouseButtonEvent(750, 250);
            try {
                org.lwjgl.glfw.CallbackBridge.setNativeInputBackend(backend);
                org.lwjgl.glfw.CallbackBridge.windowWidth = 500;
                org.lwjgl.glfw.CallbackBridge.windowHeight = 250;
                MinecraftGLSurface surface = new MinecraftGLSurface(activity);
                surface.layout(0, 0, 1000, 500);
                assertTrue(surface.dispatchGenericMotionEvent(event));
                assertEquals(java.util.Arrays.asList("cursor:375.0:125.0", "mouse:true"), events);
                MinecraftGLSurface.sendMouseButtonUnconverted(event.getDeviceId(), MotionEvent.BUTTON_PRIMARY, false);
            } finally {
                event.recycle();
                org.lwjgl.glfw.CallbackBridge.setNativeInputBackend(null);
                org.lwjgl.glfw.CallbackBridge.windowWidth = oldWidth;
                org.lwjgl.glfw.CallbackBridge.windowHeight = oldHeight;
                org.lwjgl.glfw.CallbackBridge.mouseX = oldX;
                org.lwjgl.glfw.CallbackBridge.mouseY = oldY;
            }
        });
    }

    private static MotionEvent mouseButtonEvent(float x, float y) {
        MotionEvent.PointerProperties pointer = new MotionEvent.PointerProperties();
        pointer.id = 0; pointer.toolType = MotionEvent.TOOL_TYPE_MOUSE;
        MotionEvent.PointerCoords coordinates = new MotionEvent.PointerCoords();
        coordinates.x = x; coordinates.y = y;
        MotionEvent event = MotionEvent.obtain(1, 2, MotionEvent.ACTION_BUTTON_PRESS, 1,
                new MotionEvent.PointerProperties[]{pointer}, new MotionEvent.PointerCoords[]{coordinates},
                0, MotionEvent.BUTTON_PRIMARY, 1, 1, 77, 0, InputDevice.SOURCE_MOUSE, 0);
        try {
            MotionEvent.class.getDeclaredMethod("setActionButton", int.class)
                    .invoke(event, MotionEvent.BUTTON_PRIMARY);
        } catch (ReflectiveOperationException error) {
            event.recycle();
            throw new AssertionError("Cannot construct an Android mouse-button fixture", error);
        }
        return event;
    }

    private static class CallbackBackend implements org.lwjgl.glfw.CallbackBridge.NativeInputBackend {
        private final java.util.List<String> events;
        CallbackBackend(java.util.List<String> events) { this.events = events; }
        public void key(int key, boolean down) { }
        public void text(String text) { }
        public void cursor(float x, float y, boolean relative) { events.add("cursor:" + x + ":" + y); }
        public void mouse(int button, boolean down) { events.add("mouse:" + down); }
        public void scroll(double x, double y) { }
        public boolean grabbed() { return false; }
        public void keyboard() { }
        public void toggleMouse() { }
    }
    @Test public void gameViewCanTakeMouseFocusAfterTouchscreenLaunch() {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Activity activity = instrumentation.startActivitySync(new Intent(
                instrumentation.getTargetContext(), LauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.runOnMainSync(() -> {
            MinecraftGLSurface surface = new MinecraftGLSurface(activity);
            assertTrue(surface.isFocusable());
            assertTrue(surface.isFocusableInTouchMode());
        });
    }

    @Test public void mouseAndControllerEventsStaySeparate() {
        assertFalse(PhysicalMouseInput.isMouseSource(InputDevice.SOURCE_TOUCHSCREEN));
        assertFalse(PhysicalMouseInput.isMouseSource(InputDevice.SOURCE_JOYSTICK));
        assertTrue(PhysicalMouseInput.isMouseSource(InputDevice.SOURCE_MOUSE_RELATIVE));
        assertTrue(PhysicalMouseInput.isMouseSource(InputDevice.SOURCE_MOUSE));
        MotionEvent event = MotionEvent.obtain(0, 0, MotionEvent.ACTION_MOVE, 5, 8, 0);
        try {
            event.setSource(InputDevice.SOURCE_JOYSTICK);
            assertTrue(Gamepad.isGamepadEvent(event));
            event.setSource(InputDevice.SOURCE_MOUSE | InputDevice.SOURCE_JOYSTICK);
            assertTrue(PhysicalMouseInput.isMouseEvent(event));
            assertFalse(Gamepad.isGamepadEvent(event));
            event.setSource(InputDevice.SOURCE_MOUSE_RELATIVE);
            assertFalse(Gamepad.isGamepadEvent(event));
        } finally { event.recycle(); }
        KeyEvent mouseKey = new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK,
                0, 0, -1, 0, 0, InputDevice.SOURCE_MOUSE | InputDevice.SOURCE_GAMEPAD);
        assertFalse(Gamepad.isGamepadEvent(mouseKey));
    }
}
