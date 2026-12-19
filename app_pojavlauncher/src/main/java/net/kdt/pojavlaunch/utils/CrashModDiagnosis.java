package net.kdt.pojavlaunch.utils;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Evidence for an optional action, stricter than the cases covered by the explanatory report. */
public final class CrashModDiagnosis {
    private static final String ID = "([a-z][a-z0-9_-]{1,63})";
    private static final Pattern FABRIC = Pattern.compile(
            "(?:El )?Mod ['\"][^'\"\\r\\n]{1,160}['\"] \\(" + ID + "\\) \\S+ "
                    + "(?:requires|needs|necesita|requiere) ([^\\r\\n]{1,150}?) (?:of|de) "
                    + "(?:['\"][^'\"\\r\\n]{1,160}['\"] \\(" + ID + "\\)|" + ID + "), "
                    + "(?:but (?:it is missing|which is missing|only the wrong version is present: [^!\\r\\n]+)"
                    + "|which is missing|pero (?:no (?:está|se encuentra) instalad[oa]|no se encuentra|falta))"
                    + "(?=[!.\\r\\n]|$)", Pattern.CASE_INSENSITIVE);
    private static final Pattern FORGE = Pattern.compile(
            "Mod ID:\\s*['\"]?" + ID + "['\"]?,\\s*Requested by:\\s*['\"]?" + ID
                    + "['\"]?,\\s*Expected range:\\s*['\"]?([^'\"\\r\\n]{1,120}?)['\"]?,\\s*"
                    + "Actual version:\\s*['\"]?\\[MISSING\\]", Pattern.CASE_INSENSITIVE);
    private static final Pattern FORGE_TEXT = Pattern.compile(
            "\\bMod ['\"]?" + ID + "['\"]? requires (?:mod )?['\"]?" + ID
                    + "['\"]?([^\\r\\n]{0,100})\\r?\\n\\s*Currently,\\s*['\"]?\\2['\"]? is not installed",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MIXIN = Pattern.compile(
            "Mixin apply for mod " + ID + " failed\\b"
                    + "|Mixin apply failed [^\\r\\n]{1,240}? from mod " + ID + "(?=\\s|:|$)"
                    + "|Could not execute entrypoint stage '[^'\\r\\n]+' due to errors, provided by '" + ID + "'",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PLATFORM = Pattern.compile(
            "minecraft|java|fabricloader|fabric-loader|quilt_loader|quilt-loader|forge|neoforge|"
                    + "javafml|lowcodefml|fml|minecraftforge|modloader|mixin|loader|version|any");

    public final String modId;
    public final String missingDependency;
    public final String requirement;

    private CrashModDiagnosis(String modId, String dependency, String requirement) {
        this.modId = modId;
        this.missingDependency = dependency;
        this.requirement = requirement;
    }

    static CrashModDiagnosis detect(String source, ModCompatibilityAnalyzer.Analysis analysis) {
        // Keep specific diagnoses (e.g. renderer conflicts and loader upgrades) in control.
        if (analysis.detected && !analysis.solution.isEmpty()) return null;
        Candidate result = new Candidate();
        Matcher fabric = FABRIC.matcher(source);
        while (fabric.find()) {
            String dependency = fabric.group(3) != null ? fabric.group(3) : fabric.group(4);
            boolean wrongVersion = fabric.group().toLowerCase(Locale.ROOT).contains("wrong version is present:");
            result.add(fabric.group(1), wrongVersion ? null : dependency, fabric.group(2));
        }
        Matcher forge = FORGE.matcher(source);
        while (forge.find()) result.add(forge.group(2), forge.group(1), forge.group(3));
        Matcher readable = FORGE_TEXT.matcher(source);
        while (readable.find()) result.add(readable.group(1), readable.group(2), readable.group(3));
        Matcher mixin = MIXIN.matcher(source);
        while (mixin.find()) {
            for (int i = 1; i <= mixin.groupCount(); i++) {
                if (mixin.group(i) != null) result.add(mixin.group(i), null, "");
            }
        }
        if (result.ambiguous || result.mod == null) return null;
        return new CrashModDiagnosis(result.mod, result.dependency, result.requirement);
    }

    private static final class Candidate {
        String mod;
        String dependency;
        String requirement = "";
        boolean ambiguous;

        void add(String owner, String missing, String range) {
            owner = owner.toLowerCase(Locale.ROOT);
            if (PLATFORM.matcher(owner).matches()) return;
            if (mod != null && !mod.equals(owner)) ambiguous = true;
            mod = owner;
            if (missing == null) return;
            missing = missing.toLowerCase(Locale.ROOT);
            if (PLATFORM.matcher(missing).matches() || owner.equals(missing)) return;
            if (dependency != null && !dependency.equals(missing)) ambiguous = true;
            dependency = missing;
            requirement = range.trim();
        }
    }
}
