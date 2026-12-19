package net.kdt.pojavlaunch.customcontrols;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.input.InputManager;
import android.os.Build;
import android.util.Log;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.MotionEvent;

import androidx.core.content.ContextCompat;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;
import androidx.lifecycle.LifecycleOwner;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.customcontrols.SmartInputPolicy.Type;
import net.kdt.pojavlaunch.customcontrols.mouse.PhysicalMouseInput;

import java.io.File;
import java.io.IOException;

/** Activity-scoped device listener. Never consumes input or writes launcher defaults. */
public final class SmartInputProfiles implements LifecycleEventObserver, InputManager.InputDeviceListener {
    private static volatile SmartProfileSettings gains;
    private final ControlLayout controls;
    private final Runnable refreshMenu;
    private final SmartInputPolicy policy;
    private final InputManager input;
    private SmartProfileSettings settings = new SmartProfileSettings();
    private boolean started, listening, touching, pending, automaticLayout;
    private int generation;
    private final Runnable apply = this::applyLayout;
    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (started) reload();
        }
    };

    SmartInputProfiles(ControlLayout controls, String session, Runnable refreshMenu) {
        this.controls = controls;
        this.refreshMenu = refreshMenu;
        policy = new SmartInputPolicy(session);
        input = (InputManager) controls.getContext().getSystemService(Context.INPUT_SERVICE);
    }

    // Each input path reads its own override, including the first sample during a switch.
    public static int mouse(int original) {
        return percent(Type.DESKTOP, original);
    }

    public static int gamepad(int original) {
        return percent(Type.GAMEPAD, original);
    }

    public static float touch(float original) {
        int value = percent(Type.TOUCH, 0);
        return value == 0 ? original : value / 100f;
    }

    private static int percent(Type type, int original) {
        SmartProfileSettings current = gains;
        int value = current == null ? 0 : current.percent(type);
        return value == 0 ? original : value;
    }

    @Override public void onStateChanged(LifecycleOwner owner, Lifecycle.Event event) {
        if (event == Lifecycle.Event.ON_START) {
            started = true;
            ContextCompat.registerReceiver(controls.getContext(), changes,
                    new IntentFilter(SmartProfileSettings.CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED);
            reload();
        } else if (event == Lifecycle.Event.ON_STOP) {
            started = false;
            touching = false;
            cancel();
            controls.getContext().unregisterReceiver(changes);
            listen(false);
            if (gains == settings) gains = null;
        }
    }

    private void reload() {
        boolean wasEnabled = settings.enabled;
        settings = SmartProfileSettings.read(controls.getContext());
        gains = settings.enabled ? settings : null;
        listen(settings.enabled);
        // A stop can cancel a pending restore after the switch has already been disabled.
        if (settings.enabled || wasEnabled || automaticLayout) {
            scan();
            schedule();
        }
    }

    private void listen(boolean enable) {
        if (input == null || enable == listening) return;
        if (enable) input.registerInputDeviceListener(this, Tools.MAIN_HANDLER);
        else input.unregisterInputDeviceListener(this);
        listening = enable;
    }

    @Override public void onInputDeviceAdded(int id) { scan(); }
    @Override public void onInputDeviceChanged(int id) { scan(); }
    @Override public void onInputDeviceRemoved(int id) { scan(); }

    private void scan() {
        boolean desktop = false, gamepad = false;
        if (listening) {
            for (int id : input.getInputDeviceIds()) {
                InputDevice device = input.getInputDevice(id);
                if (device == null || device.isVirtual()) continue;
                if (isPad(device)) gamepad = true;
                else if (PhysicalMouseInput.isMouseSource(device.getSources()) || isKeyboard(device)) {
                    desktop = true;
                }
            }
        }
        if (policy.devices(settings.enabled, desktop, gamepad)) schedule();
    }

    private static boolean isKeyboard(InputDevice device) {
        return device.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC
                && (Build.VERSION.SDK_INT < 29 || device.isExternal());
    }

    private static boolean isPad(InputDevice device) {
        return device.supportsSource(InputDevice.SOURCE_GAMEPAD)
                || device.supportsSource(InputDevice.SOURCE_JOYSTICK);
    }

    void observe(InputEvent event) {
        if (!started || !settings.enabled || controls.getModifiable()) return;
        if (event instanceof KeyEvent) {
            KeyEvent key = (KeyEvent) event;
            if (key.getAction() != KeyEvent.ACTION_DOWN || key.getRepeatCount() != 0
                    || (key.getFlags() & (KeyEvent.FLAG_SOFT_KEYBOARD | KeyEvent.FLAG_FALLBACK)) != 0
                    || key.getKeyCode() == KeyEvent.KEYCODE_BACK || key.isSystem()) return;
            InputDevice device = key.getDevice();
            if (device == null || device.isVirtual()) return;
            if (isPad(device)) use(Type.GAMEPAD);
            else if (isKeyboard(device)) use(Type.DESKTOP);
        } else if (event instanceof MotionEvent) {
            MotionEvent motion = (MotionEvent) event;
            if (motion.isFromSource(InputDevice.SOURCE_JOYSTICK)) {
                if (policy.active() != Type.GAMEPAD && movingStick(motion)) use(Type.GAMEPAD);
            } else if (PhysicalMouseInput.isMouseEvent(motion)) {
                int action = motion.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_BUTTON_PRESS
                        || action == MotionEvent.ACTION_SCROLL || action == MotionEvent.ACTION_MOVE
                        || action == MotionEvent.ACTION_HOVER_MOVE) use(Type.DESKTOP);
            }
        }
    }

    private static boolean movingStick(MotionEvent e) {
        return SmartInputPolicy.deliberateAxis(e.getAxisValue(MotionEvent.AXIS_X))
                || SmartInputPolicy.deliberateAxis(e.getAxisValue(MotionEvent.AXIS_Y))
                || SmartInputPolicy.deliberateAxis(e.getAxisValue(MotionEvent.AXIS_Z))
                || SmartInputPolicy.deliberateAxis(e.getAxisValue(MotionEvent.AXIS_RZ))
                || SmartInputPolicy.deliberateAxis(e.getAxisValue(MotionEvent.AXIS_RX))
                || SmartInputPolicy.deliberateAxis(e.getAxisValue(MotionEvent.AXIS_RY));
    }

    void onTouch(MotionEvent event) {
        if (!started || controls.getModifiable()) return;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            touching = true;
            if (PhysicalMouseInput.isMouseEvent(event)) observe(event);
            else if (event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) use(Type.TOUCH);
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            touching = false;
            if (pending) schedule();
        }
    }

    private void use(Type type) {
        if (policy.input(type)) schedule();
    }

    void manualSelection(String path) {
        cancel();
        automaticLayout = false;
        policy.manualSelection(path);
    }

    void editorClosed() {
        touching = false;
        if (settings.enabled || pending) schedule();
    }

    private void cancel() {
        generation++;
        pending = false;
        Tools.MAIN_HANDLER.removeCallbacks(apply);
    }

    private void schedule() {
        cancel();
        if (!started) return;
        pending = true;
        if (!touching && !controls.getModifiable()) Tools.MAIN_HANDLER.postDelayed(apply, 160);
    }

    private void applyLayout() {
        if (touching || controls.getModifiable()) return;
        pending = false;
        String name = settings.layouts.get(policy.active());
        String path = policy.target(name == null ? null : new File(Tools.CTRLMAP_PATH, name).getAbsolutePath());
        if (path == null || path.equals(controls.loadedProfile())) {
            if (!settings.enabled) automaticLayout = false;
            return;
        }
        int request = generation;
        String fallback = policy.target(null);
        PojavApplication.sExecutorService.execute(() -> {
            CustomControls layout = read(path);
            String selected = layout == null ? fallback : path;
            if (layout == null && fallback != null && !fallback.equals(path)) layout = read(fallback);
            CustomControls result = layout;
            if (result == null) return;
            Tools.MAIN_HANDLER.post(() -> {
                if (request != generation || selected.equals(controls.loadedProfile())) return;
                if (touching || controls.getModifiable()) {
                    pending = true;
                    return;
                }
                controls.installProfile(result, selected);
                automaticLayout = !controls.loadedProfile().equals(fallback);
                refreshMenu.run();
            });
        });
    }

    private static CustomControls read(String path) {
        try {
            return LayoutConverter.loadAndConvertIfNecessary(path, false);
        } catch (IOException | RuntimeException e) {
            Log.w("SmartInput", "Skipping unavailable control layout", e);
            return null;
        }
    }
}
