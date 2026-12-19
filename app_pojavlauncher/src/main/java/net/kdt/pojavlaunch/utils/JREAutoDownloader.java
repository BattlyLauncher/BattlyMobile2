package net.kdt.pojavlaunch.utils;

import android.util.Log;

import com.kdt.mcgui.ProgressLayout;

import net.kdt.pojavlaunch.Architecture;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.multirt.MultiRTUtils;
import net.kdt.pojavlaunch.multirt.Runtime;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.progresskeeper.TransferProgress;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class JREAutoDownloader {

    private static final String TAG = "JREAutoDownloader";

    public interface DownloadCallback {
        void onSuccess(String jreName);
        void onError(Exception e);
    }

    private static final ExecutorService executor = Executors.newSingleThreadExecutor();

    /**
     * Downloads and extracts the requested JRE version asynchronously.
     * @param targetVersion The Java version requested (8, 17, 21, 25).
     * @param callback Callback to return the name or error.
     */
    public static void downloadJREAsync(int targetVersion, DownloadCallback callback) {
        executor.submit(() -> {
            try {
                String name = downloadAndExtractJRE(targetVersion);
                callback.onSuccess(name);
            } catch (Exception e) {
                Log.e(TAG, "Error downloading JRE " + targetVersion, e);
                callback.onError(e);
            }
        });
    }

    public static boolean isJavaVersionInstalled(int targetVersion) {
        return findCompatibleInstalledJreName(targetVersion) != null;
    }

    public static String getCompatibleInstalledJreName(int targetVersion) {
        return findCompatibleInstalledJreName(targetVersion);
    }

    public static boolean isDownloadAvailableForCurrentArchitecture(int targetVersion) {
        int architecture = Architecture.getDeviceArchitecture();
        if (architecture == Architecture.UNSUPPORTED_ARCH) return false;
        String assetName = "jre" + targetVersion + "-android-"
                + Architecture.archAsString(architecture) + ".tar.xz";
        return RuntimeArchiveSources.supports(assetName);
    }

    /**
     * Downloads and extracts the requested JRE version synchronously.
     * @param targetVersion The Java version requested (8, 17, 21, 25).
     * @return The final name of the extracted JRE inside MultiRT (e.g. "jre-25").
     * @throws Exception If there is any error during the process.
     */
    public static synchronized String downloadAndExtractJRE(int targetVersion) throws Exception {
        int architecture = Architecture.getDeviceArchitecture();
        String archString = Architecture.archAsString(architecture);
        
        if (architecture == Architecture.UNSUPPORTED_ARCH) {
            throw new Exception("Unsupported architecture");
        }

        if (targetVersion == 25 && (architecture == Architecture.ARCH_ARM
                || architecture == Architecture.ARCH_X86)) {
            throw new Exception("Java 25 is not compatible with 32-bit devices. This device can use Minecraft versions that require Java 8, 17 or 21.");
        }

        String assetName = "jre" + targetVersion + "-android-" + archString + ".tar.xz";
        
        if (!RuntimeArchiveSources.supports(assetName)) {
            throw new Exception("Asset not found for Java " + targetVersion + " on architecture " + archString + ": " + assetName);
        }

        String jreName = "jre-" + targetVersion;
        final int downloadJavaVersion = targetVersion;
        
        File runtimeBaseDir = new File(Tools.MULTIRT_HOME);
        File downloadsDir = new File(runtimeBaseDir, "downloads");
        File jreDir = new File(runtimeBaseDir, jreName);
        
        if (!downloadsDir.exists() && !downloadsDir.mkdirs()) {
            throw new IOException("Could not create downloads directory: " + downloadsDir.getAbsolutePath());
        }

        // Si ya está extraído y es válido, retornamos inmediatamente.
        if (isJREValid(jreDir)) {
            Log.i(TAG, "JRE " + targetVersion + " already exists and is valid at " + jreDir.getAbsolutePath());
            return jreName;
        }

        File downloadedFile = new File(downloadsDir, assetName);
        
        if (!RuntimeArchiveSources.matches(assetName, downloadedFile)) {
            ProgressLayout.setProgress(ProgressLayout.UNPACK_RUNTIME, -1,
                    net.kdt.pojavlaunch.R.string.java_runtime_download_downloading, targetVersion);
            TransferProgress.Meter meter = new TransferProgress.Meter();
            downloadVerifiedArchive(assetName, downloadedFile, (curr, max) -> {
                TransferProgress sample = meter.sample(curr, max);
                if (sample != null) ProgressKeeper.submitTransfer(ProgressLayout.UNPACK_RUNTIME, sample,
                        net.kdt.pojavlaunch.R.string.java_runtime_download_downloading, downloadJavaVersion);
            });
        } else {
            Log.i(TAG, "Archive already downloaded at " + downloadedFile.getAbsolutePath());
        }

        Log.i(TAG, "Extracting JRE " + jreName);
        ProgressLayout.setProgress(ProgressLayout.UNPACK_RUNTIME, -1,
                net.kdt.pojavlaunch.R.string.java_runtime_download_installing, targetVersion);
        try (FileInputStream fis = new FileInputStream(downloadedFile)) {
            MultiRTUtils.installRuntimeNamed(Tools.NATIVE_LIB_DIR, fis, jreName);
            MultiRTUtils.postPrepare(jreName);
        } catch (Exception e) {
            // Si la extracción falla, borramos el archivo descargado para volver a intentar en el futuro.
            try {
                MultiRTUtils.removeRuntimeNamed(jreName);
            } catch (IOException cleanupError) {
                e.addSuppressed(cleanupError);
            }
            downloadedFile.delete();
            ProgressLayout.clearProgress(ProgressLayout.UNPACK_RUNTIME);
            throw new Exception("Error extracting JRE archive: " + e.getMessage(), e);
        }
        // Clear cached Runtime entry so the next read reflects the newly extracted files on disk.
        MultiRTUtils.forceReread(jreName);

        if (!isJREValid(jreDir)) {
            throw new Exception("Extracted JRE is not valid. Missing java binary in " + jreDir.getAbsolutePath());
        }

        Log.i(TAG, "JRE " + targetVersion + " successfully prepared as " + jreName);
        return jreName;
    }

    private static void downloadVerifiedArchive(String asset, File file, Tools.DownloaderFeedback monitor)
            throws IOException {
        IOException failure = new IOException("No verified download available for " + asset);
        for (String url : RuntimeArchiveSources.urls(asset)) {
            if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException();
            if (file.exists() && !file.delete()) throw new IOException("Could not reset runtime archive");
            try {
                DownloadUtils.downloadFileMonitored(url, file, null, monitor);
                if (!RuntimeArchiveSources.matches(asset, file)) throw new IOException("Runtime SHA-256 mismatch");
                return;
            } catch (IOException error) {
                failure.addSuppressed(error);
                Log.w(TAG, "Could not download verified runtime from " + url, error);
            }
        }
        if (file.exists() && !file.delete()) failure.addSuppressed(new IOException("Could not remove invalid archive"));
        ProgressLayout.clearProgress(ProgressLayout.UNPACK_RUNTIME);
        throw failure;
    }

    private static boolean isJREValid(File jreDir) {
        if (!jreDir.exists() || !jreDir.isDirectory()) {
            return false;
        }
        File javaBin = new File(jreDir, "bin/java");
        if (!javaBin.exists() || !javaBin.isFile()) {
            return false;
        }
        // Verify the installed JRE's architecture matches the current device.
        // Use forceReread to bypass the cache and always read the actual release file on disk.
        net.kdt.pojavlaunch.multirt.Runtime runtime = MultiRTUtils.forceReread(jreDir.getName());
        return MultiRTUtils.isUsableForLaunch(runtime);
    }

    private static String findCompatibleInstalledJreName(int targetVersion) {
        for (Runtime runtime : MultiRTUtils.getRuntimes()) {
            if (runtime.javaVersion != targetVersion || runtime.arch == null) {
                continue;
            }
            if (Architecture.archAsInt(runtime.arch) == Architecture.getDeviceArchitecture()
                    && isJREValid(new File(Tools.MULTIRT_HOME, runtime.name))) {
                return runtime.name;
            }
        }
        return null;
    }

    public static void promoteDefaultRuntimeIfMissing(String jreName) {
        if (LauncherPreferences.DEFAULT_PREF == null) {
            return;
        }
        String currentDefault = LauncherPreferences.DEFAULT_PREF.getString("defaultRuntime", "");
        Runtime currentRuntime = MultiRTUtils.read(currentDefault);
        boolean hasUsableDefault = currentRuntime.javaVersion > 0
                && currentRuntime.arch != null
                && Architecture.archAsInt(currentRuntime.arch) == Architecture.getDeviceArchitecture();
        if (hasUsableDefault) {
            return;
        }
        LauncherPreferences.PREF_DEFAULT_RUNTIME = jreName;
        LauncherPreferences.DEFAULT_PREF.edit().putString("defaultRuntime", jreName).apply();
    }
}
