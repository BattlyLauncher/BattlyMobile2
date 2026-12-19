package dev.horizon.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.Toast;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.customcontrols.ControlData;
import net.kdt.pojavlaunch.customcontrols.ControlLayout;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlInterface;
import net.kdt.pojavlaunch.customcontrols.handleview.DrawerPullButton;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

/** Separate panel over Horizon's Vulkan surface. Never stored in the user's layout. */
final class HorizonControlOverlay extends FrameLayout {
    private static final String HIDDEN = "horizonSettingsHidden";
    private static final String X = "horizonSettingsX", Y = "horizonSettingsY";
    private final SharedPreferences prefs = LauncherPreferences.DEFAULT_PREF;
    private final DrawerPullButton handle;
    private final ControlLayout controls;
    private boolean hidden, candidate, swiping;
    private float startX, startY;

    HorizonControlOverlay(Context context, ControlLayout controls) {
        super(context);
        this.controls = controls;
        setMotionEventSplittingEnabled(true);
        addView(controls, new LayoutParams(-1, -1));
        handle = new DrawerPullButton(context);
        handle.setId(R.id.drawer_button);
        handle.setContentDescription(context.getString(R.string.game_settings_handle));
        handle.setOnClickListener(v -> controls.notifyAppMenu());
        handle.setOnMoveFinished(() -> prefs.edit()
                .putFloat(X, handle.getX() / Math.max(1, getWidth() - handle.getWidth()))
                .putFloat(Y, handle.getY() / Math.max(1, getHeight() - handle.getHeight())).apply());
        addView(handle, new LayoutParams(dp(40), dp(32), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        hidden = prefs.getBoolean(HIDDEN, prefs.getBoolean("floatingGameSettingsHidden", false));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (changed && prefs.contains(X)) {
            handle.setX(prefs.getFloat(X, .5f) * Math.max(0, getWidth() - handle.getWidth()));
            handle.setY(prefs.getFloat(Y, 0) * Math.max(0, getHeight() - handle.getHeight()));
        }
    }

    boolean isHandleHidden() { return hidden; }

    void toggleHandle() {
        hidden = !hidden;
        prefs.edit().putBoolean(HIDDEN, hidden).apply();
        refresh(false);
        if (hidden) Toast.makeText(getContext(), R.string.game_settings_handle_recover,
                Toast.LENGTH_LONG).show();
    }

    void refresh(boolean editing) {
        boolean menu = false;
        for (ControlInterface button : controls.getButtonChildren()) {
            if (button.getControlView().getVisibility() == View.VISIBLE
                    && button.getProperties().containsKeycode(ControlData.SPECIALBTN_MENU)) {
                menu = true;
                break;
            }
        }
        handle.setVisibility(editing || (!hidden && !menu) ? View.VISIBLE : View.INVISIBLE);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            swiping = false;
            startX = event.getX();
            startY = event.getY();
            candidate = hidden && handle.getVisibility() != VISIBLE
                    && startX >= getWidth() - dp(36)
                    && event.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER;
        } else if (swiping) {
            return true;
        } else if (candidate && action == MotionEvent.ACTION_MOVE) {
            float dx = startX - event.getX(), dy = Math.abs(startY - event.getY());
            if (dy > dp(28) && dy > dx) candidate = false;
            else if (dx > dp(42) && dx > 2 * dy) {
                swiping = true;
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                controls.notifyAppMenu();
                return true;
            }
        } else if (action != MotionEvent.ACTION_MOVE) candidate = false;
        return super.dispatchTouchEvent(event);
    }
}
