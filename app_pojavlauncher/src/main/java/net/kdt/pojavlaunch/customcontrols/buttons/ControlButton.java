package net.kdt.pojavlaunch.customcontrols.buttons;

import static net.kdt.pojavlaunch.LwjglGlfwKeycode.GLFW_KEY_UNKNOWN;
import static org.lwjgl.glfw.CallbackBridge.sendKeyPress;
import static org.lwjgl.glfw.CallbackBridge.sendMouseButton;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;

import net.kdt.pojavlaunch.EfficientAndroidLWJGLKeycode;
import net.kdt.pojavlaunch.LwjglGlfwKeycode;
import net.kdt.pojavlaunch.MainActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.customcontrols.ControlData;
import net.kdt.pojavlaunch.customcontrols.ControlDisplayUtils;
import net.kdt.pojavlaunch.customcontrols.ControlLayout;
import net.kdt.pojavlaunch.customcontrols.handleview.EditControlSideDialog;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

import org.lwjgl.glfw.CallbackBridge;

@SuppressLint({"ViewConstructor", "AppCompatCustomView"})
public class ControlButton extends TextView implements ControlInterface {
    private final Paint mRectPaint = new Paint();
    protected ControlData mProperties;
    private final ControlLayout mControlLayout;
    private Drawable mDisplayIcon;

    /* Cache value from the ControlData radius for drawing purposes */
    private float mComputedRadius;

    protected boolean mIsToggled = false;
    protected boolean mIsPointerOutOfBounds = false;
    private float lastLookX, lastLookY;

    public ControlButton(ControlLayout layout, ControlData properties) {
        super(layout.getContext());
        mControlLayout = layout;
        setGravity(Gravity.CENTER);
        setAllCaps(LauncherPreferences.PREF_BUTTON_ALL_CAPS);
        setTextColor(Color.WHITE);
        setPadding(4, 4, 4, 4);
        setTextSize(14); // Nullify the default size setting
        setOutlineProvider(null); // Disable shadow casting, removing one drawing pass

        //setOnLongClickListener(this);

        //When a button is created, the width/height has yet to be processed to fit the scaling.
        setProperties(preProcessProperties(properties, layout));

        injectBehaviors();
    }

    @Override
    public View getControlView() {return this;}

    public ControlData getProperties() {
        return mProperties;
    }

    public void setProperties(ControlData properties, boolean changePos) {
        mProperties = properties;
        ControlInterface.super.setProperties(properties, changePos);
        mComputedRadius = ControlInterface.super.computeCornerRadius(mProperties.cornerRadius);

        if (mProperties.isToggle) {
            //For the toggle layer
            final TypedValue value = new TypedValue();
            getContext().getTheme().resolveAttribute(R.attr.colorAccent, value, true);
            mRectPaint.setColor(value.data);
            mRectPaint.setAlpha(128);
        } else {
            mRectPaint.setColor(Color.WHITE);
            mRectPaint.setAlpha(60);
        }

        applyDisplayContent();
    }

    private void applyDisplayContent() {
        mDisplayIcon = null;
        setCompoundDrawables(null, null, null, null);
        setCompoundDrawablePadding(0);

        if (ControlDisplayUtils.isIcon(mProperties)) {
            Drawable icon = ControlDisplayUtils.loadIcon(getContext(), mProperties.displayValue);
            if (icon != null) {
                mDisplayIcon = icon;
                setText("");
                invalidate();
                return;
            }
        }

        setText(ControlDisplayUtils.getText(mProperties));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        drawCenteredIcon(canvas);
        if (mIsToggled || (!mProperties.isToggle && isActivated())) {
            if (getBackground() instanceof ControlSkin) {
                ((ControlSkin) getBackground()).drawPress(canvas, mRectPaint);
            } else {
                canvas.drawRoundRect(0, 0, getWidth(), getHeight(), mComputedRadius, mComputedRadius, mRectPaint);
            }
        }
    }

    private void drawCenteredIcon(Canvas canvas) {
        if (mDisplayIcon == null) return;

        int contentWidth = Math.max(1, getWidth() - getPaddingLeft() - getPaddingRight());
        int contentHeight = Math.max(1, getHeight() - getPaddingTop() - getPaddingBottom());
        int iconSize = Math.max(1, (int) (Math.min(contentWidth, contentHeight) * 0.72f));
        int left = getPaddingLeft() + (contentWidth - iconSize) / 2;
        int top = getPaddingTop() + (contentHeight - iconSize) / 2;
        mDisplayIcon.setBounds(left, top, left + iconSize, top + iconSize);
        mDisplayIcon.draw(canvas);
    }


    public void loadEditValues(EditControlSideDialog editControlPopup){
        editControlPopup.loadValues(getProperties());
    }

    /** Add another instance of the ControlButton to the parent layout */
    public void cloneButton(){
        ControlData cloneData = new ControlData(getProperties());
        cloneData.dynamicX = "0.5 * ${screen_width}";
        cloneData.dynamicY = "0.5 * ${screen_height}";
        ((ControlLayout) getParent()).addControlButton(cloneData);
    }

    /** Remove any trace of this button from the layout */
    public void removeButton() {
        getControlLayoutParent().getLayout().mControlDataList.remove(getProperties());
        getControlLayoutParent().removeView(this);
    }


    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        // Android splits touches between views, but two fingers on the same
        // control still share a stream. Only the last one releases the key.
        if (event.getPointerCount() > 1 && CallbackBridge.hasNativeInputBackend()) {
            if (event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN) return true;
            if (event.getActionMasked() == MotionEvent.ACTION_POINTER_UP) {
                if (event.getActionIndex() == 0) {
                    lastLookX = event.getX(1);
                    lastLookY = event.getY(1);
                }
                return true;
            }
        }
        switch (event.getActionMasked()){
            case MotionEvent.ACTION_MOVE:
                //Send the event to be taken as a mouse action
                if(getProperties().passThruEnabled && CallbackBridge.isGrabbing()){
                    if (CallbackBridge.hasNativeInputBackend()) {
                        // Horizon has no MinecraftGLSurface. Use deltas local to this
                        // button so dragging attack never steals the other look finger.
                        float scale = LauncherPreferences.PREF_TOUCHSCREEN_SENSITIVITY;
                        float dx = event.getX() - lastLookX, dy = event.getY() - lastLookY;
                        if (dx != 0 || dy != 0) CallbackBridge.sendCursorDelta(dx * scale, dy * scale);
                        lastLookX = event.getX();
                        lastLookY = event.getY();
                    } else {
                        View gameSurface = getControlLayoutParent().getGameSurface();
                        if(gameSurface != null) gameSurface.dispatchTouchEvent(event);
                    }
                }

                //If out of bounds
                if(event.getX() < getControlView().getLeft() || event.getX() > getControlView().getRight() ||
                        event.getY() < getControlView().getTop()  || event.getY() > getControlView().getBottom()){
                    if(getProperties().isSwipeable && !mIsPointerOutOfBounds){
                        //Remove keys
                        if(!triggerToggle()) {
                            sendKeyPresses(false);
                        }
                    }
                    mIsPointerOutOfBounds = true;
                    getControlLayoutParent().onTouch(this, event);
                    break;
                }

                //Else if we now are in bounds
                if(mIsPointerOutOfBounds) {
                    getControlLayoutParent().onTouch(this, event);
                    //RE-press the button
                    if(getProperties().isSwipeable && !getProperties().isToggle){
                        sendKeyPresses(true);
                    }
                }
                mIsPointerOutOfBounds = false;
                break;

            case MotionEvent.ACTION_DOWN: // 0
            case MotionEvent.ACTION_POINTER_DOWN: // 5
                lastLookX = event.getX();
                lastLookY = event.getY();
                if(!getProperties().isToggle){
                    sendKeyPresses(true);
                }
                break;

            case MotionEvent.ACTION_UP: // 1
            case MotionEvent.ACTION_CANCEL: // 3
            case MotionEvent.ACTION_POINTER_UP: // 6
                if(getProperties().passThruEnabled && !CallbackBridge.hasNativeInputBackend()){
                    View gameSurface = getControlLayoutParent().getGameSurface();
                    if(gameSurface != null) gameSurface.dispatchTouchEvent(event);
                }
                if(mIsPointerOutOfBounds) getControlLayoutParent().onTouch(this, event);
                mIsPointerOutOfBounds = false;

                if (event.getActionMasked() == MotionEvent.ACTION_CANCEL && mProperties.isToggle
                        && CallbackBridge.hasNativeInputBackend()) break;
                if(!triggerToggle()) {
                    sendKeyPresses(false);
                }
                break;

            default:
                return false;
        }

        return super.onTouchEvent(event);
    }



    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    public boolean triggerToggle(){
        //returns true a the toggle system is triggered
        if(mProperties.isToggle){
            mIsToggled = !mIsToggled;
            invalidate();
            sendKeyPresses(mIsToggled);
            return true;
        }
        return false;
    }

    @Override protected void onDetachedFromWindow() {
        if (mIsToggled && CallbackBridge.hasNativeInputBackend()) {
            mIsToggled = false;
            sendKeyPresses(false);
        }
        super.onDetachedFromWindow();
    }

    public void sendKeyPresses(boolean isDown){
        setActivated(isDown);
        boolean appMenuHandled = false;
        boolean nativeInput = CallbackBridge.hasNativeInputBackend();
        int[] codes = mProperties.keycodes;
        keys: for(int i = 0; i < codes.length; ++i){
            int keycode = codes[i];
            if (nativeInput) {
                if (keycode == GLFW_KEY_UNKNOWN) continue;
                for (int j = 0; j < i; ++j) if (codes[j] == keycode) continue keys;
            }
            if(keycode >= GLFW_KEY_UNKNOWN){
                sendKeyPress(keycode, EfficientAndroidLWJGLKeycode.getLwjglChar(keycode), CallbackBridge.getCurrentMods(), isDown);
                CallbackBridge.setModifiers(keycode, isDown);
            }else{
                // Imported layouts sometimes contain the menu action in every keycode slot.
                // It is a UI command, not a repeatable game input, so dispatch it only once.
                if (keycode == ControlData.SPECIALBTN_MENU) {
                    if (appMenuHandled) continue;
                    appMenuHandled = true;
                }
                Log.i("punjabilauncher", "sendSpecialKey("+keycode+","+isDown+")");
                sendSpecialKey(keycode, isDown);
            }
        }
    }

    private void sendSpecialKey(int keycode, boolean isDown){
        switch (keycode) {
            case ControlData.SPECIALBTN_KEYBOARD:
                if(isDown && !CallbackBridge.requestNativeKeyboard()) MainActivity.switchKeyboardState();
                break;

            case ControlData.SPECIALBTN_KEYBOARDPAN:
                if(isDown && !CallbackBridge.requestNativeKeyboard()) MainActivity.switchKeyboardState(true);
                break;

            case ControlData.SPECIALBTN_TOGGLECTRL:
                if(isDown)getControlLayoutParent().toggleControlVisible();
                break;

            case ControlData.SPECIALBTN_VIRTUALMOUSE:
                if(isDown && !CallbackBridge.toggleNativeMouse()) MainActivity.toggleMouse(getContext());
                break;

            case ControlData.SPECIALBTN_MOUSEPRI:
                sendMouseButton(LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_LEFT, isDown);
                break;

            case ControlData.SPECIALBTN_MOUSEMID:
                sendMouseButton(LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_MIDDLE, isDown);
                break;

            case ControlData.SPECIALBTN_MOUSESEC:
                sendMouseButton(LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_RIGHT, isDown);
                break;

            case ControlData.SPECIALBTN_SCROLLDOWN:
                if (!isDown) CallbackBridge.sendScroll(0, 1d);
                break;

            case ControlData.SPECIALBTN_SCROLLUP:
                if (!isDown) CallbackBridge.sendScroll(0, -1d);
                break;
            case ControlData.SPECIALBTN_MENU:
                if (isDown) mControlLayout.notifyAppMenu();
                break;
        }
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }
}
