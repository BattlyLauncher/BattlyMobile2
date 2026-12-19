package net.kdt.pojavlaunch.modloaders;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

import org.apache.commons.codec.digest.DigestUtils;

final class ForgeArtifactVerifier {
    private static final long MAX_EXPANDED_BYTES = 512L * 1024 * 1024;

    private ForgeArtifactVerifier() {}

    static boolean valid(File file, boolean minecraft1201, File cache) {
        if (!file.isFile() || file.length() == 0) return false;
        try (ZipFile jar = new ZipFile(file)) {
            if (jar.size() == 0 || jar.size() > 100000) return false;
            String name = file.getName();
            if (minecraft1201) {
                if (name.endsWith("-srg.jar") || name.endsWith("-client.jar")) {
                    if (!hasClass(jar, "net/minecraft/client/Minecraft.class")
                            || !hasClass(jar, "net/minecraft/client/gui/screens/LoadingOverlay.class")) return false;
                } else if (name.endsWith("-extra.jar")) {
                    ZipEntry lang = jar.getEntry("assets/minecraft/lang/en_us.json");
                    if (lang == null || lang.getSize() <= 0) return false;
                } else if (name.endsWith("-universal.jar")
                        && !hasClass(jar, "net/minecraftforge/client/loading/ForgeLoadingOverlay.class")) {
                    return false;
                }
            }

            // Only reuse a CRC scan for identical bytes, even if a damaged copy kept its mtime and size.
            File verified = null;
            if (cache != null) {
                try (InputStream input = new BufferedInputStream(new FileInputStream(file), 65536)) {
                    verified = new File(cache, "forge-verified/" + DigestUtils.sha256Hex(input));
                }
                if (verified.isFile()) return true;
            }
            if (!checkEntries(file, jar)) return false;
            if (verified != null) {
                try {
                    verified.getParentFile().mkdirs();
                    verified.createNewFile();
                } catch (IOException ignored) {
                    // A read-only or full cache must not invalidate a working installation.
                }
            }
            return true;
        } catch (IOException | IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean hasClass(ZipFile jar, String name) throws IOException {
        ZipEntry entry = jar.getEntry(name);
        if (entry == null || entry.getSize() < 10) return false;
        try (java.io.DataInputStream in = new java.io.DataInputStream(jar.getInputStream(entry))) {
            return in.readInt() == 0xCAFEBABE;
        }
    }

    private static boolean checkEntries(File file, ZipFile jar) throws IOException {
        int count = 0;
        long total = 0;
        byte[] buffer = new byte[65536];
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(new FileInputStream(file), buffer.length))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++count > jar.size()) return false;
                // Reading to EOF checks the compressed stream and CRC, including data descriptors.
                int read;
                while ((read = zip.read(buffer)) != -1) {
                    total += read;
                    if (total > MAX_EXPANDED_BYTES) return false;
                }
                ZipEntry indexed = jar.getEntry(entry.getName());
                if (indexed == null || indexed.getCrc() != entry.getCrc()
                        || indexed.getSize() != entry.getSize()) return false;
            }
        }
        return count == jar.size() && total > 0;
    }
}
