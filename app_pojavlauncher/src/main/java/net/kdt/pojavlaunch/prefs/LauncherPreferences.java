package net.kdt.pojavlaunch.prefs;

import static android.os.Build.VERSION.SDK_INT;
import static android.os.Build.VERSION_CODES.P;

import static net.kdt.pojavlaunch.Architecture.is32BitsDevice;

import android.app.Activity;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Build;
import android.os.StatFs;
import android.util.DisplayMetrics;
import android.util.Log;

import androidx.preference.PreferenceManager;

import net.kdt.pojavlaunch.*;
import net.kdt.pojavlaunch.multirt.MultiRTUtils;
import net.kdt.pojavlaunch.utils.FileUtils;
import net.kdt.pojavlaunch.utils.JREUtils;
import net.kdt.pojavlaunch.utils.AdaptiveDownloadPolicy;
import net.kdt.pojavlaunch.utils.MobileGluesVersionPolicy;

import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;

public class LauncherPreferences {
    public static final String PREF_KEY_CURRENT_PROFILE = "currentProfile";
    public static final String PREF_KEY_SKIP_NOTIFICATION_CHECK = "skipNotificationPermissionCheck";

    public static SharedPreferences DEFAULT_PREF;

	public static boolean PREF_IGNORE_NOTCH = false;
	public static int PREF_NOTCH_SIZE = 0;
	public static float PREF_BUTTONSIZE = 100f;
	public static float PREF_MOUSESCALE = 1f;
    public static String PREF_CURSOR_STYLE = "default";
    public static String PREF_CURSOR_CUSTOM_PATH = "";
    public static int PREF_CURSOR_OPACITY = 100;
    public static String PREF_CURSOR_HOTSPOT = "top_left";
	public static int PREF_LONGPRESS_TRIGGER = 300;
	public static String PREF_DEFAULTCTRL_PATH = Tools.CTRLDEF_FILE;
	public static String PREF_CUSTOM_JAVA_ARGS;
    public static volatile boolean PREF_FORCE_ENGLISH;
    public static final String PREF_VERSION_REPOS = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    public static boolean PREF_CHECK_LIBRARY_SHA = true;
    public static boolean PREF_DISABLE_GESTURES = false;
    public static boolean PREF_DISABLE_LONG_PRESS_DROP = false;
    public static boolean PREF_GAMEPAD_SDL_PASSTHRU = false;
    public static boolean PREF_GAMEPAD_FORCEDSDL_PASSTHRU = false;
    public static boolean PREF_DISABLE_SWAP_HAND = false;
    public static float PREF_MOUSESPEED = 1f;
    public static float PREF_TOUCHSCREEN_SENSITIVITY = 1f;
    public static boolean PREF_INGAME_MENU_LEFT = false;
    public static int PREF_RAM_ALLOCATION;
    public static String PREF_DEFAULT_RUNTIME;
    public static boolean PREF_SUSTAINED_PERFORMANCE = false;
    public static boolean PREF_VIRTUAL_MOUSE_START = false;
    public static boolean PREF_ARC_CAPES = false;
    public static boolean PREF_BATTLY_ONBOARDING_COMPLETED = false;
    public static final String REPLAY_AUTO = "battlyReplayAuto";
    public static boolean PREF_USE_ALTERNATE_SURFACE = true;
    public static String PREF_RENDERER = "auto";
    public static String PREF_GRAPHICS_PROFILE = "auto";
    public static boolean PREF_JAVA_SANDBOX = true;
    public static float PREF_SCALE_FACTOR = 1f;

    public static boolean PREF_ENABLE_GYRO = false;
    public static float PREF_GYRO_SENSITIVITY = 1f;
    public static int PREF_GYRO_SAMPLE_RATE = 16;
    public static boolean PREF_GYRO_SMOOTHING = true;
    public static boolean PREF_GYRO_INVERT_X = false;
    public static boolean PREF_GYRO_INVERT_Y = false;

    public static boolean PREF_FORCE_VSYNC = false;

    public static boolean PREF_BUTTON_ALL_CAPS = true;
    public static boolean PREF_DUMP_SHADERS = false;
    public static float PREF_DEADZONE_SCALE = 1f;
    public static String PREF_GAMEPAD_INPUT_MODE = "battly";
    public static float PREF_GAMEPAD_CAMERA_SENSITIVITY = 1f;
    public static boolean PREF_GAMEPAD_CAMERA_INVERT_X = false;
    public static boolean PREF_GAMEPAD_CAMERA_INVERT_Y = false;
    public static boolean PREF_BIG_CORE_AFFINITY = false;
    public static boolean PREF_ZINK_PREFER_SYSTEM_DRIVER = false;
    
    public static boolean PREF_VERIFY_MANIFEST = true;
    public static String PREF_DOWNLOAD_SOURCE = "default";
    public static int PREF_DOWNLOAD_THREAD_COUNT = AdaptiveDownloadPolicy.DEFAULT_WORKERS;
    public static boolean PREF_SKIP_NOTIFICATION_PERMISSION_CHECK = false;
    public static boolean PREF_VSYNC_IN_ZINK = true;
    public static boolean PREF_FORCE_ENABLE_TOUCHCONTROLLER = false;
    public static int PREF_TOUCHCONTROLLER_VIBRATE_LENGTH = 100;

    public static boolean PREF_MOUSE_GRAB_FORCE = false;
    public static boolean PREF_OFFLINE_MODE = false;


    public static void loadPreferences(Context ctx) {
        if (DEFAULT_PREF == null) {
            DEFAULT_PREF = PreferenceManager.getDefaultSharedPreferences(ctx);
        }
        //Required for CTRLDEF_FILE and MultiRT
        Tools.initStorageConstants(ctx);
        boolean isEntryLevelDevice = isEntryLevelDevice(ctx);
        boolean isDevicePowerful = !isEntryLevelDevice && isDevicePowerful(ctx);

        PREF_BUTTONSIZE = DEFAULT_PREF.getInt("buttonscale", 100);
        PREF_MOUSESCALE = DEFAULT_PREF.getInt("mousescale", 100)/100f;
        PREF_CURSOR_STYLE = DEFAULT_PREF.getString("cursorStyle", "default");
        PREF_CURSOR_CUSTOM_PATH = DEFAULT_PREF.getString("cursorCustomPath", "");
        PREF_CURSOR_OPACITY = clamp(DEFAULT_PREF.getInt("cursorOpacity", 100), 20, 100);
        PREF_CURSOR_HOTSPOT = DEFAULT_PREF.getString("cursorHotspot", "top_left");
        PREF_MOUSESPEED = ((float)DEFAULT_PREF.getInt("mousespeed",100))/100f;
        PREF_TOUCHSCREEN_SENSITIVITY = ((float) DEFAULT_PREF.getInt(
                "touchscreenSensitivity", 100)) / 100f;
        PREF_INGAME_MENU_LEFT = DEFAULT_PREF.getBoolean("ingameMenuLeft", false);
        PREF_IGNORE_NOTCH = DEFAULT_PREF.getBoolean("ignoreNotch", false);
		PREF_LONGPRESS_TRIGGER = DEFAULT_PREF.getInt("timeLongPressTrigger", 300);
		PREF_DEFAULTCTRL_PATH = DEFAULT_PREF.getString("defaultCtrl", Tools.CTRLDEF_FILE);
        PREF_CHECK_LIBRARY_SHA = DEFAULT_PREF.getBoolean("checkLibraries",true);
        PREF_DISABLE_GESTURES = DEFAULT_PREF.getBoolean("disableGestures",false);
        PREF_DISABLE_LONG_PRESS_DROP = DEFAULT_PREF.getBoolean("disableLongPressDrop", false);
        PREF_GAMEPAD_SDL_PASSTHRU = DEFAULT_PREF.getBoolean("gamepadPassthru",false);
        PREF_GAMEPAD_FORCEDSDL_PASSTHRU = DEFAULT_PREF.getBoolean("gamepadPassthruForced",false);
        PREF_DISABLE_SWAP_HAND = DEFAULT_PREF.getBoolean("disableDoubleTap", false);
        PREF_RAM_ALLOCATION = DEFAULT_PREF.getInt("allocation", findBestRAMAllocation(ctx));
        PREF_BATTLY_ONBOARDING_COMPLETED = DEFAULT_PREF.getBoolean("battly_onboarding_completed", false);
        PREF_CUSTOM_JAVA_ARGS = DEFAULT_PREF.getString("javaArgs", "");
        PREF_SUSTAINED_PERFORMANCE = DEFAULT_PREF.getBoolean("sustainedPerformance", isEntryLevelDevice || isDevicePowerful);
        PREF_VIRTUAL_MOUSE_START = DEFAULT_PREF.getBoolean("mouse_start", false);
        PREF_ARC_CAPES = DEFAULT_PREF.getBoolean("arc_capes",false);
        PREF_USE_ALTERNATE_SURFACE = DEFAULT_PREF.getBoolean("alternate_surface", isDevicePowerful);
        PREF_RENDERER = DEFAULT_PREF.getString("renderer", "auto");
        PREF_GRAPHICS_PROFILE = DEFAULT_PREF.getString("graphicsProfile", "auto");
        PREF_JAVA_SANDBOX = DEFAULT_PREF.getBoolean("java_sandbox", true);
        PREF_SCALE_FACTOR = DEFAULT_PREF.getInt("resolutionRatio", findBestResolution(ctx, isDevicePowerful))/100f;
        PREF_ENABLE_GYRO = DEFAULT_PREF.getBoolean("enableGyro", false);
        PREF_GYRO_SENSITIVITY = ((float)DEFAULT_PREF.getInt("gyroSensitivity", 100))/100f;
        PREF_GYRO_SAMPLE_RATE = DEFAULT_PREF.getInt("gyroSampleRate", 16);
        PREF_GYRO_SMOOTHING = DEFAULT_PREF.getBoolean("gyroSmoothing", true);
        PREF_GYRO_INVERT_X = DEFAULT_PREF.getBoolean("gyroInvertX", false);
        PREF_GYRO_INVERT_Y = DEFAULT_PREF.getBoolean("gyroInvertY", false);
        PREF_FORCE_VSYNC = DEFAULT_PREF.getBoolean("force_vsync", true);
        PREF_BUTTON_ALL_CAPS = DEFAULT_PREF.getBoolean("buttonAllCaps", true);
        PREF_DUMP_SHADERS = DEFAULT_PREF.getBoolean("dump_shaders", false);
        PREF_DEADZONE_SCALE = ((float) DEFAULT_PREF.getInt("gamepad_deadzone_scale", 100))/100f;
        PREF_GAMEPAD_INPUT_MODE = DEFAULT_PREF.getString("gamepadInputMode", "battly");
        PREF_GAMEPAD_CAMERA_SENSITIVITY = DEFAULT_PREF.getInt("gamepadCameraSensitivity", 100) / 100f;
        PREF_GAMEPAD_CAMERA_INVERT_X = DEFAULT_PREF.getBoolean("gamepadCameraInvertX", false);
        PREF_GAMEPAD_CAMERA_INVERT_Y = DEFAULT_PREF.getBoolean("gamepadCameraInvertY", false);
        net.kdt.pojavlaunch.customcontrols.PeripheralInputSettings.load(DEFAULT_PREF);
        PREF_BIG_CORE_AFFINITY = DEFAULT_PREF.getBoolean("bigCoreAffinity", false);
        PREF_ZINK_PREFER_SYSTEM_DRIVER = DEFAULT_PREF.getBoolean("zinkPreferSystemDriver", false);
        PREF_DOWNLOAD_SOURCE = "default";
        if (DEFAULT_PREF.contains("downloadSource")) {
            DEFAULT_PREF.edit().remove("downloadSource").apply();
        }
        int storedDownloadThreads = DEFAULT_PREF.getInt(
                "downloadThreadCount", AdaptiveDownloadPolicy.DEFAULT_WORKERS);
        boolean hadAutomaticDownloadSetting = DEFAULT_PREF.contains("downloadThreadsAuto");
        int configuredDownloadThreads = hadAutomaticDownloadSetting
                && DEFAULT_PREF.getBoolean("downloadThreadsAuto", true)
                ? AdaptiveDownloadPolicy.DEFAULT_WORKERS
                : storedDownloadThreads;
        PREF_DOWNLOAD_THREAD_COUNT = AdaptiveDownloadPolicy.clamp(configuredDownloadThreads);
        if (hadAutomaticDownloadSetting || PREF_DOWNLOAD_THREAD_COUNT != storedDownloadThreads) {
            DEFAULT_PREF.edit()
                    .putInt("downloadThreadCount", PREF_DOWNLOAD_THREAD_COUNT)
                    .remove("downloadThreadsAuto")
                    .apply();
        }
        PREF_VERIFY_MANIFEST = DEFAULT_PREF.getBoolean("verifyManifest", true);
        PREF_SKIP_NOTIFICATION_PERMISSION_CHECK = DEFAULT_PREF.getBoolean(PREF_KEY_SKIP_NOTIFICATION_CHECK, false);
        PREF_VSYNC_IN_ZINK = DEFAULT_PREF.getBoolean("vsync_in_zink", true);
        PREF_FORCE_ENABLE_TOUCHCONTROLLER = DEFAULT_PREF.getBoolean("forceEnableTouchController", false);
        PREF_TOUCHCONTROLLER_VIBRATE_LENGTH = DEFAULT_PREF.getInt("touchControllerVibrateLength", 100);
        PREF_MOUSE_GRAB_FORCE = DEFAULT_PREF.getBoolean("always_grab_mouse", false);
        PREF_OFFLINE_MODE = DEFAULT_PREF.getBoolean(
                net.kdt.pojavlaunch.utils.BattlyOfflineMode.PREF_KEY, false);

        String argLwjglLibname = "-Dorg.lwjgl.opengl.libname=";
        for (String arg : JREUtils.parseJavaArguments(PREF_CUSTOM_JAVA_ARGS)) {
            if (arg.startsWith(argLwjglLibname)) {
                // purge arg
                DEFAULT_PREF.edit().putString("javaArgs",
                    PREF_CUSTOM_JAVA_ARGS.replace(arg, "")).apply();
            }
        }
        if(DEFAULT_PREF.contains("defaultRuntime")) {
            PREF_DEFAULT_RUNTIME = DEFAULT_PREF.getString("defaultRuntime","");
        }else{
            if(MultiRTUtils.getRuntimes().isEmpty()) {
                PREF_DEFAULT_RUNTIME = "";
                return;
            }
            PREF_DEFAULT_RUNTIME = MultiRTUtils.getRuntimes().get(0).name;
            LauncherPreferences.DEFAULT_PREF.edit().putString("defaultRuntime",LauncherPreferences.PREF_DEFAULT_RUNTIME).apply();
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /**
     * This functions aims at finding the best default RAM amount,
     * according to the RAM amount of the physical device.
     * Put not enough RAM ? Minecraft will lag and crash.
     * Put too much RAM ?
     * The GC will lag, android won't be able to breathe properly.
     * @param ctx Context needed to get the total memory of the device.
     * @return The best default value found.
     */
    private static int findBestRAMAllocation(Context ctx){
        int deviceRam = Tools.getTotalDeviceMemory(ctx);
        if (deviceRam < 1024) return 296;
        if (deviceRam < 1536) return 448;
        if (deviceRam < 2048) return 576;
        // Limit the max for 32 bits devices more harshly
        if (is32BitsDevice()) return 696;

        if (deviceRam < 3064) return 768;
        if (deviceRam < 4096) return 1024;
        if (deviceRam < 6144) return 1280;
        return 2048; //Default RAM allocation for 64 bits
    }

    /// Find a correct resolution for the device
    ///
    /// Some devices are shipped with a ridiculously high resolution, which can cause performance issues
    /// This function will try to find a resolution that is good enough for the device
    private static int findBestResolution(Context context, boolean isDevicePowerful) {
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        int minSide = Math.min(metrics.widthPixels, metrics.heightPixels);
        int deviceRam = Tools.getTotalDeviceMemory(context);
        int targetSide = isDevicePowerful ? 1080 : (deviceRam < 4096 || isLowStorageDevice(context) ? 540 : 720);
        if (minSide <= targetSide) return 100; // No need to scale down

        float ratio = (100f * targetSide / minSide);
        // The value must match the seekbar values
        int increment = context.getResources().getInteger(R.integer.resolution_seekbar_increment);
        return (int) (Math.ceil(ratio / increment) * increment);
    }

    /// Check if the device is considered powerful.
    /// Powerful devices will have some energy saving tweaks enabled by default
    private static boolean isDevicePowerful(Context context) {
        if (SDK_INT < Build.VERSION_CODES.Q) return false;
        if (Tools.getTotalDeviceMemory(context) <= 4096) return false;
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        if (Math.min(metrics.widthPixels, metrics.heightPixels) < 1080) return false;
        if (Runtime.getRuntime().availableProcessors() <= 4) return false;
        if (hasAllCoreSameFreq()) return false;
        return true;
    }

    private static boolean isEntryLevelDevice(Context context) {
        return Tools.getTotalDeviceMemory(context) < 6144 || isLowStorageDevice(context);
    }

    private static boolean isLowStorageDevice(Context context) {
        try {
            File filesDir = context.getExternalFilesDir(null);
            if (filesDir == null) filesDir = context.getFilesDir();
            StatFs statFs = new StatFs(filesDir.getAbsolutePath());
            long totalBytes = statFs.getBlockSizeLong() * statFs.getBlockCountLong();
            return totalBytes > 0 && totalBytes < 64L * 1024L * 1024L * 1024L;
        } catch (Throwable throwable) {
            return false;
        }
    }

    private static boolean hasAllCoreSameFreq() {
        int coreCount = Runtime.getRuntime().availableProcessors();
        try {
            String freq0 = Tools.read("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq");
            String freqX = Tools.read("/sys/devices/system/cpu/cpu" + (coreCount - 1) + "/cpufreq/cpuinfo_max_freq");
            if(freq0.equals(freqX)) return true;
        } catch (IOException e) {
            Log.e("LauncherPreferences", "Failed to read CPU frequencies", e);
        }
        return false;
    }

    /** Compute the notch size to avoid being out of bounds */
    public static void computeNotchSize(Activity activity) {
        if (Build.VERSION.SDK_INT < P) return;
        try {
            final Rect cutout;
            if(SDK_INT >= Build.VERSION_CODES.S){
                cutout = activity.getWindowManager().getCurrentWindowMetrics().getWindowInsets().getDisplayCutout().getBoundingRects().get(0);
            } else {
                cutout = activity.getWindow().getDecorView().getRootWindowInsets().getDisplayCutout().getBoundingRects().get(0);
            }

            // Notch values are rotation sensitive, handle all cases
            int orientation = activity.getResources().getConfiguration().orientation;
            if (orientation == Configuration.ORIENTATION_PORTRAIT) LauncherPreferences.PREF_NOTCH_SIZE = cutout.height();
            else if (orientation == Configuration.ORIENTATION_LANDSCAPE) LauncherPreferences.PREF_NOTCH_SIZE = cutout.width();
            else LauncherPreferences.PREF_NOTCH_SIZE = Math.min(cutout.width(), cutout.height());

        }catch (Exception e){
            Log.i("NOTCH DETECTION", "No notch detected, or the device if in split screen mode");
            LauncherPreferences.PREF_NOTCH_SIZE = 0;
        }
        Tools.updateWindowSize(activity);
    }
    public static void writeMGRendererSettings() throws IOException {
        writeMGRendererSettings(false, null);
    }

    public static void writeMGRendererSettings(boolean forceNoAngle) throws IOException {
        writeMGRendererSettings(forceNoAngle, null);
    }

    public static void writeMGRendererSettings(boolean forceNoAngle, String minecraftVersion) throws IOException {
        LinkedHashMap<String, Object> MGConfigJson = new LinkedHashMap<>();
        boolean androidEmulator = Tools.isAndroidEmulator();
        // Copying the defaultValues from pref_renderer.xml to use as defaults here too

        // We need to get the string and convert it to int because the android:defaultValues only takes in string-arrays.
        // Using .getInt() leads to a class cast exception and using integer-arrays will just crash the layout/fragment.
        String angleSetting = DEFAULT_PREF.getString("mg_renderer_setting_angle", "0");
        if (forceNoAngle) {
            angleSetting = "0";
        } else if (androidEmulator) {
            angleSetting = "3";
        }
        MGConfigJson.put("enableANGLE", Integer.parseInt(angleSetting));
        int noErrorSetting = Integer.parseInt(DEFAULT_PREF.getString("mg_renderer_setting_errorSetting", "0"));
        if (requiresMobileGluesShaderErrorWorkaround(minecraftVersion)) {
            noErrorSetting = Math.max(noErrorSetting, 2);
            Logger.appendToLog("Info: MobileGlues shader/program error workaround enabled for "
                    + minecraftVersion);
        }
        MGConfigJson.put("enableNoError", noErrorSetting);
        MGConfigJson.put("fsr1Setting", Integer.parseInt(DEFAULT_PREF.getString("mg_renderer_setting_fsr", "0")));

        // These guys are SwitchPreferences so they get special treatment, they need to be converted to ints
        int gl43exts = DEFAULT_PREF.getBoolean("mg_renderer_setting_gl43exts", false) ? 1 : 0;
        int computeShaderext = DEFAULT_PREF.getBoolean("mg_renderer_computeShaderext", false) ? 1 : 0;
        int angleDepthClearFixMode = Integer.parseInt(
                DEFAULT_PREF.getString("mg_renderer_setting_angleDepthClearFixModeV2", "0"));
        int timerQueryExt = DEFAULT_PREF.getBoolean("mg_renderer_setting_timerQueryExt", false) ? 1 : 0;
        int dsaExt = DEFAULT_PREF.getBoolean("mg_renderer_dsaExt", false) ? 1 : 0;
        MGConfigJson.put("enableExtGL43", gl43exts);
        MGConfigJson.put("enableExtComputeShader", computeShaderext);
        // Android persisted the old default (0) even when settings were never changed.
        MGConfigJson.put("angleDepthClearFixMode", angleDepthClearFixMode == 0 ? 3 : Math.max(0, angleDepthClearFixMode));
        MGConfigJson.put("enableExtTimerQuery", timerQueryExt);
        MGConfigJson.put("enableExtDirectStateAccess", dsaExt);
        putNonEmpty(MGConfigJson, "multidrawOrder",
                DEFAULT_PREF.getString("mg_renderer_multidraw_order", ""));
        putNonEmpty(MGConfigJson, "multidrawOrderArrays",
                DEFAULT_PREF.getString("mg_renderer_multidraw_arrays", ""));
        putNonEmpty(MGConfigJson, "multidrawOrderElements",
                DEFAULT_PREF.getString("mg_renderer_multidraw_elements", ""));
        putNonEmpty(MGConfigJson, "multidrawOrderElementsBaseVertex",
                DEFAULT_PREF.getString("mg_renderer_multidraw_elements_base_vertex", ""));
        putNonEmpty(MGConfigJson, "multidrawOrderArraysIndirect",
                DEFAULT_PREF.getString("mg_renderer_multidraw_arrays_indirect", ""));
        putNonEmpty(MGConfigJson, "multidrawOrderElementsIndirect",
                DEFAULT_PREF.getString("mg_renderer_multidraw_elements_indirect", ""));
        MGConfigJson.put("hideMGEnvLevel", Integer.parseInt(
                DEFAULT_PREF.getString("mg_renderer_hide_environment", "0")));
        int customGlVersion = Integer.parseInt(
                DEFAULT_PREF.getString("mg_renderer_custom_gl_version", "0"));
        if (customGlVersion > 0) {
            MGConfigJson.put("customGLVersion", customGlVersion);
        }
        if (androidEmulator) {
            MGConfigJson.put("customGLVersion", 33);
        }
        MGConfigJson.put("maxGlslCacheSize", Integer.parseInt(DEFAULT_PREF.getString("mg_renderer_setting_glsl_cache_size", "128")));
        File configFile = new File(Tools.DIR_DATA + "/MobileGlues", "config.json");
        FileUtils.ensureParentDirectory(configFile);
        try {
            Tools.write(configFile.getAbsolutePath(),Tools.GLOBAL_GSON.toJson(MGConfigJson));
            Logger.appendToLog("Writing MG configs to " + configFile.getAbsolutePath());
            Logger.appendToLog("MG Config is " + Tools.GLOBAL_GSON.toJson(MGConfigJson));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static void putNonEmpty(LinkedHashMap<String, Object> target, String key, String value) {
        if (value != null && !value.trim().isEmpty()) {
            target.put(key, value.trim());
        }
    }

    static boolean requiresMobileGluesShaderErrorWorkaround(String minecraftVersion) {
        return MobileGluesVersionPolicy.requiresShaderErrorWorkaround(minecraftVersion);
    }
}
