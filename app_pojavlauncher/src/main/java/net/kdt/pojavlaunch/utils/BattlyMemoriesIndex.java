package net.kdt.pojavlaunch.utils;

import net.kdt.pojavlaunch.value.launcherprofiles.InstanceDirectoryPolicy;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Read-only snapshot. Profile paths and imported instance contents are not trusted. */
final class BattlyMemoriesIndex {
    private static final Pattern NAME = Pattern.compile(
            "(\\d{4}-\\d{2}-\\d{2}_\\d{2}\\.\\d{2}\\.\\d{2})(?:_\\d+)?\\.png");
    private static final DateTimeFormatter DATE = DateTimeFormatter
            .ofPattern("uuuu-MM-dd_HH.mm.ss", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    private static final long PNG = 0x89504E470D0A1A0AL;

    private BattlyMemoriesIndex() {}

    static final class Shot {
        final File file;
        final String instance;
        final LocalDateTime date;
        final String world;
        private final long size;
        private final long modified;

        Shot(File file, String instance, LocalDateTime date, String world) {
            this.file = file;
            this.instance = instance;
            this.date = date;
            this.world = world;
            size = file.length();
            modified = file.lastModified();
        }

        boolean sameGroup(Shot other) {
            return file.getParentFile().equals(other.file.getParentFile())
                    && date.toLocalDate().equals(other.date.toLocalDate()) && world.equals(other.world);
        }

        FileInputStream open() throws IOException {
            if (!safeFile(file) || size != file.length() || modified != file.lastModified()) {
                throw new IOException("Screenshot changed");
            }
            return new FileInputStream(file);
        }
    }

    static List<Shot> scan(File home, File privateFiles, File vanilla, Map<File, String> instances) {
        List<Shot> result = new ArrayList<>();
        Set<File> visited = new HashSet<>();
        for (Map.Entry<File, String> entry : instances.entrySet()) {
            if (Thread.currentThread().isInterrupted()) break;
            File game = InstanceDirectoryPolicy.withoutCurrentDirectory(entry.getKey());
            File directory = new File(game, "screenshots");
            try {
                if (!game.equals(vanilla) && !new File(home, "custom_instances").equals(game.getParentFile())
                        && !new File(privateFiles, "horizon").equals(game.getParentFile())) continue;
                if (!directPath(directory) || !visited.add(directory)) continue;
                File[] files = directory.listFiles();
                if (files == null) continue;
                for (File file : files) {
                    if (Thread.currentThread().isInterrupted()) return result;
                    Matcher name = NAME.matcher(file.getName());
                    if (!name.matches()) continue;
                    try {
                        LocalDateTime date = LocalDateTime.parse(name.group(1), DATE);
                        if (!safeFile(file)) continue;
                        try (DataInputStream in = new DataInputStream(
                                new BufferedInputStream(new FileInputStream(file), 1024))) {
                            if (in.readLong() != PNG || in.readInt() != 13 || in.readInt() != 0x49484452) continue;
                            int width = in.readInt(), height = in.readInt();
                            if (width <= 0 || height <= 0 || width > 16384 || height > 16384
                                    || (long) width * height > 64000000L) continue;
                            in.readFully(new byte[9]); // Remaining IHDR fields and CRC.
                            result.add(new Shot(file, entry.getValue(), date, world(in)));
                        }
                    } catch (IOException | SecurityException | DateTimeParseException ignored) {
                        // Ignore a partial capture or a file removed during discovery.
                    }
                }
            } catch (IOException | SecurityException ignored) {
                // One unavailable instance should not hide the rest.
            }
        }
        result.sort(Comparator.comparing((Shot s) -> s.instance, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(s -> s.file.getParent())
                .thenComparing(s -> s.date.toLocalDate(), Comparator.reverseOrder())
                .thenComparing(s -> s.world)
                .thenComparing(s -> s.date, Comparator.reverseOrder())
                .thenComparing(s -> s.file.getName()));
        return result;
    }

    private static boolean safeFile(File file) throws IOException {
        return directPath(file) && file.isFile()
                && file.length() > 45 && file.length() <= 96L * 1024 * 1024;
    }

    @SuppressWarnings("NewApi") // Only host-side Windows tests reach the java.nio.file branch.
    private static boolean directPath(File file) throws IOException {
        if (!file.equals(file.getCanonicalFile())) return false;
        // Windows canonical paths retain links. Android resolves them, including before API 26.
        if (File.separatorChar == '\\') {
            for (File part = file; part != null; part = part.getParentFile()) {
                if (Files.isSymbolicLink(part.toPath())) return false;
            }
        }
        return true;
    }

    // Only explicit PNG text fields before image data. Never infer a world from saves or play time.
    private static String world(DataInputStream in) throws IOException {
        int remaining = 16384;
        while (remaining >= 12) {
            int length = in.readInt();
            int type = in.readInt();
            if (type == 0x49444154 || type == 0x49454E44 || length < 0 || length > remaining - 12) break;
            remaining -= length + 12;
            if (type == 0x74455874 && length <= 512) { // tEXt
                byte[] data = new byte[length];
                in.readFully(data);
                String text = new String(data, StandardCharsets.ISO_8859_1);
                int split = text.indexOf(0);
                if (split > 0) {
                    String key = text.substring(0, split);
                    String value = text.substring(split + 1).trim();
                    if (("World".equalsIgnoreCase(key) || "WorldName".equalsIgnoreCase(key)
                            || "LevelName".equalsIgnoreCase(key)) && !value.isEmpty()
                            && value.length() <= 80 && !value.matches("(?s).*\\p{Cntrl}.*")) return value;
                }
            } else if (in.skipBytes(length) != length) break;
            in.readInt(); // CRC
        }
        return "";
    }
}
