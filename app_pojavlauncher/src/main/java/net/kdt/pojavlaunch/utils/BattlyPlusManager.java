package net.kdt.pojavlaunch.utils;

import android.content.Context;
import android.content.SharedPreferences;

import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.value.MinecraftAccount;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class BattlyPlusManager {
    public interface Callback {
        void onResult(boolean isPlus);
    }

    public static final String PREFS_NAME = "battly_account";
    public static final String PREF_IS_PREMIUM = "battly_is_premium";
    public static final String PREF_PREMIUM_ACCOUNT = "battly_premium_account";
    public static final String PREF_TOKEN = "battly_token";

    private static final String STATUS_URL = "https://api.battlylauncher.com/api/mobile/plus/status";
    private static final String ENTITLEMENTS_URL = "https://api.battlylauncher.com/api/v2/battlyworlds/entitlements";

    private BattlyPlusManager() {
    }

    public static boolean isPlus(Context context) {
        if (context == null) {
            return false;
        }
        MinecraftAccount currentAccount = PojavProfile.serviceProfile(context.getApplicationContext());
        return isPlus(context, currentAccount);
    }

    /** Returns the cached entitlement for this exact account, not the selected account. */
    public static boolean isPlus(Context context, MinecraftAccount account) {
        if (context == null) return false;
        account = PojavProfile.serviceProfile(context, account);
        if (!isBattlyAccountEligible(account)) return false;
        SharedPreferences preferences = accountPrefs(context);
        String accountKey = premiumPreferenceKey(account.username);
        if (preferences.contains(accountKey)) {
            return preferences.getBoolean(accountKey, false);
        }
        String premiumAccount = preferences.getString(PREF_PREMIUM_ACCOUNT, "");
        return preferences.getBoolean(PREF_IS_PREMIUM, false)
                && sameAccount(account, premiumAccount);
    }

    static boolean isBattlyAccountEligible(MinecraftAccount account) {
        return account != null && account.isBattly();
    }

    static boolean sameAccount(MinecraftAccount account, String username) {
        return account != null
                && account.username != null
                && !account.username.trim().isEmpty()
                && account.username.equalsIgnoreCase(username == null ? "" : username.trim());
    }

    public static String premiumPreferenceKey(String username) {
        String normalized = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        return PREF_IS_PREMIUM + ":" + normalized;
    }

    public static String getToken(Context context) {
        List<String> candidates = getTokenCandidates(context);
        return candidates.isEmpty() ? "" : candidates.get(0);
    }

    public static List<String> getTokenCandidates(Context context) {
        ArrayList<String> tokens = new ArrayList<>();
        if (context == null) {
            return tokens;
        }
        // Never fall back to another saved account for authenticated services.
        String token = tokenFromAccount(PojavProfile.serviceProfile(context));
        if (isUsableBattlyToken(token)) tokens.add(token);
        return tokens;
    }

    public static void setPlus(Context context, boolean plus) {
        if (context == null) {
            return;
        }
        MinecraftAccount currentAccount = PojavProfile.serviceProfile(context.getApplicationContext());
        if (isBattlyAccountEligible(currentAccount) && Tools.isValidString(currentAccount.username)) {
            setPlusForAccount(context, currentAccount.username, plus);
            return;
        }
        accountPrefs(context).edit()
                .putBoolean(PREF_IS_PREMIUM, false)
                .remove(PREF_PREMIUM_ACCOUNT)
                .apply();
    }

    public static void updateFromLoginResponse(Context context, JSONObject response) {
        MinecraftAccount currentAccount = context == null ? null
                : PojavProfile.serviceProfile(context.getApplicationContext());
        updateFromLoginResponse(context, currentAccount == null ? null : currentAccount.username, response);
    }

    public static void updateFromLoginResponse(Context context, String username, JSONObject response) {
        Boolean premium = findPremiumFlag(response);
        if (premium != null && Tools.isValidString(username)) {
            setPlusForAccount(context, username, premium);
        }
    }

    static Boolean mobileStatusPremium(JSONObject response) {
        return response != null && Boolean.TRUE.equals(response.opt("ok"))
                && response.opt("premium") instanceof Boolean
                ? (Boolean) response.opt("premium") : null;
    }

    static Boolean playStatusPremium(JSONObject response) {
        return response != null && "battly_plus".equals(response.optString("productId"))
                && response.opt("premium") instanceof Boolean
                ? (Boolean) response.opt("premium") : null;
    }

    static boolean updateFromPlayStatus(Context context, String username, JSONObject response) {
        Boolean premium = playStatusPremium(response);
        if (premium == null || !Tools.isValidString(username)) return false;
        setPlusForAccount(context, username, premium);
        return true;
    }

    public static void refreshAsync(Context context, Callback callback) {
        Context appContext = context == null ? null : context.getApplicationContext();
        if (appContext == null) {
            if (callback != null) {
                callback.onResult(false);
            }
            return;
        }
        if (BattlyOfflineMode.isOffline(appContext)) {
            if (callback != null) callback.onResult(isPlus(appContext));
            return;
        }
        MinecraftAccount currentAccount = PojavProfile.serviceProfile(appContext);
        if (!isBattlyAccountEligible(currentAccount)) {
            setPlus(appContext, false);
            if (callback != null) {
                callback.onResult(false);
            }
            return;
        }
        String activeToken = tokenFromAccount(currentAccount);
        String accountUsername = currentAccount.username;
        if (!isUsableBattlyToken(activeToken)) {
            if (callback != null) {
                callback.onResult(getCachedPlusForAccount(appContext, accountUsername));
            }
            return;
        }
        saveResolvedToken(appContext, currentAccount, activeToken);
        new Thread(() -> {
            boolean current = getCachedPlusForAccount(appContext, accountUsername);
            Boolean premium = mobileStatusPremium(requestStatus(STATUS_URL, activeToken));
            if (premium == null) {
                JSONObject legacy = requestStatus(ENTITLEMENTS_URL, activeToken);
                JSONObject entitlements = legacy == null ? null : legacy.optJSONObject("entitlements");
                Object value = entitlements == null ? null : entitlements.opt("battlyWorldsPlus");
                if (value instanceof Boolean) premium = (Boolean) value;
            }
            if (premium != null) {
                current = premium;
                setPlusForAccount(appContext, accountUsername, premium);
            }
            boolean finalCurrent = isCurrentAccount(appContext, accountUsername)
                    ? current : isPlus(appContext);
            if (callback != null) {
                Tools.runOnUiThread(() -> callback.onResult(finalCurrent));
            }
        }, "Battly+ Refresh").start();
    }

    private static JSONObject requestStatus(String url, String token) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setConnectTimeout(6000);
            connection.setReadTimeout(6000);
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            try (InputStream body = connection.getInputStream()) {
                return new JSONObject(readFully(body));
            }
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static void setPlusForAccount(Context context, String username, boolean plus) {
        if (context == null || !Tools.isValidString(username)) {
            return;
        }
        SharedPreferences.Editor editor = accountPrefs(context).edit()
                .putBoolean(premiumPreferenceKey(username), plus);
        if (isCurrentAccount(context.getApplicationContext(), username)) {
            editor.putBoolean(PREF_IS_PREMIUM, plus);
            if (plus) {
                editor.putString(PREF_PREMIUM_ACCOUNT, username);
            } else {
                editor.remove(PREF_PREMIUM_ACCOUNT);
            }
        }
        editor.apply();
    }

    private static boolean getCachedPlusForAccount(Context context, String username) {
        SharedPreferences preferences = accountPrefs(context);
        String accountKey = premiumPreferenceKey(username);
        if (preferences.contains(accountKey)) {
            return preferences.getBoolean(accountKey, false);
        }
        return preferences.getBoolean(PREF_IS_PREMIUM, false)
                && username != null
                && username.equalsIgnoreCase(preferences.getString(PREF_PREMIUM_ACCOUNT, ""));
    }

    private static boolean isCurrentAccount(Context context, String username) {
        MinecraftAccount currentAccount = PojavProfile.serviceProfile(context);
        return isBattlyAccountEligible(currentAccount) && sameAccount(currentAccount, username);
    }

    private static Boolean findPremiumFlag(JSONObject root) {
        if (root == null) {
            return null;
        }
        Boolean fallback = findPremiumFlagInObject(root);
        if (Boolean.TRUE.equals(fallback)) return true;
        java.util.Iterator<String> keys = root.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject child = root.optJSONObject(key);
            if (child == null) {
                continue;
            }
            Boolean nested = findPremiumFlag(child);
            if (Boolean.TRUE.equals(nested)) return true;
            if (fallback == null && nested != null) fallback = nested;
        }
        return fallback;
    }

    private static Boolean findPremiumFlagInObject(JSONObject object) {
        if (object == null) {
            return null;
        }
        String[] trueKeys = {
                "battlyWorldsPlus",
                "battlyPlus",
                "battly_plus",
                "battlyplus",
                "isPremium",
                "is_premium",
                "premium",
                "plus"
        };
        for (String key : trueKeys) {
            if (object.has(key)) {
                Object value = object.opt(key);
                if (value instanceof Boolean) {
                    return (Boolean) value;
                }
                if (value instanceof Number) {
                    return ((Number) value).intValue() == 1;
                }
                return isPremiumText(String.valueOf(value));
            }
        }
        String tier = object.optString("tier",
                object.optString("plan", object.optString("role",
                        object.optString("status", object.optString("subscriptionId", "")))));
        if (Tools.isValidString(tier)) {
            return isPremiumText(tier);
        }
        return null;
    }

    private static boolean isPremiumText(String value) {
        if (!Tools.isValidString(value)) {
            return false;
        }
        String text = value.trim();
        return "true".equalsIgnoreCase(text)
                || "1".equals(text)
                || "yes".equalsIgnoreCase(text)
                || "active".equalsIgnoreCase(text)
                || "plus".equalsIgnoreCase(text)
                || "premium".equalsIgnoreCase(text)
                || "battly+".equalsIgnoreCase(text)
                || "forever-boost".equalsIgnoreCase(text)
                || text.toLowerCase(java.util.Locale.ROOT).contains("premium")
                || text.toLowerCase(java.util.Locale.ROOT).contains("plus");
    }

    private static String readFully(InputStream inputStream) throws Exception {
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
        }
        return builder.toString();
    }

    private static SharedPreferences accountPrefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static String tokenFromAccount(MinecraftAccount account) {
        if (account == null || !account.isBattly()) {
            return "";
        }
        return account.accessToken == null ? "" : account.accessToken.trim();
    }

    private static boolean isUsableBattlyToken(String token) {
        return Tools.isValidString(token)
                && !"0".equals(token)
                && !"battly".equalsIgnoreCase(token)
                && token.length() >= 32;
    }


    private static void saveResolvedToken(Context context, MinecraftAccount account, String token) {
        SharedPreferences.Editor editor = accountPrefs(context).edit().putString(PREF_TOKEN, token);
        if (account != null) {
            editor.putString("battly_username", account.username == null ? "" : account.username);
            editor.putString("battly_uuid", account.profileId == null ? "" : account.profileId);
        }
        editor.apply();
    }
}
