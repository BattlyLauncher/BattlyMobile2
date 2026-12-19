package net.kdt.pojavlaunch.customcontrols;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.test.platform.app.InstrumentationRegistry;

import net.kdt.pojavlaunch.CustomControlsActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlInterface;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlSkin;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlSkin.Style;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;

import static org.junit.Assert.*;

public class ControlStyleDeviceTest {
    private final Instrumentation runner = InstrumentationRegistry.getInstrumentation();

    @Test public void styleChangesStayVisualAndRoundTrip() throws Exception {
        Activity activity = runner.startActivitySync(new Intent(runner.getTargetContext(),
                CustomControlsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            runner.waitForIdleSync();
            ControlLayout layout = activity.findViewById(R.id.customctrl_controllayout);
            CustomControls profile = new CustomControls();
            ControlJoystickData stick = new ControlJoystickData();
            stick.dynamicX = String.valueOf(Tools.dpToPx(76));
            stick.dynamicY = String.valueOf(Tools.dpToPx(185));
            stick.setWidth(Tools.dpToPx(146));
            stick.setHeight(Tools.dpToPx(146));
            stick.swipeSprint = true;
            stick.sprintThreshold = 87;
            profile.mJoystickDataList.add(stick);
            ControlData jump = new ControlData("Jump", new int[]{32}, Tools.dpToPx(360), Tools.dpToPx(184), 74, 74);
            jump.cornerRadius = 60;
            jump.bgColor = 0x66001018;
            profile.mControlDataList.add(jump);
            profile.mControlDataList.add(new ControlData("Shift", new int[]{340}, Tools.dpToPx(300), Tools.dpToPx(270), 65, 65));
            ControlData fps = ControlData.createPerformanceWidget();
            profile.mControlDataList.add(fps);
            assertFalse(ControlSkin.supports(ControlData.createVoiceAudioWidget()));
            assertFalse(ControlSkin.supports(ControlData.createDeviceImageWidget("", "")));
            runner.runOnMainSync(() -> {
                layout.loadLayout(profile);
                layout.editControlButton(layout.getButtonChildren().get(0));
            });
            runner.waitForIdleSync();
            runner.runOnMainSync(() -> {
                assertEquals(Style.CLASSIC, Style.of(stick));
                choose(layout, Style.PIXEL);
                assertEquals(Style.PIXEL, Style.of(stick));
                assertEquals(Style.CLASSIC, Style.of(jump));
                layout.findViewById(R.id.ctrl_style_all).performClick();
                layout.findViewById(R.id.ctrl_style_cancel).performClick();
                assertEquals(Style.CLASSIC, Style.of(jump));
                applyAll(layout);
                assertEquals(Style.PIXEL, Style.of(jump));
                assertNull(fps.controlStyle);
            });
            capture("pixel");
            runner.runOnMainSync(() -> {
                choose(layout, Style.PULSE);
                applyAll(layout);
                assertEquals(Style.PULSE, Style.of(jump));
                assertTrue(stick.swipeSprint);
                assertEquals(87, stick.sprintThreshold);
                assertEquals(0x66001018, jump.bgColor);
                assertEquals(60f, jump.cornerRadius, 0f);
                assertEquals(32, jump.keycodes[0]);
                assertEquals(String.valueOf(Tools.dpToPx(360)), jump.dynamicX);
                assertEquals(Style.PULSE, Style.of(new ControlJoystickData(stick)));
                assertEquals(Style.PULSE, Style.of(new ControlData(jump)));
                layout.editControlButton(layout.getButtonChildren().get(1));
            });
            runner.waitForIdleSync();
            capture("pulse");
            runner.runOnMainSync(() -> {
                choose(layout, Style.ORBIT);
                assertEquals(Style.PULSE, Style.of(stick));
                assertEquals(Style.ORBIT, Style.of(jump));
                layout.findViewById(R.id.ctrl_style_accent).performClick();
            });
            runner.waitForIdleSync();
            runner.runOnMainSync(() -> {
                EditText hex = layout.findViewById(R.id.color_selector_hex_edit);
                View panel = (View) layout.findViewById(R.id.color_selector_hue_view).getParent();
                while (panel.findViewById(R.id.side_dialog_title_textview) == null) {
                    panel = (View) panel.getParent();
                }
                TextView title = panel.findViewById(R.id.side_dialog_title_textview);
                assertEquals(activity.getString(R.string.control_style_accent), title.getText().toString());
                hex.setText("FFCBAEFF");
                assertEquals(0xffcbaeff, ControlSkin.accent(jump));
                title.performClick();
                applyAll(layout);
                assertEquals(jump.styleAccent, stick.styleAccent);
                assertNull(fps.controlStyle);
            });
            capture("orbit");
            File saved = File.createTempFile("control-style-", ".json", activity.getCacheDir());
            try {
                profile.save(saved.getAbsolutePath());
                CustomControls restored = LayoutConverter.loadAndConvertIfNecessary(saved.getAbsolutePath());
                assertEquals(Style.ORBIT, Style.of(restored.mJoystickDataList.get(0)));
                assertEquals(jump.styleAccent, restored.mControlDataList.get(0).styleAccent);
                assertEquals(stick.styleAccent, restored.mJoystickDataList.get(0).styleAccent);
                assertTrue(restored.mJoystickDataList.get(0).swipeSprint);
                assertEquals(32, restored.mControlDataList.get(0).keycodes[0]);
            } finally {
                assertTrue(saved.delete());
            }
            runner.runOnMainSync(() -> {
                choose(layout, Style.CLASSIC);
                applyAll(layout);
                for (ControlInterface child : layout.getButtonChildren()) {
                    assertNull(child.getProperties().controlStyle);
                    assertNull(child.getProperties().styleAccent);
                    assertFalse(child.getControlView().getBackground() instanceof ControlSkin);
                }
                jump.controlStyle = "future";
                assertEquals(Style.CLASSIC, Style.of(jump));
            });
        } finally {
            runner.runOnMainSync(activity::finish);
        }
    }

    private static void choose(ControlLayout layout, Style style) {
        View tile = layout.findViewById(R.id.ctrl_style_options).findViewWithTag(style);
        assertTrue(tile.performClick());
        assertTrue(tile.isSelected());
    }

    private static void applyAll(ControlLayout layout) {
        layout.findViewById(R.id.ctrl_style_all).performClick();
        assertEquals(View.VISIBLE, layout.findViewById(R.id.ctrl_style_confirm).getVisibility());
        layout.findViewById(R.id.ctrl_style_apply).performClick();
    }

    private void capture(String name) throws Exception {
        if (!"true".equals(InstrumentationRegistry.getArguments().getString("capture"))) return;
        SystemClock.sleep(1000);
        Bitmap frame = runner.getUiAutomation().takeScreenshot();
        File file = new File(runner.getTargetContext().getCacheDir(), "controls-" + name + ".png");
        try (FileOutputStream stream = new FileOutputStream(file)) {
            frame.compress(Bitmap.CompressFormat.PNG, 100, stream);
        } finally {
            frame.recycle();
        }
    }
}
