package net.kdt.pojavlaunch.modloaders.modpacks.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Only an exact file match identifies a project. No filename or title searches. */
public final class WorkspaceModUpdates {
    static final long FILE_LIMIT = 256L << 20;
    private static final int PAGE = 20;
    private static final int MAX_MODS = 400;
    private static final String MODRINTH = "https://api.modrinth.com/v2/version_files";
    private static final String CURSEFORGE = "https://api.curseforge.com/v1/fingerprints/432";

    public static final class Update {
        public final File original;
        public final String from, to, provider;
        public final String filename;
        public final long size;
        final String project, before, url, hash;

        Update(File original, String before, String project, String from, String to,
               String filename, String url, String hash, long size) {
            this.original = original;
            this.before = before;
            this.project = project;
            this.from = from;
            this.to = to;
            this.filename = filename;
            this.url = url;
            this.hash = hash;
            this.size = size;
            provider = project.startsWith("mr:") ? "Modrinth" : "CurseForge";
        }
    }

    public static final class Report {
        public final List<Update> updates = new ArrayList<>();
        public int skipped;
        public boolean partial;
    }

    public final String minecraft, loader;
    private final String key;
    private final Set<String> seen = new HashSet<>();
    private final Set<String> duplicates = new HashSet<>();

    public WorkspaceModUpdates(String minecraft, String loader, String key) {
        this.minecraft = minecraft;
        this.loader = loader.toLowerCase(Locale.ROOT);
        this.key = key;
        if (!minecraft.matches("(?:1|2[6-9])\\.\\d+(?:\\.\\d+)?")
                || !this.loader.matches("fabric|quilt|forge|neoforge")) throw new IllegalArgumentException();
    }

    public Report check(File directory) throws IOException {
        seen.clear();
        duplicates.clear();
        Report result = new Report();
        File[] files = directory.listFiles(f -> f.isFile() && !f.getName().startsWith(".")
                && f.getName().toLowerCase(Locale.ROOT).endsWith(".jar"));
        if (files == null || !directory.getCanonicalFile().equals(directory.getAbsoluteFile())) {
            throw new IOException("Invalid mods directory");
        }
        Arrays.sort(files);
        Map<String, File> mods = new HashMap<>();
        long remaining = 4L << 30;
        Set<String> repeated = new HashSet<>();
        for (File file : files) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            if (mods.size() >= MAX_MODS || file.length() > FILE_LIMIT || file.length() > remaining
                    || !file.getCanonicalFile().equals(file.getAbsoluteFile())) {
                result.skipped++;
                continue;
            }
            remaining -= file.length();
            String hash = digest(file, "SHA-512");
            if (mods.put(hash, file) != null) {
                repeated.add(hash);
                result.skipped++;
            }
        }
        List<String> hashes = new ArrayList<>(mods.keySet());
        List<String> missing = new ArrayList<>();
        int checked = 0;
        for (int i = 0; i < hashes.size(); i += PAGE) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            List<String> page = hashes.subList(i, Math.min(i + PAGE, hashes.size()));
            JsonObject query = new JsonObject();
            query.addProperty("algorithm", "sha512");
            JsonArray values = new JsonArray();
            for (String hash : page) values.add(hash);
            query.add("hashes", values);
            try {
                JsonObject current = post(MODRINTH, query);
                JsonArray known = new JsonArray();
                for (String hash : page) {
                    if (current.has(hash)) known.add(hash);
                    else missing.add(hash);
                }
                if (known.size() == 0) continue;
                query.add("hashes", known);
                query.add("loaders", single(loader));
                query.add("game_versions", single(minecraft));
                query.add("version_types", single("release"));
                JsonObject latest = post(MODRINTH + "/update", query);
                for (String hash : page) {
                    if (!current.has(hash)) continue;
                    JsonObject old = current.getAsJsonObject(hash);
                    if (!hash.equals(primary(old).getAsJsonObject("hashes").get("sha512").getAsString())) continue;
                    record("mr:" + str(old, "project_id"), repeated.contains(hash));
                    if (!compatible(old)) continue;
                    checked++;
                    if (!latest.has(hash)) continue;
                    Update update = modrinth(mods.get(hash), hash, old, latest.getAsJsonObject(hash));
                    if (update != null) result.updates.add(update);
                }
            } catch (IOException | RuntimeException e) {
                result.partial = true;
                break;
            }
        }
        if (key != null && !key.trim().isEmpty()) {
            for (int i = 0; i < missing.size(); i += PAGE) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                try {
                    checked += curseforge(missing.subList(i, Math.min(i + PAGE, missing.size())), mods, repeated, result);
                } catch (IOException | RuntimeException e) {
                    result.partial = true;
                    break;
                }
            }
        }
        result.skipped += mods.size() - checked;
        int candidates = result.updates.size();
        result.updates.removeIf(update -> duplicates.contains(update.project));
        result.skipped += candidates - result.updates.size();
        result.updates.sort((a, b) -> a.original.compareTo(b.original));
        return result;
    }

    private void record(String project, boolean repeated) {
        if (!seen.add(project) || repeated) duplicates.add(project);
    }

    private boolean compatible(JsonObject version) {
        return contains(version, "loaders", loader) && contains(version, "game_versions", minecraft);
    }

    private static JsonObject primary(JsonObject version) {
        for (JsonElement element : version.getAsJsonArray("files")) {
            JsonObject file = element.getAsJsonObject();
            if (file.get("primary").getAsBoolean()) return file;
        }
        throw new IllegalArgumentException("No primary file");
    }

    Update modrinth(File file, String hash, JsonObject old, JsonObject next) {
        String project = str(old, "project_id");
        if (project.isEmpty() || !project.equals(str(next, "project_id"))
                || !compatible(old) || !compatible(next) || !"release".equals(str(next, "version_type"))
                || !"listed".equals(str(next, "status")) || str(old, "id").equals(str(next, "id"))
                || !newer(old, next, "date_published")) return null;
        JsonObject download = primary(next);
        String target = str(download.getAsJsonObject("hashes"), "sha512");
        if (hash.equals(target) || !target.matches("[a-f0-9]{128}")) return null;
        return new Update(file, hash, "mr:" + project, str(old, "version_number"), str(next, "version_number"),
                str(download, "filename"), str(download, "url"), target, download.get("size").getAsLong());
    }

    private int curseforge(List<String> hashes, Map<String, File> files, Set<String> repeated, Report report)
            throws IOException {
        JsonArray values = new JsonArray();
        Map<String, String> local = new HashMap<>();
        for (String hash : hashes) {
            File file = files.get(hash);
            values.add(fingerprint(file));
            local.put(digest(file, "SHA-1"), hash);
        }
        JsonObject request = new JsonObject();
        request.add("fingerprints", values);
        JsonObject data = post(CURSEFORGE, request).getAsJsonObject("data");
        int checked = 0;
        for (JsonElement element : data.getAsJsonArray("exactMatches")) {
            JsonObject match = element.getAsJsonObject();
            JsonObject old = match.getAsJsonObject("file");
            String hash = local.remove(sha1(old));
            if (hash == null || !curseCompatible(old)) continue;
            String project = "cf:" + str(old, "modId");
            record(project, repeated.contains(hash));
            checked++;
            JsonObject best = null;
            for (JsonElement item : match.getAsJsonArray("latestFiles")) {
                JsonObject next = item.getAsJsonObject();
                if (curseCompatible(next) && str(old, "modId").equals(str(next, "modId"))
                        && !str(old, "id").equals(str(next, "id")) && "1".equals(str(next, "releaseType"))
                        && next.get("isAvailable").getAsBoolean() && !str(next, "downloadUrl").isEmpty()
                        && !sha1(next).isEmpty() && !sha1(next).equals(sha1(old))
                        && newer(best == null ? old : best, next, "fileDate")) best = next;
            }
            if (best != null) report.updates.add(new Update(files.get(hash), hash, project, str(old, "displayName"),
                    str(best, "displayName"), str(best, "fileName"), str(best, "downloadUrl"), sha1(best),
                    best.get("fileLength").getAsLong()));
        }
        return checked;
    }

    private boolean curseCompatible(JsonObject file) {
        return "432".equals(str(file, "gameId")) && !str(file, "modId").isEmpty()
                && contains(file, "gameVersions", loader) && contains(file, "gameVersions", minecraft);
    }

    static String sha1(JsonObject file) {
        for (JsonElement element : file.getAsJsonArray("hashes")) {
            JsonObject hash = element.getAsJsonObject();
            String value = str(hash, "value").toLowerCase(Locale.ROOT);
            if ("1".equals(str(hash, "algo")) && value.matches("[a-f0-9]{40}")) return value;
        }
        return "";
    }

    private static String str(JsonObject object, String field) {
        JsonElement element = object.get(field);
        return element == null || element.isJsonNull() ? "" : element.getAsString();
    }

    static boolean contains(JsonObject object, String field, String value) {
        for (JsonElement entry : object.getAsJsonArray(field)) {
            if (value.equalsIgnoreCase(entry.getAsString())) return true;
        }
        return false;
    }

    private static boolean newer(JsonObject old, JsonObject next, String field) {
        return Instant.parse(str(next, field)).isAfter(Instant.parse(str(old, field)));
    }

    private static JsonArray single(String value) {
        JsonArray array = new JsonArray();
        array.add(value);
        return array;
    }

    static HttpURLConnection connect(URL url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(20000);
        connection.setRequestProperty("User-Agent", "BattlyMobile/Workspace (https://battlylauncher.com)");
        return connection;
    }

    private JsonObject post(String endpoint, JsonObject request) throws IOException {
        return post(endpoint, request, CURSEFORGE.equals(endpoint) ? key : null);
    }

    static JsonArray curseFiles(JsonArray ids, String key) throws IOException {
        JsonObject request = new JsonObject();
        request.add("fileIds", ids);
        return post("https://api.curseforge.com/v1/mods/files", request, key).getAsJsonArray("data");
    }

    private static JsonObject post(String endpoint, JsonObject request, String apiKey) throws IOException {
        HttpURLConnection connection = connect(new URL(endpoint));
        try {
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            if (apiKey != null) connection.setRequestProperty("x-api-key", apiKey);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(request.toString().getBytes(StandardCharsets.UTF_8));
            }
            if (connection.getResponseCode() != 200) throw new IOException("Lookup failed");
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                while ((n = input.read(buffer)) != -1) {
                    if (bytes.size() + n > 4 << 20) throw new IOException("Response too large");
                    bytes.write(buffer, 0, n);
                }
                return JsonParser.parseString(bytes.toString("UTF-8")).getAsJsonObject();
            }
        } finally {
            connection.disconnect();
        }
    }

    static String digest(File file, String algorithm) throws IOException {
        try (InputStream input = new FileInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance(algorithm);
            byte[] buffer = new byte[65536];
            int n;
            long total = 0;
            while ((n = input.read(buffer)) != -1) {
                if ((total += n) > FILE_LIMIT) throw new IOException("Mod too large");
                digest.update(buffer, 0, n);
            }
            StringBuilder output = new StringBuilder();
            for (byte b : digest.digest()) output.append(Integer.toHexString((b & 255) | 256).substring(1));
            return output.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    // CurseForge MurmurHash2, seed 1. Count filtered bytes first to avoid holding JARs in memory.
    public static long fingerprint(File file) throws IOException {
        int length = 0, h = 0, word = 0, shift = 0;
        int m = 0x5bd1e995;
        byte[] buffer = new byte[65536];
        for (int pass = 0; pass < 2; pass++) {
            h = 1 ^ length;
            try (InputStream input = new FileInputStream(file)) {
                int n;
                long total = 0;
                while ((n = input.read(buffer)) != -1) {
                    if ((total += n) > FILE_LIMIT) throw new IOException("Mod too large");
                    for (int i = 0; i < n; i++) {
                        int b = buffer[i] & 255;
                        if (b == 9 || b == 10 || b == 13 || b == 32) continue;
                        if (pass == 0) {
                            length++;
                            continue;
                        }
                        word |= b << shift;
                        shift += 8;
                        if (shift == 32) {
                            word *= m;
                            h = h * m ^ (word ^ (word >>> 24)) * m;
                            shift = word = 0;
                        }
                    }
                }
            }
        }
        if (shift != 0) h = (h ^ word) * m;
        h = (h ^ (h >>> 13)) * m;
        return (h ^ (h >>> 15)) & 0xffffffffL;
    }
}
