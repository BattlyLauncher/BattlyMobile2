package net.kdt.pojavlaunch;

import static net.kdt.pojavlaunch.MainActivity.touchCharInput;
import static net.kdt.pojavlaunch.Tools.LOCAL_RENDERER;
import static net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_MOUSE_GRAB_FORCE;
import static net.kdt.pojavlaunch.utils.MCOptionUtils.getMcScale;
import static org.lwjgl.glfw.CallbackBridge.sendMouseButton;
import static org.lwjgl.glfw.CallbackBridge.windowHeight;
import static org.lwjgl.glfw.CallbackBridge.windowWidth;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.os.Build;
import android.system.ErrnoException;
import android.system.Os;
import android.util.AttributeSet;
import android.util.Log;
import android.view.Display;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

import net.kdt.pojavlaunch.customcontrols.ControlLayout;
import net.kdt.pojavlaunch.customcontrols.gamepad.DefaultDataProvider;
import net.kdt.pojavlaunch.customcontrols.gamepad.Gamepad;
import net.kdt.pojavlaunch.customcontrols.gamepad.ControllerTypeResolver;
import net.kdt.pojavlaunch.customcontrols.gamepad.ControllerInputSettings;
import net.kdt.pojavlaunch.customcontrols.gamepad.ControllerInputVisualizer;
import net.kdt.pojavlaunch.customcontrols.gamepad.ControllerRemapperBridge;
import net.kdt.pojavlaunch.customcontrols.gamepad.direct.DirectGamepad;
import net.kdt.pojavlaunch.customcontrols.gamepad.direct.DirectGamepadEnableHandler;
import net.kdt.pojavlaunch.customcontrols.mouse.AbstractTouchpad;
import net.kdt.pojavlaunch.customcontrols.mouse.CursorCoordinates;
import net.kdt.pojavlaunch.customcontrols.mouse.AndroidPointerCapture;
import net.kdt.pojavlaunch.customcontrols.mouse.PhysicalMouseButtons;
import net.kdt.pojavlaunch.customcontrols.mouse.InGUIEventProcessor;
import net.kdt.pojavlaunch.customcontrols.mouse.InGameEventProcessor;
import net.kdt.pojavlaunch.customcontrols.mouse.TouchEventProcessor;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.utils.DisplayRefreshRateUtils;
import net.kdt.pojavlaunch.utils.FramePacingPolicy;
import net.kdt.pojavlaunch.utils.JREUtils;
import net.kdt.pojavlaunch.utils.MCOptionUtils;
import net.kdt.pojavlaunch.utils.TouchControllerUtils;

import org.libsdl.app.SDLActivity;
import org.libsdl.app.SDLControllerManager;
import org.lwjgl.glfw.CallbackBridge;


import fr.spse.gamepad_remapper.GamepadHandler;
import fr.spse.gamepad_remapper.RemapperManager;
import fr.spse.gamepad_remapper.RemapperView;

/**
 * Class dealing with showing minecraft surface and taking inputs to dispatch them to minecraft
 */
public class MinecraftGLSurface extends View implements GrabListener, DirectGamepadEnableHandler {
    private final net.kdt.pojavlaunch.customcontrols.keyboard.PhysicalKeyboardInput mPhysicalKeyboard =
            new net.kdt.pojavlaunch.customcontrols.keyboard.PhysicalKeyboardInput();
    private final android.hardware.input.InputManager.InputDeviceListener mKeyboardDevices =
            new android.hardware.input.InputManager.InputDeviceListener() {
                @Override public void onInputDeviceAdded(int id) {}
                @Override public void onInputDeviceChanged(int id) {}
                @Override public void onInputDeviceRemoved(int id) { mPhysicalKeyboard.releaseDevice(id); }
            };

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        android.hardware.input.InputManager inputs = (android.hardware.input.InputManager)
                getContext().getSystemService(Context.INPUT_SERVICE);
        if (inputs != null) inputs.registerInputDeviceListener(mKeyboardDevices,
                new android.os.Handler(android.os.Looper.getMainLooper()));
    }

    @Override protected void onDetachedFromWindow() {
        android.hardware.input.InputManager inputs = (android.hardware.input.InputManager)
                getContext().getSystemService(Context.INPUT_SERVICE);
        if (inputs != null) inputs.unregisterInputDeviceListener(mKeyboardDevices);
        mPhysicalKeyboard.releaseAll();
        super.onDetachedFromWindow();
    }
    private static final PhysicalMouseButtons PHYSICAL_MOUSE =
            new PhysicalMouseButtons(CallbackBridge::sendMouseButton);

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus) {
            PHYSICAL_MOUSE.releaseAll();
            mPhysicalKeyboard.releaseAll();
        }
    }
    /* Gamepad object for gamepad inputs, instantiated on need */
    private GamepadHandler mGamepadHandler;
    /* The RemapperView.Builder object allows you to set which buttons to remap */
    private final RemapperView.Builder mRemapperViewBuilder = new RemapperView.Builder(null)
            .remapA(true)
            .remapB(true)
            .remapX(true)
            .remapY(true)

            .remapLeftJoystick(true)
            .remapRightJoystick(true)
            .remapStart(true)
            .remapSelect(true)
            .remapLeftShoulder(true)
            .remapRightShoulder(true)
            .remapLeftTrigger(true)
            .remapRightTrigger(true)
            .remapDpad(true);
    private RemapperManager mInputManager;
    private String mInputManagerDescriptor;

    /* Sensitivity, adjusted according to screen size */
    private final double mSensitivityFactor = (1.4 * (1080f/ Tools.getDisplayMetrics((Activity) getContext()).heightPixels));

    /* Surface ready listener, used by the activity to launch minecraft */
    SurfaceReadyListener mSurfaceReadyListener = null;
    final Object mSurfaceReadyListenerLock = new Object();
    Runnable mFirstFrameListener = null;
    boolean mFirstFrameReported = false;
    private static final int SURFACE_FRAME_PROBE_SIZE = 24;
    private static final int SURFACE_FRAME_PROBE_INTERVAL_MS = 250;
    private static final int SURFACE_FRAME_PROBE_MAX_ATTEMPTS = 80;
    private Runnable mSurfaceViewFrameProbe = null;
    private int mSurfaceViewFrameProbeAttempts = 0;
    /* View holding the surface, either a SurfaceView or a TextureView */
    View mSurface;
    String TAG = "MinecraftGLSurface";

    private final InGameEventProcessor mIngameProcessor = new InGameEventProcessor(mSensitivityFactor);
    private final InGUIEventProcessor mInGUIProcessor = new InGUIEventProcessor(this);
    private TouchEventProcessor mCurrentTouchProcessor = mInGUIProcessor;
    private AndroidPointerCapture mPointerCapture;

    public void setLauncherMenuOpen(boolean open) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || mPointerCapture == null) return;
        if (open) PHYSICAL_MOUSE.releaseAll();
        mPointerCapture.setLauncherMenuOpen(open);
    }
    private boolean mLastGrabState = false;
    public static boolean sdlEnabled = false;
    private static boolean sdlWindowBridgeEnabled = false;
    private static volatile boolean sdlInputBridgeEnabled = false;
    boolean useSurfaceView = LauncherPreferences.PREF_USE_ALTERNATE_SURFACE;

    public MinecraftGLSurface(Context context) {
        this(context, null);
    }

    public MinecraftGLSurface(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        setFocusable(true);
        // Launching from the touchscreen must not prevent the physical mouse from taking focus.
        setFocusableInTouchMode(true);
        CallbackBridge.setDirectGamepadEnableHandler(this);
        SDLControllerManager.setDirectGamepadEnableHandler(this);
    }

    public static void setSdlWindowBridgeEnabled(boolean enabled) {
        sdlWindowBridgeEnabled = enabled;
    }

    public static boolean isSdlWindowBridgeEnabled() {
        return sdlWindowBridgeEnabled;
    }

    public static void setSdlInputBridgeEnabled(boolean enabled) {
        sdlInputBridgeEnabled = enabled;
    }

    public static boolean isSdlInputBridgeEnabled() {
        return sdlInputBridgeEnabled;
    }

    @RequiresApi(api = Build.VERSION_CODES.O)
    private void setUpPointerCapture(AbstractTouchpad touchpad) {
        if(mPointerCapture != null) mPointerCapture.detach();
        mPointerCapture = new AndroidPointerCapture(touchpad, this);
    }

    /** Initialize the view and all its settings
     * @param isAlreadyRunning set to true to tell the view that the game is already running
     *                         (only updates the window without calling the start listener)
     * @param touchpad the optional cursor-emulating touchpad, used for touch event processing
     *                 when the cursor is not grabbed
     */
    public void start(boolean isAlreadyRunning, AbstractTouchpad touchpad){
        if(Tools.isAndroid8OrHigher()) setUpPointerCapture(touchpad);
        mInGUIProcessor.setAbstractTouchpad(touchpad);
        useSurfaceView = FramePacingPolicy.useSurfaceView(
                LauncherPreferences.PREF_USE_ALTERNATE_SURFACE, LOCAL_RENDERER);
        Log.i(TAG, "Minecraft surface backend: " + (useSurfaceView ? "SurfaceView" : "TextureView")
                + ", renderer=" + LOCAL_RENDERER);
        if (LauncherPreferences.PREF_USE_ALTERNATE_SURFACE && !useSurfaceView) {
            Logger.appendToLog("Info: Alternate SurfaceView disabled automatically for "
                    + Build.MANUFACTURER + " " + Build.MODEL + " on Android "
                    + Build.VERSION.SDK_INT + " to prevent rotated game output");
        }
        if(useSurfaceView){
            SurfaceView surfaceView = new SurfaceView(getContext());
            mSurface = surfaceView;

            surfaceView.getHolder().addCallback(new SurfaceHolder.Callback() {
                private boolean isCalled = isAlreadyRunning;
                @Override
                public void surfaceCreated(@NonNull SurfaceHolder holder) {
                    if (sdlWindowBridgeEnabled) {
                        SDLActivity.attachExternalSurface(holder.getSurface(),
                                surfaceView.getWidth(), surfaceView.getHeight(), false);
                    }
                    if(isCalled) {
                        JREUtils.setupBridgeWindow(surfaceView.getHolder().getSurface());
                        startSurfaceViewFirstFrameProbe(surfaceView);
                        return;
                    }
                    isCalled = true;

                    realStart(surfaceView.getHolder().getSurface());
                    startSurfaceViewFirstFrameProbe(surfaceView);
                }

                @Override
                public void surfaceChanged(@NonNull SurfaceHolder holder, int format, int width, int height) {
                    refreshSize();
                }

                @Override
                public void surfaceDestroyed(@NonNull SurfaceHolder holder) {
                    if (sdlWindowBridgeEnabled) {
                        SDLActivity.detachExternalSurface(holder.getSurface());
                    }
                    cancelSurfaceViewFirstFrameProbe();
                }
            });

            ((ViewGroup)getParent()).addView(surfaceView);
        }else{
            TextureView textureView = new TextureView(getContext());
            textureView.setOpaque(true);
            textureView.setAlpha(1.0f);
            mSurface = textureView;

            textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                private boolean isCalled = isAlreadyRunning;
                private Surface sdlSurface;
                @Override
                public void onSurfaceTextureAvailable(@NonNull SurfaceTexture surface, int width, int height) {
                    Surface tSurface = new Surface(surface);
                    if (sdlWindowBridgeEnabled) {
                        sdlSurface = tSurface;
                        SDLActivity.attachExternalSurface(tSurface, width, height, isCalled);
                    }
                    if(isCalled) {
                        JREUtils.setupBridgeWindow(tSurface);
                        return;
                    }
                    isCalled = true;

                    realStart(tSurface);
                }

                @Override
                public void onSurfaceTextureSizeChanged(@NonNull SurfaceTexture surface, int width, int height) {
                    refreshSize();
                }

                @Override
                public boolean onSurfaceTextureDestroyed(@NonNull SurfaceTexture surface) {
                    if (sdlSurface != null) {
                        SDLActivity.detachExternalTexture(sdlSurface, surface);
                        sdlSurface = null;
                        return false; // SDL's worker releases both objects after EGL teardown.
                    }
                    return true;
                }

                @Override
                public void onSurfaceTextureUpdated(@NonNull SurfaceTexture surface) {
                    reportFirstFrame();
                }
            });

            ((ViewGroup)getParent()).addView(textureView);
        }


    }

    /**
     * The touch event for both grabbed an non-grabbed mouse state on the touch screen
     * Does not cover the virtual mouse touchpad
     */
    @Override
    @SuppressWarnings("accessibility")
    public boolean onTouchEvent(MotionEvent e) {
        // Kinda need to send this back to the layout
        if(((ControlLayout)getParent()).getModifiable()) return false;

        // Looking for a mouse to handle, won't have an effect if no mouse exists.
        for (int i = 0; i < e.getPointerCount(); i++) {
            int toolType = e.getToolType(i);
            if(toolType == MotionEvent.TOOL_TYPE_MOUSE) {
                if(Tools.isAndroid8OrHigher() &&
                        mPointerCapture != null) {
                    // Can't handleAutomaticCapture if mouse isn't captured
                    if (!CallbackBridge.isGrabbing() // Only capture if not in menu and user said so
                            && !PREF_MOUSE_GRAB_FORCE) {
                        // This returns true but we really can't consume this.
                        // Else we don't receive ACTION_MOVE
                        return !dispatchGenericMotionEvent(e);
                    }
                    mPointerCapture.handleAutomaticCapture();
                    return true;
                }
            }else if(toolType != MotionEvent.TOOL_TYPE_STYLUS) continue;

            // Mouse found
            if(CallbackBridge.isGrabbing()) return false;
            sendMenuCursorPosition(e.getX(i), e.getY(i));
            return true; //mouse event handled successfully
        }
        TouchControllerUtils.processTouchEvent(e, this);
        if (mIngameProcessor == null || mInGUIProcessor == null) return true;
        return mCurrentTouchProcessor.processTouchEvent(e);
    }

    private void sendMenuCursorPosition(float x, float y) {
        CallbackBridge.sendCursorPos(
                CursorCoordinates.toGame(x, getWidth(), CallbackBridge.windowWidth, LauncherPreferences.PREF_SCALE_FACTOR),
                CursorCoordinates.toGame(y, getHeight(), CallbackBridge.windowHeight, LauncherPreferences.PREF_SCALE_FACTOR));
    }

    private void createGamepad(View contextView, InputDevice inputDevice) {
        boolean useNativeInput = ControllerInputSettings.shouldUseNativeInput(
                LauncherPreferences.PREF_GAMEPAD_INPUT_MODE,
                CallbackBridge.sGamepadDirectInput || sdlEnabled);
        if(useNativeInput && !sdlEnabled) {
            ControllerTypeResolver.Style style = ControllerTypeResolver.Style.fromPreference(
                    LauncherPreferences.DEFAULT_PREF.getString(ControllerTypeResolver.PREFERENCE_KEY, "auto"));
            mGamepadHandler = new DirectGamepad(inputDevice, style);
        }else if(!useNativeInput) {
            ControllerTypeResolver.Style style = ControllerTypeResolver.Style.fromPreference(
                    LauncherPreferences.DEFAULT_PREF.getString(ControllerTypeResolver.PREFERENCE_KEY, "auto"));
            mGamepadHandler = new Gamepad(contextView, inputDevice, DefaultDataProvider.INSTANCE, true, style);
        }else mGamepadHandler = (code, value) -> {}; // Ensure it isn't null while also not processing the events.
    }

    private RemapperManager getInputManager(InputDevice device) {
        String descriptor = device == null ? "" : device.getDescriptor();
        if (mInputManager == null || !descriptor.equals(mInputManagerDescriptor)) {
            ControllerRemapperBridge.ensureProfile(getContext(), device);
            mInputManager = new RemapperManager(getContext(), mRemapperViewBuilder);
            mInputManagerDescriptor = descriptor;
        }
        return mInputManager;
    }

    private boolean routesGamepadThroughSdl() {
        return sdlEnabled && ControllerInputSettings.shouldUseNativeInput(
                LauncherPreferences.PREF_GAMEPAD_INPUT_MODE, true);
    }

    /**
     * The event for mouse/joystick movements
     */
    @SuppressLint("NewApi")
    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        boolean gamepadEvent = Gamepad.isGamepadEvent(event);
        if (gamepadEvent) ControllerInputVisualizer.onMotionEvent(event);
        if(routesGamepadThroughSdl() && gamepadEvent) {
            final MotionEvent copy = MotionEvent.obtain(event);
            PojavApplication.sExecutorService.execute(()->{
                try {
                    MainActivity.motionListener.onGenericMotion(this, copy);
                    copy.recycle();
                } catch (Throwable ignored) {
                    Log.e(TAG, "SDL failed to send motionevent!");
                }
            });
            return true;
        }
        if(gamepadEvent){
            if(mGamepadHandler == null) createGamepad(this, event.getDevice());
            getInputManager(event.getDevice()).handleMotionEventInput(
                    getContext(), event, mGamepadHandler);
            return true;
        }

        // A joystick event must be consumed before View dispatch. Calling super first lets
        // Android synthesize compatibility DPAD keys for stick movement on DualShock/DualSense;
        // those fake keys then execute the user's DPAD bindings (chat, F5, etc.).
        super.dispatchGenericMotionEvent(event);
        int mouseCursorIndex = -1;

        for(int i = 0; i < event.getPointerCount(); i++) {
            if(event.getToolType(i) != MotionEvent.TOOL_TYPE_MOUSE && event.getToolType(i) != MotionEvent.TOOL_TYPE_STYLUS ) continue;
            // Mouse found
            mouseCursorIndex = i;
            break;
        }
        if (mouseCursorIndex == -1 && event.getPointerCount() > 0
                && net.kdt.pojavlaunch.customcontrols.mouse.PhysicalMouseInput.isMouseSource(event.getSource())) {
            mouseCursorIndex = 0;
        }
        if(mouseCursorIndex == -1) return false; // we cant consoom that, theres no mice!

        if (mPointerCapture != null && net.kdt.pojavlaunch.customcontrols.mouse.PhysicalMouseInput.isMouseEvent(event)) {
            mPointerCapture.onPhysicalMouseMotion();
        }
        // Make sure we grabbed the mouse if necessary
        if (mPointerCapture != null && CallbackBridge.isGrabbing()) {
            mPointerCapture.handleAutomaticCapture();
        }
        updateGrabState(CallbackBridge.isGrabbing());
        if (!CallbackBridge.isGrabbing()
                && (event.getActionMasked() == MotionEvent.ACTION_BUTTON_PRESS
                || event.getActionMasked() == MotionEvent.ACTION_BUTTON_RELEASE
                || event.getActionMasked() == MotionEvent.ACTION_SCROLL)) {
            // Android may coalesce hover events. Click at this event's position, not the previous hover.
            sendMenuCursorPosition(event.getX(mouseCursorIndex), event.getY(mouseCursorIndex));
        }
        switch(event.getActionMasked()) {
            case MotionEvent.ACTION_HOVER_MOVE:
            case MotionEvent.ACTION_MOVE:
                if (CallbackBridge.isGrabbing()) {
                    CallbackBridge.sendCursorPos(event.getX(mouseCursorIndex) * LauncherPreferences.PREF_SCALE_FACTOR,
                            event.getY(mouseCursorIndex) * LauncherPreferences.PREF_SCALE_FACTOR);
                } else {
                    sendMenuCursorPosition(event.getX(mouseCursorIndex), event.getY(mouseCursorIndex));
                }
                return true;
            case MotionEvent.ACTION_SCROLL:
                CallbackBridge.sendScroll(event.getAxisValue(MotionEvent.AXIS_HSCROLL), event.getAxisValue(MotionEvent.AXIS_VSCROLL));
                return true;
            case MotionEvent.ACTION_BUTTON_PRESS:
                return sendMouseButtonUnconverted(event.getDeviceId(), event.getActionButton(),true);
            case MotionEvent.ACTION_BUTTON_RELEASE:
                return sendMouseButtonUnconverted(event.getDeviceId(), event.getActionButton(),false);
            default:
                return false;
        }
    }

    /** The event for keyboard/ gamepad button inputs */
    @Override
    public boolean onKeyPreIme(int keyCode, KeyEvent event) {
        // A dismissed IME can still consume the first key through its stale connection.
        if (!CallbackBridge.isGrabbing()
                && event.isFromSource(InputDevice.SOURCE_KEYBOARD)
                && (event.getFlags() & KeyEvent.FLAG_SOFT_KEYBOARD) == 0
                && keyCode != KeyEvent.KEYCODE_BACK && keyCode != KeyEvent.KEYCODE_UNKNOWN
                && processKeyEvent(event)) return true;
        return super.onKeyPreIme(keyCode, event);
    }

    public boolean processKeyEvent(KeyEvent event) {
        ControllerInputVisualizer.onKeyEvent(event);
        //Log.i("KeyEvent", event.toString());

        //Filtering useless events by order of probability
        int eventKeycode = event.getKeyCode();
        if(eventKeycode == KeyEvent.KEYCODE_UNKNOWN) return true;
        if(eventKeycode == KeyEvent.KEYCODE_VOLUME_DOWN) return false;
        if(eventKeycode == KeyEvent.KEYCODE_VOLUME_UP) return false;
        if (event.getRepeatCount() != 0 && eventKeycode != KeyEvent.KEYCODE_DEL) {
            if (!CallbackBridge.isGrabbing() && event.isFromSource(InputDevice.SOURCE_KEYBOARD)
                    && (event.getFlags() & KeyEvent.FLAG_SOFT_KEYBOARD) == 0) {
                EfficientAndroidLWJGLKeycode.execKey(event, -1);
            }
            return true;
        }
        int action = event.getAction();
        if(action == KeyEvent.ACTION_MULTIPLE) return true;
        // Ignore the cancelled up events. They occur when the user switches layouts.
        // In accordance with https://developer.android.com/reference/android/view/KeyEvent#FLAG_CANCELED
        if(action == KeyEvent.ACTION_UP &&
                (event.getFlags() & KeyEvent.FLAG_CANCELED) != 0) {
            mPhysicalKeyboard.process(event, false);
            return true;
        }

        //Sometimes, key events comes from SOME keys of the software keyboard
        //Even weirder, is is unknown why a key or another is selected to trigger a keyEvent
        if((event.getFlags() & KeyEvent.FLAG_SOFT_KEYBOARD) == KeyEvent.FLAG_SOFT_KEYBOARD){
            if (eventKeycode == KeyEvent.KEYCODE_DEL && isSdlInputBridgeEnabled()) {
                if (action == KeyEvent.ACTION_DOWN) SDLActivity.sendSoftBackspace();
                return true;
            }
            if(eventKeycode == KeyEvent.KEYCODE_ENTER) {
                if (isSdlInputBridgeEnabled()) {
                    SDLActivity.submitSoftReturnKey();
                }
                return true;
            }
            touchCharInput.dispatchKeyEvent(event);
            return true;
        }

        //Sometimes, key events may come from the mouse
        if(( (event.getSource() & InputDevice.SOURCE_MOUSE_RELATIVE) == InputDevice.SOURCE_MOUSE_RELATIVE
                ||   (event.getSource() & InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE)  ){
            int mouseButton = PhysicalMouseButtons.fromKey(eventKeycode, event.getScanCode());
            if (mouseButton != 0) {
                return sendMouseButtonUnconverted(event.getDeviceId(), mouseButton,
                        event.getAction() == KeyEvent.ACTION_DOWN);
            }
        }
        // Android bundles in garbage KeyEvents for compatibility with old apps
        // that don't have controller code so we are, checking for em.
        boolean isGamepadEvent = Gamepad.isGamepadEvent(event);
        if (routesGamepadThroughSdl() && isGamepadEvent) {
            final KeyEvent copy = new KeyEvent(event);
            PojavApplication.sExecutorService.execute(() -> {
                try {
                    SDLActivity.handleKeyEvent(this, eventKeycode, copy, null);
                } catch (Throwable ignored) {
                    Log.e(TAG, "SDL failed to send keyevent!");
                }
            });
            return true;
        }
        if(isGamepadEvent){
            if(mGamepadHandler == null) createGamepad(this, event.getDevice());

            // DualShock/DualSense expose their real D-pad through HAT_X/HAT_Y. Android may also
            // synthesize DPAD KeyEvents from analog movement without marking them FLAG_FALLBACK.
            // Consume that duplicate key path; the physical D-pad remains handled by HAT axes.
            InputDevice controller = event.getDevice();
            boolean hasHatDpad = controller != null
                    && controller.getMotionRange(MotionEvent.AXIS_HAT_X) != null
                    && controller.getMotionRange(MotionEvent.AXIS_HAT_Y) != null;
            if (ControllerInputSettings.shouldSuppressDuplicateDpadKey(
                    eventKeycode, event.getFlags(), hasHatDpad)) {
                Log.i(TAG, "Ignoring synthetic controller DPAD key "
                        + KeyEvent.keyCodeToString(eventKeycode));
                return true;
            }

            if (event.getAction() == KeyEvent.ACTION_DOWN
                    && eventKeycode >= KeyEvent.KEYCODE_DPAD_UP
                    && eventKeycode <= KeyEvent.KEYCODE_DPAD_CENTER) {
                String device = event.getDevice() == null ? "unknown" : event.getDevice().getName();
                String message = "[Battly/Gamepad] key device=" + device
                        + " code=" + KeyEvent.keyCodeToString(eventKeycode)
                        + " source=0x" + Integer.toHexString(event.getSource())
                        + " flags=0x" + Integer.toHexString(event.getFlags())
                        + " scan=" + event.getScanCode();
                Log.i(TAG, message);
                System.out.println(message);
            }

            getInputManager(event.getDevice()).handleKeyEventInput(
                    getContext(), event, mGamepadHandler);
            return true;
        }

        if (mPhysicalKeyboard.process(event, CallbackBridge.isGrabbing())) return true;
        int index = EfficientAndroidLWJGLKeycode.getIndexByKey(eventKeycode);
        if (EfficientAndroidLWJGLKeycode.containsIndex(index)
                || (event.isFromSource(InputDevice.SOURCE_KEYBOARD)
                && EfficientAndroidLWJGLKeycode.printableCharacter(event) != 0)) {
            EfficientAndroidLWJGLKeycode.execKey(event, index);
            return true;
        }

        // Some events will be generated an infinite number of times when no consumed
        return (event.getFlags() & KeyEvent.FLAG_FALLBACK) == KeyEvent.FLAG_FALLBACK;
    }

    /** Convert the mouse button, then send it
     * @return Whether the event was processed
     */
    public static boolean sendMouseButtonUnconverted(int button, boolean status) {
        return sendMouseButtonUnconverted(-1, button, status);
    }

    public static boolean sendMouseButtonUnconverted(int deviceId, int button, boolean status) {
        return PHYSICAL_MOUSE.send(deviceId, button, status);
    }

    /** Called when the size need to be set at any point during the surface lifecycle **/
    public void refreshSize(){
        refreshSize(false);
    }

    /** Same as refreshSize, but allows you to force an immediate size update **/
    public void refreshSize(boolean immediate) {
        refreshSize(immediate, false);
    }

    private void refreshSize(boolean immediate, boolean preparingGame) {
        if(isInLayout() && !immediate) {
            post(this::refreshSize);
            return;
        }
        // Use the width and height of the View instead of display dimensions to avoid
        // getting squiched/stretched due to inconsistencies between the layout and
        // screen dimensions.
        int newWidth = Tools.getDisplayFriendlyRes(
                Math.max(getWidth(), getHeight()), LauncherPreferences.PREF_SCALE_FACTOR);
        int newHeight = Tools.getDisplayFriendlyRes(
                Math.min(getWidth(), getHeight()), LauncherPreferences.PREF_SCALE_FACTOR);
        if (newHeight < 1 || newWidth < 1) {
            Log.e("MGLSurface", String.format("Impossible resolution : %dx%d", newWidth, newHeight));
            return;
        }
        windowWidth = newWidth;
        windowHeight = newHeight;
        if(mSurface == null){
            Log.w("MGLSurface", "Attempt to refresh size on null surface");
            return;
        }
        if(useSurfaceView){
            SurfaceView view = (SurfaceView) mSurface;
            if(view.getHolder() != null){
                view.getHolder().setFixedSize(windowWidth, windowHeight);
            }
        }else{
            TextureView view = (TextureView)mSurface;
            if(view.getSurfaceTexture() != null){
                view.getSurfaceTexture().setDefaultBufferSize(windowWidth, windowHeight);
            }
        }

        // GLFW, SDL and the Android buffer must agree on one pixel size. Sending the
        // unscaled display size here caused modern LWJGL/SDL snapshots to render zoomed.
        if (sdlWindowBridgeEnabled) {
            SDLActivity.resizeExternalSurface(windowWidth, windowHeight, preparingGame);
        }

        CallbackBridge.sendUpdateWindowSize(windowWidth, windowHeight);

    }

    private void realStart(Surface surface){
        // Initial size set. Request immedate refresh, otherwise the initial width and height for the game
        // may be broken/unknown.
        refreshSize(true, true);
        // Report and request a real mode advertised by Android instead of the old fixed 60 Hz.
        android.view.Display display = getDisplay();
        float currentHz = display == null ? 0f : display.getRefreshRate();
        float targetHz;
        if (getContext() instanceof Activity) {
            targetHz = DisplayRefreshRateUtils.requestMaximumSupportedRefreshRate(
                    (Activity) getContext());
        } else {
            targetHz = DisplayRefreshRateUtils.getMaximumSupportedRefreshRate(display);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            surface.setFrameRate(targetHz, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,
                    Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS);
        }
        try {
            // Samsung may expose only 60 Hz while the game process is being prepared,
            // then reveal the selected high-refresh mode once this surface exists.
            // Update the inherited JVM environment at the last safe point before launch.
            Os.setenv("BATTLY_DISPLAY_REFRESH_RATE", Float.toString(targetHz), true);
        } catch (ErrnoException error) {
            Log.w(TAG, "Unable to expose the display refresh rate to Minecraft", error);
        }
        Log.i(TAG, "Surface frame-rate: current=" + currentHz
                + " Hz, requested=" + targetHz + " Hz");

        //Load Minecraft options:
        // Modern RenderPearl versions parse this strictly as a boolean.
        MCOptionUtils.set("fullscreen", "false");
        MCOptionUtils.set("overrideWidth", String.valueOf(windowWidth));
        MCOptionUtils.set("overrideHeight", String.valueOf(windowHeight));
        MCOptionUtils.save();
        Logger.appendToLog("Info: Frame pacing: surface=" + (useSurfaceView ? "SurfaceView" : "TextureView")
                + ", displayTarget=" + targetHz + " Hz, forceVsync=" + LauncherPreferences.PREF_FORCE_VSYNC
                + ", zinkVsync=" + LauncherPreferences.PREF_VSYNC_IN_ZINK
                + ", gameVsync=" + MCOptionUtils.get("enableVsync")
                + ", gameMaxFps=" + MCOptionUtils.get("maxFps"));
        getMcScale();

        JREUtils.setupBridgeWindow(surface);

        new Thread(() -> {
            try {
                // Wait until the listener is attached
                synchronized(mSurfaceReadyListenerLock) {
                    if(mSurfaceReadyListener == null) mSurfaceReadyListenerLock.wait();
                }

                mSurfaceReadyListener.isReady();
            } catch (Throwable e) {
                Tools.showError(getContext(), e, true);
            }
        }, "JVM Main thread").start();
    }

    private void reportFirstFrame() {
        if (mFirstFrameReported) {
            return;
        }
        mFirstFrameReported = true;
        cancelSurfaceViewFirstFrameProbe();
        Runnable listener = mFirstFrameListener;
        if (listener != null) {
            post(listener);
        }
    }

    private void startSurfaceViewFirstFrameProbe(SurfaceView surfaceView) {
        cancelSurfaceViewFirstFrameProbe();
        mSurfaceViewFrameProbeAttempts = 0;
        mSurfaceViewFrameProbe = () -> probeSurfaceViewFirstFrame(surfaceView);
        Tools.MAIN_HANDLER.postDelayed(mSurfaceViewFrameProbe, SURFACE_FRAME_PROBE_INTERVAL_MS);
    }

    private void cancelSurfaceViewFirstFrameProbe() {
        if (mSurfaceViewFrameProbe != null) {
            Tools.MAIN_HANDLER.removeCallbacks(mSurfaceViewFrameProbe);
            mSurfaceViewFrameProbe = null;
        }
    }

    private void probeSurfaceViewFirstFrame(SurfaceView surfaceView) {
        if (mFirstFrameReported || mSurfaceViewFrameProbe == null) {
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            if (++mSurfaceViewFrameProbeAttempts >= SURFACE_FRAME_PROBE_MAX_ATTEMPTS) {
                Log.w(TAG, "SurfaceView first-frame probe unavailable on this Android version; hiding launcher overlay.");
                reportFirstFrame();
            } else {
                Tools.MAIN_HANDLER.postDelayed(mSurfaceViewFrameProbe, SURFACE_FRAME_PROBE_INTERVAL_MS);
            }
            return;
        }
        if (!surfaceView.isAttachedToWindow()
                || surfaceView.getWidth() <= 0
                || surfaceView.getHeight() <= 0
                || surfaceView.getHolder() == null
                || surfaceView.getHolder().getSurface() == null
                || !surfaceView.getHolder().getSurface().isValid()) {
            scheduleNextSurfaceViewProbe();
            return;
        }

        Bitmap bitmap = Bitmap.createBitmap(
                SURFACE_FRAME_PROBE_SIZE,
                SURFACE_FRAME_PROBE_SIZE,
                Bitmap.Config.ARGB_8888);
        try {
            PixelCopy.request(surfaceView, bitmap, result -> {
                try {
                    if (result == PixelCopy.SUCCESS && bitmapHasVisibleGameContent(bitmap)) {
                        reportFirstFrame();
                    } else {
                        scheduleNextSurfaceViewProbe();
                    }
                } finally {
                    bitmap.recycle();
                }
            }, Tools.MAIN_HANDLER);
        } catch (IllegalArgumentException e) {
            bitmap.recycle();
            scheduleNextSurfaceViewProbe();
        }
    }

    private void scheduleNextSurfaceViewProbe() {
        if (mFirstFrameReported || mSurfaceViewFrameProbe == null) {
            return;
        }
        mSurfaceViewFrameProbeAttempts++;
        if (mSurfaceViewFrameProbeAttempts >= SURFACE_FRAME_PROBE_MAX_ATTEMPTS) {
            Log.w(TAG, "SurfaceView first-frame probe timed out; hiding launcher overlay to avoid blocking the game.");
            reportFirstFrame();
            return;
        }
        Tools.MAIN_HANDLER.postDelayed(mSurfaceViewFrameProbe, SURFACE_FRAME_PROBE_INTERVAL_MS);
    }

    private boolean bitmapHasVisibleGameContent(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);

        int visiblePixels = 0;
        for (int color : pixels) {
            int alpha = (color >>> 24) & 0xff;
            int red = (color >>> 16) & 0xff;
            int green = (color >>> 8) & 0xff;
            int blue = color & 0xff;
            if (alpha > 32 && red + green + blue > 36) {
                visiblePixels++;
            }
        }
        return visiblePixels >= Math.max(8, pixels.length / 32);
    }

    @Override
    public void onGrabState(boolean isGrabbing) {
        post(()->updateGrabState(isGrabbing));
    }

    private TouchEventProcessor pickEventProcessor(boolean isGrabbing) {
        return isGrabbing ? mIngameProcessor : mInGUIProcessor;
    }

    private void updateGrabState(boolean isGrabbing) {
        if(mLastGrabState != isGrabbing) {
            mCurrentTouchProcessor.cancelPendingActions();
            CallbackBridge.resetSdlInputState();
            mCurrentTouchProcessor = pickEventProcessor(isGrabbing);
            mLastGrabState = isGrabbing;
        }
    }

    @Override
    public void onDirectGamepadEnabled() {
        post(()->{
            if(mGamepadHandler != null && mGamepadHandler instanceof Gamepad) {
                ((Gamepad)mGamepadHandler).removeSelf();
            }
            // Force gamepad recreation on next event
            mGamepadHandler = null;
        });
    }

    /** A small interface called when the listener is ready for the first time */
    public interface SurfaceReadyListener {
        void isReady();
    }

    public void setSurfaceReadyListener(SurfaceReadyListener listener){
        synchronized (mSurfaceReadyListenerLock) {
            mSurfaceReadyListener = listener;
            mSurfaceReadyListenerLock.notifyAll();
        }
    }

    public void setFirstFrameListener(Runnable listener) {
        mFirstFrameListener = listener;
        if (mFirstFrameReported && listener != null) {
            post(listener);
        }
    }
}
