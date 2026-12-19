package net.kdt.pojavlaunch.modloaders.modpacks.api;

import net.kdt.pojavlaunch.modloaders.modpacks.api.WorkspaceModUpdates.Update;
import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchFilters;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipFile;

import static net.kdt.pojavlaunch.modloaders.modpacks.api.WorkspaceModUpdates.FILE_LIMIT;
import static net.kdt.pojavlaunch.modloaders.modpacks.api.WorkspaceModUpdates.digest;

/** Stage the entire selection on the instance volume before taking the restore point. */
public final class WorkspaceModBatch {
    public interface Backup {
        void capture(File game, List<File> paths) throws IOException;
    }

    interface Fetch {
        void download(Update update, File destination) throws IOException;
    }

    private WorkspaceModBatch() {}

    public static void apply(File game, String loader, List<Update> updates, Backup backup) throws IOException {
        apply(game, loader, updates, backup, WorkspaceModBatch::download);
    }

    static synchronized void apply(File game, String loader, List<Update> updates, Backup backup, Fetch fetch)
            throws IOException {
        if (updates.isEmpty() || updates.size() > 400) throw new IOException("Invalid selection");
        File root = game.getCanonicalFile();
        File mods = new File(root, "mods");
        if (!mods.equals(mods.getCanonicalFile()) || !mods.isDirectory()) throw new IOException("Invalid directory");
        List<File> paths = new ArrayList<>();
        Set<String> names = new HashSet<>();
        long total = 0;
        for (Update update : updates) {
            if (!mods.equals(update.original.getParentFile()) || !safeName(update.filename)
                    || update.size <= 0 || update.size > FILE_LIMIT || (total += update.size) > 1024L << 20
                    || !names.add(update.filename.toLowerCase(Locale.ROOT)) || paths.contains(update.original)) {
                throw new IOException("Invalid mod batch");
            }
            File target = new File(mods, update.filename);
            paths.add(update.original);
            if (!target.equals(update.original)) paths.add(target);
            verifyPaths(update, target);
        }
        File temp = new File(root, ".mod-update-" + UUID.randomUUID());
        if (!temp.mkdir()) throw new IOException("Cannot stage updates");
        List<File> staged = new ArrayList<>();
        List<File> previous = new ArrayList<>();
        boolean success = false;
        int installed = 0;
        try {
            for (Update update : updates) {
                File file = new File(temp, staged.size() + ".part");
                staged.add(file);
                fetch.download(update, file);
                if (file.length() != update.size || !hashMatches(file, update)) throw new IOException("Invalid download");
                WorkspaceArchive.validate(file, SearchFilters.TYPE_MOD);
                verifyLoader(file, loader);
            }
            for (Update update : updates) verifyOriginal(update, mods);
            backup.capture(root, paths);
            for (int i = 0; i < updates.size(); i++) {
                Update update = updates.get(i);
                verifyOriginal(update, mods);
                File saved = new File(temp, i + ".old");
                move(update.original, saved);
                previous.add(saved);
                move(staged.get(i), new File(mods, update.filename));
                installed++;
            }
            success = true;
        } finally {
            // Never delete an original on rollback failure. The restore point also covers new names.
            boolean restored = true;
            for (int i = previous.size() - 1; i >= 0; i--) {
                File saved = previous.get(i);
                if (success) {
                    saved.delete();
                    continue;
                }
                Update update = updates.get(i);
                try {
                    File target = new File(mods, update.filename);
                    if (i < installed) {
                        if (!hashMatches(target, update)) throw new IOException("Target changed");
                        move(target, staged.get(i));
                    }
                    move(saved, update.original);
                } catch (IOException | RuntimeException e) {
                    restored = false;
                }
            }
            for (File file : staged) file.delete();
            temp.delete();
            if (!restored) throw new RestoreRequired();
        }
    }

    public static final class RestoreRequired extends IOException {}

    private static boolean safeName(String name) {
        return name.length() <= 240 && !name.startsWith(".") && name.toLowerCase(Locale.ROOT).endsWith(".jar")
                && !name.matches(".*[\\\\/:*?\"<>|\\p{Cntrl}].*") && !name.contains("\n") && !name.contains("\r");
    }

    private static void verifyPaths(Update update, File target) throws IOException {
        if (!update.original.isFile() || !update.original.equals(update.original.getCanonicalFile())
                || !target.equals(target.getCanonicalFile()) || !target.equals(update.original) && target.exists()) {
            throw new IOException("File conflict");
        }
    }

    private static void verifyOriginal(Update update, File mods) throws IOException {
        verifyPaths(update, new File(mods, update.filename));
        if (!update.before.equals(digest(update.original, "SHA-512"))) throw new IOException("Mod changed");
    }

    private static boolean hashMatches(File file, Update update) throws IOException {
        return update.hash.equals(digest(file, update.project.startsWith("mr:") ? "SHA-512" : "SHA-1"));
    }

    private static void move(File from, File to) throws IOException {
        if (to.exists() || !from.renameTo(to)) throw new IOException("Cannot move mod");
    }

    private static void verifyLoader(File file, String loader) throws IOException {
        try (ZipFile zip = new ZipFile(file)) {
            boolean fabric = zip.getEntry("fabric.mod.json") != null;
            boolean forge = zip.getEntry("META-INF/mods.toml") != null;
            switch (loader) {
                case "fabric": if (fabric) return; break;
                case "quilt": if (fabric || zip.getEntry("quilt.mod.json") != null) return; break;
                case "forge": if (forge || zip.getEntry("mcmod.info") != null) return; break;
                case "neoforge": if (forge || zip.getEntry("META-INF/neoforge.mods.toml") != null) return; break;
            }
            throw new IOException("Missing loader metadata");
        }
    }

    private static void download(Update update, File destination) throws IOException {
        URL url = new URL(update.url);
        String host = url.getHost().toLowerCase(Locale.ROOT);
        boolean allowed = update.project.startsWith("mr:") ? host.equals("cdn.modrinth.com")
                : host.endsWith(".forgecdn.net");
        if (!allowed || !"https".equals(url.getProtocol()) || url.getUserInfo() != null
                || url.getPort() != -1) throw new IOException("Unexpected download location");
        HttpURLConnection connection = WorkspaceModUpdates.connect(url);
        try {
            if (connection.getResponseCode() != 200) throw new IOException("Download failed");
            try (InputStream input = connection.getInputStream();
                 FileOutputStream output = new FileOutputStream(destination)) {
                byte[] buffer = new byte[65536];
                int n;
                long total = 0;
                while ((n = input.read(buffer)) != -1) {
                    if ((total += n) > update.size) throw new IOException("Invalid size");
                    output.write(buffer, 0, n);
                }
                output.getFD().sync();
            }
        } finally {
            connection.disconnect();
        }
    }
}
