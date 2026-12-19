package net.kdt.pojavlaunch.modloaders.modpacks.api;

import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchFilters;
import net.kdt.pojavlaunch.utils.LibraryContentRules;
import net.kdt.pojavlaunch.utils.RestorePoints;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** One document selection, pinned to the original instance and Workspace section. */
public final class WorkspaceImport {
    private final File game;
    private final File directory;
    private final WorkspaceWorldTarget worldTarget;
    private final int type;
    private final Set<String> names = new HashSet<>();

    public static File directory(File game, int type) {
        switch (type) {
            case SearchFilters.TYPE_MOD: return new File(game, "mods");
            case SearchFilters.TYPE_RESOURCEPACK: return new File(game, "resourcepacks");
            case SearchFilters.TYPE_SHADER: return new File(game, "shaderpacks");
            case SearchFilters.TYPE_DATAPACK: return new File(game, "datapacks");
            case SearchFilters.TYPE_WORLD: return new File(game, "saves");
            default: throw new IllegalArgumentException("Unsupported Workspace section");
        }
    }

    public WorkspaceImport(File game, int type) throws IOException {
        this(game, type, null);
    }

    public WorkspaceImport(File game, int type, WorkspaceWorldTarget worldTarget) throws IOException {
        if (worldTarget != null && type != SearchFilters.TYPE_DATAPACK) {
            throw new IllegalArgumentException("Only datapacks can target a save");
        }
        this.game = game;
        this.type = type;
        this.worldTarget = worldTarget;
        directory = worldTarget == null ? directory(game.getCanonicalFile(), type) : worldTarget.datapacks(game);
        checkPath(directory);
    }

    private void checkDestination() throws IOException {
        if (worldTarget != null) worldTarget.datapacks(game);
        checkPath(directory);
    }

    private static void checkPath(File path) throws IOException {
        if (!path.equals(path.getCanonicalFile())) throw new IOException("Unexpected import path");
    }

    public Item plan(String displayName) throws IOException {
        String name = LibraryContentRules.sanitizeImportedModName(displayName)
                .replaceAll("[:*?\"<>|\\p{Cf}]", "_");
        boolean mod = type == SearchFilters.TYPE_MOD;
        String suffix = mod ? ".jar" : ".zip";
        if (name.startsWith(".") || (mod ? !LibraryContentRules.isSupportedModFile(name)
                : !name.toLowerCase(Locale.ROOT).endsWith(suffix))) {
            throw new IOException("Unsupported document name");
        }
        String stem = name.substring(0, name.length() - suffix.length()).trim();
        if (stem.isEmpty() || stem.startsWith(".")) throw new IOException("Missing document name");
        boolean world = type == SearchFilters.TYPE_WORLD;
        File target = new File(directory, world ? stem : stem + suffix);
        if (!world) {
            checkPath(target);
            if (target.exists() && !target.isFile()) throw new IOException("Not a regular file");
            if (!names.add(target.getName().toLowerCase(Locale.ROOT))) {
                throw new IOException("Duplicate document name");
            }
        }
        return new Item(target, !world && target.isFile());
    }

    public final class Item {
        private final File target;
        private final long length;
        private final long modified;
        public final boolean replacement;

        private Item(File target, boolean replacement) {
            this.target = target;
            this.replacement = replacement;
            length = replacement ? target.length() : 0;
            modified = replacement ? target.lastModified() : 0;
        }

        public String name() {
            return target.getName();
        }

        public File install(InputStream input, boolean allowReplacement) throws IOException {
            if (input == null || (replacement && !allowReplacement)) {
                throw new IOException("Missing document or replacement approval");
            }
            checkDestination();
            if (worldTarget == null && !directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
                throw new IOException("Cannot create Workspace directory");
            }
            // Validate outside the save. An invalid document must not even create datapacks/.
            File staging = worldTarget == null ? directory : worldTarget.world.getParentFile();
            checkPath(staging);
            File staged = File.createTempFile(".battly-import-", ".tmp", staging);
            try {
                try (FileOutputStream output = new FileOutputStream(staged)) {
                    WorkspaceArchive.copy(input, output);
                    output.getFD().sync();
                }
                WorkspaceArchive.validate(staged, type);
                checkDestination();
                if (type == SearchFilters.TYPE_WORLD) {
                    // Same bounded extraction and unique save names as downloaded worlds.
                    return WorldArchiveInstaller.install(staged, directory, name());
                }
                commit(staged);
                return target;
            } finally {
                staged.delete();
            }
        }

        private void commit(File staged) throws IOException {
            synchronized (RestorePoints.class) {
                if (worldTarget != null) {
                    checkDestination();
                    // Never recreate a world that disappeared while the picker was open.
                    if (!directory.isDirectory() && !directory.mkdir() && !directory.isDirectory()) {
                        throw new IOException("Cannot create save datapacks directory");
                    }
                    checkDestination();
                }
                checkPath(target);
                if (replacement) {
                    if (!target.isFile() || length != target.length() || modified != target.lastModified()) {
                        throw new IOException("File changed after selection");
                    }
                } else if (target.exists()) {
                    throw new IOException("File appeared after selection");
                }
                if (worldTarget == null) {
                    RestorePoints.captureInstall(game, target, staged);
                }
                if (!replacement && !target.createNewFile()) {
                    throw new IOException("File appeared after selection");
                }

                // Android renames atomically over the approved file or our exclusive reservation.
                if (staged.renameTo(target)) return;
                if (!replacement) {
                    if (!target.isFile() || target.length() != 0 || !target.delete()
                            || target.exists() || !staged.renameTo(target)) {
                        throw new IOException("Cannot install document");
                    }
                    return;
                }
                // Some filesystems reject rename over an existing entry. Keep the original
                // in a unique sibling until the new file is in place, even if rollback fails.
                File backup = new File(directory, staged.getName() + ".bak");
                if (backup.exists() || !target.renameTo(backup)) {
                    throw new IOException("Cannot back up import destination");
                }
                if (target.exists() || !staged.renameTo(target)) {
                    if (!target.exists() && !backup.renameTo(target)) {
                        throw new IOException("Original file retained at " + backup);
                    }
                    throw new IOException("Cannot replace import destination");
                }
                backup.delete();
            }
        }
    }
}
