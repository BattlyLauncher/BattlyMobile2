package net.kdt.pojavlaunch.battlyworlds;

import java.io.File;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resolves a hosted version without ever modifying an existing launcher profile. */
final class BattlyWorldsVersionResolver {
    private static final Pattern FORGE_SUFFIX = Pattern.compile("^([0-9][^-]*)-forge-(.+)$");
    private static final Pattern FORGE_PREFIX = Pattern.compile("^forge-([0-9][^-]*)-(.+)$");
    private static final Pattern FABRIC = Pattern.compile("^fabric-loader-(.+)-([0-9][^-]*)$");
    private static final Pattern QUILT = Pattern.compile("^quilt-loader-(.+)-([0-9][^-]*)$");

    private BattlyWorldsVersionResolver() {
    }

    /** Finds the on-disk ID for equivalent Forge/Fabric IDs emitted by another launcher. */
    static String findInstalledVersionId(File versionsDirectory, String requestedVersion) {
        if (requestedVersion == null || requestedVersion.trim().isEmpty()) return "";
        File exactJson = versionJson(versionsDirectory, requestedVersion);
        if (exactJson.isFile() && exactJson.canRead()) return requestedVersion;
        File[] directories = versionsDirectory == null ? null : versionsDirectory.listFiles(File::isDirectory);
        if (directories == null) return requestedVersion;
        String requestedCanonical = canonical(requestedVersion);
        for (File directory : directories) {
            String candidate = directory.getName();
            if (requestedCanonical.equals(canonical(candidate))
                    && versionJson(versionsDirectory, candidate).isFile()) {
                return candidate;
            }
        }
        return requestedVersion;
    }

    static String canonical(String versionId) {
        String normalized = versionId == null ? "" : versionId.trim().toLowerCase(Locale.ROOT);
        Matcher matcher = FORGE_SUFFIX.matcher(normalized);
        if (matcher.matches()) return "forge:" + matcher.group(1) + ":" + matcher.group(2);
        matcher = FORGE_PREFIX.matcher(normalized);
        if (matcher.matches()) return "forge:" + matcher.group(1) + ":" + matcher.group(2);
        matcher = FABRIC.matcher(normalized);
        if (matcher.matches()) return "fabric:" + matcher.group(2) + ":" + matcher.group(1);
        matcher = QUILT.matcher(normalized);
        if (matcher.matches()) return "quilt:" + matcher.group(2) + ":" + matcher.group(1);
        return normalized;
    }

    private static File versionJson(File versionsDirectory, String versionId) {
        return new File(new File(versionsDirectory == null ? new File("") : versionsDirectory, versionId),
                versionId + ".json");
    }
}
