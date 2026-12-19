package net.kdt.pojavlaunch.utils;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Verify only the selected Java/native pair. A version marker cannot detect a partial update. */
public final class LwjglComponentIntegrity {
    private LwjglComponentIntegrity() {}

    public static Map<String, Long> verify(Context context, String version, String abi,
                                           File modules, File natives) throws IOException {
        AssetManager assets = context.getAssets();
        Map<String, Long> checksums = new HashMap<>();
        try (ZipFile apk = new ZipFile(context.getApplicationInfo().sourceDir)) {
            verifyDirectory(assets, apk, "components/lwjgl3/" + version, modules, ".jar", null);
            verifyDirectory(assets, apk, "components/lwjgl-" + version + "-natives/" + abi,
                    natives, ".so", checksums);
        }
        return checksums;
    }

    private static void verifyDirectory(AssetManager assets, ZipFile apk, String path, File directory,
                                        String suffix, Map<String, Long> checksums) throws IOException {
        String[] names = assets.list(path);
        if (names == null || names.length == 0) throw new IOException("Missing " + path);
        FileUtils.ensureDirectory(directory);
        for (String name : names) {
            if (!name.endsWith(suffix)) continue;
            String asset = path + "/" + name;
            ZipEntry entry = apk.getEntry("assets/" + asset);
            // Split APK assets need not be present in base.apk.
            long expected = entry == null ? checksum(assets.open(asset)) : entry.getCrc();
            if (checksums != null) checksums.put(name, expected);
            File installed = new File(directory, name);
            if (installed.isFile() && installed.length() > 0
                    && checksum(new FileInputStream(installed)) == expected) continue;
            replace(installed, assets.open(asset), expected);
            Log.i("LwjglIntegrity", "Restored " + asset);
        }
    }

    public static long checksum(InputStream source) throws IOException {
        try (InputStream input = source) {
            CRC32 crc = new CRC32();
            byte[] buffer = new byte[65536];
            int read;
            while ((read = input.read(buffer)) != -1) crc.update(buffer, 0, read);
            return crc.getValue();
        }
    }

    static void replace(File file, InputStream source, long expected) throws IOException {
        try (InputStream input = source) {
            File tmp = File.createTempFile("lwjgl-", ".tmp", file.getParentFile());
            try {
                try (FileOutputStream out = new FileOutputStream(tmp)) {
                    org.apache.commons.io.IOUtils.copy(input, out);
                }
                if (tmp.length() == 0 || checksum(new FileInputStream(tmp)) != expected) {
                    throw new IOException("Cannot restore " + file.getName());
                }
                FileUtils.replaceFile(tmp, file);
            } finally {
                tmp.delete();
            }
        }
    }

    public static String resourceRoot(String abi) {
        switch (abi) {
            case "arm64-v8a": return "linux/arm64/org/lwjgl/";
            case "armeabi-v7a": return "linux/arm32/org/lwjgl/";
            case "x86": return "linux/x86/org/lwjgl/";
            case "x86_64": return "linux/x64/org/lwjgl/";
            default: throw new IllegalArgumentException("Unsupported LWJGL ABI: " + abi);
        }
    }
}
