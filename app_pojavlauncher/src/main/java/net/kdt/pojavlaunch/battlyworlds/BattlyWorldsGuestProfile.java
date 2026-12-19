package net.kdt.pojavlaunch.battlyworlds;

import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class BattlyWorldsGuestProfile {
    private BattlyWorldsGuestProfile() {}

    static File sharedDirectory(File filesDir, String contentId) {
        if (!WorldsContent.validId(contentId)) throw new IllegalArgumentException("Invalid Worlds inventory ID");
        return new File(filesDir, "worlds-guests/shared-" + contentId);
    }

    public static MinecraftProfile create(File filesDir, String versionId, String contentId) {
        MinecraftProfile profile = create(filesDir, versionId);
        if (contentId != null && !contentId.isEmpty()) {
            profile.gameDir = sharedDirectory(filesDir, contentId).getAbsolutePath();
        }
        return profile;
    }

    public static MinecraftProfile create(File filesDir, String versionId) {
        MinecraftProfile profile = MinecraftProfile.createTemplate();
        profile.lastVersionId = versionId == null ? MinecraftProfile.LATEST_RELEASE : versionId;
        String key = UUID.nameUUIDFromBytes(profile.lastVersionId.getBytes(StandardCharsets.UTF_8)).toString();
        profile.gameDir = new File(filesDir, "worlds-guests/" + key).getAbsolutePath();
        return profile;
    }
}
