package dev.horizon.android;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.view.MotionEvent;
import android.view.View;

import androidx.test.platform.app.InstrumentationRegistry;

import net.kdt.pojavlaunch.CustomControlsActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.customcontrols.ControlData;
import net.kdt.pojavlaunch.customcontrols.ControlLayout;
import net.kdt.pojavlaunch.customcontrols.CustomControls;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlButton;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlInterface;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

import org.junit.Test;
import org.lwjgl.glfw.CallbackBridge;

import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class HorizonButtonsTest implements CallbackBridge.NativeInputBackend {
    private final Instrumentation runner = InstrumentationRegistry.getInstrumentation();
    private final List<String> events = new ArrayList<>();

    public void key(int code, boolean down) { events.add("k" + code + down); }
    public void keyWithChar(int code, char label, boolean down) { key(code, down); }
    public void text(String text) { fail("Unexpected second character: " + text); }
    public void cursor(float x, float y, boolean relative) { events.add("move"); }
    public void mouse(int button, boolean down) { events.add("m" + button + down); }
    public void scroll(double x, double y) { events.add("scroll" + y); }
    public boolean grabbed() { return true; }
    public void keyboard() { events.add("keyboard"); }
    public void toggleMouse() { events.add("pointer"); }

    private static void send(View v, int action, int x) {
        MotionEvent e = MotionEvent.obtain(1, 2, action, x, 12, 0);
        try { assertTrue(v.dispatchTouchEvent(e)); } finally { e.recycle(); }
    }

    private static void tap(View v) {
        send(v, MotionEvent.ACTION_DOWN, 12);
        send(v, MotionEvent.ACTION_UP, 12);
    }

    @Test public void horizonThemeCanInflateControlEditor() {
        runner.runOnMainSync(() -> {
            android.content.Context context = new android.view.ContextThemeWrapper(
                    runner.getTargetContext(), R.style.BattlyHorizonTheme);
            View panel = android.view.LayoutInflater.from(context)
                    .inflate(R.layout.dialog_control_button_setting, null);
            assertNotNull(panel.findViewById(R.id.ctrl_style_all));
        });
    }

    @Test public void touchBothStockLayouts() throws Exception {
        Activity activity = runner.startActivitySync(new Intent(runner.getTargetContext(),
                CustomControlsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            for (String file : new String[]{"default.json", "default_new.json"}) {
                try (InputStreamReader reader = new InputStreamReader(activity.getAssets().open(file))) {
                    CustomControls profile = Tools.GLOBAL_GSON.fromJson(reader, CustomControls.class);
                    runner.runOnMainSync(() -> verifyLayout(activity, file, profile));
                }
            }
        } finally { runner.runOnMainSync(activity::finish); }
    }

    private void verifyLayout(Activity activity, String file, CustomControls profile) {
        CallbackBridge.setNativeInputBackend(this);
        try {
            ControlLayout layout = new ControlLayout(activity);
            layout.loadLayout(profile);
            layout.setControlVisible(true);
            layout.setMenuListener(() -> events.add("menu"));
            int count = 0;
            for (ControlInterface child : layout.getButtonChildren()) {
                if (!(child instanceof ControlButton)) continue;
                ControlData data = child.getProperties();
                if (data.isPerformanceWidget()) continue;
                int code = data.keycodes[0];
                events.clear();
                tap(child.getControlView());
                if (data.isToggle) tap(child.getControlView());
                String name = file + ": " + data.name;
                switch (code) {
                    case -1: assertEquals(name, Arrays.asList("keyboard"), events); break;
                    case -2:
                        assertFalse(layout.areControlVisible());
                        tap(child.getControlView());
                        assertTrue(layout.areControlVisible());
                        break;
                    case -3: assertEquals(name, Arrays.asList("m0true", "m0false"), events); break;
                    case -4: assertEquals(name, Arrays.asList("m1true", "m1false"), events); break;
                    case -5: assertEquals(name, Arrays.asList("pointer"), events); break;
                    default:
                        assertTrue(name, code > 0);
                        assertEquals(name, Arrays.asList("k" + code + "true", "k" + code + "false"), events);
                }
                count++;
            }
            assertEquals(file, file.equals("default.json") ? 17 : 13, count);
            events.clear();
            for (int code : new int[]{-6, -7, -8, -9, -10}) {
                ControlData button = new ControlData("Custom", new int[]{code}, 0, 0, 50, 50);
                layout.addControlButton(button);
                tap(layout.getChildAt(layout.getChildCount() - 1));
            }
            assertEquals(Arrays.asList("m2true", "m2false", "scroll-1.0", "scroll1.0",
                    "menu", "keyboard"), events);
            events.clear();
            ControlData attack = new ControlData("Aim", new int[]{-3}, 0, 0, 100, 100);
            attack.passThruEnabled = true;
            layout.addControlButton(attack);
            View aim = layout.getChildAt(layout.getChildCount() - 1);
            send(aim, MotionEvent.ACTION_DOWN, 12);
            send(aim, MotionEvent.ACTION_MOVE, 25);
            send(aim, MotionEvent.ACTION_UP, 25);
            assertEquals(Arrays.asList("m0true", "move", "m0false"), events);
            events.clear();
            attack.isToggle = true;
            send(aim, MotionEvent.ACTION_DOWN, 12);
            send(aim, MotionEvent.ACTION_CANCEL, 12);
            assertTrue(events.isEmpty());
            layout.addControlButton(new ControlData("Combo", new int[]{341, 87, 87, 348}, 0, 0, 80, 80));
            tap(layout.getChildAt(layout.getChildCount() - 1));
            assertEquals(Arrays.asList("k341true", "k87true", "k348true",
                    "k341false", "k87false", "k348false"), events);
        } finally { CallbackBridge.setNativeInputBackend(null); }
    }

    @Test public void hotbarDoesNotPlaceAndLookingDoesNotClick() {
        runner.runOnMainSync(() -> {
            boolean disabled = LauncherPreferences.PREF_DISABLE_GESTURES;
            try {
                LauncherPreferences.PREF_DISABLE_GESTURES = false;
                HorizonTouchView look = new HorizonTouchView(runner.getTargetContext(), this,
                        (x, y) -> x < .1 ? 8 : -1);
                look.layout(0, 0, 600, 200);
                tap(look);
                assertEquals(Arrays.asList("k57true", "k57false"), events);
                events.clear();
                send(look, 0, 300);
                send(look, 2, 490);
                send(look, 1, 490);
                assertEquals(Arrays.asList("move"), events);
                events.clear();
                send(look, 0, 300);
                send(look, 1, 300);
                assertEquals(Arrays.asList("m1true", "m1false"), events);
                events.clear();
                send(look, 0, 300);
                send(look, 3, 300);
                LauncherPreferences.PREF_DISABLE_GESTURES = true;
                send(look, 0, 300);
                send(look, 1, 300);
                assertTrue(events.isEmpty());
            } finally { LauncherPreferences.PREF_DISABLE_GESTURES = disabled; }
        });
    }
}
