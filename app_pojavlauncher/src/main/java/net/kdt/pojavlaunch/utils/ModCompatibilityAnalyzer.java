package net.kdt.pojavlaunch.utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts the primary mod-resolution failure from Fabric, Quilt and Forge logs.
 * This class deliberately has no Android dependencies so the parser can be unit tested.
 */
public final class ModCompatibilityAnalyzer {
    private static final Pattern STRUCTURED_DEPENDENCY = Pattern.compile(
            "(?:HARD_DEP|HARD_DEP_INCOMPATIBLE_PRESELECTED)\\s+([^\\s{},]+)\\s+([^\\s{},]+)"
                    + "\\s+\\{(?:depends|recommends)\\s+([^\\s@}]+)\\s+@\\s+\\[([^\\r\\n}]+)\\]\\}",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SPANISH_DEPENDENCY = Pattern.compile(
            "(?:¡)?El mod ['\"]([^'\"]+)['\"] \\(([^)]+)\\)\\s+([^\\s]+)\\s+"
                    + "(?:necesita|requiere)\\s+(.+?)\\s+de ['\"]([^'\"]+)['\"] \\(([^)]+)\\),"
                    + "\\s+pero .*?:\\s*([^!\\r\\n]+)!",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern ENGLISH_DEPENDENCY = Pattern.compile(
            "Mod ['\"]([^'\"]+)['\"] \\(([^)]+)\\)\\s+([^\\s]+)\\s+"
                    + "(?:needs|requires)\\s+(.+?)\\s+of ['\"]([^'\"]+)['\"] \\(([^)]+)\\),"
                    + "\\s+but .*?:\\s*([^!\\r\\n]+)!",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SPANISH_REPLACE = Pattern.compile(
            "Cambia ['\"]([^'\"]+)['\"] \\(([^)]+)\\)\\s+([^\\s]+)\\s+por la versi[oó]n\\s+([^\\s.]+(?:\\.[^\\s.]+)*)\\.?",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern ENGLISH_REPLACE = Pattern.compile(
            "(?:Replace|Change) ['\"]?([^'\"(]+?)['\"]?\\s*\\(([^)]+)\\)\\s+([^\\s]+)"
                    + "\\s+(?:with|to)\\s+(?:version\\s+)?([^\\s.]+(?:\\.[^\\s.]+)*)\\.?",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern STRUCTURED_REPLACE = Pattern.compile(
            "\\[([^\\s\\]]+)\\s+([^\\]]+)]\\s*->\\s*add:([^\\s]+)\\s+([^\\s(\\]]+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern FORGE_LANGUAGE = Pattern.compile(
            "Mod File\\s+([^\\r\\n]+?\\.jar)\\s+needs language provider\\s+([^:\\s]+):([^\\s]+)"
                    + "\\s+or above.*?found\\s+([^\\s\\r\\n]+)",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern FORGE_MISSING_MOD = Pattern.compile(
            "(?:Mod\\s+['\"]?([^'\"\\s]+)['\"]?|Mod ID:\\s*([^,\\s]+)).{0,180}?"
                    + "(?:requires|needs|depends on)\\s+(?:mod\\s+)?['\"]?([^'\"\\s,]+)['\"]?"
                    + "(?:\\s+(?:version|range)\\s+([^\\r\\n,]+))?",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern MIXIN_MOD_FAILURE = Pattern.compile(
            "Mixin apply for mod\\s+([^\\s]+)\\s+failed",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern LOADING_MINECRAFT = Pattern.compile(
            "Loading Minecraft\\s+([^\\s]+)\\s+with\\s+(?:Fabric|Quilt) Loader\\s+([^\\s]+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern UNSUPPORTED_CLASS_MAJOR = Pattern.compile(
            "Unsupported class file major version\\s+(\\d+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern QUILT_VERSION = Pattern.compile(
            "Quilt Loader Version:\\s*([^\\s]+)",
            Pattern.CASE_INSENSITIVE);

    private ModCompatibilityAnalyzer() {
    }

    public static Analysis analyze(String source) {
        if (source == null || source.trim().isEmpty()) return Analysis.none();
        String lower = source.toLowerCase(Locale.ROOT);
        if (lower.contains("incompatibleclasschangeerror")
                && lower.contains("letmedespawn$equiplootstack")) {
            return new Analysis(true, "Fabric", "Let Me Despawn calls a Minecraft method with an incompatible signature.",
                    "Update Let Me Despawn to a build for this exact Minecraft version, or disable it. Changing LWJGL or the renderer will not repair this mod's Java API mismatch.",
                    "", "", Collections.emptyList(), primaryExcerpt(source));
        }
        if (lower.contains("nosuchmethoderror") && lower.contains("class_342.method_1870")
                && lower.contains("me.shedaniel.clothconfig2")) {
            return new Analysis(true, "Fabric", "Cloth Config does not match this Minecraft version.",
                    "Install the Cloth Config build for this exact Minecraft version. Do not remove every mod or change Java to work around a missing Minecraft method.",
                    "", "", Collections.emptyList(), primaryExcerpt(source));
        }
        if (lower.contains("invalidinjectionexception") && lower.contains("sodium.mixins.json")
                && lower.contains("net.vulkanmod.mixin") && lower.contains("merged by")) {
            return new Analysis(true, "Fabric", "Sodium and VulkanMod are replacing the same renderer classes.",
                    "Disable VulkanMod to keep Sodium and its addons, or use a separate instance for VulkanMod. This is not the Vulkan renderer selected in Battly settings. Battly does not delete either mod.",
                    "", "", Collections.emptyList(), primaryExcerpt(source));
        }
        if (lower.contains("invalidmodfileexception") && lower.contains("[accesstransformers]")
                && lower.contains("multi-object list") && lower.contains("dynamic-fps-")
                && lower.contains("1.20.0-forge.jar")
                && (lower.contains("minecraft=26.") || lower.contains("--version, 26."))) {
            return new Analysis(true, "Forge",
                    "This Minecraft 26.x instance is loading a Dynamic FPS build for Minecraft 1.20.x.",
                    "Use the modpack's Minecraft 1.20.1 instance or install mods explicitly made for the selected Minecraft 26.x version. Do not edit accessTransformers or delete worlds to bypass this version mismatch.",
                    "", "", Collections.emptyList(), primaryExcerpt(source.substring(Math.max(0, source.indexOf("InvalidModFileException")))));
        }
        if (lower.contains("resolutionexception") && lower.contains("modules org.lwjglx and org.lwjgl export package org.lwjgl")) {
            return new Analysis(true, "Forge",
                    "Two LWJGL modules export the same Java package.",
                    "Repair the bundled LWJGL component and update Battly. An old LWJGL 2 bridge must not be mixed into a modern Forge runtime; changing the renderer or removing unrelated mods will not repair the module path.",
                    "", "", Collections.emptyList(), primaryExcerpt(source));
        }
        if (lower.contains("toni.missingmodschecker.missingmodswindow.open")
                && lower.contains("java.awt.insets.initids")) {
            return new Analysis(true, "Fabric",
                    "Missing Mods Checker tried to open a desktop window to request missing pack files.",
                    "Check config/missing_mods_checker.json in this instance. Install the listed mods and resource packs in their respective folders, then launch again.",
                    "", "", Collections.emptyList(), primaryExcerpt(source));
        }
        if (lower.contains("failed loading native physx libraries")
                && lower.contains("unsatisfiedlinkerror")
                && lower.contains("libphysxjnibindings")
                && (lower.contains("libstdc++.so.6") || lower.contains("libc.so.6")
                    || lower.contains("em_x86_64") || lower.contains("em_aarch64"))) {
            int cause = lower.indexOf("failed loading native physx libraries");
            return new Analysis(true, lower.contains("net.minecraftforge") ? "Forge" : detectLoader(lower),
                    "Physics Mod could not load its desktop PhysX native library on Android. Mod resources could not finish loading.",
                    "Use an Android compatibility addon matching this Physics Mod and PhysX version, or disable Physics Mod. Do not remove Oculus or Embeddium or replace Android system libraries. Missing mod textures and translations are secondary to this loading failure.",
                    "", "", Collections.emptyList(), primaryExcerpt(source.substring(Math.max(0, source.lastIndexOf('\n', cause)))));
        }
        if (lower.contains("net.hnt3r.utils.hunterprotection") && lower.contains("kernel32")) {
            return new Analysis(true, "Fabric",
                    "This Hunter client build requires Windows kernel32 and cannot run on Android.",
                    "Disable this client or install an Android-compatible build. This is not the Krypton renderer or the standard Krypton network mod.",
                    "", "", Collections.emptyList(), primaryExcerpt(source));
        }
        if (lower.contains("morecosmetics") && lower.contains("java.awt.component.initids")) {
            return new Analysis(true, "Fabric",
                    "MoreCosmetics initialized its desktop debug console without the required headless JVM mode.",
                    "Update Battly to the headless launch-argument correction. This is separate from Voice Chat's native codec dependencies.",
                    "", "", Collections.emptyList(), primaryExcerpt(source));
        }
        if (lower.contains("de.maxhenkel.voicechat") && lower.contains("libm.so.6")) {
            return new Analysis(true, "Fabric",
                    "Simple Voice Chat loaded Linux desktop audio libraries instead of Android codecs.",
                    "Update Battly to use its Android codec replacements. If this repeats, this mod build has a different JNI API: use a compatible Voice Chat build. Do not rename libm.so.6 or replace Android system libraries.",
                    "", "", Collections.emptyList(), primaryExcerpt(source));
        }
        if (lower.contains("forge-47.4.26") && lower.contains("optifine_hd_u_i6")
                && lower.contains("net/minecraft/client/gui/screens/loadingoverlay")) {
            return new Analysis(true, "Forge",
                    "Forge 47.4.26 and this OptiFine I6 build fail to load Minecraft's LoadingOverlay.",
                    "Test OptiFine I6 with its documented Forge 47.2.18 build, or disable OptiFine. Keep the current instance and worlds; do not replace the client JAR with a vanilla JAR.",
                    "", "", Collections.emptyList(), primaryExcerpt(source));
        }
        if (lower.contains("krypton.mixins.json")
                && lower.contains("e4mc.mixins.json")
                && lower.contains("@redirect conflict")) {
            MutableIssue conflict = new MutableIssue(
                    "krypton", findModVersion(source, "krypton"),
                    "e4mc", "disable one of these network patches");
            conflict.modName = "Krypton + e4mc";
            conflict.dependencyName = "Network Mixin conflict";
            return new Analysis(true, "Fabric",
                    "Krypton and e4mc are modifying the same Minecraft network cipher and cannot start together.",
                    "Recommended solution: disable Krypton and keep e4mc enabled. Battly does not delete the mod.",
                    "", "", Collections.singletonList(conflict.freeze()),
                    primaryExcerpt(source));
        }
        if (lower.contains("nullpointerexception")
                && lower.contains("net.minecraftforge.resource.resourcepackloader.modresourcepacks")
                && lower.contains("org.embeddedt.embeddium.gui.frame.tab.tabheaderwidget")) {
            int cause = lower.indexOf("net.minecraftforge.resource.resourcepackloader.modresourcepacks");
            int lineStart = source.lastIndexOf('\n', cause);
            return new Analysis(true, "Forge",
                    "Embeddium's video settings queried Forge's uninitialized mod resource-pack table.",
                    "Update Battly for the optional resource-pack lookup correction. This error does not establish an OptiFine conflict; keep the modpack's mods installed.",
                    "", "", Collections.emptyList(), primaryExcerpt(source.substring(Math.max(0, lineStart))));
        }
        if (lower.contains("embeddium.mixins.json")
                && lower.contains("optifinetransformationservice.initialize")
                && (lower.contains("injectionerror") || lower.contains("mixinapplyerror")
                    || lower.contains("invalidmixinexception") || lower.contains("critical injection failure"))) {
            MutableIssue conflict = new MutableIssue(
                    "embeddium", findModVersion(source, "embeddium"),
                    "optifine", "remove one of these rendering replacements");
            conflict.modName = "Embeddium + OptiFine";
            conflict.dependencyName = "Rendering conflict";
            return new Analysis(true, "Forge",
                    "OptiFine and Embeddium are modifying the same Minecraft renderer and cannot start together.",
                    "Recommended solution: disable Embeddium or OptiFine. Battly does not delete either mod automatically.",
                    "", "", Collections.singletonList(conflict.freeze()),
                    primaryExcerpt(source));
        }
        if (!containsMarker(lower)) return Analysis.none();

        String loader = detectLoader(lower);
        Analysis bytecodeFailure = analyzeUnsupportedBytecode(source, loader);
        if (bytecodeFailure != null) return bytecodeFailure;

        LinkedHashMap<String, MutableIssue> issues = new LinkedHashMap<>();
        parseStructuredDependencies(source, issues);
        parseReadableDependencies(source, SPANISH_DEPENDENCY, issues);
        parseReadableDependencies(source, ENGLISH_DEPENDENCY, issues);
        parseForgeFailures(source, issues);
        parseMixinFailures(source, issues);

        Replacement replacement = parseReplacement(source);
        List<Issue> immutableIssues = new ArrayList<>();
        for (MutableIssue issue : issues.values()) immutableIssues.add(issue.freeze());

        String summary = buildSummary(replacement, immutableIssues);
        String solution = replacement == null ? "" : replacement.toSentence();
        String primaryExcerpt = primaryExcerpt(source);
        return new Analysis(true, loader, summary, solution,
                replacement == null ? "" : replacement.currentMinecraftVersion(),
                replacement == null ? "" : replacement.requiredMinecraftVersion(),
                Collections.unmodifiableList(immutableIssues), primaryExcerpt);
    }

    private static boolean containsMarker(String lower) {
        return lower.contains("incompatible mods found")
                || lower.contains("mod resolution failed")
                || lower.contains("mod resolution encountered")
                || lower.contains("some of your mods are incompatible")
                || lower.contains("depends minecraft")
                || lower.contains("needs minecraft")
                || lower.contains("cambia 'minecraft'")
                || lower.contains("cambia \"minecraft\"")
                || lower.contains("formattedexception")
                || lower.contains("modloadingexception")
                || lower.contains("missing mandatory dependencies")
                || lower.contains("needs language provider javafml")
                || lower.contains("mixin apply for mod")
                || lower.contains("invalidinjectionexception")
                || lower.contains("unsupported class file major version");
    }

    private static String detectLoader(String lower) {
        if (lower.contains("net.fabricmc") || lower.contains("fabric loader")
                || lower.contains("fabric-api")) return "Fabric";
        if (lower.contains("org.quiltmc") || lower.contains("quilt loader")) return "Quilt";
        if (lower.contains("net.neoforged") || lower.contains("neoforge")) return "NeoForge";
        if (lower.contains("net.minecraftforge") || lower.contains("javafml")
                || lower.contains("modloadingexception")) return "Forge";
        return "Mod loader";
    }

    private static void parseStructuredDependencies(String source,
                                                    Map<String, MutableIssue> issues) {
        Matcher matcher = STRUCTURED_DEPENDENCY.matcher(source);
        while (matcher.find()) {
            MutableIssue issue = issue(issues, matcher.group(1), matcher.group(2),
                    matcher.group(3), cleanRequirement(matcher.group(4)));
            if ("minecraft".equalsIgnoreCase(issue.dependencyId)) {
                issue.dependencyName = "Minecraft";
            } else if ("java".equalsIgnoreCase(issue.dependencyId)) {
                issue.dependencyName = "Java";
            }
        }
    }

    private static void parseReadableDependencies(String source, Pattern pattern,
                                                  Map<String, MutableIssue> issues) {
        Matcher matcher = pattern.matcher(source);
        while (matcher.find()) {
            String modName = matcher.group(1).trim();
            String modId = matcher.group(2).trim();
            String installedVersion = matcher.group(3).trim();
            String requirement = matcher.group(4).trim();
            String dependencyName = matcher.group(5).trim();
            String dependencyId = matcher.group(6).trim();
            String currentVersion = matcher.group(7).trim();
            MutableIssue issue = issue(issues, modId, installedVersion, dependencyId, requirement);
            issue.modName = modName;
            issue.dependencyName = dependencyName;
            issue.currentVersion = currentVersion;
        }
    }

    private static void parseForgeFailures(String source, Map<String, MutableIssue> issues) {
        Matcher language = FORGE_LANGUAGE.matcher(source);
        if (language.find()) {
            MutableIssue issue = issue(issues, fileBaseName(language.group(1)), "",
                    language.group(2), language.group(3) + "+");
            issue.modName = fileBaseName(language.group(1));
            issue.dependencyName = language.group(2);
            issue.currentVersion = language.group(4);
        }

        Matcher missing = FORGE_MISSING_MOD.matcher(source);
        while (missing.find()) {
            String modId = value(missing.group(1), missing.group(2));
            if (modId == null) continue;
            issue(issues, modId, "", missing.group(3),
                    missing.group(4) == null ? "required" : missing.group(4).trim());
        }
    }

    private static void parseMixinFailures(String source, Map<String, MutableIssue> issues) {
        Matcher game = LOADING_MINECRAFT.matcher(source);
        String minecraftVersion = game.find() ? game.group(1).trim() : "";
        Matcher matcher = MIXIN_MOD_FAILURE.matcher(source);
        while (matcher.find()) {
            String modId = matcher.group(1).trim();
            MutableIssue issue = issue(issues, modId, findModVersion(source, modId),
                    "minecraft", minecraftVersion.isEmpty()
                            ? "a build for this Minecraft version"
                            : "a build for Minecraft " + minecraftVersion);
            issue.dependencyName = "Minecraft";
            issue.currentVersion = minecraftVersion;
        }
    }

    private static Analysis analyzeUnsupportedBytecode(String source, String loader) {
        Matcher majorMatcher = UNSUPPORTED_CLASS_MAJOR.matcher(source);
        if (!majorMatcher.find()) return null;

        int major = Integer.parseInt(majorMatcher.group(1));
        int javaVersion = Math.max(0, major - 44);
        Matcher gameMatcher = LOADING_MINECRAFT.matcher(source);
        boolean hasLoadingLine = gameMatcher.find();
        String minecraftVersion = hasLoadingLine ? gameMatcher.group(1).trim() : "";
        String loaderVersion = hasLoadingLine ? gameMatcher.group(2).trim() : "";
        if (loaderVersion.isEmpty()) {
            Matcher quiltMatcher = QUILT_VERSION.matcher(source);
            if (quiltMatcher.find()) loaderVersion = quiltMatcher.group(1).trim();
        }

        String loaderName = "Mod loader".equals(loader) ? "Quilt" : loader;
        String versionLabel = loaderVersion.isEmpty() ? loaderName : loaderName + " " + loaderVersion;
        String javaLabel = javaVersion > 0 ? "Java " + javaVersion : "class version " + major;
        MutableIssue mutable = new MutableIssue(
                versionLabel, loaderVersion, "java", javaLabel);
        mutable.modName = versionLabel;
        mutable.dependencyName = "Java bytecode";
        mutable.currentVersion = Integer.toString(major);
        List<Issue> issues = Collections.singletonList(mutable.freeze());
        String gameLabel = minecraftVersion.isEmpty() ? "this Minecraft version"
                : "Minecraft " + minecraftVersion;
        String summary = versionLabel + " is too old to read " + gameLabel
                + " (" + javaLabel + ").";
        String solution = "Recommended solution: install a newer " + loaderName
                + " build made for " + gameLabel + ".";
        return new Analysis(true, loaderName, summary, solution, "", "",
                issues, primaryExcerpt(source));
    }

    private static String findModVersion(String source, String modId) {
        Pattern versionLine = Pattern.compile(
                "(?m)^\\s*-\\s+" + Pattern.quote(modId) + "\\s+([^\\s]+)",
                Pattern.CASE_INSENSITIVE);
        Matcher matcher = versionLine.matcher(source);
        return matcher.find() ? matcher.group(1).trim() : "";
    }

    private static MutableIssue issue(Map<String, MutableIssue> issues, String modId,
                                      String installedVersion, String dependencyId,
                                      String requirement) {
        String key = normalize(modId) + "|" + normalize(dependencyId);
        MutableIssue issue = issues.get(key);
        if (issue == null) {
            issue = new MutableIssue(modId, installedVersion, dependencyId, requirement);
            issues.put(key, issue);
        }
        return issue;
    }

    private static Replacement parseReplacement(String source) {
        Matcher spanish = SPANISH_REPLACE.matcher(source);
        if (spanish.find()) {
            return new Replacement(spanish.group(1).trim(), spanish.group(2).trim(),
                    spanish.group(3).trim(), spanish.group(4).trim());
        }
        Matcher english = ENGLISH_REPLACE.matcher(source);
        if (english.find()) {
            return new Replacement(english.group(1).trim(), english.group(2).trim(),
                    english.group(3).trim(), english.group(4).trim());
        }
        Matcher structured = STRUCTURED_REPLACE.matcher(source);
        if (structured.find() && structured.group(1).equalsIgnoreCase(structured.group(3))) {
            String id = structured.group(1).trim();
            String name = "minecraft".equalsIgnoreCase(id) ? "Minecraft" : id;
            return new Replacement(name, id, structured.group(2).trim(), structured.group(4).trim());
        }
        return null;
    }

    private static String buildSummary(Replacement replacement, List<Issue> issues) {
        if (replacement != null && "minecraft".equalsIgnoreCase(replacement.id)) {
            return "This modpack is not compatible with Minecraft " + replacement.currentVersion
                    + ". " + countLabel(issues.size()) + " require Minecraft "
                    + replacement.requiredVersion + ".";
        }
        if (!issues.isEmpty()) {
            return countLabel(issues.size())
                    + " have missing or incompatible dependencies.";
        }
        return "The mod loader found incompatible mods or unsatisfied dependencies.";
    }

    private static String countLabel(int count) {
        if (count == 1) return "One mod";
        if (count > 1) return count + " mods";
        return "Some mods";
    }

    private static String primaryExcerpt(String source) {
        int start = firstIndex(source,
                "Mod resolution failed", "Incompatible mods found", "Some of your mods are incompatible",
                "Missing mandatory dependencies", "ModLoadingException",
                "Mixin apply for mod", "Unsupported class file major version");
        if (start < 0) start = 0;
        int awt = firstIndexAfter(source, start,
                "java.awt.Insets.initIDs", "FabricMainWindow.open", "FabricGuiEntry.open");
        int end = awt >= 0 ? awt : Math.min(source.length(), start + 24_000);
        return source.substring(start, end).trim();
    }

    private static int firstIndex(String source, String... values) {
        int result = -1;
        for (String value : values) {
            int index = source.indexOf(value);
            if (index >= 0 && (result < 0 || index < result)) result = index;
        }
        return result;
    }

    private static int firstIndexAfter(String source, int start, String... values) {
        int result = -1;
        for (String value : values) {
            int index = source.indexOf(value, start);
            if (index >= 0 && (result < 0 || index < result)) result = index;
        }
        return result;
    }

    private static String cleanRequirement(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ");
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static String fileBaseName(String value) {
        if (value == null) return "";
        String normalized = value.replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        return slash >= 0 ? normalized.substring(slash + 1).trim() : normalized.trim();
    }

    private static String value(String first, String second) {
        if (first != null && !first.trim().isEmpty()) return first.trim();
        if (second != null && !second.trim().isEmpty()) return second.trim();
        return null;
    }

    public static final class Analysis {
        public final boolean detected;
        public final String loader;
        public final String summary;
        public final String solution;
        public final String currentMinecraftVersion;
        public final String recommendedMinecraftVersion;
        public final List<Issue> issues;
        public final String primaryExcerpt;

        private Analysis(boolean detected, String loader, String summary, String solution,
                         String currentMinecraftVersion, String recommendedMinecraftVersion,
                         List<Issue> issues, String primaryExcerpt) {
            this.detected = detected;
            this.loader = loader;
            this.summary = summary;
            this.solution = solution;
            this.currentMinecraftVersion = currentMinecraftVersion;
            this.recommendedMinecraftVersion = recommendedMinecraftVersion;
            this.issues = issues;
            this.primaryExcerpt = primaryExcerpt;
        }

        private static Analysis none() {
            return new Analysis(false, "", "", "", "", "",
                    Collections.emptyList(), "");
        }
    }

    public static final class Issue {
        public final String modName;
        public final String modId;
        public final String installedVersion;
        public final String dependencyName;
        public final String dependencyId;
        public final String requirement;
        public final String currentVersion;

        private Issue(String modName, String modId, String installedVersion,
                      String dependencyName, String dependencyId, String requirement,
                      String currentVersion) {
            this.modName = modName;
            this.modId = modId;
            this.installedVersion = installedVersion;
            this.dependencyName = dependencyName;
            this.dependencyId = dependencyId;
            this.requirement = requirement;
            this.currentVersion = currentVersion;
        }
    }

    private static final class MutableIssue {
        private String modName;
        private final String modId;
        private final String installedVersion;
        private String dependencyName;
        private final String dependencyId;
        private final String requirement;
        private String currentVersion = "";

        private MutableIssue(String modId, String installedVersion, String dependencyId,
                             String requirement) {
            this.modName = modId;
            this.modId = modId;
            this.installedVersion = installedVersion == null ? "" : installedVersion;
            this.dependencyName = dependencyId;
            this.dependencyId = dependencyId;
            this.requirement = requirement == null ? "" : requirement;
        }

        private Issue freeze() {
            return new Issue(modName, modId, installedVersion, dependencyName, dependencyId,
                    requirement, currentVersion);
        }
    }

    private static final class Replacement {
        private final String name;
        private final String id;
        private final String currentVersion;
        private final String requiredVersion;

        private Replacement(String name, String id, String currentVersion,
                            String requiredVersion) {
            this.name = name;
            this.id = id;
            this.currentVersion = currentVersion;
            this.requiredVersion = requiredVersion;
        }

        private String toSentence() {
            return "Recommended solution: change " + name + " from " + currentVersion
                    + " to " + requiredVersion + ".";
        }

        private String currentMinecraftVersion() {
            return "minecraft".equalsIgnoreCase(id) ? currentVersion : "";
        }

        private String requiredMinecraftVersion() {
            return "minecraft".equalsIgnoreCase(id) ? requiredVersion : "";
        }
    }
}
