package net.kdt.pojavlaunch.multirt;

import static net.kdt.pojavlaunch.Tools.NATIVE_LIB_DIR;
import static org.apache.commons.io.FileUtils.listFiles;

import android.content.res.AssetManager;
import android.system.Os;
import android.util.Log;

import com.kdt.mcgui.ProgressLayout;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Architecture;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.MathUtils;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;

public class MultiRTUtils {

    private static final HashMap<String, Runtime> sCache = new HashMap<>();

    private static final File RUNTIME_FOLDER = new File(Tools.MULTIRT_HOME);
    private static final String JAVA_VERSION_STR = "JAVA_VERSION=\"";
    private static final String OS_ARCH_STR = "OS_ARCH=\"";

    public static List<Runtime> getRuntimes() {
        if (!RUNTIME_FOLDER.exists() && !RUNTIME_FOLDER.mkdirs()) {
            throw new RuntimeException("Failed to create runtime directory");
        }

        ArrayList<Runtime> runtimes = new ArrayList<>();
        File[] files = RUNTIME_FOLDER.listFiles();
        if (files != null)
            for (File f : files) {
                if (isRuntimeCandidate(f)) {
                    runtimes.add(read(f.getName()));
                }
            }
        else
            throw new RuntimeException("The runtime directory does not exist");

        return runtimes;
    }

    private static boolean isRuntimeCandidate(File file) {
        if (file == null || !file.isDirectory()) return false;
        String name = file.getName();
        return !"downloads".equals(name)
                && !"download".equals(name)
                && !"tmp".equals(name)
                && !"temp".equals(name)
                && !name.startsWith(".");
    }

    public static String getExactJreName(int majorVersion) {
        List<Runtime> runtimes = getRuntimes();
        for (Runtime r : runtimes)
            if (r.javaVersion == majorVersion && isUsableForLaunch(r))
                return r.name;

        return null;
    }

    public static String getNearestJreName(int majorVersion) {
        List<Runtime> runtimes = getRuntimes();
        MathUtils.RankedValue<Runtime> nearestRankedRuntime = MathUtils.findNearestPositive(majorVersion, runtimes,
                (runtime) -> isUsableForLaunch(runtime) ? runtime.javaVersion : 0);
        if (nearestRankedRuntime == null)
            return null;
        Runtime nearestRuntime = nearestRankedRuntime.value;
        if (nearestRuntime == null)
            return null;
        return nearestRuntime.name;
    }

    public static boolean isUsableForLaunch(Runtime runtime) {
        return runtime != null && runtime.name != null && runtime.arch != null
                && Architecture.archAsInt(runtime.arch) == Architecture.getDeviceArchitecture()
                && RuntimeLaunchFiles.complete(new File(RUNTIME_FOLDER, runtime.name),
                        runtime.javaVersion, runtime.arch);
    }

    public static void installRuntimeNamed(String nativeLibDir, InputStream runtimeInputStream, String name)
            throws IOException {
        File dest = new File(RUNTIME_FOLDER, name);
        File staging = new File(RUNTIME_FOLDER, "." + name + ".installing");
        File backup = new File(RUNTIME_FOLDER, "." + name + ".backup");
        RuntimeInstallTransaction.recover(dest, backup);
        if (staging.exists()) FileUtils.deleteDirectory(staging);
        try {
            uncompressTarXZ(runtimeInputStream, staging);
            unpack200(nativeLibDir, staging.getAbsolutePath());
            RuntimeInstallTransaction.validate(staging);
            RuntimeInstallTransaction.promote(staging, dest, backup);
            sCache.remove(name);
            ProgressLayout.clearProgress(ProgressLayout.UNPACK_RUNTIME);
            read(name);
        } catch (IOException | RuntimeException exception) {
            if (staging.exists()) FileUtils.deleteDirectory(staging);
            throw exception;
        } finally {
            runtimeInputStream.close();
        }
    }

    public static void installRuntimeAssetDirectory(AssetManager assetManager, String assetPath, String name)
            throws IOException {
        File dest = new File(RUNTIME_FOLDER, "/" + name);
        if (dest.exists())
            FileUtils.deleteDirectory(dest);
        copyAssetDirectory(assetManager, assetPath, dest);
        unpack200(NATIVE_LIB_DIR, RUNTIME_FOLDER + "/" + name);
        ProgressLayout.clearProgress(ProgressLayout.UNPACK_RUNTIME);
        forceReread(name);
    }

    public static void postPrepare(String name) throws IOException {
        File dest = new File(RUNTIME_FOLDER, "/" + name);
        if (!dest.exists())
            return;
        Runtime runtime = read(name);
        String libFolder = "lib";
        if (new File(dest, libFolder + "/" + runtime.arch).exists())
            libFolder = libFolder + "/" + runtime.arch;
        File ftIn = new File(dest, libFolder + "/libfreetype.so.6");
        File ftOut = new File(dest, libFolder + "/libfreetype.so");
        if (ftIn.exists() && (!ftOut.exists() || ftIn.length() != ftOut.length())) {
            if (!ftIn.renameTo(ftOut))
                throw new IOException("Failed to rename freetype");
        }

        // Refresh libraries
        copyDummyNativeLib("libawt_xawt.so", dest, libFolder);
    }

    public static void installRuntimeNamedBinpack(InputStream universalFileInputStream,
            InputStream platformBinsInputStream, String name, String binpackVersion) throws IOException {
        File dest = new File(RUNTIME_FOLDER, "/" + name);
        if (dest.exists())
            FileUtils.deleteDirectory(dest);
        installRuntimeNamedNoRemove(universalFileInputStream, dest);
        installRuntimeNamedNoRemove(platformBinsInputStream, dest);

        unpack200(NATIVE_LIB_DIR, RUNTIME_FOLDER + "/" + name);

        File binpack_verfile = new File(RUNTIME_FOLDER, "/" + name + "/pojav_version");
        FileOutputStream fos = new FileOutputStream(binpack_verfile);
        fos.write(binpackVersion.getBytes());
        fos.close();

        ProgressLayout.clearProgress(ProgressLayout.UNPACK_RUNTIME);

        forceReread(name);
    }

    public static String readInternalRuntimeVersion(String name) {
        File versionFile = new File(RUNTIME_FOLDER, "/" + name + "/pojav_version");
        try {
            if (versionFile.exists()) {
                return Tools.read(versionFile.getAbsolutePath());
            } else {
                return null;
            }
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
    }

    public static void writeInternalRuntimeVersion(String name, String version) throws IOException {
        File versionFile = new File(RUNTIME_FOLDER, "/" + name + "/pojav_version");
        File parent = versionFile.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Failed to create runtime version directory for " + name);
        }
        try (FileOutputStream fos = new FileOutputStream(versionFile)) {
            fos.write(version.getBytes());
        }
    }

    public static void removeRuntimeNamed(String name) throws IOException {
        File dest = new File(RUNTIME_FOLDER, "/" + name);
        if (dest.exists()) {
            FileUtils.deleteDirectory(dest);
            sCache.remove(name);
        }
    }

    public static File getRuntimeHome(String name) {
        File dest = new File(RUNTIME_FOLDER, name);
        Log.i("MiltiRTUitls", "Dest exists? " + dest.exists());
        if ((!dest.exists()) || MultiRTUtils.forceReread(name).versionString == null)
            throw new RuntimeException("Selected runtime is broken!");
        return dest;
    }

    public static Runtime forceReread(String name) {
        sCache.remove(name);
        return read(name);
    }

    public static Runtime read(String name) {
        Runtime returnRuntime = sCache.get(name);
        if (returnRuntime != null)
            return returnRuntime;
        File release = new File(RUNTIME_FOLDER, name + "/release");
        if (!release.exists()) {
            return new Runtime(name);
        }
        try {
            String content = Tools.read(release.getAbsolutePath());
            String javaVersion = Tools.extractUntilCharacter(content, JAVA_VERSION_STR, '"');
            String osArch = Tools.extractUntilCharacter(content, OS_ARCH_STR, '"');
            if (javaVersion != null && osArch != null) {
                String[] javaVersionSplit = javaVersion.split("\\.");
                int javaVersionInt;
                if (javaVersionSplit[0].equals("1")) {
                    // Legacy pre-Java 9 versioning: e.g. "1.8.0_392"
                    javaVersionInt = javaVersionSplit.length > 1
                            ? Integer.parseInt(javaVersionSplit[1].split("-")[0]) : 0;
                } else {
                    // Modern versioning, may include pre-release suffix e.g. "25-ea", "21.0.1-ea"
                    javaVersionInt = Integer.parseInt(javaVersionSplit[0].split("-")[0]);
                }
                returnRuntime = new Runtime(name, javaVersion, osArch, javaVersionInt);
            } else {
                returnRuntime = new Runtime(name);
            }
        } catch (IOException | NumberFormatException e) {
            returnRuntime = new Runtime(name);
        }
        sCache.put(name, returnRuntime);
        return returnRuntime;
    }

    /**
     * Unpacks all .pack files into .jar Serves only for java 8, as java 9 brought
     * project jigsaw
     *
     * @param nativeLibraryDir The native lib path, required to execute the
     *                         unpack200 binary
     * @param runtimePath      The path to the runtime to walk into
     */
    private static void unpack200(String nativeLibraryDir, String runtimePath) throws IOException {

        File basePath = new File(runtimePath);
        Collection<File> files = listFiles(basePath, new String[] { "pack" }, true);

        File workdir = new File(nativeLibraryDir);

        ProcessBuilder processBuilder = new ProcessBuilder().directory(workdir);
        for (File jarFile : files) {
            try {
                Process process = processBuilder.command("./libunpack200.so", "-r", jarFile.getAbsolutePath(),
                        jarFile.getAbsolutePath().replace(".pack", "")).start();
                int exitCode = process.waitFor();
                File unpackedJar = new File(jarFile.getAbsolutePath().replace(".pack", ""));
                if (exitCode != 0 || !unpackedJar.isFile() || unpackedJar.length() == 0L) {
                    throw new IOException("Failed to unpack " + jarFile.getName()
                            + " (exit code " + exitCode + ")");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Runtime extraction interrupted at " + jarFile.getName(), e);
            }
        }
    }

    @SuppressWarnings("SameParameterValue")
    private static void copyDummyNativeLib(String name, File dest, String libFolder) throws IOException {
        File fileLib = new File(dest, "/" + libFolder + "/" + name);
        FileInputStream is = new FileInputStream(new File(NATIVE_LIB_DIR, name));
        FileOutputStream os = new FileOutputStream(fileLib);
        IOUtils.copy(is, os);
        is.close();
        os.close();
    }

    private static void installRuntimeNamedNoRemove(InputStream runtimeInputStream, File dest) throws IOException {
        uncompressTarXZ(runtimeInputStream, dest);
        runtimeInputStream.close();
    }

    private static void copyAssetDirectory(AssetManager assetManager, String assetPath, File destination)
            throws IOException {
        String[] assetList = assetManager.list(assetPath);
        if (assetList == null || assetList.length == 0) {
            File parent = destination.getParentFile();
            if (parent != null) {
                net.kdt.pojavlaunch.utils.FileUtils.ensureDirectory(parent);
            }
            try (InputStream inputStream = assetManager.open(assetPath);
                    FileOutputStream outputStream = new FileOutputStream(destination)) {
                IOUtils.copy(inputStream, outputStream);
            }
            return;
        }

        net.kdt.pojavlaunch.utils.FileUtils.ensureDirectory(destination);
        for (String child : assetList) {
            copyAssetDirectory(assetManager, assetPath + "/" + child, new File(destination, child));
        }
    }

    public static void uncompressTarXZ(final InputStream tarFileInputStream, final File dest) throws IOException {
        net.kdt.pojavlaunch.utils.FileUtils.ensureDirectory(dest);

        byte[] buffer = new byte[8192];
        final String rootPath = dest.getCanonicalPath() + File.separator;
        long lastProgressUpdate = 0L;
        try (TarArchiveInputStream tarIn = new TarArchiveInputStream(
                new XZCompressorInputStream(tarFileInputStream))) {
            TarArchiveEntry tarEntry = tarIn.getNextTarEntry();
            while (tarEntry != null) {

            final String tarEntryName = tarEntry.getName();
            // Some runtime archives contain a root metadata entry named "./".
            // It has no payload to extract and resolves to dest itself, so skip it
            // without weakening the traversal checks applied to actual entries.
            if (isArchiveRootEntry(tarEntryName)) {
                tarEntry = tarIn.getNextTarEntry();
                continue;
            }
            // publishProgress(null, "Unpacking " + tarEntry.getName());
                long now = System.nanoTime();
                if (lastProgressUpdate == 0L || now - lastProgressUpdate >= 100_000_000L) {
                    ProgressLayout.setProgress(ProgressLayout.UNPACK_RUNTIME, 100,
                            R.string.global_unpacking, tarEntryName);
                    lastProgressUpdate = now;
                }

                File destPath = new File(dest, tarEntry.getName());
                if (!destPath.getCanonicalPath().startsWith(rootPath)) {
                    throw new IOException("Unsafe runtime archive path: " + tarEntry.getName());
                }
                net.kdt.pojavlaunch.utils.FileUtils.ensureParentDirectory(destPath);
                if (tarEntry.isSymbolicLink()) {
                    validateSymbolicLinkTarget(dest, destPath, tarEntry.getLinkName());
                    try {
                        Os.symlink(tarEntry.getLinkName(), destPath.getAbsolutePath());
                    } catch (Throwable e) {
                        Log.e("MultiRT", e.toString());
                    }

                } else if (tarEntry.isDirectory()) {
                    net.kdt.pojavlaunch.utils.FileUtils.ensureDirectory(destPath);
                } else if (!destPath.exists() || destPath.length() != tarEntry.getSize()) {
                    try (FileOutputStream os = new FileOutputStream(destPath)) {
                        IOUtils.copyLarge(tarIn, os, buffer);
                    }
                }
                tarEntry = tarIn.getNextTarEntry();
            }
        }
    }

    private static boolean isArchiveRootEntry(String entryName) {
        if (entryName == null || entryName.isEmpty()) return true;
        String normalized = entryName.replace('\\', '/');
        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }
        return normalized.isEmpty() || ".".equals(normalized);
    }

    private static void validateSymbolicLinkTarget(File root, File link, String linkTarget) throws IOException {
        if (linkTarget == null || linkTarget.isEmpty() || new File(linkTarget).isAbsolute()) {
            throw new IOException("Unsafe runtime symbolic link: " + linkTarget);
        }
        File linkParent = link.getParentFile();
        if (linkParent == null) {
            throw new IOException("Unsafe runtime symbolic link: " + linkTarget);
        }
        String rootPath = root.getCanonicalPath();
        String resolvedTarget = new File(linkParent, linkTarget).getCanonicalPath();
        if (!resolvedTarget.equals(rootPath)
                && !resolvedTarget.startsWith(rootPath + File.separator)) {
            throw new IOException("Unsafe runtime symbolic link: " + linkTarget);
        }
    }
}
