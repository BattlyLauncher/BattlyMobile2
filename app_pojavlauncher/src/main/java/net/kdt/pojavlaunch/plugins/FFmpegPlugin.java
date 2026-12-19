package net.kdt.pojavlaunch.plugins;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.util.Log;

import java.io.File;

public class FFmpegPlugin {
    public static boolean isAvailable = false;
    public static String libraryPath;
    public static String executablePath;
    public static void discover(Context context) {
        isAvailable = false;
        libraryPath = null;
        executablePath = null;
        PackageManager manager = context.getPackageManager();
        try {
            PackageInfo ffmpegPluginInfo = manager.getPackageInfo("net.kdt.pojavlaunch.ffmpeg", PackageManager.GET_SHARED_LIBRARY_FILES);
            String pluginLibraryPath = ffmpegPluginInfo.applicationInfo.nativeLibraryDir;
            if (pluginLibraryPath == null) return;
            File ffmpegExecutable = new File(pluginLibraryPath, "libffmpeg.so");
            if (!ffmpegExecutable.isFile() || !ffmpegExecutable.canExecute()) return;
            libraryPath = pluginLibraryPath;
            executablePath = ffmpegExecutable.getAbsolutePath();
            isAvailable = true;
        }catch (Exception e) {
            Log.i("FFmpegPlugin", "Failed to discover plugin", e);
        }
    }
}
