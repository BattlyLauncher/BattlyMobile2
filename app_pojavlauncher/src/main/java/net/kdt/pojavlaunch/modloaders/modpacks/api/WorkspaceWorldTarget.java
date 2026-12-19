package net.kdt.pojavlaunch.modloaders.modpacks.api;

import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchFilters;

import java.io.File;
import java.io.IOException;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/** A selected save, not a path derived from its editable Minecraft display name. */
public final class WorkspaceWorldTarget implements Serializable {
    private static final long serialVersionUID = 1L;
    public final File world;
    private final long levelModified;
    private final long levelSize;

    public static final class Unavailable extends IOException {
        private Unavailable() {
            super("The selected save is no longer available");
        }
    }

    private WorkspaceWorldTarget(File world) {
        this.world = world;
        File level = new File(world, "level.dat");
        levelSize = level.length();
        levelModified = level.lastModified();
    }

    public static List<WorkspaceWorldTarget> list(File game) throws IOException {
        List<WorkspaceWorldTarget> result = new ArrayList<>();
        File saves = WorkspaceImport.directory(game.getCanonicalFile(), SearchFilters.TYPE_WORLD);
        if (!saves.equals(saves.getCanonicalFile())) return result;
        File[] children = saves.listFiles(file -> file.isDirectory() && !file.getName().startsWith("."));
        if (children == null) return result;
        for (File child : children) {
            WorkspaceWorldTarget target = new WorkspaceWorldTarget(child);
            try {
                target.datapacks(game);
                result.add(target);
            } catch (IOException ignored) {
                // Incomplete saves and links outside the instance are not destinations.
            }
        }
        return result;
    }

    public String label(String displayName) {
        String folder = world.getName();
        if (displayName == null || displayName.trim().isEmpty() || folder.equals(displayName)) return folder;
        return displayName + " · " + folder;
    }

    File datapacks(File game) throws IOException {
        File saves = WorkspaceImport.directory(game.getCanonicalFile(), SearchFilters.TYPE_WORLD);
        File level = new File(world, "level.dat");
        File packs = WorkspaceImport.directory(world, SearchFilters.TYPE_DATAPACK);
        if (!saves.equals(world.getParentFile()) || !saves.equals(saves.getCanonicalFile())
                || !world.equals(world.getCanonicalFile()) || !world.isDirectory()
                || !level.equals(level.getCanonicalFile()) || !level.isFile()
                || level.length() != levelSize || level.lastModified() != levelModified
                || !packs.equals(packs.getCanonicalFile()) || (packs.exists() && !packs.isDirectory())) {
            throw new Unavailable();
        }
        return packs;
    }
}
