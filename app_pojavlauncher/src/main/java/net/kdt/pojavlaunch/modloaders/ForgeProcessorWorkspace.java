package net.kdt.pojavlaunch.modloaders;

import android.content.Context;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.DownloadUtils;
import net.kdt.pojavlaunch.value.DependentLibrary;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;

/** Run Forge against pristine inputs, never the Android shader-patched game or stale processor caches. */
final class ForgeProcessorWorkspace {
    private ForgeProcessorWorkspace() {}

    static void prepare(Context context, File root, String minecraft, DependentLibrary[]... groups)
            throws IOException {
        if (minecraft == null || !minecraft.matches("[a-zA-Z0-9][a-zA-Z0-9._+-]*")) {
            throw new IOException("Invalid Forge parent version");
        }
        File libraries = new File(root, "libraries");
        FileUtils.forceMkdir(libraries);
        Tools.copyAssetFile(context, "launcher_profiles.json", root.getAbsolutePath(), false);
        for (DependentLibrary[] group : groups) {
            if (group == null) continue;
            for (DependentLibrary library : group) {
                String path = ModloaderInstallUtils.artifactPath(library);
                if (path == null || ModloaderInstallUtils.libraryUrl(library, path) == null) continue;
                File target = new File(libraries, path);
                if (!target.getCanonicalPath().startsWith(libraries.getCanonicalPath() + File.separator)) {
                    throw new IOException("Invalid Forge library path");
                }
                File source = new File(Tools.DIR_HOME_LIBRARY, path);
                if (source.isFile() && !target.exists()) FileUtils.copyFile(source, target, false);
            }
        }

        File parent = new File(Tools.DIR_HOME_VERSION, minecraft);
        File metadata = new File(parent, minecraft + ".json");
        if (metadata.isFile()) {
            JsonObject version = JsonParser.parseString(Tools.read(metadata)).getAsJsonObject();
            JsonObject downloads = version.getAsJsonObject("downloads");
            JsonObject client = downloads == null ? null : downloads.getAsJsonObject("client");
            if (client != null && client.has("sha1")) {
                String sha = client.get("sha1").getAsString();
                if (!sha.matches("[0-9a-f]{40}")) throw new IOException("Invalid Minecraft client SHA-1");
                File staged = new File(root, "versions/" + minecraft + "/" + minecraft + ".jar");
                FileUtils.forceMkdir(staged.getParentFile());
                File original = new File(parent, minecraft + ".jar");
                if (original.isFile() && Tools.compareSHA1(original, sha)) {
                    FileUtils.copyFile(original, staged, false);
                } else {
                    DownloadUtils.ensureSha1(staged, sha, () -> {
                        DownloadUtils.downloadFile("https://piston-data.mojang.com/v1/objects/" + sha + "/client.jar", staged);
                        return null;
                    });
                }
                FileUtils.copyFile(metadata, new File(staged.getParentFile(), metadata.getName()), false);
            }
        }
    }

    static void writeMetadata(String id, String json) throws IOException {
        if (!id.matches("[a-zA-Z0-9][a-zA-Z0-9._+-]*")) throw new IOException("Invalid Forge version ID");
        File directory = new File(Tools.DIR_HOME_VERSION, id);
        FileUtils.forceMkdir(directory);
        File staged = File.createTempFile("forge-", ".tmp", directory);
        try {
            Tools.write(staged.getAbsolutePath(), json);
            net.kdt.pojavlaunch.utils.FileUtils.replaceFile(staged, new File(directory, id + ".json"));
        } finally {
            staged.delete();
        }
    }

    static void publish(File root, File game, ForgeInstallationValidator.Status expected, JsonObject data)
            throws IOException {
        for (String path : expected.generated) {
            String key = path.endsWith("-client.jar") ? "PATCHED_SHA"
                    : path.endsWith("-extra.jar") ? "MC_EXTRA_SHA" : "MC_SRG_SHA";
            if (!data.has(key) || !data.get(key).isJsonObject()) continue;
            JsonObject hashes = data.getAsJsonObject(key);
            if (!hashes.has("client") || !hashes.get("client").isJsonPrimitive()) continue;
            String hash = hashes.get("client").getAsString().replace("'", "");
            if (hash.matches("[0-9a-fA-F]{40}") && !Tools.compareSHA1(new File(root, path), hash)) {
                throw new IOException("Forge processor checksum mismatch for " + path);
            }
        }
        for (String path : expected.generated) {
            File target = new File(game, path);
            if (!expected.missingFiles.contains(target.getAbsolutePath())) continue;
            if (!target.getCanonicalPath().startsWith(game.getCanonicalPath() + File.separator)) {
                throw new IOException("Invalid Forge processor path");
            }
            FileUtils.forceMkdir(target.getParentFile());
            File source = new File(root, path);
            File temporary = File.createTempFile("forge-", ".tmp", target.getParentFile());
            try {
                FileUtils.copyFile(source, temporary, false);
                net.kdt.pojavlaunch.utils.FileUtils.replaceFile(temporary, target);
            } finally {
                temporary.delete();
            }
        }
    }
}
