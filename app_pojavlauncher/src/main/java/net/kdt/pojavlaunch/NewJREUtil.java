package net.kdt.pojavlaunch;

import static net.kdt.pojavlaunch.Architecture.archAsString;

import android.app.Activity;
import android.content.res.AssetManager;
import android.util.Log;

import net.kdt.pojavlaunch.multirt.MultiRTUtils;
import net.kdt.pojavlaunch.multirt.Runtime;

import java.io.File;
import java.io.IOException;

public class NewJREUtil {
    private static boolean checkInternalRuntime(AssetManager assetManager, InternalRuntime internalRuntime) {
        String launcher_runtime_version;
        String installed_runtime_version = MultiRTUtils.readInternalRuntimeVersion(internalRuntime.name);
        try {
            launcher_runtime_version = Tools.read(assetManager.open(internalRuntime.path+"/version"));
        }catch (IOException exc) {
            //we don't have a runtime included in the APK!
            //if we have one installed AND it matches our arch -> return true -> proceed
            //if we don't have one, or arch is wrong -> return false -> fall back to auto-downloader
            if (installed_runtime_version == null) return false;
            return MultiRTUtils.isUsableForLaunch(MultiRTUtils.forceReread(internalRuntime.name));
        }
        // this implicitly checks for null, so it will unpack the runtime even if we don't have one installed
        if (!launcher_runtime_version.equals(installed_runtime_version)
                || !MultiRTUtils.isUsableForLaunch(MultiRTUtils.forceReread(internalRuntime.name)))
            return unpackInternalRuntime(assetManager, internalRuntime, launcher_runtime_version);
        else return true;
    }

    private static boolean unpackInternalRuntime(AssetManager assetManager, InternalRuntime internalRuntime, String version) {
        String arch = archAsString(Tools.DEVICE_ARCHITECTURE);
        try {
            if (hasAsset(assetManager, internalRuntime.path + "/full-" + arch + ".tar.xz")) {
                MultiRTUtils.installRuntimeNamed(
                        Tools.NATIVE_LIB_DIR,
                        assetManager.open(internalRuntime.path + "/full-" + arch + ".tar.xz"),
                        internalRuntime.name);
                MultiRTUtils.writeInternalRuntimeVersion(internalRuntime.name, version);
            } else if (hasAsset(assetManager, internalRuntime.path + "/full-" + arch + "/release")) {
                MultiRTUtils.installRuntimeAssetDirectory(assetManager, internalRuntime.path + "/full-" + arch, internalRuntime.name);
                MultiRTUtils.writeInternalRuntimeVersion(internalRuntime.name, version);
            } else {
                MultiRTUtils.installRuntimeNamedBinpack(
                        assetManager.open(internalRuntime.path+"/universal.tar.xz"),
                        assetManager.open(internalRuntime.path+"/bin-" + arch + ".tar.xz"),
                        internalRuntime.name, version);
            }
            MultiRTUtils.postPrepare(internalRuntime.name);
            return MultiRTUtils.isUsableForLaunch(MultiRTUtils.forceReread(internalRuntime.name));
        }catch (IOException e) {
            Log.e("NewJREAuto", "Internal JRE unpack failed", e);
            return false;
        }
    }

    private static boolean hasAsset(AssetManager assetManager, String path) {
        try {
            assetManager.open(path).close();
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }


    /** @return true if everything is good, false otherwise.  */
    public static boolean installNewJreIfNeeded(Activity activity, JMinecraftVersionList.Version versionInfo) {
        // Legacy metadata means Java 8, not "no runtime required". The startup bootstrap normally
        // installs it first, but launches still need this synchronous guard if the user is faster
        // than the background download or the first attempt failed.
        int gameRequiredVersion = 8;
        if (versionInfo.javaVersion != null
                && !"jre-legacy".equalsIgnoreCase(versionInfo.javaVersion.component)) {
            gameRequiredVersion = versionInfo.javaVersion.majorVersion;
        }

        if (gameRequiredVersion >= 25 && Architecture.is32BitsDevice()) {
            Tools.dialogOnUiThread(activity, activity.getString(R.string.global_error),
                    activity.getString(R.string.multirt_java25_unsupported_32bit));
            return false;
        }

        AssetManager assetManager = activity.getAssets();
        String exact = MultiRTUtils.getExactJreName(gameRequiredVersion);
        if (exact != null && !exact.startsWith("Internal-")) return true;

        // Check whether there is a bundled (internal) runtime for the exact version.
        for (InternalRuntime ir : InternalRuntime.values()) {
            if (ir.majorVersion == gameRequiredVersion) {
                if (checkInternalRuntime(assetManager, ir)) {
                    return true;
                }
                break;
            }
        }

        // Download an exact runtime only when Battly actually publishes it for this ABI.
        // Minecraft 1.17 requests Java 16, for example, but Java 17 is the supported Android
        // runtime and must be reused instead of attempting a permanently missing asset.
        if (net.kdt.pojavlaunch.utils.JREAutoDownloader
                .isDownloadAvailableForCurrentArchitecture(gameRequiredVersion)) {
            try {
                net.kdt.pojavlaunch.utils.JREAutoDownloader.downloadAndExtractJRE(gameRequiredVersion);
                return true;
            } catch (Exception e) {
                Log.e("NewJREAuto", "Failed to download exact JRE " + gameRequiredVersion +
                        ", trying any compatible installed version.", e);
            }
        } else {
            Log.i("NewJREUtil", "No Android build exists for exact Java " + gameRequiredVersion
                    + "; using the nearest compatible installed runtime.");
        }

        // Last resort: fall back to the nearest installed runtime that is >= required.
        // This restores the old ">=" behaviour for cases where an exact version is unavailable.
        if (MultiRTUtils.getNearestJreName(gameRequiredVersion) != null) return true;

        showRuntimeFail(activity, gameRequiredVersion);
        return false;
    }

    private static void showRuntimeFail(Activity activity, int javaVersion) {
        Tools.dialogOnUiThread(activity, activity.getString(R.string.global_error),
                activity.getString(R.string.multirt_nocompatiblert, javaVersion));
    }

    private enum InternalRuntime {
        JRE_17(17, "Internal-17", "components/jre-new"),
        JRE_21(21, "Internal-21", "components/jre-21"),
        JRE_25(25, "Internal-25", "components/jre-25");
        public final int majorVersion;
        public final String name;
        public final String path;
        InternalRuntime(int majorVersion, String name, String path) {
            this.majorVersion = majorVersion;
            this.name = name;
            this.path = path;
        }
    }

}
