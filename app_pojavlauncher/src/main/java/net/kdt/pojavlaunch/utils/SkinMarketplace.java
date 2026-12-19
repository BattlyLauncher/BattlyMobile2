package net.kdt.pojavlaunch.utils;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Public catalogue shared with Battly for desktop. Requests never include account credentials. */
public final class SkinMarketplace {
    private static final String API = "https://battlylauncher.com/api/skins";
    private static final int PAGE_SIZE = 18;

    public static final class Skin {
        public final String id, name, url;
        public final boolean slim;

        private Skin(JSONObject item) {
            id = item.optString("skinId");
            name = item.optString("name").trim();
            url = item.optString("fileUrl");
            slim = "alex".equals(item.optString("model"));
        }

        public byte[] texture(boolean download) throws IOException {
            byte[] png = get(download ? API + "/" + id + "/download" : url, 100 * 1024);
            BitmapFactory.Options size = new BitmapFactory.Options();
            size.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(png, 0, png.length, size);
            if (!"image/png".equals(size.outMimeType) || size.outWidth != 64
                    || (size.outHeight != 64 && size.outHeight != 32)) throw new IOException("Invalid skin PNG");
            Bitmap decoded = BitmapFactory.decodeByteArray(png, 0, png.length);
            if (decoded == null) throw new IOException("Incomplete skin PNG");
            decoded.recycle();
            return png;
        }
    }

    public final List<Skin> items = new ArrayList<>();
    public final int pages;

    static String query(String term, int model, int sort, int page) {
        Uri.Builder url = Uri.parse(API).buildUpon()
                .appendQueryParameter("limit", String.valueOf(PAGE_SIZE))
                .appendQueryParameter("page", String.valueOf(Math.max(1, Math.min(1000, page))));
        String q = term.trim();
        if (!q.isEmpty()) url.appendQueryParameter("q", q.substring(0, Math.min(q.length(), 100)));
        if (model == 1 || model == 2) url.appendQueryParameter("model", model == 1 ? "steve" : "alex");
        if (sort == 1 || sort == 2) url.appendQueryParameter("sortBy", sort == 1 ? "popular" : "rated");
        return url.build().toString();
    }

    public static SkinMarketplace load(String term, int model, int sort, int page) throws IOException, JSONException {
        byte[] response = get(query(term, model, sort, page), 512 * 1024);
        return new SkinMarketplace(new JSONObject(new String(response, StandardCharsets.UTF_8)));
    }

    SkinMarketplace(JSONObject response) throws JSONException {
        if (!response.optBoolean("success")) throw new JSONException("Catalogue unavailable");
        JSONObject pagination = response.optJSONObject("pagination");
        pages = pagination == null ? 1 : Math.max(1, Math.min(1000, pagination.optInt("pages", 1)));
        JSONArray results = response.getJSONArray("data");
        for (int i = 0; i < Math.min(results.length(), PAGE_SIZE); i++) {
            JSONObject item = results.optJSONObject(i);
            if (item == null || !"public".equals(item.optString("visibility"))) continue;
            Skin skin = new Skin(item);
            if (skin.id.matches("[A-Za-z0-9_-]{1,128}") && !skin.name.isEmpty()
                    && skin.url.matches("https://cdn[.]battlylauncher[.]com/skins/[A-Za-z0-9_-]+[.]png")) {
                items.add(skin);
            }
        }
    }

    private static byte[] get(String url, int limit) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(12000);
        try {
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) throw new IOException("HTTP " + code);
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                while ((n = input.read(buffer)) != -1) {
                    if (bytes.size() + n > limit) throw new IOException("Response too large");
                    bytes.write(buffer, 0, n);
                }
                return bytes.toByteArray();
            }
        } finally {
            connection.disconnect();
        }
    }
}
