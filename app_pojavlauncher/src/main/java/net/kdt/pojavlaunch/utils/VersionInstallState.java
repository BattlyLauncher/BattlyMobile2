package net.kdt.pojavlaunch.utils;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import net.kdt.pojavlaunch.JMinecraftVersionList;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/** Checks whether a selected Minecraft version has usable local metadata. */
public final class VersionInstallState {
    private VersionInstallState() {
    }

    public static boolean isLoaderVersion(String versionId) {
        if (versionId == null) return false;
        String id = versionId.toLowerCase(java.util.Locale.ROOT);
        return id.contains("-forge-") || id.contains("-neoforge-")
                || id.startsWith("fabric-loader-") || id.startsWith("quilt-loader-")
                || id.startsWith("ornithe-loader-")
                || id.contains("-optifine_");
    }

    public static boolean hasLocalMetadata(File versionsDirectory, String versionId) {
        if (versionsDirectory == null || !isLocalVersionId(versionId)) {
            return false;
        }
        File metadata = metadataFile(versionsDirectory, versionId);
        return metadata.isFile() && metadata.canRead() && metadata.length() > 0;
    }

    public static void requireLocalMetadataChain(File versionsDirectory, String versionId, Gson gson)
            throws LocalMetadataException {
        Set<String> visited = new HashSet<>();
        String current = versionId;
        do {
            if (!visited.add(current) || !hasLocalMetadata(versionsDirectory, current)) {
                throw new LocalMetadataException(current);
            }
            JMinecraftVersionList.Version metadata;
            try (Reader reader = new InputStreamReader(new FileInputStream(metadataFile(versionsDirectory, current)),
                    StandardCharsets.UTF_8)) {
                metadata = gson.fromJson(reader, JMinecraftVersionList.Version.class);
            } catch (IOException | JsonParseException invalidMetadata) {
                throw new LocalMetadataException(current);
            }
            if (metadata == null || (isBlank(metadata.mainClass) && isBlank(metadata.inheritsFrom))) {
                throw new LocalMetadataException(current);
            }
            current = metadata.inheritsFrom;
        } while (!isBlank(current));
    }

    private static File metadataFile(File directory, String id) {
        return new File(new File(directory, id), id + ".json");
    }

    private static boolean isLocalVersionId(String id) {
        return !isBlank(id) && !id.equals(".") && !id.equals("..")
                && id.indexOf('/') < 0 && id.indexOf('\\') < 0 && id.indexOf('\0') < 0;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    public static final class LocalMetadataException extends IOException {
        public final String versionId;

        private LocalMetadataException(String versionId) {
            super("Missing or unusable local metadata for " + versionId);
            this.versionId = versionId;
        }
    }
}
