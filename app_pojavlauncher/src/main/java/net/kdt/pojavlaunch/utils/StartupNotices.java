package net.kdt.pojavlaunch.utils;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Log;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.Tools;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.regex.Pattern;

public final class StartupNotices {
    private static final String ENDPOINT = "https://api.battlylauncher.com/api/mobile/notices";
    private static final Pattern ID = Pattern.compile("[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}");
    private static final Pattern HTTPS = Pattern.compile("https://[^\\s\\\\/?#@]+(?:[/?#][^\\s\\\\]*)?");
    private static final Pattern IMAGE = Pattern.compile(".+\\.(png|jpe?g|webp)", Pattern.CASE_INSENSITIVE);
    private static final Pattern VIDEO = Pattern.compile(".+\\.mp4", Pattern.CASE_INSENSITIVE);

    public interface Callback { void loaded(StartupNotices notices); }

    private final JSONArray items;

    StartupNotices(String json) throws JSONException {
        items = new JSONObject(json).getJSONArray("items");
    }

    public static void load(Context context, Callback callback) {
        String language = CreatorCampaign.language(LocaleUtils.getCurrentLocale(context));
        PojavApplication.sExecutorService.execute(() -> {
            try {
                StartupNotices notices = new StartupNotices(LauncherFeed.download(ENDPOINT, language));
                Tools.runOnUiThread(() -> callback.loaded(notices));
            } catch (IOException | JSONException | RuntimeException e) {
                Log.i("StartupNotices", "No startup notices available");
            }
        });
    }

    static final class Notice {
        final String id, title, message, action, link, image, video;

        Notice(JSONObject item) {
            id = field(item, "id", 36);
            title = field(item, "title", 120);
            message = field(item, "message", 1200);
            link = url(item, "link", null);
            action = field(item, "action", 64);
            image = url(item, "image", IMAGE);
            video = url(item, "video", VIDEO);
        }

        private static String field(JSONObject item, String key, int limit) {
            Object value = item.opt(key);
            if (!(value instanceof String) || ((String) value).length() > limit) return "";
            return ((String) value).trim();
        }

        private static String url(JSONObject item, String key, Pattern media) {
            String value = field(item, key, 1024);
            if (!HTTPS.matcher(value).matches()) return "";
            Uri uri = Uri.parse(value);
            String host = uri.getHost();
            if (host == null || host.isEmpty() || !host.equals(uri.getEncodedAuthority())) return "";
            if (media != null && (!"cdn.battlylauncher.com".equals(host)
                    || uri.getPath() == null || !media.matcher(uri.getPath()).matches())) return "";
            return value;
        }
    }

    Notice next(SharedPreferences prefs, String account) {
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            long end = item.optLong("expiresAt", 0);
            if (end != 0 && end <= System.currentTimeMillis()) continue;
            Notice notice = new Notice(item);
            if (ID.matcher(notice.id).matches() && !notice.title.isEmpty() && !notice.message.isEmpty()
                    && !prefs.getBoolean(account + ":" + notice.id, false)) return notice;
        }
        return null;
    }

    public StartupNoticeDialog showNext(Activity activity, String account) {
        if (activity.isFinishing() || activity.isDestroyed() || !activity.hasWindowFocus()) return null;
        SharedPreferences prefs = activity.getSharedPreferences("startup_notices", Context.MODE_PRIVATE);
        Notice notice = next(prefs, account);
        if (notice == null) return null;
        StartupNoticeDialog dialog = new StartupNoticeDialog(activity, notice);
        dialog.onVisible(() -> prefs.edit().putBoolean(account + ":" + notice.id, true).apply());
        dialog.show();
        return dialog;
    }
}
