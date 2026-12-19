package net.kdt.pojavlaunch.utils;

import net.kdt.pojavlaunch.PojavApplication;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.DigestInputStream;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Per-game, opt-in history. Call on a worker before changing any of the named files. */
public final class RestorePoints {
    public static final int MAX_POINTS = 15;
    public static final int MAX_FILES = 64;
    public static final int POINT_MIB = 128;
    public static final int HISTORY_MIB = 512;
    private static final long LIMIT = POINT_MIB * 1024L * 1024;
    private static final int MAGIC = 0x42525001;
    private static final String PATTERN = "[0-9]{13}-[0-9a-f]{64}\\.brp";
    private static final Pattern SENSITIVE = Pattern.compile(
            "password|passwd|secret|token|credential|api[_ -]?key|private[_ -]?key|session[_ -]?id|authorization|bearer |webhook",
            Pattern.CASE_INSENSITIVE);

    private RestorePoints() {}

    // Keep history out of instance exports, duplicates and imported modpacks.
    private static File store(File game) throws IOException {
        android.content.Context app = PojavApplication.getAppContext();
        File parent = app == null ? game : app.getNoBackupFilesDir(); // JVM tests have no Application.
        String id = hex(sha().digest(game.getCanonicalPath().getBytes(StandardCharsets.UTF_8)));
        return new File(parent, ".battly-restore/" + id);
    }

    public static synchronized boolean isEnabled(File game) throws IOException {
        return new File(store(game), "enabled").isFile();
    }

    public static synchronized void setEnabled(File game, boolean enabled) throws IOException {
        File dir = store(game);
        File flag = new File(dir, "enabled");
        if (enabled) {
            mkdir(dir);
            if (!flag.isFile() && !flag.createNewFile()) throw new IOException("Cannot enable history");
        } else if (flag.isFile() && !flag.delete()) {
            throw new IOException("Cannot pause history");
        }
    }

    public static synchronized void capture(File gameDir, List<File> files, String label) throws IOException {
        if (!isEnabled(gameDir) || files.isEmpty()) return;
        File game = gameDir.getCanonicalFile();
        List<Entry> entries = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String prefix = game.getPath() + File.separator;
        for (File file : files) {
            String path = net.kdt.pojavlaunch.value.launcherprofiles.InstanceDirectoryPolicy
                    .withoutCurrentDirectory(file).getAbsolutePath();
            if (!path.startsWith(prefix)) throw new IOException("Not an instance file");
            String name = path.substring(prefix.length()).replace(File.separatorChar, '/');
            if (!seen.add(name)) continue;
            if (entries.size() >= MAX_FILES) throw new IOException("Too many files for a restore point");
            entries.add(current(game, name));
        }
        save(game, entries, label, null);
        prune(store(game));
    }

    public static synchronized void captureInstall(File game, File target, File staged) throws IOException {
        if (!isEnabled(game)) return;
        if (!staged.isFile() || staged.length() > LIMIT) throw new IOException("Cannot back up installed file");
        capture(game, Collections.singletonList(target), "Workspace: " + target.getName());
    }

    public static final class Point {
        public final String label;
        public final long created;
        public final long bytes;
        private final File archive;
        private final List<Entry> entries;

        private Point(File archive, String label, List<Entry> entries, long bytes) {
            this.archive = archive;
            this.label = label;
            this.entries = entries;
            this.bytes = bytes;
            created = Long.parseLong(archive.getName().substring(0, 13));
        }

        public int count() { return entries.size(); }
    }

    private static final class Entry {
        final String path;
        final long size; // -1 records absence, distinct from an empty file.

        Entry(String path, long size) {
            this.path = path;
            this.size = size;
        }
    }

    public static final class Preview {
        public final List<String> recover = new ArrayList<>();
        public final List<String> remove = new ArrayList<>();
        private final Point point;
        private final List<Entry> before = new ArrayList<>();
        private final List<String> hashes = new ArrayList<>();

        private Preview(Point point) { this.point = point; }
    }

    private static List<File> archives(File dir) throws IOException {
        if (!dir.exists()) return Collections.emptyList();
        File[] files = dir.listFiles(f -> f.getName().matches(PATTERN) && f.isFile());
        if (files == null) throw new IOException("Cannot read history");
        Arrays.sort(files, (a, b) -> b.getName().compareTo(a.getName()));
        return Arrays.asList(files);
    }

    private static void prune(File dir) throws IOException {
        long total = 0;
        int count = 0;
        for (File file : archives(dir)) {
            total += file.length();
            if (++count > MAX_POINTS || total > HISTORY_MIB * 1024L * 1024) {
                if (!file.delete()) throw new IOException("Cannot rotate history");
            }
        }
    }

    public static synchronized List<Point> list(File game) throws IOException {
        List<Point> points = new ArrayList<>();
        for (File file : archives(store(game))) {
            if (points.size() == MAX_POINTS) break;
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
                points.add(header(file, in));
            } catch (IOException damaged) {
                // An unreadable point must not hide the rest of the history.
            }
        }
        return points;
    }

    private static Point header(File file, DataInputStream in) throws IOException {
        if (file.length() > LIMIT + 128 * 1024 || in.readInt() != MAGIC) throw new IOException("Invalid history");
        String label = in.readUTF();
        int count = in.readInt();
        if (label.length() > 120 || count < 1 || count > MAX_FILES) throw new IOException("Invalid header");
        List<Entry> entries = new ArrayList<>();
        Set<String> names = new HashSet<>();
        long total = 0;
        for (int i = 0; i < count; i++) {
            String name = in.readUTF();
            long size = in.readLong();
            if (!allowed(name) || !names.add(name.toLowerCase(Locale.ROOT))
                    || size < -1 || size > LIMIT - total) throw new IOException("Invalid restore entry");
            entries.add(new Entry(name, size));
            total += Math.max(0, size);
        }
        return new Point(file, label, entries, total);
    }

    private static boolean allowed(String name) {
        if (name.length() > 512 || name.matches(".*[\\\\:\\p{Cntrl}\\p{Cf}].*")
                || name.contains("\n") || name.contains("\r")) return false;
        String path = name.toLowerCase(Locale.ROOT);
        for (String part : path.split("/", -1)) {
            if (part.isEmpty() || part.startsWith(".") || part.endsWith(".") || part.endsWith(" ")) return false;
        }
        if (path.matches("options(of|shaders)?\\.txt")) return true;
        if (path.matches("mods/[^/]+\\.(jar|disabledmod|jar\\.disabled)")
                || path.matches("resourcepacks/[^/]+\\.zip")
                || path.matches("shaderpacks/[^/]+\\.(zip|disabledshader|zip\\.txt)")
                || path.matches("datapacks/[^/]+\\.(zip|disableddatapack)")) return true;
        return path.matches("config/[^/]+\\.(properties|json5?|toml|cfg|ini|ya?ml)")
                && !path.matches(".*(auth|account|credential|secret|token|password|session|login|key|cookie|oauth|usercache).*");
    }

    private static File target(File game, String name) throws IOException {
        if (!allowed(name)) throw new IOException("Unsupported restore path");
        File file = new File(game, name);
        if (!file.equals(file.getCanonicalFile()) || (file.exists() && !file.isFile())) {
            throw new IOException("Invalid restore target");
        }
        return file;
    }

    private static Entry current(File game, String name) throws IOException {
        File file = target(game, name);
        return new Entry(name, file.isFile() ? file.length() : -1);
    }

    private static void save(File game, List<Entry> entries, String label, List<String> expected) throws IOException {
        long remaining = LIMIT;
        Set<String> names = new HashSet<>();
        for (Entry entry : entries) {
            remaining -= Math.max(0, entry.size);
            if (remaining < 0 || !names.add(entry.path.toLowerCase(Locale.ROOT))) {
                throw new IOException("Restore point too large or ambiguous");
            }
        }
        File dir = store(game);
        File temp = File.createTempFile("capture-", ".tmp", dir);
        MessageDigest digest = sha();
        try {
            try (FileOutputStream stream = new FileOutputStream(temp);
                 DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new DigestOutputStream(stream, digest)))) {
                out.writeInt(MAGIC);
                String title = label == null ? "" : label.replaceAll("[\\p{Cntrl}\\p{Cf}]", " ");
                out.writeUTF(title.substring(0, Math.min(120, title.length())));
                out.writeInt(entries.size());
                for (Entry entry : entries) {
                    out.writeUTF(entry.path);
                    out.writeLong(entry.size);
                }
                for (int i = 0; i < entries.size(); i++) {
                    String hash = fingerprint(game, entries.get(i), out);
                    if (expected != null && !expected.get(i).equals(hash)) throw new IOException("File changed");
                }
                out.flush();
                stream.getFD().sync();
            }
            List<File> previous = archives(dir);
            long time = System.currentTimeMillis();
            if (!previous.isEmpty()) time = Math.max(time, 1 + Long.parseLong(previous.get(0).getName().substring(0, 13)));
            File result = new File(dir, time + "-" + hex(digest.digest()) + ".brp");
            if (!temp.renameTo(result)) throw new IOException("Cannot publish restore point");
        } finally {
            temp.delete();
        }
    }

    private static String fingerprint(File game, Entry entry, OutputStream out) throws IOException {
        File file = target(game, entry.path);
        if (entry.size != (file.isFile() ? file.length() : -1)) throw new IOException("File changed");
        if (entry.size < 0) return "";
        MessageDigest digest = sha();
        try (InputStream in = new DigestInputStream(new FileInputStream(file), digest)) {
            if (entry.path.toLowerCase(Locale.ROOT).startsWith("config/") || !entry.path.contains("/")) {
                copySettings(in, out, entry.size);
            } else {
                copy(in, out, entry.size);
            }
            if (in.read() != -1) throw new IOException("File changed");
        }
        return hex(digest.digest());
    }

    public static synchronized Preview preview(File gameDir, Point point) throws IOException {
        File game = gameDir.getCanonicalFile();
        Preview plan = new Preview(point);
        read(game, point, null);
        long remaining = LIMIT;
        for (Entry entry : point.entries) {
            Entry before = current(game, entry.path);
            remaining -= Math.max(0, before.size);
            if (remaining < 0) throw new IOException("Current files exceed safety copy limit");
            plan.before.add(before);
            plan.hashes.add(fingerprint(game, before, null));
            if (entry.size >= 0) plan.recover.add(entry.path);
            else if (before.size >= 0) plan.remove.add(entry.path);
        }
        return plan;
    }

    /** Only after confirmation. Stage and verify everything before replacing any target. */
    public static synchronized void restore(File gameDir, Preview plan, String backupLabel) throws IOException {
        File game = gameDir.getCanonicalFile();
        List<File> staged = new ArrayList<>();
        try {
            read(game, plan.point, staged);
            save(game, plan.before, backupLabel, plan.hashes);
            for (int i = 0; i < staged.size(); i++) {
                Entry before = plan.before.get(i);
                if (!plan.hashes.get(i).equals(fingerprint(game, before, null))) throw new IOException("File changed");
                File dest = target(game, before.path);
                File replacement = staged.get(i);
                if (replacement != null) {
                    replace(replacement, dest);
                } else if (before.size >= 0 && !dest.delete()) {
                    throw new IOException("Cannot remove installed file");
                }
            }
            prune(store(game));
        } finally {
            for (File temp : staged) if (temp != null) temp.delete();
        }
    }

    private static void replace(File staged, File dest) throws IOException {
        if (staged.renameTo(dest)) return;
        // Some filesystems reject rename over an existing entry. Keep the original until commit.
        File previous = new File(staged.getParentFile(), staged.getName() + ".bak");
        if (!dest.isFile() || previous.exists() || !dest.renameTo(previous)) {
            throw new IOException("Cannot prepare replacement");
        }
        if (dest.exists() || !staged.renameTo(dest)) {
            if (!dest.exists()) previous.renameTo(dest);
            throw new IOException("Cannot restore file");
        }
        previous.delete();
    }

    private static void read(File game, Point point, List<File> staged) throws IOException {
        File archive = point.archive;
        if (!store(game).equals(archive.getParentFile()) || !archive.isFile()) throw new IOException("Missing point");
        MessageDigest digest = sha();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                new DigestInputStream(new FileInputStream(archive), digest)))) {
            Point actual = header(archive, in);
            if (actual.count() != point.count()) throw new IOException("Changed point");
            for (int i = 0; i < actual.count(); i++) {
                Entry entry = actual.entries.get(i);
                Entry original = point.entries.get(i);
                if (!entry.path.equals(original.path) || entry.size != original.size) throw new IOException("Changed point");
                File dest = target(game, entry.path);
                if (staged == null) {
                    copy(in, null, entry.size);
                } else if (entry.size < 0) {
                    staged.add(null);
                } else {
                    mkdir(dest.getParentFile());
                    File temp = File.createTempFile(".battly-restore-", ".tmp", dest.getParentFile());
                    staged.add(temp);
                    try (FileOutputStream out = new FileOutputStream(temp)) {
                        copy(in, out, entry.size);
                        out.getFD().sync();
                    }
                }
            }
            if (in.read() != -1 || !archive.getName().endsWith("-" + hex(digest.digest()) + ".brp")) {
                throw new IOException("Damaged restore point");
            }
        }
    }

    private static void copySettings(InputStream in, OutputStream out, long left) throws IOException {
        byte[] buffer = new byte[16384];
        String tail = "";
        while (left > 0) {
            int n = in.read(buffer, 0, (int) Math.min(left, buffer.length));
            if (n <= 0) throw new IOException("Incomplete settings");
            String text = tail + new String(buffer, 0, n, StandardCharsets.UTF_8);
            if (text.indexOf('\0') >= 0 || SENSITIVE.matcher(text).find()) {
                throw new IOException("Cannot include sensitive settings");
            }
            tail = text.substring(Math.max(0, text.length() - 32));
            if (out != null) out.write(buffer, 0, n);
            left -= n;
        }
    }

    private static void copy(InputStream in, OutputStream out, long left) throws IOException {
        byte[] buffer = new byte[65536];
        while (left > 0) {
            int n = in.read(buffer, 0, (int) Math.min(left, buffer.length));
            if (n <= 0) throw new IOException("Incomplete file");
            if (out != null) out.write(buffer, 0, n);
            left -= n;
        }
    }

    private static void mkdir(File dir) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) throw new IOException("Cannot create directory");
    }

    private static MessageDigest sha() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder text = new StringBuilder();
        for (byte b : bytes) text.append(Integer.toHexString((b & 255) + 256).substring(1));
        return text.toString();
    }
}
