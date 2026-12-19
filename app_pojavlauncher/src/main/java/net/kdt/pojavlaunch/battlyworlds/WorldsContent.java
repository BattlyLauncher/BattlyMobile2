package net.kdt.pojavlaunch.battlyworlds;

import com.google.gson.JsonObject;
import net.kdt.pojavlaunch.modloaders.modpacks.api.WorkspaceModUpdates;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/** A Worlds inventory names exact catalog artifacts, never host paths. All I/O runs off the UI thread. */
final class WorldsContent {
    static final int LIMIT = 240;
    private static final long FILE_LIMIT = 256L << 20, TOTAL_LIMIT = 1L << 30;
    private static final String HEX = "0123456789abcdef";

    static final class Inventory {
        final List<String> names = new ArrayList<>();
        final JSONArray files = new JSONArray();
        JSONObject json() throws Exception {
            return new JSONObject().put("version", 1).put("files", files);
        }
    }

    static Inventory scan(File game) throws Exception {
        Inventory result = new Inventory();
        List<String> enabled = new ArrayList<>();
        File options = new File(game, "options.txt");
        if (options.isFile()) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    new FileInputStream(options), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.startsWith("resourcePacks:")) continue;
                    JSONArray packs = new JSONArray(line.substring("resourcePacks:".length()));
                    for (int i = 0; i < packs.length(); i++) {
                        String id = packs.getString(i);
                        enabled.add(id.startsWith("file/") ? id.substring(5) : id);
                    }
                    break;
                }
            }
        }
        long total = 0;
        Set<String> seen = new HashSet<>();
        for (String folder : new String[]{"mods", "resourcepacks"}) {
            boolean mod = folder.equals("mods");
            File dir = new File(game.getCanonicalFile(), folder);
            if (!dir.exists()) continue;
            if (!dir.getCanonicalFile().equals(dir)) throw new IOException(folder);
            File[] files = dir.listFiles();
            if (files == null) throw new IOException(folder);
            Arrays.sort(files, (a, b) -> {
                int order = mod ? 0 : Integer.compare(enabled.indexOf(a.getName()), enabled.indexOf(b.getName()));
                return order != 0 ? order : a.getName().compareTo(b.getName());
            });
            for (File file : files) {
                String name = file.getName();
                if (name.startsWith(".")) continue;
                if (!mod && file.isDirectory() && enabled.contains(name)) throw new IOException(name);
                if (!file.isFile() || !name.toLowerCase(Locale.ROOT).endsWith(mod ? ".jar" : ".zip")) continue;
                long size = file.length();
                if (!file.getCanonicalFile().equals(file) || size <= 0 || size > FILE_LIMIT
                        || result.names.size() >= LIMIT || (total += size) > TOTAL_LIMIT) throw new IOException(name);
                MessageDigest sha256 = digest("SHA-256"), sha512 = digest("SHA-512"), sha1 = digest("SHA-1");
                try (InputStream input = new FileInputStream(file)) {
                    transfer(input, null, size, sha256, sha512, sha1);
                }
                String hash = hex(sha256);
                if (!seen.add(hash)) throw new IOException(name);
                result.names.add(name);
                result.files.put(new JSONObject().put("kind", mod ? "mod" : "pack")
                        .put("enabled", !mod && enabled.contains(name)).put("size", size)
                        .put("sha256", hash).put("sha512", hex(sha512)).put("sha1", hex(sha1))
                        .put("fingerprint", WorkspaceModUpdates.fingerprint(file)));
            }
        }
        return result;
    }

    static final class Artifact {
        String name, kind, sha256, provider, digest, url;
        // Optional display hint. Neither parsing nor installation requires a project ID.
        com.google.gson.JsonElement projectId;
        long size;
        boolean enabled;

        boolean mod() { return "mod".equals(kind); }
        boolean modrinth() { return "modrinth".equals(provider); }
        String filename() { return sha256 + (mod() ? ".jar" : ".zip"); }
        File target(File root) { return new File(new File(root, mod() ? "mods" : "resourcepacks"), filename()); }

        URL checkedUrl(String value) throws IOException {
            URL parsed = new URL(value);
            String host = parsed.getHost();
            boolean trusted = modrinth()
                    ? "cdn.modrinth.com".equals(host) && parsed.getPath().startsWith("/data/")
                    : "curseforge".equals(provider) && ("edge.forgecdn.net".equals(host)
                    || "mediafilez.forgecdn.net".equals(host) || "media.forgecdn.net".equals(host))
                    && parsed.getPath().startsWith("/files/");
            if (!trusted || !"https".equals(parsed.getProtocol()) || parsed.getUserInfo() != null
                    || parsed.getPort() != -1 || parsed.getRef() != null) throw new IOException("Invalid catalog URL");
            return parsed;
        }

        void verify(InputStream input, OutputStream output) throws IOException {
            MessageDigest host = digest("SHA-256"), catalog = digest(modrinth() ? "SHA-512" : "SHA-1");
            transfer(input, output, size, host, catalog);
            if (!sha256.equals(hex(host)) || !digest.equals(hex(catalog))) throw new IOException("SHA-256: " + name);
        }

        void fetch(File destination, java.util.concurrent.atomic.AtomicBoolean cancelled) throws IOException {
            URL current = checkedUrl(url);
            for (int attempt = 0; attempt < 4; attempt++) {
                HttpURLConnection http = (HttpURLConnection) current.openConnection();
                http.setInstanceFollowRedirects(false);
                http.setConnectTimeout(12000);
                http.setReadTimeout(20000);
                http.setRequestProperty("Accept-Encoding", "identity");
                try {
                    int status = http.getResponseCode();
                    if (status >= 300 && status < 400 && http.getHeaderField("Location") != null) {
                        current = checkedUrl(new URL(current, http.getHeaderField("Location")).toString());
                        continue;
                    }
                    if (status != 200) throw new IOException(name + " (HTTP " + status + ")");
                    try (InputStream input = new FilterInputStream(http.getInputStream()) {
                        @Override public int read(byte[] b, int off, int len) throws IOException {
                            if (cancelled.get()) throw new InterruptedIOException();
                            return super.read(b, off, len);
                        }
                    }; OutputStream output = new FileOutputStream(destination)) {
                        verify(input, output);
                    }
                    return;
                } catch (IOException e) {
                    throw new IOException(name + ": " + e.getMessage(), e);
                } finally {
                    http.disconnect();
                }
            }
            throw new IOException(name);
        }
    }

    int version;
    String id;
    List<Artifact> files;

    static boolean validId(String id) {
        return id != null && id.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
    }

    static WorldsContent parse(JsonObject room) throws IOException {
        if (!room.has("sharedContent") || room.get("sharedContent").isJsonNull()) return null;
        WorldsContent content = new com.google.gson.Gson().fromJson(room.get("sharedContent"), WorldsContent.class);
        if (content.version != 1 || !validId(content.id) || content.files == null ||
                content.files.isEmpty() || content.files.size() > LIMIT) throw new IOException("Invalid inventory");
        Set<String> seen = new HashSet<>();
        long total = 0;
        for (Artifact f : content.files) {
            if (f == null || (!f.mod() && !"pack".equals(f.kind)) || f.name == null ||
                    f.name.length() > 200 || f.name.matches("(?s).*[\\p{Cntrl}/\\\\].*") ||
                    !f.name.toLowerCase(Locale.ROOT).endsWith(f.mod() ? ".jar" : ".zip") ||
                    f.size <= 0 || f.size > FILE_LIMIT || (total += f.size) > TOTAL_LIMIT ||
                    f.sha256 == null || !f.sha256.matches("[0-9a-f]{64}") || !seen.add(f.sha256) ||
                    f.digest == null || !f.digest.matches(f.modrinth() ? "[0-9a-f]{128}" : "[0-9a-f]{40}"))
                throw new IOException("Invalid catalog file");
            f.checkedUrl(f.url);
        }
        return content;
    }

    interface Progress { void file(int number, String name) throws IOException; }

    // Rooms last at most 12 hours. Only remove catalog files we installed, never saves or settings.
    static void cleanExpiredDownloads(File current, long now) throws IOException {
        File parent = current.getParentFile().getCanonicalFile();
        File[] rooms = parent.listFiles();
        if (rooms == null) return;
        for (File room : rooms) {
            String name = room.getName();
            if (name.equals(current.getName()) || !name.startsWith("shared-")
                    || !validId(name.substring(7)) || !room.equals(room.getCanonicalFile())) continue;
            File manifest = new File(room, ".worlds-downloads");
            if (!manifest.isFile() || !manifest.equals(manifest.getCanonicalFile()) || manifest.length() > 20000
                    || now - manifest.lastModified() < 86400000L) continue;
            boolean cleaned = true;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    new FileInputStream(manifest), StandardCharsets.UTF_8))) {
                String path;
                while ((path = reader.readLine()) != null) {
                    if (!path.matches("(mods/[a-f0-9]{64}\\.jar|resourcepacks/[a-f0-9]{64}\\.zip)")) continue;
                    File file = new File(room, path);
                    if (file.isFile() && file.equals(file.getCanonicalFile()) && !file.delete()) cleaned = false;
                }
            }
            if (cleaned) manifest.delete();
        }
    }

    void install(File root, Progress progress) throws Exception {
        install(root, progress, new java.util.concurrent.atomic.AtomicBoolean());
    }

    void install(File root, Progress progress, java.util.concurrent.atomic.AtomicBoolean cancelled) throws Exception {
        if (root.exists()) {
            verifyInstalled(root);
            return;
        }
        File stage = new File(root.getParentFile(), ".incoming-" + UUID.randomUUID());
        if (!stage.mkdirs()) throw new IOException("Worlds: " + stage.getName());
        try {
            for (String folder : new String[]{"mods", "resourcepacks"}) {
                if (!new File(stage, folder).mkdir()) throw new IOException(folder);
            }
            JSONArray packs = new JSONArray().put("vanilla");
            StringBuilder manifest = new StringBuilder();
            int number = 0;
            for (Artifact f : files) {
                progress.file(++number, f.name);
                f.fetch(f.target(stage), cancelled);
                manifest.append(f.mod() ? "mods/" : "resourcepacks/").append(f.filename()).append('\n');
                if (!f.mod() && f.enabled) packs.put("file/" + f.filename());
            }
            if (cancelled.get()) throw new InterruptedIOException();
            try (OutputStream out = new FileOutputStream(new File(stage, ".worlds-downloads"))) {
                out.write(manifest.toString().getBytes(StandardCharsets.UTF_8));
            }
            if (packs.length() > 1) {
                try (OutputStream out = new FileOutputStream(new File(stage, "options.txt"))) {
                    out.write(("resourcePacks:" + packs + "\n").getBytes(StandardCharsets.UTF_8));
                }
            }
            if (!stage.renameTo(root)) throw new IOException("Worlds: " + id);
        } finally {
            if (stage.exists()) {
                for (Artifact f : files) f.target(stage).delete();
                new File(stage, ".worlds-downloads").delete();
                new File(stage, "options.txt").delete();
                new File(stage, "mods").delete();
                new File(stage, "resourcepacks").delete();
                stage.delete();
            }
        }
    }

    void verifyInstalled(File root) throws IOException {
        Set<File> expected = new HashSet<>();
        for (Artifact f : files) {
            File path = f.target(root.getCanonicalFile());
            if (!path.getCanonicalFile().equals(path) || !path.isFile()) throw new IOException(f.name);
            try (InputStream input = new FileInputStream(path)) {
                f.verify(input, null);
            }
            expected.add(path);
        }
        for (String folder : new String[]{"mods", "resourcepacks"}) {
            File[] entries = new File(root.getCanonicalFile(), folder).listFiles();
            if (entries == null) throw new IOException(folder);
            for (File path : entries) {
                if (!expected.contains(path) && !path.getName().startsWith(".")) throw new IOException(path.getName());
            }
        }
    }

    private static void transfer(InputStream input, OutputStream output, long size, MessageDigest... digests)
            throws IOException {
        byte[] buffer = new byte[65536];
        int n;
        while ((n = input.read(buffer)) != -1) {
            if ((size -= n) < 0 || Thread.currentThread().isInterrupted()) throw new IOException("Worlds download interrupted");
            for (MessageDigest digest : digests) digest.update(buffer, 0, n);
            if (output != null) output.write(buffer, 0, n);
        }
        if (size != 0) throw new IOException("Incomplete Worlds file");
    }

    private static MessageDigest digest(String algorithm) {
        try { return MessageDigest.getInstance(algorithm); }
        catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }

    private static String hex(MessageDigest digest) {
        StringBuilder text = new StringBuilder();
        for (byte b : digest.digest()) text.append(HEX.charAt((b & 255) >>> 4)).append(HEX.charAt(b & 15));
        return text.toString();
    }
}
