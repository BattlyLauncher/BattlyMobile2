package net.kdt.pojavlaunch.modloaders.modpacks.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchFilters;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/** Validate the staged bytes, never a second read from a document provider. */
final class WorkspaceArchive {
    private static final long MAX_BYTES = 8L * 1024 * 1024 * 1024;
    private static final int MAX_ENTRIES = 100_000;
    private static final int MAX_METADATA = 1024 * 1024;
    private static final int BUFFER_SIZE = 64 * 1024;

    private WorkspaceArchive() {}

    static void copy(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        long total = 0;
        int n;
        while ((n = input.read(buffer)) != -1) {
            total += n;
            if (total > MAX_BYTES) throw new IOException("Document too large");
            output.write(buffer, 0, n);
        }
    }

    static void validate(File file, int type) throws IOException {
        try (ZipFile zip = new ZipFile(file)) {
            if (zip.size() == 0 || zip.size() > MAX_ENTRIES) throw new ZipException("Invalid entry count");
            boolean resource = type == SearchFilters.TYPE_RESOURCEPACK;
            boolean data = type == SearchFilters.TYPE_DATAPACK;
            boolean metadata = false;
            boolean content = false;
            int worlds = 0;
            long remaining = MAX_BYTES;
            byte[] buffer = new byte[BUFFER_SIZE];
            Set<String> paths = new HashSet<>();
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String path = entry.getName();
                if (!safe(path) || !paths.add(path)) throw new ZipException("Unsafe archive path");
                if (entry.isDirectory()) continue;
                long size = entry.getSize();
                if (size < 0 || size > remaining) throw new ZipException("Invalid archive size");
                remaining -= size;

                boolean pack = (resource || data) && path.equals("pack.mcmeta");
                if (pack && size > MAX_METADATA) throw new ZipException("Pack metadata too large");
                ByteArrayOutputStream json = pack ? new ByteArrayOutputStream() : null;
                // ZipFile does not guarantee a CRC check. Count real bytes as well as declared sizes.
                CRC32 crc = new CRC32();
                long read = 0;
                try (InputStream stream = zip.getInputStream(entry)) {
                    int n;
                    while ((n = stream.read(buffer)) != -1) {
                        read += n;
                        if (read > size) throw new ZipException("Archive entry exceeds declared size");
                        crc.update(buffer, 0, n);
                        if (pack) json.write(buffer, 0, n);
                    }
                }
                if (read != size || crc.getValue() != entry.getCrc()) {
                    throw new ZipException("Corrupt archive entry");
                }
                if (pack) metadata = hasPackMetadata(json);
                if (size == 0) continue;
                if (type == SearchFilters.TYPE_MOD) content = true;
                if (resource && path.startsWith("assets/")) content = true;
                if (data && path.startsWith("data/")) content = true;
                if (type == SearchFilters.TYPE_SHADER && path.startsWith("shaders/")) content = true;
                if (type == SearchFilters.TYPE_WORLD && (path.equals("level.dat") || path.endsWith("/level.dat"))) {
                    worlds++;
                    content = true;
                }
            }
            if (!content || worlds > 1 || ((resource || data) && !metadata)) {
                throw new ZipException("Archive does not match the selected section");
            }
        }
    }

    private static boolean safe(String path) {
        if (path.isEmpty() || path.length() > 4096 || path.startsWith("/") || path.contains("\\")
                || path.contains(":") || path.indexOf('\0') >= 0 || path.contains("//")) return false;
        int depth = 0;
        for (String part : path.split("/")) {
            if (++depth > 64 || part.equals(".") || part.equals("..")) return false;
        }
        return true;
    }

    private static boolean hasPackMetadata(ByteArrayOutputStream json) {
        try {
            JsonElement root = JsonParser.parseString(new String(json.toByteArray(), StandardCharsets.UTF_8));
            if (!root.isJsonObject()) return false;
            JsonElement pack = root.getAsJsonObject().get("pack");
            return pack != null && pack.isJsonObject();
        } catch (JsonParseException ignored) {
            return false;
        }
    }
}
