package net.kdt.pojavlaunch.utils;

import java.io.File;
import java.io.IOException;
import java.util.Enumeration;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/** Detects known desktop-native mod builds that cannot load under Android's bionic libc. */
public final class AndroidNativeModDetector {
    private static final String[] CODECS = {"opus4j", "rnnoise4j", "speex4j", "lame4j"};
    private static final String[] CODEC_PREFIXES = {
            "de/maxhenkel/opus4j/", "de/maxhenkel/rnnoise4j/",
            "de/maxhenkel/speex4j/", "de/maxhenkel/lame4j/"
    };

    private AndroidNativeModDetector() {}

    public static boolean isIncompatible(File modFile) {
        return isIncompatible(modFile, Collections.emptySet());
    }

    public static boolean isIncompatible(File modFile, boolean distantHorizonsNativeSupport) {
        Set<String> capabilities = new LinkedHashSet<>();
        if (distantHorizonsNativeSupport) {
            capabilities.add(NativeDependencyCatalog.CAPABILITY_DISTANT_HORIZONS_ZSTD);
            capabilities.add(NativeDependencyCatalog.CAPABILITY_SQLITE_JDBC_ANDROID);
        }
        return isIncompatible(modFile, capabilities);
    }

    public static boolean isIncompatible(File modFile, Set<String> availableCapabilities) {
        if (modFile == null || !modFile.isFile()) return false;
        Set<String> required = requiredCapabilities(modFile);
        return availableCapabilities == null || !availableCapabilities.containsAll(required);
    }

    public static Set<String> requiredCapabilities(File modFile) {
        return inspectCapabilities(modFile, null);
    }

    public static Set<String> inspectCapabilities(File modFile, java.util.function.Consumer<JarFile> inspect) {
        if (modFile == null || !modFile.isFile()) return Collections.emptySet();
        try (JarFile jar = new JarFile(modFile, false)) {
            if (inspect != null) inspect.accept(jar);
            return requiredCapabilities(modFile, jar);
        } catch (IOException | RuntimeException ignored) {
            // The launch validation reports unreadable archives separately.
            return Collections.emptySet();
        }
    }

    static Set<String> requiredCapabilities(File modFile, JarFile jar) {
        String name = modFile.getName().toLowerCase(Locale.ROOT);
        Set<String> required = new LinkedHashSet<>();
        boolean isAxiom = name.contains("axiom");
        boolean isVoxy = name.contains("voxy");
        boolean isDistantHorizons = name.contains("distanthorizons") || name.contains("distant-horizons");
        boolean desktopDhZstd = false;
        int codecs = 0;
        boolean voiceChat = jar.getEntry("de/maxhenkel/voicechat/natives/OpusManager.class") != null;
        boolean hunter = jar.getEntry("net/hnt3r/utils/HunterProtection.class") != null;
        boolean hasRelocatedImGui = jar.getEntry("imgui/moulberry92/ImGui.class") != null;
        boolean hasImGui = jar.getEntry("imgui/ImGui.class") != null;
        isDistantHorizons |= jar.getEntry("dh_sqlite/SQLiteJDBCLoader.class") != null;
        Enumeration<JarEntry> entries = jar.entries();
        while (entries.hasMoreElements()) {
            String path = entries.nextElement().getName();
            isAxiom |= path.startsWith("com/moulberry/axiom/");
            isVoxy |= path.startsWith("me/cortex/voxy/");
            isDistantHorizons |= path.startsWith("com/seibel/distanthorizons/");
            if (!desktopDhZstd && path.regionMatches(true, path.length() - 3, ".so", 0, 3)) {
                desktopDhZstd = isDesktopDhZstd(path);
            }
            if (!voiceChat && path.startsWith("de/maxhenkel/")) {
                for (int i = 0; i < CODECS.length; i++) {
                    if (path.startsWith(CODEC_PREFIXES[i])) codecs |= 1 << i;
                }
            }
        }
        for (int i = 0; i < CODECS.length; i++) {
            if (voiceChat || (codecs & (1 << i)) != 0) required.add("codec_" + CODECS[i]);
        }
        if (hunter) required.add("windows_kernel32");
        if (hasRelocatedImGui) {
            required.add(NativeDependencyCatalog.CAPABILITY_IMGUI_MOULBERRY92);
        }
        if (isAxiom && (!hasRelocatedImGui || hasImGui)) {
            required.add(NativeDependencyCatalog.CAPABILITY_IMGUI_JAVA);
        }
        if (isVoxy) {
            required.add(NativeDependencyCatalog.CAPABILITY_VOXY_NATIVE);
        }
        if (isDistantHorizons && desktopDhZstd) {
            required.add(NativeDependencyCatalog.CAPABILITY_DISTANT_HORIZONS_ZSTD);
        }
        if (isDistantHorizons) {
            required.add(NativeDependencyCatalog.CAPABILITY_SQLITE_JDBC_ANDROID);
        }
        return Collections.unmodifiableSet(required);
    }

    public static Set<String> requiredCapabilitiesFromDirectory(File gameDirectory) {
        if (gameDirectory == null) return Collections.emptySet();
        File[] mods = new File(gameDirectory, "mods").listFiles(file -> file.isFile()
                && file.getName().toLowerCase(Locale.ROOT).endsWith(".jar"));
        if (mods == null) return Collections.emptySet();
        Set<String> required = new LinkedHashSet<>();
        for (File mod : mods) required.addAll(requiredCapabilities(mod));
        return Collections.unmodifiableSet(required);
    }

    static boolean containsDesktopDhZstd(File modFile) {
        try (JarFile jar = new JarFile(modFile)) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                if (isDesktopDhZstd(entries.nextElement().getName())) return true;
            }
        } catch (IOException | RuntimeException ignored) {
            // A damaged JAR is handled by the normal mod-loader diagnostics.
        }
        return false;
    }

    private static boolean isDesktopDhZstd(String entry) {
        String path = entry.toLowerCase(Locale.ROOT);
        return path.contains("libzstd-jni_dh") && path.endsWith(".so")
                && (path.contains("/linux/") || path.startsWith("linux/"));
    }
}
