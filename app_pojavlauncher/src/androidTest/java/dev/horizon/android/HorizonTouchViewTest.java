package dev.horizon.android;

import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import androidx.test.platform.app.InstrumentationRegistry;
import net.kdt.pojavlaunch.customcontrols.ControlLayout;
import org.junit.Test;
import org.lwjgl.glfw.CallbackBridge;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class HorizonTouchViewTest {
    private static void send(View view, int action, int... positions) {
        int n = positions.length;
        MotionEvent.PointerProperties[] ids = new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[n];
        for (int i = 0; i < n; i++) {
            ids[i] = new MotionEvent.PointerProperties();
            ids[i].id = i + 3;
            coords[i] = new MotionEvent.PointerCoords();
            coords[i].x = positions[i];
            coords[i].y = 50;
        }
        MotionEvent event = MotionEvent.obtain(1, 2, action, n, ids, coords, 0, 0, 1, 1, 0, 0, 0, 0);
        try { assertTrue(view.dispatchTouchEvent(event)); } finally { event.recycle(); }
    }

    @Test public void concurrentMovementSprintAndLook() {
        android.app.Instrumentation inst = InstrumentationRegistry.getInstrumentation();
        inst.runOnMainSync(() -> {
            List<String> events = new ArrayList<>();
            boolean[] captured = {true};
            CallbackBridge.NativeInputBackend backend = new CallbackBridge.NativeInputBackend() {
                public void key(int key, boolean down) { events.add(key + ":" + down); }
                public void text(String text) {}
                public void cursor(float x, float y, boolean relative) { events.add(relative + ":" + x); }
                public void mouse(int button, boolean down) { events.add("click:" + down); }
                public void scroll(double x, double y) {}
                public boolean grabbed() { return captured[0]; }
                public void keyboard() {}
                public void toggleMouse() {}
            };
            CallbackBridge.setNativeInputBackend(backend);
            try {
                ControlLayout layout = new ControlLayout(inst.getTargetContext());
                layout.setMotionEventSplittingEnabled(true);
                HorizonTouchView look = new HorizonTouchView(layout.getContext(), backend);
                layout.addView(look, new FrameLayout.LayoutParams(600, 200));
                for (int i = 0; i < 2; i++) {
                    int code = i == 0 ? 87 : 341;
                    View button = new View(layout.getContext());
                    button.setOnTouchListener((v, e) -> {
                        if (e.getAction() != MotionEvent.ACTION_MOVE)
                            CallbackBridge.sendKeyPress(code, 0, e.getAction() == MotionEvent.ACTION_DOWN);
                        return true;
                    });
                    FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(100, 100);
                    params.leftMargin = 100 * i;
                    layout.addView(button, params);
                }
                layout.measure(View.MeasureSpec.EXACTLY | 600, View.MeasureSpec.EXACTLY | 200);
                layout.layout(0, 0, 600, 200);
                for (boolean first : new boolean[]{true, false}) {
                    events.clear();
                    int a = first ? 300 : 40, b = first ? 40 : 300;
                    send(layout, 0, a);
                    send(layout, 5 | 256, a, b);
                    send(layout, 5 | 512, a, b, 150);
                    send(layout, 2, first ? 315 : 40, first ? 40 : 315, 150);
                    assertTrue(events.contains("87:true"));
                    assertTrue(events.contains("341:true"));
                    assertTrue(events.contains("true:15.0"));
                    send(layout, 3, a, b, 150);
                    assertTrue(events.contains("87:false"));
                    assertTrue(events.contains("341:false"));
                }
                events.clear();
                send(layout, 0, 310);
                send(layout, 5 | 256, 310, 510);
                send(layout, 6, 310, 510);
                send(layout, 2, 310, 540);
                send(layout, 3, 310, 540);
                assertTrue(events.isEmpty());
                captured[0] = false;
                look.captureChanged(false);
                look.toggleVirtualMouse();
                send(layout, 0, 350);
                send(layout, 2, 490);
                send(layout, 1, 490);
                assertTrue(events.contains("false:440.0"));
                assertFalse(events.contains("click:true"));
                send(layout, 0, 350);
                send(layout, 1, 350);
                assertTrue(events.contains("click:true"));
                assertTrue(events.contains("click:false"));
            } finally { CallbackBridge.setNativeInputBackend(null); }
        });
    }
}
