package com.kdt.mcgui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.widget.Button;
import android.widget.CheckedTextView;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ToggleButton;

import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.VoiceChatProbeActivity;
import net.kdt.pojavlaunch.customcontrols.ControlDialog;

import org.junit.Test;

import static org.junit.Assert.*;

public class BattlyDialogDeviceTest {
    private AlertDialog dialog;

    @Test
    public void styledConfirmationRecoversFromAccentColoredTextAtShowTime() {
        try (ActivityScenario<VoiceChatProbeActivity> scenario = ActivityScenario.launch(VoiceChatProbeActivity.class)) {
            scenario.onActivity(activity -> {
                dialog = Tools.createStyledDialogBuilder(activity)
                        .setTitle(R.string.battlyworlds_join_code)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.battlyworlds_join, null).create();
                dialog.setOnShowListener(ignored ->
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(0xff92efd2));
                Tools.styleDialog(dialog);
                dialog.show();
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                try {
                    assertRenderedLabel(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
                } finally {
                    dialog.dismiss();
                }
            });
        }
    }

    @Test
    public void dialogActionsRenderTextWithAndWithoutAppCompat() {
        try (ActivityScenario<VoiceChatProbeActivity> scenario = ActivityScenario.launch(VoiceChatProbeActivity.class)) {
            for (boolean nativeDialog : new boolean[]{true, false}) {
                android.app.Dialog[] shown = new android.app.Dialog[1];
                scenario.onActivity(activity -> {
                    shown[0] = nativeDialog
                            ? new android.app.AlertDialog.Builder(activity)
                                    .setTitle(R.string.replay_title)
                                    .setPositiveButton(R.string.replay_save, null)
                                    .setNegativeButton(android.R.string.cancel, null)
                                    .setNeutralButton(R.string.replay_stop, null).show()
                            : new AlertDialog.Builder(activity)
                                    .setTitle(R.string.replay_title)
                                    .setPositiveButton(R.string.replay_save, null)
                                    .setNegativeButton(android.R.string.cancel, null)
                                    .setNeutralButton(R.string.replay_stop, null).show();
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                scenario.onActivity(activity -> {
                    try {
                        Button save = shown[0].findViewById(android.R.id.button1);
                        assertEquals(activity.getString(R.string.replay_save), save.getText().toString());
                        assertRenderedLabel(save);
                        assertRenderedLabel(shown[0].findViewById(android.R.id.button2));
                        assertRenderedLabel(shown[0].findViewById(android.R.id.button3));
                        save.setEnabled(false);
                        assertRenderedLabel(save);
                    } finally {
                        shown[0].dismiss();
                    }
                });
            }
        }
    }

    @Test
    public void controlDialogDrawsItsLabelNextToTheIcon() {
        try (ActivityScenario<VoiceChatProbeActivity> scenario = ActivityScenario.launch(VoiceChatProbeActivity.class)) {
            ControlDialog[] actions = new ControlDialog[1];
            scenario.onActivity(activity -> {
                ControlDialog modal = new ControlDialog(activity, R.string.bui_controls, R.drawable.bui_gamepad_2);
                modal.primary(R.string.global_save, R.drawable.bui_check, v -> modal.dismiss());
                modal.show();
                actions[0] = modal;
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                Button save = actions[0].findViewById(R.id.control_dialog_confirm);
                assertRenderedLabel(save);
                save.performClick();
                assertFalse(actions[0].isShowing());
            });
        }
    }

    private static void assertRenderedLabel(Button button) {
        String label = button.getText().toString();
        assertFalse(label.trim().isEmpty());
        android.graphics.Rect visible = new android.graphics.Rect();
        assertTrue(label, button.getGlobalVisibleRect(visible));
        assertEquals(label, button.getWidth(), visible.width());
        Bitmap pixels = Bitmap.createBitmap(button.getWidth(), button.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(pixels);
            canvas.drawColor(0xff10191f);
            button.draw(canvas);
            int background = pixels.getPixel(button.getPaddingLeft() / 2, button.getHeight() / 2);
            int ink = 0;
            for (int y = 0; y < pixels.getHeight(); y++) {
                for (int x = button.getCompoundPaddingLeft(); x < pixels.getWidth() - button.getCompoundPaddingRight(); x++) {
                    if (ColorUtils.calculateContrast(pixels.getPixel(x, y), background) >= 4.5) ink++;
                }
            }
            assertTrue(label + " has no readable glyphs", ink > 10);
        } finally {
            pixels.recycle();
        }
    }

    @Test
    public void accountLinkActionHasReadableTextOnItsActualBackground() {
        try (ActivityScenario<VoiceChatProbeActivity> scenario = ActivityScenario.launch(VoiceChatProbeActivity.class)) {
            boolean[] confirmed = {false};
            scenario.onActivity(activity -> dialog = mcAccountSpinner.confirmLink(activity, "Alex", "Alex",
                    () -> confirmed[0] = true));
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                Button link = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                assertTrue(link.isShown());
                assertRenderedLabel(link);
                assertEquals(activity.getString(R.string.account_link_battly), link.getText().toString());
                Bitmap fill = Bitmap.createBitmap(link.getWidth(), link.getHeight(), Bitmap.Config.ARGB_8888);
                link.getBackground().draw(new Canvas(fill));
                int background = fill.getPixel(fill.getWidth() / 2, fill.getHeight() / 2);
                fill.recycle();
                assertEquals(0xff92efd2, background);
                assertTrue(ColorUtils.calculateContrast(link.getCurrentTextColor(), background) >= 4.5);
                assertFalse(confirmed[0]);
                link.performClick();
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            assertTrue(confirmed[0]);
        }
    }

    @Test
    public void defaultDialogsKeepSingleAndMultipleChoiceState() {
        try (ActivityScenario<VoiceChatProbeActivity> scenario = ActivityScenario.launch(VoiceChatProbeActivity.class)) {
            for (boolean multiple : new boolean[]{false, true}) {
                scenario.onActivity(activity -> {
                    String[] items = {"Fabric", "Quilt"};
                    AlertDialog.Builder builder = new AlertDialog.Builder(activity);
                    if (multiple) builder.setMultiChoiceItems(items, new boolean[]{true, false}, null);
                    else builder.setSingleChoiceItems(items, 0, null);
                    dialog = builder.show();
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                scenario.onActivity(activity -> {
                    ListView list = dialog.getListView();
                    CheckedTextView first = (CheckedTextView) list.getChildAt(0);
                    assertTrue(first.isChecked());
                    assertEquals(0xff92efd2, first.getCurrentTextColor());
                    list.performItemClick(list.getChildAt(1), 1, list.getItemIdAtPosition(1));
                    assertTrue(list.isItemChecked(1));
                    assertEquals(multiple, list.isItemChecked(0));
                    dialog.dismiss();
                });
            }
        }
    }

    @Test
    public void cropperLeavesRoomForControlsBeforeLauncherMetricsAreReady() {
        try (ActivityScenario<VoiceChatProbeActivity> scenario = ActivityScenario.launch(VoiceChatProbeActivity.class)) {
            scenario.onActivity(activity -> dialog = new AlertDialog.Builder(activity)
                    .setTitle(R.string.cropper_title)
                    .setView(R.layout.dialog_cropper)
                    .setPositiveButton(android.R.string.ok, null).show());
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                ToggleButton lock = dialog.findViewById(R.id.crop_dialog_hlock);
                assertTrue(dialog.findViewById(R.id.crop_dialog_view).getHeight() > 0);
                android.graphics.Rect visible = new android.graphics.Rect();
                assertTrue(lock.getGlobalVisibleRect(visible));
                assertEquals(lock.getHeight(), visible.height());
                lock.performClick();
                assertTrue(lock.isChecked());
                assertEquals(0xff92efd2, lock.getCurrentTextColor());
                dialog.dismiss();
            });
        }
    }

    @Test
    public void editPreferenceKeepsAndroidBindingAndBattlyFocusState() {
        try (ActivityScenario<VoiceChatProbeActivity> scenario = ActivityScenario.launch(VoiceChatProbeActivity.class)) {
            scenario.onActivity(activity -> {
                dialog = new AlertDialog.Builder(activity).setView(R.layout.dialog_bui_preference_edit).show();
                EditText input = dialog.findViewById(android.R.id.edit);
                assertNotNull(input);
                assertTrue(input.getBackground().isStateful());
                assertEquals(0xffeaf2f4, input.getCurrentTextColor());
                input.setText("-Xmx2G");
                assertEquals("-Xmx2G", input.getText().toString());
                dialog.dismiss();
            });
        }
    }
}
