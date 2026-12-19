package net.kdt.pojavlaunch.utils;

import android.util.AtomicFile;

import androidx.annotation.NonNull;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Detects shader loaders and an actively selected shader pack without loading mod classes. */
public final class ShaderRuntimeDetector {
    private static final int MAX_CONFIG_LINES = 2048;

    private ShaderRuntimeDetector() {
    }

    @NonNull
    public static Result detect(File gameDir) {
        if (gameDir == null || !gameDir.isDirectory()) return Result.NONE;

        File config = activeConfig(gameDir);
        if (config == null) return Result.NONE;
        Selection selection = readSelection(config);
        return new Result(true, selection.enabled, selection.packName);
    }

    private static File activeConfig(File gameDir) {
        File optifine = new File(gameDir, "optionsshaders.txt");
        File iris = new File(gameDir, "config/iris.properties");
        File oculus = new File(gameDir, "config/oculus.properties");
        boolean hasIris = false, hasOculus = false, hasOther = false;
        File[] files = new File(gameDir, "mods").listFiles();
        if (files != null) for (File file : files) {
            String name = file.getName().toLowerCase(Locale.ROOT);
            if (!name.endsWith(".jar") || !file.isFile()) continue;
            hasIris |= name.contains("iris");
            hasOculus |= name.contains("oculus");
            hasOther |= name.contains("optifine") || name.contains("canvas");
        }
        // Oculus builds may use Iris's file. Never fall through to stale OptiFine
        // settings when a shader loader is present but has no active pack.
        if (hasOculus && oculus.isFile()) return oculus;
        if (hasIris || hasOculus) return iris;
        return hasOther || optifine.isFile() ? optifine : null;
    }

    static boolean disableSelectedPack(File gameDir) throws IOException {
        File file = activeConfig(gameDir);
        if (file == null || !readSelection(file).enabled
                || !file.getCanonicalPath().startsWith(gameDir.getCanonicalPath() + File.separator)) return false;
        AtomicFile config = new AtomicFile(file);
        String old = new String(config.readFully(), StandardCharsets.UTF_8);
        String updated = disabledConfig(old, file.getName().endsWith(".properties"));
        if (updated.equals(old)) return false;
        FileOutputStream out = config.startWrite();
        try {
            out.write(updated.getBytes(StandardCharsets.UTF_8));
            config.finishWrite(out);
        } catch (IOException failure) {
            config.failWrite(out);
            throw failure;
        }
        return updated.equals(new String(config.readFully(), StandardCharsets.UTF_8));
    }

    static String disabledConfig(String text, boolean properties) {
        String key = properties ? "enableShaders" : "shaderPack";
        Matcher setting = Pattern.compile("(?im)^([ \\t]*" + key + "[ \\t]*[=:][ \\t]*)[^\\r\\n]*").matcher(text);
        if (setting.find()) return setting.replaceAll(properties ? "$1false" : "$1OFF");
        if (!properties) return text;
        String newline = text.contains("\r\n") ? "\r\n" : "\n";
        return text + (text.endsWith("\n") ? "" : newline) + "enableShaders=false" + newline;
    }

    @NonNull
    private static Selection readSelection(File file) {
        if (!file.isFile() || file.length() > 1024L * 1024L) return Selection.NONE;
        boolean explicitlyEnabled = true;
        String packName = "";
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            int lines = 0;
            while ((line = reader.readLine()) != null && lines++ < MAX_CONFIG_LINES) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
                int separator = trimmed.indexOf('=');
                if (separator < 0) separator = trimmed.indexOf(':');
                if (separator < 0) continue;
                String key = trimmed.substring(0, separator).trim().toLowerCase(Locale.ROOT);
                String value = trimmed.substring(separator + 1).trim();
                if ("enableshaders".equals(key)) {
                    explicitlyEnabled = Boolean.parseBoolean(value);
                } else if ("shaderpack".equals(key) || key.endsWith(".shaderpack")) {
                    packName = value;
                }
            }
        } catch (Exception ignored) {
            return Selection.NONE;
        }
        boolean selected = explicitlyEnabled && !packName.isEmpty()
                && !"off".equalsIgnoreCase(packName)
                && !"none".equalsIgnoreCase(packName)
                && !"false".equalsIgnoreCase(packName);
        return new Selection(selected, selected ? packName : "");
    }

    private static final class Selection {
        static final Selection NONE = new Selection(false, "");
        final boolean enabled;
        final String packName;

        Selection(boolean enabled, String packName) {
            this.enabled = enabled;
            this.packName = packName;
        }
    }

    public static final class Result {
        static final Result NONE = new Result(false, false, "");
        public final boolean pipelineInstalled;
        public final boolean shaderEnabled;
        public final String packName;

        Result(boolean pipelineInstalled, boolean shaderEnabled, String packName) {
            this.pipelineInstalled = pipelineInstalled;
            this.shaderEnabled = shaderEnabled;
            this.packName = packName == null ? "" : packName;
        }
    }
}
