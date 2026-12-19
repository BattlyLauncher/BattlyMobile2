package net.kdt.pojavlaunch.battlyworlds;

import android.content.Context;
import android.net.Uri;
import android.util.LruCache;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.battlyworlds.WorldsContent.Artifact;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** Optional display data only. The inventory remains the source of every install decision. */
final class WorldsCatalog {
    private static final String MODRINTH = "https://api.modrinth.com/v2/projects?ids=";
    private static final String FILES = "https://api.curseforge.com/v1/mods/files";
    private static final String PROJECT = "https://api.battlylauncher.com/curseforge/mod/";
    private static final Pattern DATA = Pattern.compile("^/data/([A-Za-z0-9]{1,32})/");
    private static final Pattern FORGE = Pattern.compile("^/files/([0-9]{1,6})/([0-9]{1,3})/");
    private static final LruCache<String, Project> CACHE = new LruCache<>(256);

    static final class Project {
        final String title, summary, logo;

        Project(JSONObject json, boolean modrinth) {
            title = field(json, modrinth ? "title" : "name", 160);
            summary = field(json, modrinth ? "description" : "summary", 600);
            JSONObject image = modrinth ? json : json.optJSONObject("logo");
            String url = field(image, modrinth ? "icon_url" : "thumbnailUrl", 2048);
            if (!modrinth && url.isEmpty()) url = field(image, "url", 2048);
            logo = url.matches(modrinth ? "https://cdn\\.modrinth\\.com/.*"
                    : "https://(?:media|mediafilez|edge)\\.forgecdn\\.net/.*") ? url : null;
        }

        private static String field(JSONObject obj, String key, int limit) {
            if (obj == null || !(obj.opt(key) instanceof String)) return "";
            String s = obj.optString(key).trim();
            return s.length() > limit ? s.substring(0, limit) : s;
        }
    }

    interface Listener {
        void loaded(Artifact file, Project project);
    }

    private final ExecutorService workers = Executors.newFixedThreadPool(3);
    private volatile OkHttpClient client;
    private final Context context;

    WorldsCatalog(Context context) {
        this.context = context.getApplicationContext();
    }

    void close() {
        workers.shutdownNow();
        if (client != null) client.dispatcher().cancelAll();
    }

    void load(List<Artifact> files, Listener listener) {
        List<Artifact> mr = new ArrayList<>(), cf = new ArrayList<>();
        for (Artifact file : files) (file.modrinth() ? mr : cf).add(file);
        for (List<Artifact> group : java.util.Arrays.asList(mr, cf)) {
            for (int i = 0; i < group.size(); i += 24) {
                List<Artifact> batch = group.subList(i, Math.min(i + 24, group.size()));
                workers.execute(() -> {
                    if (batch.get(0).modrinth()) modrinth(batch, listener);
                    else curseForge(batch, listener);
                });
            }
        }
    }

    private void deliver(Artifact file, Project project, Listener listener) {
        if (workers.isShutdown() || project.title.isEmpty()) return;
        Tools.MAIN_HANDLER.post(() -> {
            if (!workers.isShutdown()) listener.loaded(file, project);
        });
    }

    static String modrinthId(Artifact file) throws IOException {
        Matcher match = DATA.matcher(file.checkedUrl(file.url).getPath());
        return match.find() ? match.group(1) : "";
    }

    private void modrinth(List<Artifact> files, Listener listener) {
        Map<String, List<Artifact>> pending = new LinkedHashMap<>();
        try {
            for (Artifact file : files) {
                String id = modrinthId(file);
                if (id.isEmpty()) continue;
                Project cached = CACHE.get("mr:" + id);
                if (cached != null) deliver(file, cached, listener);
                else {
                    if (!pending.containsKey(id)) pending.put(id, new ArrayList<>());
                    pending.get(id).add(file);
                }
            }
            if (pending.isEmpty()) return;
            String ids = Uri.encode(new JSONArray(pending.keySet()).toString());
            JSONArray projects = new JSONArray(read(new Request.Builder().url(MODRINTH + ids)));
            for (int i = 0; i < projects.length(); i++) {
                JSONObject json = projects.optJSONObject(i);
                if (json == null) continue;
                String id = json.optString("id");
                List<Artifact> matches = pending.get(id);
                if (matches == null) continue;
                Project project = new Project(json, true);
                if (!project.title.isEmpty()) CACHE.put("mr:" + id, project);
                for (Artifact file : matches) deliver(file, project, listener);
            }
        } catch (Exception ignored) {
            // The original file rows are already usable.
        }
    }

    // ForgeCDN splits the numeric file ID, e.g. /files/5284/14/ means 5284014, not a mod ID.
    static int forgeFileId(Artifact file) throws IOException {
        Matcher match = FORGE.matcher(file.checkedUrl(file.url).getPath());
        return match.find() ? Integer.parseInt(match.group(1)) * 1000 + Integer.parseInt(match.group(2)) : 0;
    }

    static boolean matches(Artifact file, JSONObject result) {
        if (result.optInt("gameId") != 432 || result.optLong("fileLength") != file.size) return false;
        JSONArray hashes = result.optJSONArray("hashes");
        for (int i = 0; hashes != null && i < hashes.length(); i++) {
            JSONObject hash = hashes.optJSONObject(i);
            if (hash != null && hash.optInt("algo") == 1
                    && file.digest.equalsIgnoreCase(hash.optString("value"))) return true;
        }
        return false;
    }

    private void curseForge(List<Artifact> files, Listener listener) {
        Map<Artifact, Integer> ids = new LinkedHashMap<>();
        Map<Integer, Artifact> missing = new LinkedHashMap<>();
        try {
            for (Artifact file : files) {
                String id = file.projectId != null && file.projectId.isJsonPrimitive()
                        ? file.projectId.getAsString() : "";
                if (id.matches("[1-9][0-9]{0,8}")) ids.put(file, Integer.parseInt(id));
                else {
                    int fileId = forgeFileId(file);
                    if (fileId > 0) missing.put(fileId, file);
                }
            }
            // Existing rooms contain SHA-1 and a CDN URL, but no Murmur fingerprint or project ID.
            String key = context.getString(R.string.curseforge_api_key).trim();
            if (!missing.isEmpty() && !key.isEmpty() && !"DUMMY".equals(key)) {
                JSONObject body = new JSONObject().put("fileIds", new JSONArray(missing.keySet()));
                Request.Builder lookup = new Request.Builder().url(FILES).header("x-api-key", key)
                        .post(RequestBody.create(body.toString(), MediaType.get("application/json")));
                JSONArray results = new JSONObject(read(lookup)).getJSONArray("data");
                for (int i = 0; i < results.length(); i++) {
                    JSONObject result = results.optJSONObject(i);
                    if (result == null) continue;
                    Artifact file = missing.get(result.optInt("id"));
                    if (file != null && matches(file, result)) ids.put(file, result.optInt("modId"));
                }
            }
        } catch (Exception ignored) {
            // Still resolve any project IDs already supplied by Worlds.
        }
        for (Artifact file : ids.keySet()) {
            if (workers.isShutdown()) return;
            int id = ids.get(file);
            if (id <= 0) continue;
            try {
                Project project = CACHE.get("cf:" + id);
                if (project == null) {
                    JSONObject data = new JSONObject(read(new Request.Builder().url(PROJECT + id)))
                            .getJSONObject("data");
                    JSONObject json = data.has("data") ? data.getJSONObject("data") : data;
                    if (json.optInt("id") != id || json.optInt("gameId") != 432) continue;
                    project = new Project(json, false);
                    if (!project.title.isEmpty()) CACHE.put("cf:" + id, project);
                }
                deliver(file, project, listener);
            } catch (Exception ignored) {
                // A missing project must not hide the rest of the batch.
            }
        }
    }

    private synchronized OkHttpClient http() {
        if (client == null) client = new OkHttpClient.Builder()
                .followRedirects(false).callTimeout(8, TimeUnit.SECONDS).build();
        return client;
    }

    private String read(Request.Builder request) throws IOException {
        if (workers.isShutdown()) throw new IOException("Panel closed");
        try (Response response = http().newCall(request.header("User-Agent",
                "BattlyLauncher/BattlyWorlds (battlylauncher.com)").build()).execute()) {
            if (!response.isSuccessful() || response.body().source().request(4L << 20))
                throw new IOException("Catalog response unavailable");
            return response.body().string();
        }
    }
}
