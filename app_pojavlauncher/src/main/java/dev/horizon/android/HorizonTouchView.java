package dev.horizon.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.LwjglGlfwKeycode;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import org.lwjgl.glfw.CallbackBridge;

final class HorizonTouchView extends View {
    interface Hotbar { int slot(double x, double y); }
    private final Hotbar hotbar;
    private final CallbackBridge.NativeInputBackend input;
    private final Drawable arrow;
    private final int slop;
    private int owner = -1;
    private float lastX, lastY, startX, startY, x, y;
    private boolean virtual, captured, pressed, tap;
    private final Runnable mine = this::startMining;

    HorizonTouchView(Context context, CallbackBridge.NativeInputBackend input) {
        this(context, input, (x, y) -> -1);
    }

    HorizonTouchView(Context context, CallbackBridge.NativeInputBackend input, Hotbar hotbar) {
        super(context);
        this.hotbar = hotbar;
        this.input = input;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        arrow = context.getDrawable(R.drawable.ic_mouse_pointer);
        int size = Math.round(24 * getResources().getDisplayMetrics().density);
        arrow.setBounds(0, 0, size, size);
        captured = input.grabbed();
        virtual = LauncherPreferences.PREF_VIRTUAL_MOUSE_START;
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        CallbackBridge.windowWidth = CallbackBridge.physicalWidth = w;
        CallbackBridge.windowHeight = CallbackBridge.physicalHeight = h;
        x = w / 2f;
        y = h / 2f;
        syncPointer();
    }

    void captureChanged(boolean value) {
        if (value == captured) return;
        release();
        captured = value;
        syncPointer();
    }

    void toggleVirtualMouse() { setVirtualMouse(!virtual); }

    void setVirtualMouse(boolean enabled) {
        release();
        virtual = enabled;
        syncPointer();
    }

    private void syncPointer() {
        if (virtual && !captured) input.cursor(x, y, false);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (!virtual || captured) return;
        canvas.save();
        canvas.translate(x, y);
        arrow.draw(canvas);
        canvas.restore();
    }

    private void startMining() {
        if (tap && captured && input.grabbed() && !LauncherPreferences.PREF_DISABLE_GESTURES) {
            tap = false;
            pressed = true;
            input.mouse(0, true);
        }
    }

    void cancelGesture() { release(); }

    private void release() {
        removeCallbacks(mine);
        if (pressed) input.mouse(0, false);
        pressed = tap = false;
        owner = -1;
    }

    @Override protected void onDetachedFromWindow() {
        release();
        super.onDetachedFromWindow();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        captureChanged(input.grabbed());
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) release();
                int index = event.getActionIndex();
                float px = event.getX(index), py = event.getY(index);
                // A second finger on the play surface is not a tap by the look finger.
                if (owner != -1) {
                    tap = false;
                    removeCallbacks(mine);
                }
                if (captured && getWidth() > 0 && getHeight() > 0) {
                    int slot = hotbar.slot(px / getWidth(), py / getHeight());
                    if (slot >= 0 && slot < 9) {
                        int key = LwjglGlfwKeycode.GLFW_KEY_1 + slot;
                        input.key(key, true);
                        input.key(key, false);
                        break;
                    }
                }
                if (owner != -1) break;
                owner = event.getPointerId(index);
                startX = lastX = px;
                startY = lastY = py;
                tap = captured ? !LauncherPreferences.PREF_DISABLE_GESTURES : virtual;
                if (captured && tap) {
                    postDelayed(mine, LauncherPreferences.PREF_LONGPRESS_TRIGGER);
                } else if (!virtual && !captured) {
                    input.cursor(lastX, lastY, false);
                    input.mouse(0, true);
                    pressed = true;
                }
                break;
            case MotionEvent.ACTION_MOVE:
                int i = event.findPointerIndex(owner);
                if (i < 0) break;
                float nx = event.getX(i), ny = event.getY(i);
                if (tap && (Math.abs(nx - startX) > slop || Math.abs(ny - startY) > slop)) {
                    tap = false;
                    removeCallbacks(mine);
                }
                if (captured) {
                    float scale = LauncherPreferences.PREF_TOUCHSCREEN_SENSITIVITY;
                    if (nx != lastX || ny != lastY) input.cursor((nx - lastX) * scale, (ny - lastY) * scale, true);
                } else if (virtual) {
                    x = Math.max(0, Math.min(getWidth() - 1, x + nx - lastX));
                    y = Math.max(0, Math.min(getHeight() - 1, y + ny - lastY));
                    syncPointer();
                } else input.cursor(nx, ny, false);
                lastX = nx;
                lastY = ny;
                break;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
                if (event.getPointerId(event.getActionIndex()) != owner) break;
                if (tap && Math.abs(event.getX(event.getActionIndex()) - startX) <= slop
                        && Math.abs(event.getY(event.getActionIndex()) - startY) <= slop) {
                    int button = captured ? 1 : 0;
                    input.mouse(button, true);
                    input.mouse(button, false);
                }
                release();
                break;
            case MotionEvent.ACTION_CANCEL:
                release();
                break;
        }
        return true;
    }
}
