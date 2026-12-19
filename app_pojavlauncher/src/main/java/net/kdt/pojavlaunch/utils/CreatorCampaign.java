package net.kdt.pojavlaunch.utils;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import net.kdt.pojavlaunch.PojavApplication;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class CreatorCampaign {
    private static final String ENDPOINT =
            "https://api.battlylauncher.com/battlylauncher/launcher/config-launcher/creator.json";
    private static final List<Runnable> waiting = new ArrayList<>();
    private static boolean fetching;
    private static String requestedLanguage;
    private static long refreshAt;
    private static CreatorCampaign current;

    final String id, channelId, handle, name, skin, avatar, banner;
    final JSONObject trailer, onboarding, behind, event;
    final long expiresAt;
    private final JSONArray videos;

    private CreatorCampaign(JSONObject data, JSONObject channel) {
        id = data.optString("id");
        expiresAt = data.optLong("expiresAt", Long.MAX_VALUE);
        channelId = channel.optString("id");
        handle = channel.optString("handle");
        name = channel.optString("name", handle);
        skin = channel.optString("skin");
        avatar = image(channel.optString("avatar"));
        banner = image(channel.optString("banner"));
        trailer = panel(data, "trailer", "title", "message", "action", "dismiss");
        onboarding = panel(data, "onboarding", "title", "message", "action");
        behind = panel(data, "behind", "title", "message", "action");
        JSONObject challenge = panel(data, "event", "title", "headline", "message",
                "reachedTitle", "reachedMessage", "action");
        event = challenge != null && challenge.optLong("goal", 0) > 0
                && challenge.optLong("count", -1) >= 0
                && challenge.optString("asOf").matches("\\d{4}-\\d{2}-\\d{2}") ? challenge : null;
        videos = data.optJSONArray("videos");
    }

    static CreatorCampaign parse(String body) throws JSONException {
        JSONObject data = new JSONObject(body);
        JSONObject channel = data.optJSONObject("channel");
        if (!data.optBoolean("enabled") || !data.optString("id").matches("[\\w.-]{1,64}")
                || channel == null || !channel.optString("id").matches("UC[\\w-]{22}")
                || !channel.optString("handle").startsWith("@")) return null;
        return new CreatorCampaign(data, channel);
    }

    private static String image(String url) {
        return url.matches("https://(yt3\\.googleusercontent\\.com|yt3\\.ggpht\\.com|cdn\\.battlylauncher\\.com)/[^\\s]+")
                ? url : null;
    }

    private static JSONObject panel(JSONObject data, String key, String... required) {
        JSONObject panel = data.optJSONObject(key);
        if (panel == null || !panel.optBoolean("enabled")) return null;
        for (String field : required) {
            if (text(panel, field, Locale.ENGLISH).isEmpty()) return null;
        }
        return panel;
    }

    static String language(Locale locale) {
        String code = locale.getLanguage();
        String country = locale.getCountry();
        switch (code) {
            case "in": return "id";
            case "iw": return "he";
            case "tl": return "fil";
            case "nb": case "nn": return "no";
            case "pt": return "BR".equals(country) ? "pt-BR" : "pt";
            case "zh":
                if ("Hans".equals(locale.getScript())) return "zh-CN";
                return "Hant".equals(locale.getScript()) || "TW".equals(country)
                        || "HK".equals(country) || "MO".equals(country) ? "zh-TW" : "zh-CN";
            default: return code.matches("[a-z]{2,3}") ? code : "en";
        }
    }

    static String text(JSONObject obj, String key, Locale locale) {
        JSONObject translations = obj.optJSONObject(key);
        if (translations == null) return "";
        String value = translations.optString(locale.toLanguageTag()).trim();
        if (value.isEmpty()) value = translations.optString(language(locale)).trim();
        if (value.isEmpty()) value = translations.optString(locale.getLanguage()).trim();
        return value.isEmpty() ? translations.optString("en").trim() : value;
    }

    static boolean videoId(String id) {
        return id.matches("[a-zA-Z0-9_-]{11}");
    }

    List<JSONObject> videos(JSONObject panel) {
        List<JSONObject> results = new ArrayList<>();
        JSONArray ids = panel.optJSONArray("videos");
        if (videos == null || ids == null) return results;
        for (int i = 0; i < ids.length() && results.size() < 12; i++) {
            String id = ids.optString(i);
            if (!videoId(id)) continue;
            for (int j = 0; j < videos.length(); j++) {
                JSONObject video = videos.optJSONObject(j);
                if (video != null && id.equals(video.optString("id"))
                        && !text(video, "title", Locale.ENGLISH).isEmpty()) {
                    results.add(video);
                    break;
                }
            }
        }
        return results;
    }

    public boolean hasOnboarding() {
        return onboarding != null;
    }

    // Only keep the public document for this process. Never wait for it to start the launcher.
    public static CreatorCampaign active(Context context) {
        return current != null && current.expiresAt > System.currentTimeMillis()
                && !BattlyOfflineMode.isOffline(context) ? current : null;
    }

    public static long refreshDelay() {
        return Math.max(1000L, refreshAt - SystemClock.elapsedRealtime());
    }

    public static void load(Context context, Runnable ready) {
        String language = language(LocaleUtils.getCurrentLocale(context));
        if (BattlyOfflineMode.isOffline(context)
                || ((requestedLanguage == null || language.equals(requestedLanguage))
                    && SystemClock.elapsedRealtime() < refreshAt)) {
            if (ready != null) ready.run();
            return;
        }
        if (fetching && !language.equals(requestedLanguage)) {
            waiting.add(() -> load(context, ready));
            return;
        }
        if (ready != null) waiting.add(ready);
        if (fetching) return;
        fetching = true;
        requestedLanguage = language;
        PojavApplication.sExecutorService.execute(() -> {
            try {
                CreatorCampaign campaign = parse(LauncherFeed.download(ENDPOINT, language));
                new Handler(Looper.getMainLooper()).post(() -> accept(campaign, 300_000));
            } catch (IOException | JSONException | RuntimeException e) {
                Log.i("CreatorCampaign", "Channel updates unavailable");
                new Handler(Looper.getMainLooper()).post(() -> accept(null, 60_000));
            }
        });
    }

    static void accept(CreatorCampaign campaign, long ttl) {
        current = campaign;
        refreshAt = SystemClock.elapsedRealtime() + ttl;
        fetching = false;
        List<Runnable> callbacks = new ArrayList<>(waiting);
        waiting.clear();
        for (Runnable ready : callbacks) ready.run();
    }
}
