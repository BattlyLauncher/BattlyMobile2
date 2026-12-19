package net.kdt.pojavlaunch.modloaders.modpacks.api;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.kdt.pojavlaunch.utils.DownloadUtils;
import net.kdt.pojavlaunch.utils.PhysicsModSupport;
import net.kdt.pojavlaunch.utils.SafeFilePaths;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Collect evidence during the native dependency scan. Only the user's confirmation starts I/O to CurseForge. */
public final class ModpackRepair {
    private static final long PHYSICS_DROID = 9124151;
    private static final Pattern CURSE_FILE = Pattern.compile(
            "https://www\\.curseforge\\.com/minecraft/(mc-mods|texture-packs)/[a-zA-Z0-9_-]+/download/([0-9]{1,10})/?");
    private final File root;
    private final String minecraft;
    private final boolean forgeArm64, fabric;
    private final PhysicsModSupport physics;
    private boolean checker;
    private final List<RequiredFile> missing = new ArrayList<>();

    public ModpackRepair(File root, String minecraft, String versionId, String mainClass, boolean arm64) {
        this(root, minecraft, versionId, mainClass, arm64, new PhysicsModSupport(null, 0));
    }

    public ModpackRepair(File root, String minecraft, String versionId, String mainClass, boolean arm64,
                         PhysicsModSupport physics) {
        this.root = root;
        this.physics = physics;
        String loader = versionId.toLowerCase(Locale.ROOT);
        Matcher base = Pattern.compile("(?:^|[-_])(1\\.\\d+(?:\\.\\d+)?)(?:$|[-_])").matcher(loader);
        this.minecraft = versionId.equals(minecraft) && base.find() ? base.group(1) : minecraft;
        fabric = loader.contains("fabric") || (mainClass != null && mainClass.startsWith("net.fabricmc."));
        forgeArm64 = arm64 && "1.20.1".equals(this.minecraft) && !fabric
                && loader.contains("forge") && !loader.contains("neoforge");
    }

    public void inspect(JarFile jar) {
        if (fabric && jar.getEntry("toni/missingmodschecker/Bootstrap.class") != null
                && jar.getEntry("toni/missingmodschecker/MissingModsWindow.class") != null
                && jar.getEntry("fabric.mod.json") != null) checker = true;
        if (!forgeArm64 || jar.getEntry("META-INF/mods.toml") == null) return;
        physics.inspect(jar, false);
    }

    public boolean needsPhysicsDroid() {
        return physics.needsAdapter();
    }

    public boolean prepare() throws IOException {
        missing.clear();
        if (needsPhysicsDroid()) {
            missing.add(new RequiredFile(PHYSICS_DROID, "mods", "PhysicsDroid-Forge-1.0.0.jar"));
        } else if (checker) {
            File config = SafeFilePaths.resolveRelative(root, "config/missing_mods_checker.json");
            if (!config.isFile()) return false;
            if (config.length() > 262144) throw new IOException("missing_mods_checker.json is too large");
            try (Reader reader = new InputStreamReader(new FileInputStream(config), StandardCharsets.UTF_8)) {
                collect(new Gson().fromJson(reader, Requirement[].class));
            }
        }
        return !missing.isEmpty();
    }

    private void collect(Requirement[] requirements) throws IOException {
        if (requirements == null || requirements.length > 256) throw new IOException("Invalid missing_mods_checker.json");
        Set<String> seen = new HashSet<>();
        for (Requirement entry : requirements) {
            if (entry == null || entry.pattern == null) continue;
            String folder = entry.destination == null ? "mods" : entry.destination;
            boolean mod = "mods".equals(folder);
            if (!mod && !"resourcepacks".equals(folder)) continue;
            // Do not execute arbitrary regular expressions or follow URLs from an untrusted pack.
            String name = entry.pattern;
            if (name.length() > 255 || !name.endsWith(mod ? ".jar" : ".zip")
                    || name.contains("*") || name.contains("?") || name.contains("|")) continue;
            SafeFilePaths.requireFileName(name);
            String relative = folder + "/" + name;
            if (!seen.add(relative) || SafeFilePaths.resolveRelative(root, relative).isFile()) continue;
            Matcher match = CURSE_FILE.matcher(entry.url == null ? "" : entry.url);
            long id = match.matches() && mod == "mc-mods".equals(match.group(1))
                    ? Long.parseLong(match.group(2)) : 0;
            missing.add(new RequiredFile(id, folder, name));
        }
    }

    public String fileList() {
        StringBuilder text = new StringBuilder();
        for (RequiredFile file : missing) {
            if (text.length() > 0) text.append('\n');
            text.append(file.folder).append('/').append(file.name);
        }
        return text.toString();
    }

    public int count() {
        int downloadable = 0;
        for (RequiredFile file : missing) if (file.id > 0) downloadable++;
        return downloadable;
    }

    public boolean canDownload() {
        return count() > 0;
    }

    public interface Progress {
        void downloading(int index, String file);
    }

    public void install(String apiKey, Progress progress) throws IOException {
        JsonArray ids = new JsonArray();
        for (RequiredFile file : missing) if (file.id > 0) ids.add(file.id);
        Map<Long, JsonObject> files = new HashMap<>();
        for (JsonElement element : WorkspaceModUpdates.curseFiles(ids, apiKey)) {
            JsonObject data = element.getAsJsonObject();
            files.put(data.get("id").getAsLong(), data);
        }
        int index = 0;
        for (RequiredFile file : missing) {
            if (file.id == 0) continue;
            progress.downloading(++index, file.name);
            JsonObject data = files.get(file.id);
            if (data == null || data.get("gameId").getAsInt() != 432 || !data.get("isAvailable").getAsBoolean()) {
                throw new IOException("Unavailable CurseForge file: " + file.name);
            }
            String name = data.get("fileName").getAsString();
            String sha1 = WorkspaceModUpdates.sha1(data);
            boolean valid = needsPhysicsDroid()
                    ? data.get("modId").getAsLong() == 1738041 && "c22c7d955c87b75432416fc2db98c39258919f00".equals(sha1)
                    : name.equals(file.name);
            if ("mods".equals(file.folder)) {
                valid &= WorkspaceModUpdates.contains(data, "gameVersions", minecraft)
                        && WorkspaceModUpdates.contains(data, "gameVersions", fabric ? "Fabric" : "Forge");
            }
            if (!valid || sha1.isEmpty()) throw new IOException("Incompatible CurseForge file: " + file.name);
            String url = CurseforgeApi.fallbackDownloadUrl(file.id, name);
            File target = SafeFilePaths.resolveRelative(root, file.folder + "/" + file.name);
            if (target.exists()) throw new IOException("File already exists: " + file.name);
            ModFileDownload.install(root, target, data.get("fileLength").getAsLong(), sha1, null,
                    new String[]{url}, (source, staged, refresh) -> DownloadUtils.downloadFileMonitored(
                            source, staged, null, (current, total) -> {}, refresh));
        }
    }

    private static final class Requirement {
        String pattern, destination, url;
    }

    private static final class RequiredFile {
        final long id;
        final String folder, name;
        RequiredFile(long id, String folder, String name) {
            this.id = id;
            this.folder = folder;
            this.name = name;
        }
    }
}
