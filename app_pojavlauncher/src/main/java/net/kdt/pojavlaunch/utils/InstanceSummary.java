package net.kdt.pojavlaunch.utils;

import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only apply automatic filters for version formats that identify the game unambiguously. */
public final class InstanceSummary {
    private static final Pattern RELEASE = Pattern.compile("^((?:1|2[6-9])\\.\\d+(?:\\.\\d+)?)(?:-(?:forge|neoforge|fabric|quilt|optifine).*|$)", Pattern.CASE_INSENSITIVE);
    private static final Pattern LOADER = Pattern.compile("^(?:fabric|quilt)-loader-[^-]+-((?:1|2[6-9])\\.\\d+(?:\\.\\d+)?)$", Pattern.CASE_INSENSITIVE);
    public final String version;
    public final String loader;

    public InstanceSummary(MinecraftProfile profile) {
        String id = profile == null || profile.lastVersionId == null ? "" : profile.lastVersionId;
        String raw = (id + " " + (profile == null ? "" : profile.loaderName)).toLowerCase(Locale.ROOT);
        loader = raw.contains("neoforge") ? "NeoForge" : raw.contains("forge") ? "Forge"
                : raw.contains("fabric") ? "Fabric" : raw.contains("quilt") ? "Quilt" : "";
        Matcher release = RELEASE.matcher(id);
        Matcher modded = LOADER.matcher(id);
        version = release.matches() ? release.group(1) : modded.matches() ? modded.group(1) : null;
    }
}
