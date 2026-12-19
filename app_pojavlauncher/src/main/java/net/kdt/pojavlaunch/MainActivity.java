package net.kdt.pojavlaunch;

import static net.kdt.pojavlaunch.Tools.currentDisplayMetrics;
import static net.kdt.pojavlaunch.Tools.dialogForceClose;
import static net.kdt.pojavlaunch.Tools.hasMods;
import static net.kdt.pojavlaunch.Tools.runMethodbyReflection;
import static net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_ENABLE_GYRO;
import static net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_SUSTAINED_PERFORMANCE;
import static net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_USE_ALTERNATE_SURFACE;
import static net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_VIRTUAL_MOUSE_START;
import static org.lwjgl.glfw.CallbackBridge.sendKeyPress;
import static org.lwjgl.glfw.CallbackBridge.windowHeight;
import static org.lwjgl.glfw.CallbackBridge.windowWidth;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.view.Gravity;

import androidx.annotation.Keep;
import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.kdt.LoggerView;
import com.google.android.gms.ads.nativead.NativeAd;

import net.kdt.pojavlaunch.battlyworlds.BattlyWorldsDialog;
import net.kdt.pojavlaunch.battlyworlds.BattlyWorldsAvatarLoader;
import net.kdt.pojavlaunch.battlyworlds.BattlyWorldsFeature;
import net.kdt.pojavlaunch.battlyworlds.BattlyWorldsInvites;
import net.kdt.pojavlaunch.battlysocial.BattlySocialManager;
import net.kdt.pojavlaunch.battlyworlds.BattlyWorldsManager;
import net.kdt.pojavlaunch.battlyworlds.BattlyWorldsPreferences;
import net.kdt.pojavlaunch.customcontrols.ControlButtonMenuListener;
import net.kdt.pojavlaunch.customcontrols.ControlData;
import net.kdt.pojavlaunch.customcontrols.ControlDeviceImageManager;
import net.kdt.pojavlaunch.customcontrols.ControlDrawerData;
import net.kdt.pojavlaunch.customcontrols.ControlJoystickData;
import net.kdt.pojavlaunch.customcontrols.ControlLayout;
import net.kdt.pojavlaunch.customcontrols.CustomControls;
import net.kdt.pojavlaunch.customcontrols.EditorExitable;
import net.kdt.pojavlaunch.customcontrols.gamepad.Gamepad;
import net.kdt.pojavlaunch.customcontrols.keyboard.LwjglCharSender;
import net.kdt.pojavlaunch.customcontrols.keyboard.SdlCharSender;
import net.kdt.pojavlaunch.customcontrols.keyboard.TouchCharInput;
import net.kdt.pojavlaunch.customcontrols.mouse.GyroControl;
import net.kdt.pojavlaunch.customcontrols.mouse.HotbarView;
import net.kdt.pojavlaunch.customcontrols.mouse.Touchpad;
import net.kdt.pojavlaunch.analytics.Telemetry;
import net.kdt.pojavlaunch.lifecycle.ContextExecutor;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.prefs.QuickSettingSideDialog;
import net.kdt.pojavlaunch.services.GameService;
import net.kdt.pojavlaunch.utils.JREUtils;
import net.kdt.pojavlaunch.utils.AdaptiveGraphicsPolicy;
import net.kdt.pojavlaunch.utils.GLInfoUtils;
import net.kdt.pojavlaunch.utils.MinecraftCompatibilityEngine;
import net.kdt.pojavlaunch.utils.MinecraftGraphicsBackendPolicy;
import net.kdt.pojavlaunch.utils.MobileGluesVersionPolicy;
import net.kdt.pojavlaunch.utils.RendererPluginRegistry;
import net.kdt.pojavlaunch.utils.ControllerProfileManager;
import net.kdt.pojavlaunch.utils.MCOptionUtils;
import net.kdt.pojavlaunch.utils.TouchControllerUtils;
import net.kdt.pojavlaunch.utils.BattlyClientCompat;
import net.kdt.pojavlaunch.utils.BattlyNativeAdHelper;
import net.kdt.pojavlaunch.utils.BattlyWorldsTrailerDialog;
import net.kdt.pojavlaunch.utils.VanillaPostShaderCompat;
import net.kdt.pojavlaunch.utils.ShaderRuntimeDetector;
import net.kdt.pojavlaunch.utils.LogTailReader;
import net.kdt.pojavlaunch.utils.GameHealthMonitor;

import org.libsdl.app.SDLActivity;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import org.libsdl.app.SDL;
import org.lwjgl.glfw.CallbackBridge;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.Objects;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;

public class MainActivity extends BaseActivity implements ControlButtonMenuListener, EditorExitable, ServiceConnection {
    public static volatile ClipboardManager GLOBAL_CLIPBOARD;
    public static final String TAG = "MainActivity";
    public static final String INTENT_MINECRAFT_VERSION = "intent_version";
    public static final String INTENT_WORLDS_GUEST = "intent_worlds_guest";
    public static final String INTENT_WORLDS_CONTENT = "intent_worlds_content";

    public File worldsGameDirectory() {
        return Tools.getGameDirPath(minecraftProfile);
    }
    private static final String FLOATING_SETTINGS_HIDDEN = "floatingGameSettingsHidden";
    private static final String FLOATING_SETTINGS_X = "floatingGameSettingsX";
    private static final String FLOATING_SETTINGS_Y = "floatingGameSettingsY";
    private boolean settingsSwipeCandidate;
    private boolean settingsSwipeConsumed;
    private float settingsSwipeX, settingsSwipeY;
    private static final int REQUEST_CONTROL_DEVICE_IMAGE = 6204;
    private static final int REQUEST_GAME_MICROPHONE_PERMISSION = 7291;
    private static final String PREF_GAME_MICROPHONE_PERMISSION_ASKED =
            "game_microphone_permission_asked";

    volatile public static boolean isInputStackCall;
    protected static View.OnGenericMotionListener motionListener = (v, event) -> false;

    public static TouchCharInput touchCharInput;
    private MinecraftGLSurface minecraftGLView;
    private static Touchpad touchpad;
    private LoggerView loggerView;
    private FrameLayout mContentFrame;
    private View mGameStartingOverlay;
    private TextView mGameStartingSubtitle;
    private ImageView mGameStartingLogo;
    private ProgressBar mGameStartingProgress;
    private FrameLayout mGameStartingAdContainer;
    private NativeAd mGameStartingNativeAd;
    private Runnable mPendingGameLaunch;
    private boolean mGameStartingAdLoadComplete;
    private boolean mGameStartingFirstFrameReady;
    private long mGameStartingShownAt;
    private final Runnable mFinishGameStartingOverlay = this::finishGameStartingOverlay;
    private static final long STARTING_OVERLAY_MIN_MS = 1200L;
    private static final long STARTING_AD_MAX_WAIT_MS = 1800L;
    private DrawerLayout drawerLayout;
    private View navDrawer;
    private ListView drawerActions;
    private TextView drawerTitle;
    private View mDrawerPullButton;
    private GyroControl mGyroControl = null;
    private ControlLayout mControlLayout;
    private net.kdt.pojavlaunch.replay.ReplayController mReplay;
    private boolean mGameForeground;
    private boolean mGameVisible;
    private String sessionControlPath;
    private HotbarView mHotbarView;
    private boolean mRendererAutoSelected;
    private String mAdaptiveGraphicsDiagnostic = "";
    private final MCOptionUtils.MCOptionListener mOptionListener = MCOptionUtils::getMcScale;
    private GameHealthMonitor mGameHealthMonitor;

    MinecraftProfile minecraftProfile;

    private ArrayAdapter<String> gameActionArrayAdapter;
    private AdapterView.OnItemClickListener gameActionClickListener;
    public ArrayAdapter<String> ingameControlsEditorArrayAdapter;
    public AdapterView.OnItemClickListener ingameControlsEditorListener;
    private GameService.LocalBinder mServiceBinder;
    private boolean mSdlWindowBridgeRequired;
    private boolean mSdlInputBridgeRequired;

    private QuickSettingSideDialog mQuickSettingSideDialog;
    private BroadcastReceiver mBattlyWorldsInviteReceiver;
    private View mLanInvitePrompt;
    private boolean mLanInvitePromptHidden;
    private String mLastLanPromptToken = "";
    private final AtomicBoolean mLanLogReadInProgress = new AtomicBoolean();
    private final Runnable mLanInviteChecker = new Runnable() {
        @Override
        public void run() {
            checkLanInvitePrompt();
            if (BattlyWorldsPreferences.isAutoLanDetectionEnabled(MainActivity.this)) {
                Tools.MAIN_HANDLER.postDelayed(this, 10000);
            }
        }
    };

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CallbackBridge.setAndroidAudioContext(this);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleGameBack();
            }
        });
        boolean worldsGuest = getIntent().getBooleanExtra(INTENT_WORLDS_GUEST, false);
        minecraftProfile = worldsGuest
                ? net.kdt.pojavlaunch.battlyworlds.BattlyWorldsGuestProfile.create(
                        getFilesDir(), getIntent().getStringExtra(INTENT_MINECRAFT_VERSION),
                        getIntent().getStringExtra(INTENT_WORLDS_CONTENT))
                : LauncherProfiles.getCurrentProfile();
        BattlySocialManager.heartbeatGame(this,
                minecraftProfile == null ? "" : minecraftProfile.lastVersionId);
        ControllerProfileManager.apply(this, minecraftProfile);

        File gameDirectory = Tools.getGameDirPath(minecraftProfile);
        if (worldsGuest && !gameDirectory.isDirectory() && !gameDirectory.mkdirs()) {
            Toast.makeText(this, R.string.game_guest_directory_error, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        String gameDirPath = gameDirectory.getAbsolutePath();
        MCOptionUtils.load(gameDirPath);
        if (Tools.hasTouchController(new File(gameDirPath)) || LauncherPreferences.PREF_FORCE_ENABLE_TOUCHCONTROLLER) {
            TouchControllerUtils.initialize(this);
        }

        Intent gameServiceIntent = new Intent(this, GameService.class);
        // Start the service a bit early
        ContextCompat.startForegroundService(this, gameServiceIntent);
        initLayout(R.layout.activity_basemain);
        showGameStartingOverlay();
        CallbackBridge.addGrabListener(touchpad);
        CallbackBridge.addGrabListener(minecraftGLView);

        mGyroControl = new GyroControl(this);

        // Enabling this on TextureView results in a broken white result
        if(PREF_USE_ALTERNATE_SURFACE) getWindow().setBackgroundDrawable(null);
        else getWindow().setBackgroundDrawable(new ColorDrawable(Color.BLACK));

        // Set the sustained performance mode for available APIs
        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
            getWindow().setSustainedPerformanceMode(PREF_SUSTAINED_PERFORMANCE);

        ingameControlsEditorArrayAdapter = GameDrawerAdapter.editor(this);
        ingameControlsEditorListener = (parent, view, position, id) -> {
            switch(position) {
                case 0: mControlLayout.addControlButton(new ControlData("New")); break;
                case 1: mControlLayout.addDrawer(new ControlDrawerData()); break;
                case 2: mControlLayout.addJoystickButton(new ControlJoystickData()); break;
                case 3: mControlLayout.addControlButton(ControlData.createPerformanceWidget()); break;
                case 4: mControlLayout.addControlButton(ControlData.createVoiceMicrophoneWidget()); break;
                case 5: mControlLayout.addControlButton(ControlData.createVoiceAudioWidget()); break;
                case 6: addDeviceImage(); break;
                case 7: mControlLayout.openLoadDialog(); break;
                case 8: mControlLayout.openSaveDialog(this); break;
                case 9: mControlLayout.openSetDefaultDialog(); break;
                case 10: mControlLayout.openExitDialog(this); break;
            }
        };

        // Recompute the gui scale when options are changed
        MCOptionUtils.addMCOptionListener(mOptionListener);
        mControlLayout.setModifiable(false);

        // Set the activity for the executor. Must do this here, or else Tools.showErrorRemote() may not
        // execute the correct method
        ContextExecutor.setActivity(this);
        if (BattlyWorldsFeature.ENABLED) {
            BattlyWorldsInvites.setGameActive(this, true);
            mBattlyWorldsInviteReceiver = BattlyWorldsInvites.createGameInviteReceiver(this);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(mBattlyWorldsInviteReceiver,
                        BattlyWorldsInvites.inviteIntentFilter(),
                        Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(mBattlyWorldsInviteReceiver, BattlyWorldsInvites.inviteIntentFilter());
            }
            if (!Tools.isValidString(getIntent().getStringExtra(INTENT_WORLDS_CONTENT))) {
                BattlyWorldsInvites.joinPendingIfAny(this);
            }
            if (BattlyWorldsPreferences.isAutoLanDetectionEnabled(this)) {
                Tools.MAIN_HANDLER.postDelayed(mLanInviteChecker, 10000);
            }
        }
        //Now, attach to the service. The game will only start when this happens, to make sure that we know the right state.
        bindService(gameServiceIntent, this, 0);
    }

    protected void initLayout(int resId) {
        String version = getIntent().getStringExtra(INTENT_MINECRAFT_VERSION);
        version = version == null ? minecraftProfile.lastVersionId : version;
        JMinecraftVersionList.Version mVersionInfo = Tools.getVersionInfo(version);

        // The surface backend is selected while activity_basemain is inflated. Resolve Auto here,
        // so it follows the same initialization path as an explicitly selected renderer.
        resolveRendererBeforeSurfaceCreation(version, mVersionInfo);
        initializeSdlIntegration();

        setContentView(resId);
        if (mSdlWindowBridgeRequired || mSdlInputBridgeRequired) {
            SDLActivity.bindExternalHost(this, findViewById(R.id.content_frame));
        }
        bindValues();
        mControlLayout.setMenuListener(this);

        mDrawerPullButton.setOnClickListener(v -> onClickedMenu());
        drawerLayout.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
            @Override
            public void onDrawerSlide(@NonNull View drawer, float offset) {
                if (offset > 0) minecraftGLView.setLauncherMenuOpen(true);
            }

            @Override
            public void onDrawerClosed(@NonNull View drawer) {
                minecraftGLView.setLauncherMenuOpen(isInEditor);
            }
        });
        mDrawerPullButton.setContentDescription(getString(R.string.game_settings_handle));
        ((net.kdt.pojavlaunch.customcontrols.handleview.DrawerPullButton) mDrawerPullButton)
                .setOnMoveFinished(this::saveFloatingSettingsPosition);
        mControlLayout.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r - l != oldR - oldL || b - t != oldB - oldT) restoreFloatingSettingsPosition();
        });

        try {
            File latestLogFile = new File(Tools.DIR_GAME_HOME, "latestlog.txt");
            if(!latestLogFile.exists() && !latestLogFile.createNewFile())
                throw new IOException("Failed to create a new log file");
            Logger.begin(latestLogFile.getAbsolutePath());
            // FIXME: is it safe for multi thread?
            GLOBAL_CLIPBOARD = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            touchCharInput.setCharacterSender(mSdlInputBridgeRequired
                    ? new SdlCharSender()
                    : new LwjglCharSender());

            setTitle("Minecraft " + minecraftProfile.lastVersionId);

            // LWJGL 2's Display.processMessages also calls glfwPollEvents through
            // LWJGLX. Direct callbacks can park Android's UI thread at a JVM safepoint.
            isInputStackCall = true;
            CallbackBridge.nativeSetUseInputStackQueue(isInputStackCall);

            Tools.getDisplayMetrics(this);
            windowWidth = Tools.getDisplayFriendlyRes(
                    Math.max(currentDisplayMetrics.widthPixels, currentDisplayMetrics.heightPixels), 1f);
            windowHeight = Tools.getDisplayFriendlyRes(
                    Math.min(currentDisplayMetrics.widthPixels, currentDisplayMetrics.heightPixels), 1f);


            // Menu
            gameActionArrayAdapter = GameDrawerAdapter.game(this);
            gameActionClickListener = (parent, view, position, id) -> {
                boolean closeDrawer = true;
                switch ((int) id) {
                    case 0: dialogForceClose(MainActivity.this); break;
                    case 1: openLogOutput(); break;
                    case 2: dialogSendCustomKey(); break;
                    case 3: openQuickSettings(); break;
                    case 4:
                        openCustomControls();
                        closeDrawer = false;
                        break;
                    case 5: openBattlyWorlds(); break;
                    case 6: showFloatingSettingsOptions(); break;
                    case 7: mControlLayout.openProfiles(path -> sessionControlPath = path); break;
                    case 8:
                        if (Build.VERSION.SDK_INT >= 24) {
                            if (mReplay == null) mReplay = new net.kdt.pojavlaunch.replay.ReplayController(this, mControlLayout, mContentFrame);
                            mReplay.show(minecraftGLView.mSurface);
                        } else {
                            Toast.makeText(this, R.string.replay_unsupported, Toast.LENGTH_SHORT).show();
                        }
                        break;
                    case 9: net.kdt.pojavlaunch.utils.PerformanceCenter.show(this); break;
                }
                if (closeDrawer) {
                    drawerLayout.closeDrawers();
                }
            };
            showGameActions();
            drawerLayout.closeDrawers();

            final String finalVersion = version;
            minecraftGLView.setSurfaceReadyListener(() ->
                    net.kdt.pojavlaunch.utils.BattlyAccessManager.guard(this,
                    () -> continueAfterGameMicrophonePermission(() -> {
                try {
                    updateGameStartingStage(R.string.launcher_starting_stage_profile, 28);
                    // Setup virtual mouse right before launching
                    if (PREF_VIRTUAL_MOUSE_START) {
                        touchpad.post(() -> touchpad.switchState());
                    }

                    runCraft(finalVersion, mVersionInfo);
                }catch (Throwable e){
                    returnToLauncherAfterGameFailure(e);
                }
            }), () -> {}));
        } catch (Throwable e) {
            Tools.showError(this, e, true);
        }
    }

    private void resumeReplayIfReady() {
        if (Build.VERSION.SDK_INT < 24 || !mGameForeground || !mGameStartingFirstFrameReady
                || minecraftGLView == null || minecraftGLView.mSurface == null) return;
        if (mReplay == null) {
            if (!LauncherPreferences.DEFAULT_PREF.getBoolean(LauncherPreferences.REPLAY_AUTO, true)) return;
            mReplay = new net.kdt.pojavlaunch.replay.ReplayController(this, mControlLayout, mContentFrame);
        }
        mReplay.resume(minecraftGLView.mSurface);
    }

    private void stopReplay() {
        if (Build.VERSION.SDK_INT >= 24 && mReplay != null) {
            mReplay.close();
            mReplay = null;
        }
    }

    private void loadControls() {
        try {
            // Load keys
            mControlLayout.loadLayout(
                    minecraftProfile.controlFile == null
                            ? LauncherPreferences.PREF_DEFAULTCTRL_PATH
                            : Tools.CTRLMAP_PATH + "/" + minecraftProfile.controlFile);
        } catch(IOException e) {
            try {
                Log.w("MainActivity", "Unable to load the control file, loading the default now", e);
                mControlLayout.loadLayout(Tools.CTRLDEF_FILE);
            } catch (IOException ioException) {
                Tools.showError(this, ioException);
            }
        } catch (Throwable th) {
            Tools.showError(this, th);
        }
        refreshFloatingSettings();
        mControlLayout.toggleControlVisible();
    }

    @Override
    public void onAttachedToWindow() {
        // Post to get the correct display dimensions after layout.
        LauncherPreferences.computeNotchSize(this);
        mControlLayout.post(()->{
            Tools.getDisplayMetrics(this);
            loadControls();
            mControlLayout.bindInputProfiles(this, this::refreshFloatingSettings);
        });
    }

    /** Boilerplate binding */
    private void bindValues(){
        mContentFrame = findViewById(R.id.content_frame);
        mGameStartingOverlay = findViewById(R.id.main_game_starting_overlay);
        mGameStartingSubtitle = findViewById(R.id.main_game_starting_subtitle);
        mGameStartingLogo = findViewById(R.id.main_game_starting_logo);
        mGameStartingProgress = findViewById(R.id.main_game_starting_progress);
        mGameStartingAdContainer = findViewById(R.id.main_game_starting_ad);
        mControlLayout = findViewById(R.id.main_control_layout);
        minecraftGLView = findViewById(R.id.main_game_render_view);
        touchpad = findViewById(R.id.main_touchpad);
        drawerLayout = findViewById(R.id.main_drawer_options);
        navDrawer = findViewById(R.id.main_navigation_view);
        drawerActions = navDrawer.findViewById(R.id.game_drawer_actions);
        drawerTitle = navDrawer.findViewById(R.id.game_drawer_title);
        navDrawer.findViewById(R.id.game_drawer_close).setOnClickListener(v -> drawerLayout.closeDrawer(navDrawer));
        loggerView = findViewById(R.id.mainLoggerView);
        mControlLayout = findViewById(R.id.main_control_layout);
        touchCharInput = findViewById(R.id.mainTouchCharInput);
        mDrawerPullButton = findViewById(R.id.drawer_button);
        mHotbarView = findViewById(R.id.hotbar_view);
        applyIngameMenuSide();
        minecraftGLView.setFirstFrameListener(this::hideGameStartingOverlay);
    }

    private void applyIngameMenuSide() {
        ViewGroup.LayoutParams rawParams = navDrawer.getLayoutParams();
        if (!(rawParams instanceof DrawerLayout.LayoutParams)) return;
        DrawerLayout.LayoutParams params = (DrawerLayout.LayoutParams) rawParams;
        params.gravity = LauncherPreferences.PREF_INGAME_MENU_LEFT ? Gravity.LEFT : Gravity.RIGHT;
        navDrawer.setLayoutParams(params);
        ViewCompat.setOnApplyWindowInsetsListener(navDrawer, (view, insets) -> {
            // In immersive mode Samsung still reports the full hidden navigation
            // bar as a mandatory gesture area. It doesn't obscure drawer buttons.
            int types = WindowInsetsCompat.Type.systemBars();
            if (shouldIgnoreNotch()) types |= WindowInsetsCompat.Type.displayCutout();
            Insets safe = insets.getInsets(types);
            boolean left = params.gravity == Gravity.LEFT;
            view.setPadding(left ? safe.left : 0, safe.top, left ? 0 : safe.right, safe.bottom);
            return insets;
        });
    }

    private void resolveRendererBeforeSurfaceCreation(String versionId,
                                                      JMinecraftVersionList.Version version) {
        String requestedRenderer = normalizeRendererSelection(minecraftProfile.pojavRendererName);
        if (requestedRenderer == null) {
            requestedRenderer = normalizeRendererSelection(LauncherPreferences.PREF_RENDERER);
        }
        mRendererAutoSelected = requestedRenderer == null;
        MinecraftCompatibilityEngine.Report compatibility = MinecraftCompatibilityEngine.evaluate(
                this, versionId, version, requestedRenderer);
        mSdlWindowBridgeRequired = compatibility.lwjglChannel.startsWith("3.4.");
        mSdlInputBridgeRequired = MinecraftCompatibilityEngine.requiresSdlInputBridge(
                compatibility.lwjglChannel);
        MinecraftGLSurface.setSdlWindowBridgeEnabled(mSdlWindowBridgeRequired);
        MinecraftGLSurface.setSdlInputBridgeEnabled(mSdlInputBridgeRequired);
        String baselineRenderer = compatibility.rendererId;
        ShaderRuntimeDetector.Result shaderRuntime = ShaderRuntimeDetector.detect(
                Tools.getGameDirPath(minecraftProfile));
        GLInfoUtils.GLInfo graphics = GLInfoUtils.getGlInfo();
        ActivityManager.MemoryInfo memoryInfo = new ActivityManager.MemoryInfo();
        ActivityManager activityManager = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (activityManager != null) activityManager.getMemoryInfo(memoryInfo);
        long memoryMb = memoryInfo.totalMem / 1024L / 1024L;
        String graphicsProfile = minecraftProfile.graphicsProfile;
        if (graphicsProfile == null || graphicsProfile.trim().isEmpty()) {
            graphicsProfile = LauncherPreferences.PREF_GRAPHICS_PROFILE;
        }
        int configuredResolution = LauncherPreferences.DEFAULT_PREF == null
                ? Math.round(LauncherPreferences.PREF_SCALE_FACTOR * 100f)
                : LauncherPreferences.DEFAULT_PREF.getInt("resolutionRatio",
                Math.round(LauncherPreferences.PREF_SCALE_FACTOR * 100f));
        boolean configuredSustained = LauncherPreferences.DEFAULT_PREF == null
                ? LauncherPreferences.PREF_SUSTAINED_PERFORMANCE
                : LauncherPreferences.DEFAULT_PREF.getBoolean("sustainedPerformance",
                LauncherPreferences.PREF_SUSTAINED_PERFORMANCE);
        AdaptiveGraphicsPolicy.Decision graphicsDecision = new AdaptiveGraphicsPolicy.Input(
                graphicsProfile,
                graphics.vendor + " " + graphics.renderer,
                shaderRuntime.shaderEnabled,
                compatibility.family.modern,
                compatibility.family.requiresDesktopGl,
                Architecture.is32BitsDevice(),
                memoryMb,
                configuredResolution,
                configuredSustained,
                baselineRenderer,
                Tools.getCompatibleRenderers(this).rendererIds,
                Collections.emptyList()).decide();

        if (mRendererAutoSelected) {
            requestedRenderer = graphicsDecision.rendererId;
        } else if (!compatibility.rendererId.equals(requestedRenderer)) {
            requestedRenderer = compatibility.rendererId;
        }
        LauncherPreferences.PREF_SCALE_FACTOR = graphicsDecision.resolutionPercent / 100f;
        LauncherPreferences.PREF_SUSTAINED_PERFORMANCE = graphicsDecision.enableSustainedPerformance;
        if (mRendererAutoSelected || !compatibility.rendererId.equals(requestedRenderer)) {
            Log.i(TAG, "Auto renderer resolved before surface creation: " + requestedRenderer);
        } else {
            Log.i("RdrDebug", "__P_renderer=" + requestedRenderer);
        }
        Tools.LOCAL_RENDERER = RendererPluginRegistry.runtimeRendererFor(this, requestedRenderer);
        String shaderName = shaderRuntime.shaderEnabled ? shaderRuntime.packName : "off";
        String decisionLine = "Adaptive graphics: profile=" + graphicsProfile
                + ", shader=" + shaderName
                + ", gpu=" + graphics.renderer
                + ", renderer=" + requestedRenderer
                + ", resolution=" + graphicsDecision.resolutionPercent + "%"
                + ", sustained=" + graphicsDecision.enableSustainedPerformance;
        Log.i(TAG, decisionLine);
        Logger.appendToLog(decisionLine);
        mAdaptiveGraphicsDiagnostic = decisionLine;
    }

    private void initializeSdlIntegration() {
        if (!mSdlWindowBridgeRequired && !mSdlInputBridgeRequired
                && !LauncherPreferences.PREF_GAMEPAD_SDL_PASSTHRU) {
            return;
        }
        try {
            SDL.loadLibrary("SDL3", this);
            try {
                SDL.loadLibrary("SDL2", this);
            } catch (UnsatisfiedLinkError ignored) {
                // SDL2 is optional; modern Minecraft uses SDL3.
            }
            SDL.setupJNI();
            if (mSdlWindowBridgeRequired) {
                SDLActivity.nativeSetenv("SDL_TOUCH_MOUSE_EVENTS", "0");
                SDLActivity.nativeSetenv("SDL_MOUSE_TOUCH_EVENTS", "0");
                SDLActivity.nativeSetenv("SDL_OPENGL_FORCE_SRGB_FRAMEBUFFER", "0");
            }
            SDL.initialize();
            SDL.setContext(this);
            Tools.SDL.markMainReady();
            motionListener = (View.OnGenericMotionListener)
                    runMethodbyReflection("org.libsdl.app.SDLActivity", "getMotionListener");
            if (LauncherPreferences.PREF_GAMEPAD_FORCEDSDL_PASSTHRU) {
                Tools.SDL.initializeControllerSubsystems();
            }
            Logger.appendToLog("Info: SDL Android surface bridge=" + mSdlWindowBridgeRequired
                    + ", input bridge=" + mSdlInputBridgeRequired);
        } catch (UnsatisfiedLinkError error) {
            // Older installations can still launch through GLFW without SDL.
            if (mSdlWindowBridgeRequired) {
                Logger.appendToLog("Warning: SDL game bridge initialization failed: " + error);
            }
        } catch (ReflectiveOperationException e) {
            Tools.showErrorRemote("SDL did not load properly.", e);
        }
    }

    private String normalizeRendererSelection(String renderer) {
        if (renderer == null || renderer.trim().isEmpty() || "auto".equalsIgnoreCase(renderer.trim())) {
            return null;
        }
        return "vulkan_zink".equals(renderer)
                ? "opengles3_desktopgl_zink_kopper"
                : renderer;
    }

    private void showGameStartingOverlay() {
        if (mGameStartingOverlay == null) {
            return;
        }
        updateGameStartingStage(R.string.launcher_starting_stage_surface, 8);
        Tools.MAIN_HANDLER.removeCallbacks(mFinishGameStartingOverlay);
        mGameStartingShownAt = SystemClock.uptimeMillis();
        mGameStartingFirstFrameReady = false;
        mGameStartingAdLoadComplete = false;
        mGameStartingOverlay.setVisibility(View.VISIBLE);
        mGameStartingOverlay.setAlpha(1f);
        loadGameStartingAd();
        if (mGameStartingLogo != null) {
            mGameStartingLogo.setScaleX(0.92f);
            mGameStartingLogo.setScaleY(0.92f);
            mGameStartingLogo.animate()
                    .scaleX(1.06f)
                    .scaleY(1.06f)
                    .setDuration(900)
                    .withEndAction(() -> {
                        if (mGameStartingLogo != null && mGameStartingOverlay != null
                                && mGameStartingOverlay.getVisibility() == View.VISIBLE) {
                            mGameStartingLogo.animate()
                                    .scaleX(0.96f)
                                    .scaleY(0.96f)
                                    .setDuration(900)
                                    .start();
                        }
                    })
                    .start();
        }
    }

    private void loadGameStartingAd() {
        if (mGameStartingAdContainer == null || mGameStartingNativeAd != null
                || mGameStartingOverlay.getVisibility() != View.VISIBLE) return;
        if (shouldSkipGameStartingAd()) {
            mGameStartingAdContainer.setVisibility(View.GONE);
            mGameStartingAdLoadComplete = true;
            maybeFinishGameStartingOverlay();
            Logger.appendToLog("Info: Startup ad skipped to preserve memory on a low-RAM device");
            return;
        }
        BattlyNativeAdHelper.load(this, getString(R.string.battly_starting_native_ad_unit_id),
                new BattlyNativeAdHelper.Callback() {
                    @Override
                    public void onLoaded(NativeAd ad) {
                        if (mGameStartingOverlay == null
                                || mGameStartingOverlay.getVisibility() != View.VISIBLE) {
                            ad.destroy();
                            return;
                        }
                        destroyGameStartingAd();
                        mGameStartingNativeAd = ad;
                        mGameStartingAdContainer.removeAllViews();
                        mGameStartingAdContainer.addView(
                                BattlyNativeAdHelper.createCompactView(MainActivity.this, ad));
                        mGameStartingAdContainer.setVisibility(View.VISIBLE);
                        mGameStartingAdLoadComplete = true;
                        maybeFinishGameStartingOverlay();
                    }

                    @Override
                    public void onFailed() {
                        if (mGameStartingAdContainer != null) {
                            mGameStartingAdContainer.setVisibility(View.GONE);
                        }
                        mGameStartingAdLoadComplete = true;
                        maybeFinishGameStartingOverlay();
                    }
                });
    }

    private boolean shouldSkipGameStartingAd() {
        ActivityManager manager = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (manager == null) return false;
        ActivityManager.MemoryInfo memoryInfo = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(memoryInfo);
        long totalMemoryMb = memoryInfo.totalMem / 1024L / 1024L;
        return manager.isLowRamDevice() || (totalMemoryMb > 0 && totalMemoryMb < 3000L);
    }

    private void destroyGameStartingAd() {
        if (mGameStartingAdContainer != null) {
            mGameStartingAdContainer.removeAllViews();
            mGameStartingAdContainer.setVisibility(View.GONE);
        }
        if (mGameStartingNativeAd != null) {
            mGameStartingNativeAd.destroy();
            mGameStartingNativeAd = null;
        }
    }

    private void hideGameStartingOverlay() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Tools.runOnUiThread(this::hideGameStartingOverlay);
            return;
        }
        mGameStartingFirstFrameReady = true;
        resumeReplayIfReady();
        if (mGameStartingOverlay == null) return;
        if (mGameHealthMonitor == null) {
            String version = minecraftProfile == null ? null : minecraftProfile.lastVersionId;
            mGameHealthMonitor = new GameHealthMonitor(this, Tools.LOCAL_RENDERER, version);
            mGameHealthMonitor.start();
            mGameHealthMonitor.setVisible(mGameVisible);
        }
        maybeFinishGameStartingOverlay();
    }

    private void maybeFinishGameStartingOverlay() {
        if (!mGameStartingFirstFrameReady || mGameStartingOverlay == null
                || mGameStartingOverlay.getVisibility() != View.VISIBLE) return;
        long elapsed = SystemClock.uptimeMillis() - mGameStartingShownAt;
        long wait = Math.max(0L, STARTING_OVERLAY_MIN_MS - elapsed);
        if (!mGameStartingAdLoadComplete && elapsed < STARTING_AD_MAX_WAIT_MS) {
            wait = Math.max(wait, STARTING_AD_MAX_WAIT_MS - elapsed);
        }
        Tools.MAIN_HANDLER.removeCallbacks(mFinishGameStartingOverlay);
        Tools.MAIN_HANDLER.postDelayed(mFinishGameStartingOverlay, wait);
    }

    private void finishGameStartingOverlay() {
        if (mGameStartingOverlay == null || !mGameStartingFirstFrameReady) return;
        updateGameStartingStage(R.string.launcher_starting_stage_ready, 100);
        mGameStartingOverlay.animate()
                .alpha(0f)
                .setDuration(180)
                .withEndAction(() -> {
                    mGameStartingOverlay.setVisibility(View.GONE);
                    mGameStartingOverlay.setAlpha(1f);
                    destroyGameStartingAd();
                })
                .start();
        if (mGameStartingLogo != null) {
            mGameStartingLogo.animate().cancel();
        }
    }

    private void returnToLauncherAfterGameFailure(Throwable throwable) {
        net.kdt.pojavlaunch.presencex.PresenceX.stopGame(this);
        Logger.appendToLog("Minecraft launch failed before Java runtime:\n" + Log.getStackTraceString(throwable));
        Tools.runOnUiThread(() -> {
            hideGameStartingOverlay();
            LauncherActivity.openAfterGameExit(this, -1, throwable.getMessage());
            finish();
            Tools.MAIN_HANDLER.postDelayed(
                    () -> android.os.Process.killProcess(android.os.Process.myPid()), 450);
        });
    }

    private void updateGameStartingStage(int messageResId, int progress) {
        if (mGameStartingOverlay == null) {
            return;
        }
        Tools.runOnUiThread(() -> {
            if (mGameStartingSubtitle != null) {
                mGameStartingSubtitle.animate().cancel();
                mGameStartingSubtitle.setAlpha(1f);
                mGameStartingSubtitle.setText(messageResId);
            }
            if (mGameStartingProgress != null) {
                mGameStartingProgress.setIndeterminate(false);
                mGameStartingProgress.setProgress(progress);
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        mGameForeground = true;
        resumeReplayIfReady();
        net.kdt.pojavlaunch.utils.BattlyAccessManager.checkOnResume(this);
        BattlyWorldsInvites.startInvitePolling(this);
        Tools.updateWindowSize(this);
        if (minecraftGLView != null) {
            minecraftGLView.post(() -> minecraftGLView.refreshSize(true));
            Tools.MAIN_HANDLER.postDelayed(() -> {
                if (minecraftGLView != null) {
                    Tools.updateWindowSize(this);
                    minecraftGLView.refreshSize(true);
                }
            }, 900);
        }
        if (PREF_ENABLE_GYRO && mGyroControl != null) mGyroControl.enable();
        CallbackBridge.postWindowAttrib(LwjglGlfwKeycode.GLFW_HOVERED, 1);
    }

    @Override
    protected void onPause() {
        mGameForeground = false;
        if (Build.VERSION.SDK_INT >= 24 && mReplay != null) mReplay.pause();
        net.kdt.pojavlaunch.utils.BattlyAccessManager.stopWatching(this);
        BattlyWorldsInvites.stopInvitePolling();
        if (mGyroControl != null) mGyroControl.disable();
        if (CallbackBridge.isGrabbing()){
            sendKeyPress(LwjglGlfwKeycode.GLFW_KEY_ESCAPE);
        }
        if(mQuickSettingSideDialog != null) {
            mQuickSettingSideDialog.cancel();
        }
        CallbackBridge.postWindowAttrib(LwjglGlfwKeycode.GLFW_HOVERED, 0);

        super.onPause();
    }

    @Override
    protected void onStart() {
        super.onStart();
        mGameVisible = true;
        if (mGameHealthMonitor != null) mGameHealthMonitor.setVisible(true);
        CallbackBridge.postWindowAttrib(LwjglGlfwKeycode.GLFW_VISIBLE, 1);
    }

    @Override
    protected void onStop() {
        mGameVisible = false;
        if (!isFinishing() && !isChangingConfigurations() && mGameHealthMonitor != null) {
            mGameHealthMonitor.setVisible(false);
        }
        CallbackBridge.postWindowAttrib(LwjglGlfwKeycode.GLFW_VISIBLE, 0);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        stopReplay();
        net.kdt.pojavlaunch.utils.BattlyAccessManager.release(this);
        Tools.MAIN_HANDLER.removeCallbacks(mFinishGameStartingOverlay);
        destroyGameStartingAd();
        BattlySocialManager.stopGameHeartbeat(this);
        Tools.MAIN_HANDLER.removeCallbacks(mLanInviteChecker);
        MCOptionUtils.removeMCOptionListener(mOptionListener);
        if (mGameHealthMonitor != null) {
            mGameHealthMonitor.stop();
            mGameHealthMonitor = null;
        }
        if (BattlyWorldsFeature.ENABLED) {
            boolean wasHosting = BattlyWorldsManager.isHosting();
            if (isFinishing() && !isChangingConfigurations()) {
                BattlyWorldsManager.disconnectRealtime();
            }
            if (isFinishing() && !isChangingConfigurations()
                    && wasHosting
                    && BattlyWorldsPreferences.shouldCloseOnGameExit(this)) {
                String activeRoomCode = BattlyWorldsPreferences.getActiveRoomCode(this);
                BattlyWorldsManager.setWaiting(this, true);
                if (!activeRoomCode.isEmpty()) {
                    PojavApplication.sExecutorService.execute(() -> {
                        try {
                            BattlyWorldsInvites.closeRoom(getApplicationContext(), activeRoomCode);
                        } catch (Throwable throwable) {
                            android.util.Log.w("BattlyWorlds", "Unable to close active room", throwable);
                        }
                    });
                }
            } else if (isFinishing() && !isChangingConfigurations() && !wasHosting) {
                BattlyWorldsPreferences.clearActiveRoomCode(this);
            }
            BattlyWorldsInvites.setGameActive(this, false);
            if (mBattlyWorldsInviteReceiver != null) {
                try {
                    unregisterReceiver(mBattlyWorldsInviteReceiver);
                } catch (IllegalArgumentException ignored) {
                }
                mBattlyWorldsInviteReceiver = null;
            }
        }
        CallbackBridge.removeGrabListener(touchpad);
        CallbackBridge.removeGrabListener(minecraftGLView);
        ContextExecutor.clearActivity();
        super.onDestroy();
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_RUNNING_CRITICAL && Build.VERSION.SDK_INT >= 24 && mReplay != null) {
            if (mGameForeground) mReplay.close();
            else mReplay.pause();
        }
        BattlyWorldsAvatarLoader.trimMemory();
        if (mGameHealthMonitor != null) mGameHealthMonitor.recordTrimMemory(level);
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if(mGyroControl != null) mGyroControl.updateOrientation();
        // Layout resize is practically guaranteed on a configuration change, and `onConfigurationChanged`
        // does not implicitly start a layout. So, request a layout and expect the screen dimensions to be valid after the]
        // post.
        mControlLayout.requestLayout();
        mControlLayout.post(()->{
            // Child of mControlLayout, so refreshing size here is correct
            minecraftGLView.refreshSize();
            Tools.updateWindowSize(this);
            mControlLayout.refreshControlButtonPositions();
        });
    }

    @Override
    protected void onPostResume() {
        super.onPostResume();
        if(minecraftGLView != null)  // Useful when backing out of the app
            Tools.MAIN_HANDLER.postDelayed(() -> minecraftGLView.refreshSize(), 500);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_GAME_MICROPHONE_PERMISSION) {
            runPendingGameLaunch();
            return;
        }
        if (BattlyWorldsManager.handlesMicrophonePermission(requestCode)) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
            BattlyWorldsManager.onMicrophonePermissionResult(this, granted);
        }
    }

    private void continueAfterGameMicrophonePermission(Runnable launchAction) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                || ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO)
                == android.content.pm.PackageManager.PERMISSION_GRANTED
                || LauncherPreferences.DEFAULT_PREF.getBoolean(
                PREF_GAME_MICROPHONE_PERMISSION_ASKED, false)) {
            runGameLaunchAction(launchAction);
            return;
        }

        if (Looper.myLooper() != Looper.getMainLooper()) {
            Tools.MAIN_HANDLER.post(() -> continueAfterGameMicrophonePermission(launchAction));
            return;
        }
        if (isFinishing() || isDestroyed()) return;

        mPendingGameLaunch = launchAction;
        LauncherPreferences.DEFAULT_PREF.edit()
                .putBoolean(PREF_GAME_MICROPHONE_PERMISSION_ASKED, true)
                .apply();
        androidx.appcompat.app.AlertDialog dialog = Tools.createStyledDialogBuilder(this)
                .setTitle(R.string.preference_ask_for_microphone_title)
                .setMessage(R.string.preference_ask_for_microphone_description)
                .setNegativeButton(R.string.battlyworlds_microphone_not_now,
                        (ignored, which) -> runPendingGameLaunch())
                .setPositiveButton(R.string.battlyworlds_microphone_continue,
                        (ignored, which) -> requestPermissions(
                                new String[]{android.Manifest.permission.RECORD_AUDIO},
                                REQUEST_GAME_MICROPHONE_PERMISSION))
                .setOnCancelListener(ignored -> runPendingGameLaunch())
                .create();
        Tools.styleDialog(dialog);
        dialog.show();
    }

    private void runPendingGameLaunch() {
        Runnable launchAction = mPendingGameLaunch;
        mPendingGameLaunch = null;
        runGameLaunchAction(launchAction);
    }

    private void runGameLaunchAction(Runnable launchAction) {
        if (launchAction == null || isFinishing() || isDestroyed()) return;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            new Thread(launchAction, "JVM Main thread").start();
        } else {
            launchAction.run();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == 1 && resultCode == Activity.RESULT_OK) {
            // Reload PREF_DEFAULTCTRL_PATH
            // If the storage root got unmounted/unreadable we won't be able to load the file anyway,
            // and MissingStorageActivity will be started.
            if(!Tools.checkStorageRoot(this)) return;
            LauncherPreferences.loadPreferences(getApplicationContext());
            try {
                mControlLayout.loadLayout(sessionControlPath != null ? sessionControlPath : LauncherPreferences.PREF_DEFAULTCTRL_PATH);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        if (requestCode == REQUEST_CONTROL_DEVICE_IMAGE
                && resultCode == Activity.RESULT_OK
                && data != null
                && data.getData() != null) {
            try {
                String imagePath = ControlDeviceImageManager.importCustomImage(this, data.getData());
                mControlLayout.addControlButton(ControlData.createDeviceImageWidget(
                        ControlDeviceImageManager.SOURCE_CUSTOM, imagePath));
            } catch (IOException error) {
                Tools.showError(this, error);
            }
        }
        if (BattlyWorldsFeature.ENABLED
                && BattlyWorldsFeature.VPN_ENABLED
                && requestCode == BattlyWorldsManager.REQUEST_VPN_PERMISSION) {
            BattlyWorldsManager.onVpnPermissionResult(this, resultCode);
        }
    }

    private void addDeviceImage() {
        ControlDeviceImageManager.showSourcePicker(this, source -> {
            if (ControlDeviceImageManager.SOURCE_CUSTOM.equals(source)) {
                Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                picker.addCategory(Intent.CATEGORY_OPENABLE);
                picker.setType("image/*");
                startActivityForResult(picker, REQUEST_CONTROL_DEVICE_IMAGE);
                return;
            }
            mControlLayout.addControlButton(ControlData.createDeviceImageWidget(source, ""));
        });
    }

    private void runCraft(String versionId, JMinecraftVersionList.Version version) throws Throwable {
        net.kdt.pojavlaunch.battlyworlds.BattlyWorldsInvites.verifyGuestBeforeLaunch(this, versionId);
        net.kdt.pojavlaunch.presencex.PresenceX.game(this,
                version.inheritsFrom == null ? versionId : version.inheritsFrom, versionId, minecraftProfile);
        updateGameStartingStage(R.string.launcher_starting_stage_profile, 32);
        boolean isBattlyClient = versionId != null && versionId.toLowerCase(Locale.ROOT).contains("battly client");
        if (isBattlyClient && "1.8.9".equals(version.assets)) {
            Logger.appendToLog("Info: Battly Client asset index normalized from 1.8.9 to 1.8");
            version.assets = "1.8";
        }
        String assetVersion;
        try {
            if (version.inheritsFrom != null) { // We are almost definitely modded if this runs
                File vanillaJsonFile = new File(Tools.DIR_HOME_VERSION + "/" + version.inheritsFrom + "/" + version.inheritsFrom + ".json");
                JMinecraftVersionList.Version vanillaJson;
                try { // Get the vanilla json from modded instance
                    vanillaJson = Tools.GLOBAL_GSON.fromJson(Tools.read(vanillaJsonFile.getAbsolutePath()), JMinecraftVersionList.Version.class);
                } catch (IOException ignored) { // Should never happen, we check for this in MinecraftDownloader().start()
                    throw new RuntimeException(getString(R.string.error_vanilla_json_corrupt));
                }
                // Something went wrong if this is somehow not the case anymore
                if (!Objects.equals(vanillaJson.assets, vanillaJson.assetIndex.id))
                    Tools.showErrorRemote(new RuntimeException(getString(R.string.error_vanilla_json_corrupt)));
                assetVersion = vanillaJson.assets;
            } else {
                // Else assume we are vanilla
                if (!Objects.equals(version.assets, version.assetIndex.id))
                    Tools.showErrorRemote(new RuntimeException(getString(R.string.error_vanilla_json_corrupt)));
                assetVersion = version.assets;
            }
       } catch (RuntimeException ignored){
            assetVersion = "legacy";
       } // If this fails.. oh well.
        
        updateGameStartingStage(R.string.launcher_starting_stage_renderer, 48);
        boolean usesModernAssets = isModernAssetVersion(assetVersion);
        MinecraftCompatibilityEngine.Report compatibility = MinecraftCompatibilityEngine.evaluate(
                this, versionId, version, Tools.LOCAL_RENDERER);
        if (Tools.LOCAL_RENDERER == null || !Tools.checkRendererCompatible(this, Tools.LOCAL_RENDERER)) {
            Tools.LOCAL_RENDERER = compatibility.rendererId;
            mRendererAutoSelected = true;
            Logger.appendToLog("Info: Auto-selected compatible renderer: " + Tools.LOCAL_RENDERER);
        }
        Tools.LOCAL_RENDERER = RendererPluginRegistry.runtimeRendererFor(this, Tools.LOCAL_RENDERER);
        if (mRendererAutoSelected) {
            Logger.appendToLog("Info: Auto renderer initialized before game surface: " + Tools.LOCAL_RENDERER);
        }
        Logger.appendToLog("Info: " + compatibility.diagnosticLine());
        if (usesModernAssets && shouldForceMobileGluesForModernEmulator(Tools.LOCAL_RENDERER)) {
            Log.w("runCraft", "Renderer " + Tools.LOCAL_RENDERER
                    + " is not reliable for modern Minecraft on the Android emulator; using MobileGlues");
            Tools.LOCAL_RENDERER = "opengles_mobileglues";
        }
        if(!Tools.checkRendererCompatible(this, Tools.LOCAL_RENDERER)) {
            Tools.RenderersList renderersList = Tools.getCompatibleRenderers(this);
            String firstCompatibleRenderer = renderersList.rendererIds.get(0);
            Log.w("runCraft","Incompatible renderer "+Tools.LOCAL_RENDERER+ " will be replaced with "+firstCompatibleRenderer);
            Tools.LOCAL_RENDERER = firstCompatibleRenderer;
            runOnUiThread(() -> Toast.makeText(this, R.string.autorendererselectfailed, Toast.LENGTH_LONG).show());
            Tools.releaseRenderersCache();
        }
        MinecraftGraphicsBackendPolicy.apply(compatibility.family, Tools.LOCAL_RENDERER);

        // MCL-3732 Mitigation
        // I don't trust the bug tracker. 'server-resource-pack" was removed in 1.20.3-pre3
        // so we use 12 to detect that. We still generate till 1.20.5 else we don't cover
        // 1.20.3-pre2 and such. Better to over than to under.
        File folder = new File(Tools.getGameDirPath(minecraftProfile), "server-resource-pack");
        try {
            if (Integer.parseInt(assetVersion) <= 12) folder.mkdir();
        } catch (NumberFormatException e) { folder.mkdir(); }

        MinecraftAccount minecraftAccount = PojavProfile.getCurrentProfileContent(this, null);
        if (hasMods("sodium"))
            Logger.appendToLog("WARNING: Sodium detected. Compatibility may depend on the selected renderer and installed mods.");
        Logger.appendToLog("--------- Starting game with Launcher Debug!");
        Tools.printLauncherInfo(versionId, Tools.isValidString(minecraftProfile.javaArgs) ? minecraftProfile.javaArgs : LauncherPreferences.PREF_CUSTOM_JAVA_ARGS);
        if (!mAdaptiveGraphicsDiagnostic.isEmpty()) {
            Logger.appendToLog("Info: " + mAdaptiveGraphicsDiagnostic
                    + ", effectiveRenderer=" + Tools.LOCAL_RENDERER);
        }
        if(Tools.LOCAL_RENDERER.equals("opengles_mobileglues")) {
            String rendererMinecraftVersion = MobileGluesVersionPolicy.resolveMinecraftVersion(
                    versionId, version.inheritsFrom);
            LauncherPreferences.writeMGRendererSettings(isBattlyClient, rendererMinecraftVersion);
        }
        updateGameStartingStage(R.string.launcher_starting_stage_jre, 64);
        JREUtils.redirectAndPrintJRELog();
        LauncherProfiles.load();
        int requiredJavaVersion = 8;
        if(version.javaVersion != null) requiredJavaVersion = version.javaVersion.majorVersion;
        Telemetry.logGameLaunch(versionId, requiredJavaVersion, Tools.LOCAL_RENDERER);
        VanillaPostShaderCompat.patchForAndroid(minecraftProfile, versionId, version.inheritsFrom);
        BattlyClientCompat.patchForAndroid(versionId);
        updateGameStartingStage(R.string.launcher_starting_stage_first_frame, 86);
        try {
            Tools.launchMinecraft(this, minecraftAccount, minecraftProfile, versionId, requiredJavaVersion);
        } finally {
            net.kdt.pojavlaunch.presencex.PresenceX.stopGame(this);
        }
        //Note that we actually stall in the above function, even if the game crashes. But let's be safe.
        Tools.runOnUiThread(this::hideGameStartingOverlay);
        Tools.runOnUiThread(()-> mServiceBinder.isActive = false);
    }

    private boolean isModernAssetVersion(String assetVersion) {
        return assetVersion != null
                && (assetVersion.matches("\\d+")
                || "1.17".equals(assetVersion)
                || "1.18".equals(assetVersion)
                || "1.19".equals(assetVersion));
    }

    private boolean shouldForceMobileGluesForModernEmulator(String renderer) {
        return Tools.isAndroidEmulator()
                && renderer != null
                && renderer.toLowerCase(Locale.ROOT).contains("zink");
    }

    private void dialogSendCustomKey() {
        drawerChoices(R.string.control_customkey, EfficientAndroidLWJGLKeycode.generateKeyName(),
                (dialog, position) -> EfficientAndroidLWJGLKeycode.execKeyIndex(position));
    }

    private void drawerChoices(int title, String[] choices, android.content.DialogInterface.OnClickListener listener) {
        new AlertDialog.Builder(this, R.style.GameDrawerDialog)
                .setTitle(title)
                .setAdapter(new ArrayAdapter<>(this, R.layout.item_game_drawer_choice, choices), listener)
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    boolean isInEditor;
    private void openCustomControls() {
        if(ingameControlsEditorListener == null || ingameControlsEditorArrayAdapter == null) return;

        mControlLayout.setModifiable(true);
        drawerTitle.setText(R.string.bui_controls);
        drawerActions.setAdapter(ingameControlsEditorArrayAdapter);
        drawerActions.setOnItemClickListener(ingameControlsEditorListener);
        mDrawerPullButton.setVisibility(View.VISIBLE);
        isInEditor = true;
        refreshFloatingSettings();
    }

    private void openLogOutput() {
        loggerView.setVisibility(View.VISIBLE);
    }

    private void openQuickSettings() {
        if(mQuickSettingSideDialog == null) {
            mQuickSettingSideDialog = new QuickSettingSideDialog(this, mControlLayout) {
                @Override
                public void onResolutionChanged() {
                    minecraftGLView.refreshSize();
                    mHotbarView.onResolutionChanged();
                }

                @Override
                public void onGyroStateChanged() {
                    mGyroControl.updateOrientation();
                    if (PREF_ENABLE_GYRO) {
                        mGyroControl.enable();
                    } else {
                        mGyroControl.disable();
                    }
                }
            };
        }
        mQuickSettingSideDialog.appear(true);
    }

    private void openBattlyWorlds() {
        openBattlyWorlds(false);
    }

    private void openBattlyWorlds(boolean autoHost) {
        if (!BattlyWorldsFeature.ENABLED) {
            BattlyWorldsFeature.showDisabledDialog(this);
            return;
        }
        if (!BattlyWorldsInvites.isBattlyLoggedIn(this)) {
            Toast.makeText(this, R.string.battlyworlds_login_required, Toast.LENGTH_LONG).show();
            return;
        }
        BattlyWorldsTrailerDialog.showIfNeeded(this,
                () -> new BattlyWorldsDialog(this, autoHost).show());
    }

    private void showGameActions() {
        drawerTitle.setText(R.string.controller_mode_game);
        drawerActions.setAdapter(gameActionArrayAdapter);
        drawerActions.setOnItemClickListener(gameActionClickListener);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void checkLanInvitePrompt() {
        if (!BattlyWorldsFeature.ENABLED || !BattlyWorldsPreferences.isAutoLanDetectionEnabled(this)) {
            return;
        }
        if (mLanInvitePromptHidden
                || mContentFrame == null
                || BattlyWorldsManager.getMode() != null
                || (mLanInvitePrompt != null && mLanInvitePrompt.getParent() != null)) {
            return;
        }
        if (!mLanLogReadInProgress.compareAndSet(false, true)) return;
        PojavApplication.sExecutorService.execute(() -> {
            String token = findLatestLanPortToken();
            Tools.runOnUiThread(() -> {
                mLanLogReadInProgress.set(false);
                if (isFinishing() || isDestroyed() || token.isEmpty()
                        || token.equals(mLastLanPromptToken)
                        || mLanInvitePromptHidden || BattlyWorldsManager.getMode() != null) return;
                mLastLanPromptToken = token;
                showLanInvitePrompt();
            });
        });
    }

    private String findLatestLanPortToken() {
        File latestLog = new File(Tools.DIR_GAME_HOME, "latestlog.txt");
        if (!latestLog.exists()) {
            return "";
        }
        try {
            String log = LogTailReader.readUtf8Tail(latestLog, 128 * 1024);
            String[] lines = log.split("\n");
            for (int i = lines.length - 1; i >= 0; i--) {
                String line = lines[i].trim();
                String lower = line.toLowerCase();
                if (lower.contains("local game hosted on port")
                        || lower.contains("started on port")
                        || (lower.contains("started on 0.0.0.0:") && lower.matches(".*:[0-9]{2,5}.*"))) {
                    return line;
                }
            }
        } catch (IOException ignored) {
        }
        return "";
    }

    private void showLanInvitePrompt() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.HORIZONTAL);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setPadding(dp(14), dp(12), dp(10), dp(12));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xF21A2A33);
        background.setCornerRadius(dp(20));
        background.setStroke(1, 0x335C7F87);
        panel.setBackground(background);
        panel.setElevation(dp(8));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.logo);
        icon.setPadding(dp(4), dp(4), dp(4), dp(4));
        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setColor(0x333C4E58);
        iconBackground.setCornerRadius(dp(14));
        icon.setBackground(iconBackground);
        panel.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));

        LinearLayout copy = new LinearLayout(this);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPadding(dp(12), 0, dp(10), 0);
        TextView title = new TextView(this);
        title.setText(R.string.battlyworlds_lan_prompt_title);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(14);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        TextView message = new TextView(this);
        message.setText(R.string.battlyworlds_lan_prompt_message);
        message.setTextColor(0xFFB4C5D0);
        message.setTextSize(12);
        message.setMaxLines(2);
        copy.addView(title);
        copy.addView(message);
        panel.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView action = new TextView(this);
        action.setText(R.string.battlyworlds_lan_prompt_action);
        action.setTextColor(0xFF0B171B);
        action.setTypeface(Typeface.DEFAULT_BOLD);
        action.setTextSize(13);
        action.setGravity(Gravity.CENTER);
        action.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable actionBackground = new GradientDrawable();
        actionBackground.setColor(0xFF8ADBC6);
        actionBackground.setCornerRadius(dp(14));
        action.setBackground(actionBackground);
        action.setOnClickListener(v -> {
            hideLanInvitePrompt(false);
            openBattlyWorlds(true);
        });
        panel.addView(action);

        ImageButton close = new ImageButton(this);
        close.setImageResource(R.drawable.ic_close_white);
        close.setColorFilter(0xFFFFFFFF);
        close.setBackgroundColor(Color.TRANSPARENT);
        close.setPadding(dp(9), dp(9), dp(9), dp(9));
        close.setOnClickListener(v -> hideLanInvitePrompt(true));
        panel.addView(close, new LinearLayout.LayoutParams(dp(38), dp(38)));

        int promptWidth = Math.min(dp(360), getResources().getDisplayMetrics().widthPixels - dp(36));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(promptWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.gravity = Gravity.TOP | Gravity.END;
        params.setMargins(0, dp(42), dp(18), 0);
        mLanInvitePrompt = panel;
        mContentFrame.addView(panel, params);
    }

    private void hideLanInvitePrompt(boolean remember) {
        if (remember) {
            mLanInvitePromptHidden = true;
        }
        if (mLanInvitePrompt != null && mLanInvitePrompt.getParent() instanceof ViewGroup) {
            ((ViewGroup) mLanInvitePrompt.getParent()).removeView(mLanInvitePrompt);
        }
        mLanInvitePrompt = null;
    }

    public static void toggleMouse(Context ctx) {
        if (CallbackBridge.isGrabbing()) return;

        Toast.makeText(ctx, touchpad.switchState()
                        ? R.string.control_mouseon : R.string.control_mouseoff,
                Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (mControlLayout != null && !isInEditor) mControlLayout.observeInput(event);
        if(isInEditor) {
            if(event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                if(event.getAction() == KeyEvent.ACTION_DOWN) mControlLayout.askToExit(this);
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK && !isMouseBackEvent(event)) {
            if (event.getAction() == KeyEvent.ACTION_UP
                    && (event.getFlags() & KeyEvent.FLAG_CANCELED) == 0) {
                handleGameBack();
            }
            return true;
        }
        if (event.getKeyCode() == KeyEvent.KEYCODE_ENTER) {
            // Some IMEs only dispatch ACTION_DOWN for their send button.
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                SDLActivity.disableSDLEditKeyboard();
            }
            return minecraftGLView.processKeyEvent(event);
        }
        return minecraftGLView.processKeyEvent(event);
    }

    private static boolean isMouseBackEvent(KeyEvent event) {
        int source = event.getSource();
        return ((source & InputDevice.SOURCE_MOUSE_RELATIVE) == InputDevice.SOURCE_MOUSE_RELATIVE
                || (source & InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE);
    }

    private void handleGameBack() {
        if (drawerLayout != null && navDrawer != null && drawerLayout.isDrawerVisible(navDrawer)) {
            drawerLayout.closeDrawer(navDrawer);
            return;
        }
        if (isInEditor && mControlLayout != null) {
            mControlLayout.askToExit(this);
            return;
        }
        if (touchCharInput != null && touchCharInput.isEnabled()) {
            touchCharInput.disable();
            Tools.hideKeyboard(touchCharInput);
            return;
        }
        sendKeyPress(LwjglGlfwKeycode.GLFW_KEY_ESCAPE);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (mControlLayout != null && !isInEditor) mControlLayout.observeInput(event);
        // The custom-control overlay can own focus while Minecraft is running. In that state
        // Android does not dispatch joystick MotionEvents to MinecraftGLSurface and may instead
        // synthesize DPAD compatibility keys from a stick. Route controller motion at Activity
        // level so analog sticks always reach Battly's gamepad handler exactly once.
        if (minecraftGLView != null && (Gamepad.isGamepadEvent(event)
                || (!isInEditor && net.kdt.pojavlaunch.customcontrols.mouse.PhysicalMouseInput.isMouseEvent(event)
                && !drawerLayout.isDrawerOpen(navDrawer)))) {
            return minecraftGLView.dispatchGenericMotionEvent(event);
        }
        return super.dispatchGenericMotionEvent(event);
    }

    public static void switchKeyboardState() {
        if(touchCharInput != null) touchCharInput.switchKeyboardState();
    }

    public static void setGameTextInputActive(boolean active) {
        final net.kdt.pojavlaunch.customcontrols.keyboard.TouchCharInput input = touchCharInput;
        if (input == null) return;
        Tools.MAIN_HANDLER.post(() -> {
            if (touchCharInput != input) return;
            if (MinecraftGLSurface.isSdlInputBridgeEnabled()) {
                SDLActivity.setGameTextInputActive(active);
            } else if (!net.kdt.pojavlaunch.customcontrols.keyboard.GameKeyboardPreferences
                    .autoOpen(input.getContext())) {
                return;
            } else if (active) {
                input.showKeyboard();
            } else {
                Tools.hideKeyboard(input);
                input.disable();
            }
        });
    }

    public static void switchKeyboardState(boolean panning) {
        if (touchCharInput == null) return;
        Context context = touchCharInput.getContext();
        if (context instanceof Activity) {
            Activity activity = (Activity) context;
            activity.getWindow().setSoftInputMode(panning
                    ? WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
                    : WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        touchCharInput.switchKeyboardState();
    }

    @Keep
    public static void openLink(String link) {
        Context ctx = touchpad.getContext(); // no more better way to obtain a context statically
        ((Activity)ctx).runOnUiThread(() -> {
            try {
                if(link.startsWith("file:")) {
                    int truncLength = 5;
                    if(link.startsWith("file://")) truncLength = 7;
                    String path = link.substring(truncLength);
                    Tools.openPath(ctx, new File(path), false);
                }else {
                    Intent intent = new Intent(Intent.ACTION_VIEW);
                    intent.setDataAndType(Uri.parse(link), "*/*");
                    ctx.startActivity(intent);
                }
            } catch (Throwable th) {
                Tools.showError(ctx, th);
            }
        });
    }

    @SuppressWarnings("unused") //TODO: actually use it
    public static void openPath(String path) {
        Context ctx = touchpad.getContext(); // no more better way to obtain a context statically
        ((Activity)ctx).runOnUiThread(() -> {
            try {
                Tools.openPath(ctx, new File(path), false);
            } catch (Throwable th) {
                Tools.showError(ctx, th);
            }
        });
    }

    @Keep
    public static void querySystemClipboard() {
        Tools.runOnUiThread(()->{
            ClipData clipData = GLOBAL_CLIPBOARD.getPrimaryClip();
            if(clipData == null) {
                AWTInputBridge.nativeClipboardReceived(null, null);
                return;
            }
            ClipData.Item firstClipItem = clipData.getItemAt(0);
            //TODO: coerce to HTML if the clip item is styled
            CharSequence clipItemText = firstClipItem.getText();
            if(clipItemText == null) {
                AWTInputBridge.nativeClipboardReceived(null, null);
                return;
            }
            AWTInputBridge.nativeClipboardReceived(clipItemText.toString(), "plain");
        });
    }

    @Keep
    public static void putClipboardData(String data, String mimeType) {
        Tools.runOnUiThread(()-> {
            ClipData clipData = null;
            switch(mimeType) {
                case "text/plain":
                    clipData = ClipData.newPlainText("AWT Paste", data);
                    break;
                case "text/html":
                    clipData = ClipData.newHtmlText("AWT Paste", data, data);
            }
            if(clipData != null) GLOBAL_CLIPBOARD.setPrimaryClip(clipData);
        });
    }

    @Override
    public void onClickedMenu() {
        minecraftGLView.setLauncherMenuOpen(true);
        // In-window panels (e.g. quick settings) don't trigger a window focus change.
        if (MinecraftGLSurface.isSdlInputBridgeEnabled()) {
            if (SDLActivity.isSDLEditKeyboardActive()) SDLActivity.disableSDLEditKeyboard();
        } else if (touchCharInput != null && touchCharInput.isEnabled()) {
            touchCharInput.disable();
            Tools.hideKeyboard(touchCharInput);
        }
        drawerLayout.openDrawer(navDrawer);
        navDrawer.requestLayout();
    }

    private void refreshFloatingSettings() {
        boolean hidden = LauncherPreferences.DEFAULT_PREF.getBoolean(FLOATING_SETTINGS_HIDDEN, false);
        mDrawerPullButton.setVisibility(isInEditor || (!hidden && !mControlLayout.hasMenuButton())
                ? View.VISIBLE : View.GONE);
        drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            settingsSwipeConsumed = false;
            settingsSwipeCandidate = false;
            if (drawerLayout != null && !isInEditor && !drawerLayout.isDrawerVisible(navDrawer)
                    && event.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER
                    && LauncherPreferences.DEFAULT_PREF.getBoolean(FLOATING_SETTINGS_HIDDEN, false)) {
                // The render layout may extend past the physical edge when the cutout is ignored.
                android.graphics.Point display = new android.graphics.Point();
                getWindowManager().getDefaultDisplay().getRealSize(display);
                settingsSwipeX = event.getRawX();
                settingsSwipeY = event.getRawY();
                settingsSwipeCandidate = settingsSwipeX >= display.x - dp(36);
            }
        } else if (settingsSwipeConsumed) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                settingsSwipeConsumed = false;
            }
            return true;
        } else if (settingsSwipeCandidate && action == MotionEvent.ACTION_MOVE) {
            float inward = settingsSwipeX - event.getRawX();
            float vertical = Math.abs(settingsSwipeY - event.getRawY());
            if (vertical > dp(28) && vertical > inward) {
                settingsSwipeCandidate = false;
            } else if (inward > dp(42) && inward > vertical * 2f) {
                settingsSwipeCandidate = false;
                settingsSwipeConsumed = true;
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                onClickedMenu();
                return true;
            }
        } else if (action != MotionEvent.ACTION_MOVE) {
            settingsSwipeCandidate = false;
        }
        return super.dispatchTouchEvent(event);
    }

    private void showFloatingSettingsOptions() {
        boolean hidden = LauncherPreferences.DEFAULT_PREF.getBoolean(FLOATING_SETTINGS_HIDDEN, false);
        drawerChoices(R.string.game_settings_handle,
                new String[]{getString(hidden ? R.string.game_settings_handle_show
                        : R.string.game_settings_handle_hide), getString(R.string.game_settings_handle_reset)},
                (dialog, position) -> {
                    if (position == 0) {
                        LauncherPreferences.DEFAULT_PREF.edit()
                                .putBoolean(FLOATING_SETTINGS_HIDDEN, !hidden).apply();
                        refreshFloatingSettings();
                        if (!hidden) Toast.makeText(this, R.string.game_settings_handle_recover,
                                Toast.LENGTH_LONG).show();
                    } else {
                        LauncherPreferences.DEFAULT_PREF.edit()
                                .remove(FLOATING_SETTINGS_X).remove(FLOATING_SETTINGS_Y)
                                .putBoolean(FLOATING_SETTINGS_HIDDEN, false).apply();
                        refreshFloatingSettings();
                        restoreFloatingSettingsPosition();
                    }
                });
    }

    private void saveFloatingSettingsPosition() {
        int width = mControlLayout.getWidth() - mDrawerPullButton.getWidth();
        int height = mControlLayout.getHeight() - mDrawerPullButton.getHeight();
        LauncherPreferences.DEFAULT_PREF.edit()
                .putFloat(FLOATING_SETTINGS_X, width > 0 ? mDrawerPullButton.getX() / width : 0.5f)
                .putFloat(FLOATING_SETTINGS_Y, height > 0 ? mDrawerPullButton.getY() / height : 0f)
                .apply();
    }

    private void restoreFloatingSettingsPosition() {
        if (!LauncherPreferences.DEFAULT_PREF.contains(FLOATING_SETTINGS_X)) {
            mDrawerPullButton.setTranslationX(0);
            mDrawerPullButton.setTranslationY(0);
            return;
        }
        float x = LauncherPreferences.DEFAULT_PREF.getFloat(FLOATING_SETTINGS_X, 0.5f);
        float y = LauncherPreferences.DEFAULT_PREF.getFloat(FLOATING_SETTINGS_Y, 0f);
        mDrawerPullButton.setX(x * Math.max(0, mControlLayout.getWidth() - mDrawerPullButton.getWidth()));
        mDrawerPullButton.setY(y * Math.max(0, mControlLayout.getHeight() - mDrawerPullButton.getHeight()));
    }

    @Override
    public void exitEditor() {
        try {
            mControlLayout.loadLayout((CustomControls)null);
            mControlLayout.setModifiable(false);
            mControlLayout.loadLayout(
                    sessionControlPath != null ? sessionControlPath : minecraftProfile.controlFile == null
                            ? LauncherPreferences.PREF_DEFAULTCTRL_PATH
                            : Tools.CTRLMAP_PATH + "/" + minecraftProfile.controlFile);
        } catch (IOException e) {
            Tools.showError(this,e);
        }

        showGameActions();
        isInEditor = false;
        minecraftGLView.setLauncherMenuOpen(drawerLayout.isDrawerVisible(navDrawer));
        refreshFloatingSettings();
    }

    @Override
    public void onServiceConnected(ComponentName name, IBinder service) {
        GameService.LocalBinder localBinder = (GameService.LocalBinder) service;
        mServiceBinder = localBinder;
        updateGameStartingStage(R.string.launcher_starting_stage_surface, 18);
        minecraftGLView.start(localBinder.isActive, touchpad);
        localBinder.isActive = true;
    }

    @Override
    public void onServiceDisconnected(ComponentName name) {

    }

    /*
     * Android 14 (or some devices, at least) seems to dispatch the the captured mouse events as trackball events
     * due to a bug(?) somewhere(????)
     */
    @RequiresApi(api = Build.VERSION_CODES.O)
    private boolean checkCaptureDispatchConditions(MotionEvent event) {
        // On my device, the mouse sends events as a relative mouse device.
        // Not comparing with == here because apparently `eventSource` is a mask that can
        // sometimes indicate multiple sources, like in the case of InputDevice.SOURCE_TOUCHPAD
        // (which is *also* an InputDevice.SOURCE_MOUSE when controlling a cursor)
        return net.kdt.pojavlaunch.customcontrols.mouse.PhysicalMouseInput.isMouseEvent(event);
    }

    @Override
    public boolean dispatchTrackballEvent(MotionEvent ev) {
        if(Tools.isAndroid8OrHigher() && checkCaptureDispatchConditions(ev))
            return minecraftGLView.dispatchCapturedPointerEvent(ev);
        else return super.dispatchTrackballEvent(ev);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        if (hasFocus) {
            Tools.setFullscreen(this, setFullscreen());
            Tools.updateWindowSize(this);
            if (minecraftGLView != null) {
                minecraftGLView.postDelayed(() -> minecraftGLView.refreshSize(true), 250);
            }
        }
        super.onWindowFocusChanged(hasFocus);
    }

    @Override
    public void onBackPressed() {
        handleGameBack();
    }
}
