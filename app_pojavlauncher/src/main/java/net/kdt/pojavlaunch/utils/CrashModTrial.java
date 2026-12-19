package net.kdt.pojavlaunch.utils;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Resolve on a worker, then check the same instance and file again after confirmation. */
public final class CrashModTrial {
    private static final Pattern SECTION = Pattern.compile("(?m)^[ \\t]*\\[\\[mods]][ \\t]*(?:#.*)?$");
    private static final Pattern NEXT_TABLE = Pattern.compile("(?m)^[ \\t]*\\[");
    private static final Pattern TOML_ID = Pattern.compile("(?m)^[ \\t]*modId[ \\t]*=[ \\t]*['\"]([^'\"\\r\\n]+)['\"]");
    private static final Pattern JAR_NAME = Pattern.compile("[^./\\\\:\\p{Cntrl}\\p{Cf}][^/\\\\:\\p{Cntrl}\\p{Cf}]*\\.jar");
    private final File game;
    private final File enabled;
    private final File disabled;
    private final long size;
    private final long modified;
    private final String id;

    private CrashModTrial(File game, File jar, String id) {
        this.game = game;
        this.enabled = jar;
        String base = jar.getName().substring(0, jar.getName().length() - 4);
        this.disabled = new File(jar.getParentFile(), base + ".disabledmod");
        this.size = jar.length();
        this.modified = jar.lastModified();
        this.id = id;
    }

    public String fileName() {
        return enabled.getName();
    }

    public static CrashModTrial resolve(File gameDir, String modId) throws IOException {
        File game = gameDir.getCanonicalFile();
        File mods = new File(game, "mods");
        if (!mods.equals(mods.getCanonicalFile())) return null;
        File[] jars = mods.listFiles();
        if (jars == null) return null;
        CrashModTrial result = null;
        for (File jar : jars) {
            if (!JAR_NAME.matcher(jar.getName()).matches()
                    || !jar.isFile() || !jar.equals(jar.getCanonicalFile()) || !declares(jar, modId)) continue;
            if (result != null) return null;
            result = new CrashModTrial(game, jar, modId);
            if (result.disabled.exists()) return null;
        }
        return result;
    }

    public boolean change(boolean disable, String label) throws IOException {
        synchronized (CrashModTrial.class) {
            File source = disable ? enabled : disabled;
            File target = disable ? disabled : enabled;
            if (!valid(source, target) || !declares(source, id)) return false;
            RestorePoints.capture(game, Arrays.asList(source, target), label);
            return valid(source, target) && source.renameTo(target);
        }
    }

    private boolean valid(File source, File target) throws IOException {
        return source.isFile() && source.length() == size && source.lastModified() == modified
                && source.equals(source.getCanonicalFile()) && target.equals(target.getCanonicalFile())
                && !target.exists();
    }

    private static boolean declares(File jar, String id) {
        try (ZipFile zip = new ZipFile(jar)) {
            for (String name : new String[]{"fabric.mod.json", "quilt.mod.json",
                    "META-INF/mods.toml", "META-INF/neoforge.mods.toml"}) {
                ZipEntry entry = zip.getEntry(name);
                if (entry == null || entry.getSize() < 0 || entry.getSize() > 256 * 1024) continue;
                byte[] bytes = new byte[(int) entry.getSize()];
                try (DataInputStream input = new DataInputStream(zip.getInputStream(entry))) {
                    input.readFully(bytes);
                }
                String text = new String(bytes, StandardCharsets.UTF_8);
                if (name.endsWith(".json")) {
                    JsonObject root = JsonParser.parseString(text).getAsJsonObject();
                    if (name.startsWith("quilt")) root = root.getAsJsonObject("quilt_loader");
                    if (root != null && root.has("id") && id.equals(root.get("id").getAsString())) return true;
                } else {
                    // modId in a [[dependencies.*]] block names another mod, not this archive.
                    Matcher section = SECTION.matcher(text);
                    while (section.find()) {
                        Matcher next = NEXT_TABLE.matcher(text);
                        int end = next.find(section.end()) ? next.start() : text.length();
                        Matcher owner = TOML_ID.matcher(text).region(section.end(), end);
                        if (owner.find() && id.equals(owner.group(1))) return true;
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // Never infer an ID from a filename or a broken archive.
        }
        return false;
    }
}
