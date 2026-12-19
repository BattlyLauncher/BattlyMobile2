package net.kdt.pojavlaunch.utils;

import androidx.annotation.NonNull;

import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Deterministic local crash diagnosis. Uploading is handled separately and only on user action. */
public final class CrashAnalysisEngine {
    private static final int MAX_LOG_CHARS = 2_000_000;
    private static final Pattern LOG_LINE = Pattern.compile("[^\\r\\n]+");
    private static final Pattern FORGE_LANGUAGE_MISMATCH = Pattern.compile(
            "Mod File ([^\\r\\n]+?\\.jar) needs language provider javafml:([0-9]+) or above.*?found ([0-9.]+)",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private CrashAnalysisEngine() {
    }

    public static Report analyze(MinecraftProfile profile, int exitCode, String details) {
        StringBuilder log = new StringBuilder();
        File latestLog = new File(Tools.DIR_GAME_HOME, "latestlog.txt");
        appendFile(log, latestLog);
        File gameDir = profile == null ? new File(Tools.DIR_GAME_HOME) : Tools.getGameDirPath(profile);
        File crashDir = new File(gameDir, "crash-reports");
        File latestCrash = newest(crashDir);
        // A previous crash report can outlive many launches. Never derive actions from it.
        int launchEnd = log.length();
        if (latestCrash != null && (!latestLog.isFile()
                || latestCrash.lastModified() >= latestLog.lastModified()
                || log.indexOf(latestCrash.getName()) >= 0)) appendFile(log, latestCrash);
        if (details != null) log.append('\n').append(details);
        String source = log.toString();
        String lower = source.toLowerCase(Locale.ROOT);
        List<Finding> findings = new ArrayList<>();
        ModCompatibilityAnalyzer.Analysis modCompatibility =
                ModCompatibilityAnalyzer.analyze(source);
        Finding agent = findAgentFailure(lower);
        if (agent != null) findings.add(agent);
        CrashModDiagnosis modDiagnosis = null;
        if (profile != null && exitCode != 0 && agent == null) {
            String launch = launchEnd == source.length() ? source
                    : log.substring(0, launchEnd) + "\n" + (details == null ? "" : details);
            modDiagnosis = CrashModDiagnosis.detect(launch, modCompatibility);
        }

        if (modCompatibility.detected) {
            findings.add(new Finding(Severity.HIGH, "mod_dependencies",
                    modCompatibility.summary,
                    Tools.isValidString(modCompatibility.solution)
                            ? modCompatibility.solution
                            : "Review the incompatible mods and install versions made for this Minecraft and loader version.",
                    Action.OPEN_LOG, null));
        }

        if (containsAny(lower, "org/lwjgl/sdl/sdlplatform", "org/lwjgl/sdl/sdl",
                "required lwjgl sdl module is missing")) {
            findings.add(new Finding(Severity.HIGH, "lwjgl_sdl",
                    "The LWJGL SDL module required by this Minecraft version is missing",
                    "Restart Battly so it can repair the LWJGL component for this version, then launch the game again.",
                    Action.OPEN_LOG, null));
        }
        if (containsAny(lower,
                "modules text2speech and android.text2speech.stub export package",
                "classnotfoundexception: com.mojang.text2speech.narratorlinux",
                "nosuchmethoderror: com.mojang.text2speech.narrator$initializeexception")) {
            findings.add(new Finding(Severity.HIGH, "text_to_speech",
                    "Battly's Android narrator component is inconsistent",
                    "Restart Battly to reinstall the narrator adapter. Desktop text2speech libraries are now removed automatically.",
                    Action.OPEN_LOG, null));
        }
        if (lower.contains("signer information does not match signer information of other classes in the same package")) {
            findings.add(new Finding(Severity.HIGH, "corrupt_version",
                    "This Minecraft installation contains mixed or corrupted classes",
                    "Repair or reinstall this Minecraft version. Its client JAR contains classes with incompatible signatures.",
                    Action.OPEN_INSTANCE, null));
        }

        Matcher forgeMismatch = FORGE_LANGUAGE_MISMATCH.matcher(source);
        if (forgeMismatch.find()) {
            String modFile = new File(forgeMismatch.group(1).trim()).getName();
            findings.add(new Finding(Severity.HIGH, "forge_version",
                    modFile + " is for a newer Forge version",
                    "This mod requires Forge " + forgeMismatch.group(2)
                            + " or newer, but this instance uses Forge " + forgeMismatch.group(3)
                            + ". Install a build for this instance or disable it.",
                    Action.OPEN_LOG, modFile));
        }
        Finding memory = findMemoryFailure(lower);
        if (memory != null) findings.add(memory);
        if (!modCompatibility.detected && containsAny(lower,
                "mixinapplyerror", "mixintransformererror",
                "invalidmixinexception", "invalidinjectionexception", "mixin apply failed")) {
            findings.add(new Finding(Severity.HIGH, "mixin", "A mod or its Mixin dependency is incompatible",
                    "Check the first Mixin error and the mod builds for this Minecraft and loader version.",
                    Action.OPEN_LOG, null));
        }
        Finding nativeFailure = findNativeFailure(lower);
        if (nativeFailure != null) {
            findings.add(nativeFailure);
        } else if (!modCompatibility.detected && !hasFinding(findings, "lwjgl_sdl")
                && hasNativeGraphicsFailure(lower)) {
            findings.add(new Finding(Severity.HIGH, "native", "Native graphics libraries could not be loaded",
                    "Switch renderer and clear the LWJGL native cache.", Action.RESET_RENDERER, null));
        }
        if (containsAny(lower, "glfw error 65542", "failed to create opengl context",
                "could not create gl context", "failed to create window", "egl_bad_match",
                "egl_bad_attribute", "no supported graphics backend was found")) {
            findings.add(new Finding(Severity.HIGH, "graphics_context",
                    "The renderer could not create a compatible graphics context",
                    "Reset the renderer to Automatic. If it repeats, select Holy GL4ES for old versions or Zink/MobileGlues for modern versions.",
                    Action.RESET_RENDERER, null));
        }
        if (!modCompatibility.detected && (containsAny(lower, "incompatible mod set", "incompatible mods found",
                "mod resolution encountered") || (modDiagnosis != null && modDiagnosis.missingDependency != null))
                && !hasFinding(findings, "forge_version")) {
            findings.add(new Finding(Severity.HIGH, "mod_dependencies",
                    "One or more mods have incompatible or missing dependencies",
                    "Open the full log, then install the required dependency version or disable the conflicting mod.",
                    Action.OPEN_LOG, null));
        }
        if (lower.contains("pose stack not empty")) {
            findings.add(new Finding(Severity.HIGH, "mod_render_state",
                    "A rendering mod left Minecraft in an invalid render state",
                    "Update or disable the rendering, animation or HUD mod listed immediately before this error.",
                    Action.OPEN_LOG, null));
        }
        if (!modCompatibility.detected && lower.contains("java.awt.insets.initids")) {
            findings.add(new Finding(Severity.MEDIUM, "mod_error_screen",
                    "A mod tried to open a desktop Java error window on Android",
                    "The real failure appears earlier in the log. Resolve the incompatible mods listed before this AWT error.",
                    Action.OPEN_LOG, null));
        }
        if (containsAny(lower, "sslhandshakeexception", "unknownhostexception", "connection timed out",
                "failed to download file")) {
            findings.add(new Finding(Severity.MEDIUM, "network",
                    "A required file could not be downloaded",
                    "Check the connection, disable DNS or VPN filters temporarily, and repair the instance.",
                    Action.OPEN_LOG, null));
        }
        Finding shaderFailure = findShaderFailure(lower);
        if (shaderFailure != null) findings.add(shaderFailure);
        if (containsAny(lower, "unsupportedclassversionerror", "only recognizes class file versions up to")) {
            int requiredJava = requiredJavaVersion(source);
            findings.add(new Finding(Severity.HIGH, "java", "The selected Java runtime is incompatible",
                    requiredJava > 0
                            ? "A mod requires Java " + requiredJava
                                    + " or newer. Select a compatible runtime for this instance, or install a mod build for its current Java version."
                            : "Select a Java runtime compatible with both this Minecraft version and its installed mods.",
                    Action.OPEN_INSTANCE, null));
        }
        if (hasStorageFailure(lower)) {
            findings.add(new Finding(Severity.HIGH, "storage", "Minecraft could not write to its instance directory",
                    "Repair the instance path and check free storage.", Action.OPEN_INSTANCE, null));
        }
        if (exitCode != 0 && findings.isEmpty()) {
            findings.add(new Finding(Severity.MEDIUM, "unknown", "Minecraft exited unexpectedly (" + exitCode + ")",
                    "Open the complete log for the first Caused by section.", Action.OPEN_LOG, null));
        }
        return new Report(exitCode, latestCrash, Collections.unmodifiableList(findings),
                modCompatibility, modDiagnosis);
    }

    static boolean hasStorageFailure(String lower) {
        // Crash Assistant's helper can fail to chown Android's cache while Minecraft runs normally.
        return containsAny(lower.replace("error changing dalvik-cache ownership : permission denied", ""),
                "accessdeniedexception", "permission denied", "read-only file system");
    }

    static Finding findAgentFailure(String lower) {
        if (!containsAny(lower, "classnotfoundexception: net.kdt.patch.lwjglpatchagent",
                "noclassdeffounderror: net/kdt/patch/lwjglpatchagent")
                || !containsAny(lower, "processing of -javaagent failed", "processjavastart failed",
                        "failed to load premain-class")) return null;
        return new Finding(Severity.HIGH, "lwjgl_agent", "Java could not load Battly's LWJGL component",
                "Restart Battly to restore the component. If this happens again, update Battly and share the log.",
                Action.OPEN_LOG, null);
    }

    static Finding findNativeFailure(String lower) {
        if (!containsAny(lower, "wrong elf class", "unexpected e_machine", "bad elf magic")
                && !(lower.contains("is for em_") && lower.contains("instead of em_"))) return null;
        return new Finding(Severity.HIGH, "native_architecture",
                "A native library is invalid or built for a different CPU",
                "Check the library named in the log and install a compatible build for this device.",
                Action.OPEN_LOG, null);
    }

    static Finding findMemoryFailure(String lower) {
        if (containsAny(lower, "uncaught exception of type std::bad_alloc",
                "uncaught exception of type std::__ndk1::bad_alloc",
                "terminate called after throwing an instance of 'std::bad_alloc'")) {
            return new Finding(Severity.HIGH, "native_memory", "A native memory allocation failed",
                    "Close other apps and lower the game resolution before retrying.", Action.OPEN_LOG, null);
        }
        // Exhausting an existing heap is different from failing to reserve it at startup.
        if (containsAny(lower, "java heap space", "gc overhead limit exceeded")) {
            return new Finding(Severity.HIGH, "java_heap", "Java heap exhausted",
                    "Reduce render distance or remove resource-heavy mods.", Action.OPEN_LOG, null);
        }
        if (containsAny(lower, "could not reserve enough space for object heap", "could not reserve enough space for the java heap")) {
            return new Finding(Severity.HIGH, "memory", "Java could not reserve the requested heap",
                    "Close other apps or reduce the RAM allocated to Minecraft.", Action.LOWER_MEMORY, null);
        }
        if (containsAny(lower, "outofmemoryerror", "could not reserve enough space")) {
            return new Finding(Severity.HIGH, "memory_other", "Minecraft ran out of memory",
                    "Close other apps and check the log before adjusting memory.", Action.OPEN_LOG, null);
        }
        return null;
    }

    static Finding findShaderFailure(String source) {
        String lower = source.toLowerCase(Locale.ROOT);
        if (lower.contains("a required function is missing: spv")) {
            return new Finding(Severity.HIGH, "spirv_tooling",
                    "Minecraft's native SPIR-V tools are incompatible",
                    "Update Battly Launcher and check the full log if the crash repeats.",
                    Action.OPEN_LOG, null);
        }
        boolean compilationFailed = false;
        if (!lower.contains("shader")) return null;
        Matcher lines = LOG_LINE.matcher(lower);
        while (lines.find()) {
            String line = lines.group();
            boolean failure = containsAny(line, "shader compilation failed", "shader compile failed",
                    "failed to compile shader", "failed to compile vertex shader",
                    "failed to compile fragment shader", "couldn't compile shader",
                    "could not compile shader");
            if (containsAny(line, "failed to load shader pack", "failed to compile shader pack",
                    "failed to load shaderpack", "failed to compile shaderpack")
                    || (failure && containsAny(line, "shader pack", "shaderpack"))) {
                return new Finding(Severity.MEDIUM, "shader", "A shader pack failed to load or compile",
                        "Disable the failing shader pack and check the log for details.", Action.DISABLE_SHADERS, null);
            }
            compilationFailed |= failure;
        }
        return compilationFailed ? new Finding(Severity.MEDIUM, "shader_compiler",
                "A shader failed to compile",
                "Check the full log to identify the failing shader and renderer.", Action.OPEN_LOG, null) : null;
    }

    static boolean hasNativeGraphicsFailure(String source) {
        if (source == null) return false;
        String lower = source.toLowerCase(Locale.ROOT);
        if (!containsAny(lower, "unsatisfiedlinkerror", "failed to locate", "failed to load", "dlopen")) return false;
        Matcher lines = LOG_LINE.matcher(lower);
        while (lines.find()) {
            String line = lines.group();
            boolean failure = containsAny(line, "unsatisfiedlinkerror", "failed to locate", "failed to load")
                    || (line.contains("dlopen") && line.contains("failed"));
            if (failure && containsAny(line, "liblwjgl", "libglfw", "libgl4es", "libmobileglues",
                    "libegl", "libgles", "org.lwjgl", "org/lwjgl")) return true;
        }
        return false;
    }

    static int requiredJavaVersion(String source) {
        if (source == null) return 0;
        Matcher mismatch = Pattern.compile("UnsupportedClassVersionError:[^\\r\\n]*class file version (\\d+)",
                Pattern.CASE_INSENSITIVE).matcher(source);
        if (!mismatch.find()) return 0;
        try {
            int major = Integer.parseInt(mismatch.group(1));
            return major >= 49 && major <= 100 ? major - 44 : 0;
        } catch (NumberFormatException invalid) {
            return 0;
        }
    }

    public static boolean applyRecovery(@NonNull MinecraftProfile profile, @NonNull Finding finding) throws IOException {
        File gameDir = Tools.getGameDirPath(profile);
        switch (finding.action) {
            case LOWER_MEMORY:
                if (LauncherPreferences.DEFAULT_PREF == null || LauncherPreferences.PREF_RAM_ALLOCATION <= 512) return false;
                int loweredMemory = Math.max(512, LauncherPreferences.PREF_RAM_ALLOCATION - 256);
                LauncherPreferences.DEFAULT_PREF.edit().putInt("allocation", loweredMemory).apply();
                LauncherPreferences.PREF_RAM_ALLOCATION = loweredMemory;
                return true;
            case RESET_RENDERER:
                profile.pojavRendererName = null;
                deleteMatching(new File(Tools.DIR_CACHE.getAbsolutePath()), "lwjgl_");
                return true;
            case DISABLE_SHADERS:
                return ShaderRuntimeDetector.disableSelectedPack(gameDir);
            case RESET_JAVA:
                profile.javaDir = null;
                return true;
            default:
                return false;
        }
    }

    public static boolean canApplyRecovery(Finding finding) {
        if (finding == null) return false;
        switch (finding.action) {
            case LOWER_MEMORY:
                return LauncherPreferences.PREF_RAM_ALLOCATION > 512;
            case RESET_RENDERER:
            case DISABLE_SHADERS:
            case RESET_JAVA:
                return true;
            default:
                return false;
        }
    }

    private static void appendFile(StringBuilder destination, File file) {
        if (file == null || !file.isFile() || destination.length() >= MAX_LOG_CHARS) return;
        try {
            int remaining = MAX_LOG_CHARS - destination.length();
            String value = LogTailReader.readUtf8Tail(file, remaining);
            destination.append('\n').append(value, 0, Math.min(value.length(), remaining));
        } catch (IOException ignored) {
        }
    }

    private static File newest(File directory) {
        File[] files = directory == null ? null : directory.listFiles(File::isFile);
        File newest = null;
        if (files != null) for (File file : files) {
            if (newest == null || file.lastModified() > newest.lastModified()) newest = file;
        }
        return newest;
    }

    private static boolean containsAny(String source, String... needles) {
        for (String needle : needles) if (source.contains(needle)) return true;
        return false;
    }

    private static boolean hasFinding(List<Finding> findings, String code) {
        for (Finding finding : findings) if (code.equals(finding.code)) return true;
        return false;
    }

    private static void deleteMatching(File directory, String prefix) throws IOException {
        File[] files = directory.listFiles(file -> file.getName().startsWith(prefix));
        if (files != null) for (File file : files) {
            if (file.isDirectory()) org.apache.commons.io.FileUtils.deleteDirectory(file);
            else file.delete();
        }
    }

    public enum Severity { LOW, MEDIUM, HIGH }
    public enum Action { LOWER_MEMORY, DISABLE_SUSPECT_MOD, RESET_RENDERER, DISABLE_SHADERS,
        RESET_JAVA, OPEN_INSTANCE, OPEN_LOG }

    public static final class Finding {
        public final Severity severity;
        public final String code;
        public final String title;
        public final String recommendation;
        public final Action action;
        public final String relatedFile;

        Finding(Severity severity, String code, String title, String recommendation,
                Action action, String relatedFile) {
            this.severity = severity;
            this.code = code;
            this.title = title;
            this.recommendation = recommendation;
            this.action = action;
            this.relatedFile = relatedFile;
        }
    }

    public static final class Report {
        public final int exitCode;
        public final File crashReport;
        public final List<Finding> findings;
        public final ModCompatibilityAnalyzer.Analysis modCompatibility;
        public final CrashModDiagnosis modDiagnosis;

        Report(int exitCode, File crashReport, List<Finding> findings,
               ModCompatibilityAnalyzer.Analysis modCompatibility, CrashModDiagnosis modDiagnosis) {
            this.exitCode = exitCode;
            this.crashReport = crashReport;
            this.findings = findings;
            this.modCompatibility = modCompatibility;
            this.modDiagnosis = modDiagnosis;
        }
    }
}
