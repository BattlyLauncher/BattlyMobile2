package dev.horizon.android;

import android.app.NativeActivity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import android.widget.PopupWindow;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.Keep;
import java.io.File;

import net.kdt.pojavlaunch.horizon.HorizonInstance;
import net.kdt.pojavlaunch.horizon.HorizonRuntime;
import net.kdt.pojavlaunch.horizon.HorizonNative;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.customcontrols.ControlLayout;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import org.lwjgl.glfw.CallbackBridge;

/** The upstream JNI callback name is part of the pinned native engine ABI. */
@Keep
public final class HorizonActivity extends NativeActivity implements CallbackBridge.NativeInputBackend {
    static { System.loadLibrary("horizon_android"); }

    private File instanceHome;
    private ControlLayout controls;
    private HorizonControlOverlay overlay;
    private net.kdt.pojavlaunch.customcontrols.CustomControls displayedLayout;
    private HorizonTouchView pointer;
    private Boolean displayedCapture;
    private net.kdt.pojavlaunch.horizon.HorizonControllers controllers;
    private PopupWindow controlWindow;
    private float cursorX, cursorY;
    private boolean previousCapture;
    private boolean resumed;
    private final Runnable showOverlay = this::showControls;
    private boolean editing;
    private String activeControlPath;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshControls = new Runnable() {
        @Override public void run() {
            if (resumed && controls != null && !isFinishing()) {
                boolean captured = grabbed();
                if (!editing && (displayedCapture == null || displayedCapture != captured
                        || displayedLayout != controls.getLayout())) {
                    CallbackBridge.publishNativeGrabState(captured);
                    controls.setControlVisible(displayedCapture == null || controls.areControlVisible());
                    overlay.refresh(false);
                    pointer.captureChanged(captured);
                    displayedLayout = controls.getLayout();
                    displayedCapture = captured;
                }
                handler.postDelayed(this, 32);
            }
        }
    };

    private native void nativeDocumentResult(int request, int result, String uri);

    @Override protected void attachBaseContext(android.content.Context base) {
        net.kdt.pojavlaunch.utils.LocaleUtils.configureActivity(this);
        super.attachBaseContext(base);
    }

    @Override public File getFilesDir() {
        if (instanceHome == null) {
            instanceHome = HorizonInstance.directory(super.getFilesDir(),
                    getIntent().getStringExtra(HorizonRuntime.EXTRA_INSTANCE));
            if (!instanceHome.isDirectory() && !instanceHome.mkdirs()) {
                throw new IllegalStateException("Cannot open Horizon instance directory");
            }
        }
        return instanceHome;
    }

    @Override public File getCacheDir() {
        File cache = new File(getFilesDir(), "cache");
        if (!cache.isDirectory() && !cache.mkdirs()) throw new IllegalStateException("Cannot open Horizon cache");
        return cache;
    }

    @Override protected void onCreate(Bundle state) {
        getFilesDir();
        super.onCreate(state);
        if (HorizonNative.apiVersion() != 1) throw new IllegalStateException("Battly native host ABI mismatch");
        CallbackBridge.setNativeInputBackend(this);
        net.kdt.pojavlaunch.customcontrols.PerformanceHudStats.setNativeFpsSource(HorizonNative::fps);
        Tools.updateWindowSize(this);
        net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile nativeProfile =
                new net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile();
        nativeProfile.battlyInstanceId = getIntent().getStringExtra(HorizonRuntime.EXTRA_INSTANCE);
        nativeProfile.gameDir = getFilesDir().getAbsolutePath();
        net.kdt.pojavlaunch.utils.ControllerProfileManager.apply(this, nativeProfile);
        net.kdt.pojavlaunch.utils.MCOptionUtils.load(new File(getFilesDir(), "options.txt").getAbsolutePath());
        pointer = new HorizonTouchView(this, this, HorizonNative::hotbarSlot);
        controllers = new net.kdt.pojavlaunch.horizon.HorizonControllers(pointer);
        controls = new ControlLayout(this);
        // A parent consuming DOWN cannot split subsequent fingers between its children.
        controls.setMotionEventSplittingEnabled(true);
        controls.addView(pointer, 0, new FrameLayout.LayoutParams(-1, -1));
        controls.setMenuListener(this::showControlMenu);
        controls.setId(net.kdt.pojavlaunch.R.id.horizon_controls);
        overlay = new HorizonControlOverlay(this, controls);
        // NativeActivity's Vulkan swapchain owns its window surface. Compose
        // Android controls in a separate app panel, never on that same surface.
        controlWindow = new PopupWindow(overlay, -1, -1, false);
        controlWindow.setBackgroundDrawable(new ColorDrawable(android.graphics.Color.TRANSPARENT));
        controlWindow.setClippingEnabled(false);
        // A non-focusable panel must explicitly stay behind the Android keyboard.
        controlWindow.setInputMethodMode(PopupWindow.INPUT_METHOD_NEEDED);
        String controlFile = getIntent().getStringExtra(HorizonRuntime.EXTRA_CONTROLS);
        activeControlPath = controlFile == null ? LauncherPreferences.PREF_DEFAULTCTRL_PATH
                : new File(Tools.CTRLMAP_PATH, controlFile).getAbsolutePath();
        try {
            controls.loadLayout(activeControlPath);
        } catch (Exception first) {
            activeControlPath = Tools.CTRLDEF_FILE;
            try { controls.loadLayout(Tools.CTRLDEF_FILE); }
            catch (Exception failure) { Tools.showError(this, failure); }
        }
        immersive();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) { immersive(); showControls(); }
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        handler.removeCallbacks(refreshControls);
        if (controls != null) handler.post(refreshControls);
        getWindow().getDecorView().post(showOverlay);
        if (getIntent().getBooleanExtra(HorizonRuntime.EXTRA_MANAGED, false)) {
            net.kdt.pojavlaunch.utils.BattlyAccessManager.checkOnResume(this);
        }
    }

    @Override protected void onPause() {
        resumed = false;
        previousCapture = false;
        getWindow().getDecorView().removeCallbacks(showOverlay);
        handler.removeCallbacks(refreshControls);
        if (controllers != null) controllers.close();
        if (controlWindow != null) controlWindow.dismiss();
        HorizonNative.input(8, 0, 0, 0, null);
        net.kdt.pojavlaunch.utils.BattlyAccessManager.stopWatching(this);
        super.onPause();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(refreshControls);
        if (controlWindow != null) controlWindow.dismiss();
        if (controllers != null) controllers.close();
        net.kdt.pojavlaunch.customcontrols.PerformanceHudStats.setNativeFpsSource(null);
        CallbackBridge.setNativeInputBackend(null);
        net.kdt.pojavlaunch.utils.BattlyAccessManager.release(this);
        super.onDestroy();
    }

    @Override public void key(int key, boolean down) { HorizonNative.input(1, key, down ? 1 : 0, 0, null); }
    @Override public void keyWithChar(int key, char label, boolean down) {
        HorizonNative.input(1, key, down ? 1 : 0, label, null);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        return controllers != null && controllers.motion(event) || super.dispatchGenericMotionEvent(event);
    }
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (controllers != null && controllers.key(event)) return true;
        if (event.getKeyCode() == android.view.KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == android.view.KeyEvent.ACTION_UP && !event.isCanceled()) {
                if (editing) controls.askToExit(this::exitControlEditor);
                else { key(net.kdt.pojavlaunch.LwjglGlfwKeycode.GLFW_KEY_ESCAPE, true);
                    key(net.kdt.pojavlaunch.LwjglGlfwKeycode.GLFW_KEY_ESCAPE, false); }
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
    @Override public void text(String text) { HorizonNative.input(6, 0, 0, 0, text); }
    @Override public synchronized void cursor(float x, float y, boolean relative) {
        if (relative) { HorizonNative.input(3, 0, x, y, null); return; }
        boolean captured = grabbed();
        if (captured && previousCapture) HorizonNative.input(3, 0, x - cursorX, y - cursorY, null);
        else if (!captured) HorizonNative.input(2, 0, x, y, null);
        cursorX = x; cursorY = y; previousCapture = captured;
    }
    @Override public void mouse(int button, boolean down) { HorizonNative.input(4, button, down ? 1 : 0, 0, null); }
    @Override public void scroll(double x, double y) { HorizonNative.input(5, 0, x, y, null); }
    @Override public boolean grabbed() { return HorizonNative.isCaptured(); }
    @Override public void keyboard() { HorizonNative.input(7, 0, 0, 0, null); }
    @Override public void toggleMouse() {
        runOnUiThread(() -> {
            if (grabbed()) {
                pointer.setVirtualMouse(true);
                key(256, true);
                key(256, false);
            } else pointer.toggleVirtualMouse();
        });
    }

    @Keep public void requestControlsEditor() {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed() || editing) return;
            if (grabbed()) { key(256, true); key(256, false); }
            editing = true;
            pointer.cancelGesture();
            pointer.setVisibility(View.GONE);
            controls.setModifiable(true);
            overlay.refresh(true);
        });
    }

    private void exitControlEditor() {
        editing = false;
        pointer.setVisibility(View.VISIBLE);
        displayedCapture = null;
        controls.setModifiable(false);
        if (controls.loadedProfile() != null) activeControlPath = controls.loadedProfile();
        try { controls.loadLayout(activeControlPath); }
        catch (Exception error) { Tools.showError(this, error); }
    }

    private void showControlMenu() {
        int[] labels = editing ? new int[]{net.kdt.pojavlaunch.R.string.global_save,
                net.kdt.pojavlaunch.R.string.global_load, net.kdt.pojavlaunch.R.string.customctrl_editor_exit}
                : new int[]{net.kdt.pojavlaunch.R.string.customctrl_editor_title, net.kdt.pojavlaunch.R.string.global_load,
                        net.kdt.pojavlaunch.R.string.touch_profiles,
                        overlay.isHandleHidden() ? net.kdt.pojavlaunch.R.string.game_settings_handle_show
                                : net.kdt.pojavlaunch.R.string.game_settings_handle_hide};
        String[] items = new String[labels.length];
        for (int i = 0; i < labels.length; i++) items[i] = getString(labels[i]);
        Tools.createStyledDialogBuilder(this).setTitle(net.kdt.pojavlaunch.R.string.customctrl_editor_actions)
                .setItems(items, (dialog, which) -> {
                    if (editing) {
                        if (which == 0) controls.openSaveDialog(this::exitControlEditor);
                        else if (which == 1) controls.openLoadDialog();
                        else controls.askToExit(this::exitControlEditor);
                    } else if (which == 0) requestControlsEditor();
                    else if (which == 1) controls.openLoadDialog();
                    else if (which == 2) controls.openProfiles(path -> activeControlPath = path);
                    else overlay.toggleHandle();
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void showControls() {
        if (!resumed || controlWindow == null || controlWindow.isShowing() || isFinishing() || isDestroyed()
                || getWindow().getDecorView().getWindowToken() == null) return;
        controlWindow.showAtLocation(getWindow().getDecorView(), Gravity.TOP | Gravity.START, 0, 0);
    }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 4101) nativeDocumentResult(request, result,
                data != null && data.getData() != null ? data.getData().toString() : null);
    }
}
