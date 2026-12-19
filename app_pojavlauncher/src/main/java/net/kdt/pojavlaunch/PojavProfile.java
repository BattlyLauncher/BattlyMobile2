package net.kdt.pojavlaunch;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.kdt.pojavlaunch.value.MinecraftAccount;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class PojavProfile {
	private static final String PROFILE_PREF = "pojav_profile";
	private static final String PROFILE_PREF_FILE = "file";

	public static SharedPreferences getPrefs(Context ctx) {
		return ctx.getSharedPreferences(PROFILE_PREF, Context.MODE_PRIVATE);
	}

    public static MinecraftAccount getCurrentProfileContent(@NonNull Context ctx, @Nullable String profileName) {
        return MinecraftAccount.load(profileName == null ? getCurrentProfileName(ctx) : profileName);
    }

    private static final String LINK_PREFIX = "ms_battly:";

    static String linkKey(MinecraftAccount account) {
        if (account == null || !account.isMicrosoft || account.isDemo() || account.profileId == null
                || account.accessToken == null || account.accessToken.length() < 32) return null;
        String uuid = account.profileId.replace("-", "").toLowerCase(java.util.Locale.ROOT);
        return uuid.matches("[0-9a-f]{32}") && !uuid.matches("0+") ? LINK_PREFIX + uuid : null;
    }

    static String linkValue(MinecraftAccount account) {
        if (account == null || account.isMicrosoft || account.accessToken == null
                || account.accessToken.length() < 32 || !account.isBattly()
                || account.profileId == null || account.profileId.isEmpty()) return null;
        String key = account.storageKey();
        if (key == null || key.isEmpty() || key.contains("/") || key.contains("\\") || key.contains(":")) return null;
        return key + ":" + account.profileId;
    }

    /** Only a reference is stored. The Microsoft session remains the Minecraft session. */
    public static boolean linkBattly(Context ctx, MinecraftAccount microsoft, @Nullable MinecraftAccount battly) {
        String key = linkKey(microsoft);
        if (key == null || !key.equals(linkKey(MinecraftAccount.load(microsoft.storageKey())))) return false;
        SharedPreferences.Editor editor = getPrefs(ctx).edit();
        if (battly == null) {
            editor.remove(key).apply();
        } else {
            String value = linkValue(battly);
            if (value == null || !value.equals(linkValue(MinecraftAccount.load(battly.storageKey())))) return false;
            editor.putString(key, value).apply();
        }
        return true;
    }

    public static void unlinkRemovedProfile(Context ctx, String storageKey) {
        SharedPreferences prefs = getPrefs(ctx);
        SharedPreferences.Editor editor = prefs.edit();
        String key = linkKey(MinecraftAccount.load(storageKey));
        if (key != null) editor.remove(key);
        for (java.util.Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            if (entry.getKey().startsWith(LINK_PREFIX) && entry.getValue().toString().startsWith(storageKey + ":")) {
                editor.remove(entry.getKey());
            }
        }
        editor.apply();
    }

    public static MinecraftAccount serviceProfile(Context ctx) {
        return serviceProfile(ctx, getCurrentProfileContent(ctx, null));
    }

    public static MinecraftAccount serviceProfile(Context ctx, MinecraftAccount account) {
        if (account == null || !account.isMicrosoft) return account;
        String key = linkKey(account);
        if (key == null) return null;
        String value = getPrefs(ctx).getString(key, "");
        int separator = value.indexOf(':');
        if (separator <= 0 || value.contains("/") || value.contains("\\")) return null;
        MinecraftAccount linked = MinecraftAccount.load(value.substring(0, separator));
        return value.equals(linkValue(linked)) ? linked : null;
    }

    public static String getCurrentProfileName(Context ctx) {
        String name = getPrefs(ctx).getString(PROFILE_PREF_FILE, "");
        // A dirty fix
        if (!name.isEmpty() && name.startsWith(Tools.DIR_ACCOUNT_NEW) && name.endsWith(".json")) {
            name = name.substring(0, name.length() - 5).replace(Tools.DIR_ACCOUNT_NEW, "").replace(".json", "");
            setCurrentProfile(ctx, name);
        }
        return name;
    }

	public static List<MinecraftAccount> getAllProfiles(){
		List<MinecraftAccount> mcAccountList = new ArrayList<>();;
		for (String accountName : getAllProfilesList()){
			if (MinecraftAccount.load(accountName) != null) {
				mcAccountList.add(MinecraftAccount.load(accountName));
			}
		}
		return mcAccountList;
	}

	public static List<String> getAllProfilesList(){
		List<String> accountList = new ArrayList<>();
		File accountFolder = new File(Tools.DIR_ACCOUNT_NEW);
		if(accountFolder.exists() && accountFolder.list() != null){
			for (String fileName : Objects.requireNonNull(accountFolder.list())) {
                    if (!fileName.endsWith(".json")) continue;
				accountList.add(fileName.substring(0, fileName.length() - 5));
			}
		}
		return accountList;
	}
	
	public static void setCurrentProfile(@NonNull Context ctx, @Nullable  Object obj) {
		SharedPreferences.Editor pref = getPrefs(ctx).edit();
		
		try { if (obj instanceof String) {
                String acc = (String) obj;
				pref.putString(PROFILE_PREF_FILE, acc);
                //MinecraftAccount.clearTempAccount();
			} else if (obj == null) {
				pref.putString(PROFILE_PREF_FILE, "");
			} else {
				throw new IllegalArgumentException("Profile must be String.class or null");
			}
		} finally {
			pref.apply();
		}
	}
}
