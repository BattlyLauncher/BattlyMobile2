package net.kdt.pojavlaunch.horizon;

import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import net.kdt.pojavlaunch.customcontrols.gamepad.*;
import fr.spse.gamepad_remapper.RemapperManager;
import fr.spse.gamepad_remapper.RemapperView;

/** Reuses Battly's calibrated controller profiles; Horizon never owns their mapping. */
public final class HorizonControllers {
    private final View pointer;
    private Gamepad pad;
    private RemapperManager remapper;
    private String descriptor;

    public HorizonControllers(View pointer) { this.pointer = pointer; }

    private void select(InputDevice device) {
        if (device.getDescriptor().equals(descriptor)) return;
        close();
        descriptor = device.getDescriptor();
        ControllerRemapperBridge.ensureProfile(pointer.getContext(), device);
        RemapperView.Builder builder = new RemapperView.Builder(null).remapA(true).remapB(true)
                .remapX(true).remapY(true).remapLeftJoystick(true).remapRightJoystick(true)
                .remapStart(true).remapSelect(true).remapLeftShoulder(true).remapRightShoulder(true)
                .remapLeftTrigger(true).remapRightTrigger(true).remapDpad(true);
        remapper = new RemapperManager(pointer.getContext(), builder);
        ControllerTypeResolver.Style style = ControllerTypeResolver.Style.fromPreference(
                net.kdt.pojavlaunch.prefs.LauncherPreferences.DEFAULT_PREF.getString(
                        ControllerTypeResolver.PREFERENCE_KEY, "auto"));
        pad = new Gamepad(pointer, device, DefaultDataProvider.INSTANCE, true, style);
    }

    public boolean motion(MotionEvent event) {
        if (!Gamepad.isGamepadEvent(event) || event.getDevice() == null) return false;
        select(event.getDevice());
        ControllerInputVisualizer.onMotionEvent(event);
        remapper.handleMotionEventInput(pointer.getContext(), event, pad);
        return true;
    }

    public boolean key(KeyEvent event) {
        if (!Gamepad.isGamepadEvent(event) || event.getDevice() == null) return false;
        select(event.getDevice());
        ControllerInputVisualizer.onKeyEvent(event);
        boolean hats = event.getDevice().getMotionRange(MotionEvent.AXIS_HAT_X) != null
                && event.getDevice().getMotionRange(MotionEvent.AXIS_HAT_Y) != null;
        if (!ControllerInputSettings.shouldSuppressDuplicateDpadKey(event.getKeyCode(), event.getFlags(), hats))
            remapper.handleKeyEventInput(pointer.getContext(), event, pad);
        return true;
    }

    public void close() {
        if (pad != null) pad.removeSelf();
        pad = null; remapper = null; descriptor = null;
    }
}
