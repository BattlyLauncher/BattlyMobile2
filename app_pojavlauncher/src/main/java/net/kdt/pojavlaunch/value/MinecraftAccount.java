package net.kdt.pojavlaunch.value;


import android.graphics.BitmapFactory;
import android.util.Log;

import net.kdt.pojavlaunch.*;
import net.kdt.pojavlaunch.utils.FileUtils;

import java.io.*;
import com.google.gson.*;
import android.graphics.Bitmap;
import android.util.Base64;

import androidx.annotation.Keep;
import androidx.annotation.Nullable;

import org.apache.commons.io.IOUtils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@SuppressWarnings("IOStreamConstructor")
@Keep
public class MinecraftAccount {
    private static final Object ACCOUNT_SAVE_LOCK = new Object();
    public String accessToken = "0"; // access token
    public String clientToken = "0"; // clientID: refresh and invalidate
    public String profileId = "00000000-0000-0000-0000-000000000000"; // profile UUID, for obtaining skin
    public String username = "Steve";
    public String selectedVersion = "1.7.10";
    public boolean isMicrosoft = false;
    public String msaRefreshToken = "0";
    public String xuid;
    public long expiresAt;
    public String skinFaceBase64;
    // Runtime-only Android object. Persisting Bitmap internals breaks account loading on
    // vendor ROMs that add private interfaces such as Vivo's IVivoBitmap.
    private transient Bitmap mFaceCache;
    private transient String storageKey;

    public String storageKey() {
        return storageKey == null ? username : storageKey;
    }

    /** Keep legacy names, but never overwrite another provider's session with the same player name. */
    public static MinecraftAccount forLogin(String name, boolean microsoft) {
        MinecraftAccount existing = load(name);
        String key = name;
        if (existing != null && existing.isMicrosoft != microsoft) {
            key = name + (microsoft ? ".ms" : ".battly");
        } else if (existing == null) {
            String alternate = name + (microsoft ? ".ms" : ".battly");
            if (accountExists(alternate)) key = alternate;
        }
        MinecraftAccount account = key.equals(name) ? existing : load(key);
        if (account == null || account.isMicrosoft != microsoft) account = new MinecraftAccount();
        account.storageKey = key;
        return account;
    }
    
    void updateSkinFace(String uuid) {
        try {
            File skinFile = getSkinFaceFile(storageKey());
            String faceUrl = isBattly()
                    ? "https://api.battlylauncher.com/api/face/" + URLEncoder.encode(username, StandardCharsets.UTF_8.name())
                    : "https://mc-heads.net/head/" + uuid + "/100";
            Tools.downloadFile(faceUrl, skinFile.getAbsolutePath());
            mFaceCache = null;
            
            Log.i("SkinLoader", "Update skin face success");
        } catch (IOException e) {
            // Skin refresh limit, no internet connection, etc...
            // Simply ignore updating skin face
            Log.w("SkinLoader", "Could not update skin face", e);
        }
    }

    public boolean isLocal(){
        return accessToken.equals("0") && !username.startsWith("Demo.");
    }

    public boolean isBattly() {
        return !isLocal() && !isMicrosoft && !isDemo();
    }

    public boolean isDemo(){
        return username.startsWith("Demo.");
    }

    /**
     * Identifies the placeholder Microsoft profile created by older launcher versions when
     * Minecraft: Java Edition ownership could not be verified.
     */
    public boolean isLegacyMicrosoftDemo() {
        return isMicrosoft && isDemo() && isDefaultProfileId(profileId);
    }
    
    public void updateSkinFace() {
        updateSkinFace(profileId);
    }

    public String getProfileIdForLaunch() {
        if (isBattly() && isDefaultProfileId(profileId)) {
            return getOfflineUuid(username);
        }
        return profileId;
    }
    
    public String save(String outPath) throws IOException {
        File target = new File(outPath);
        File temp = new File(outPath + ".tmp");
        File backup = new File(outPath + ".bak");
        synchronized (ACCOUNT_SAVE_LOCK) {
            FileUtils.ensureParentDirectory(target);
            try (FileOutputStream output = new FileOutputStream(temp)) {
                output.write(Tools.GLOBAL_GSON.toJson(this).getBytes(StandardCharsets.UTF_8));
                output.flush();
                output.getFD().sync();
            }

            if (backup.exists() && !backup.delete()) {
                throw new IOException("Unable to remove stale account backup");
            }
            if (target.exists() && !target.renameTo(backup)) {
                throw new IOException("Unable to back up existing account");
            }
            if (!temp.renameTo(target)) {
                if (backup.exists()) backup.renameTo(target);
                throw new IOException("Unable to replace account atomically");
            }
            if (backup.exists() && !backup.delete()) {
                Log.w("MinecraftAccount", "Could not remove account backup after save");
            }
        }
        return username;
    }
    
    public String save() throws IOException {
        return save(Tools.DIR_ACCOUNT_NEW + "/" + storageKey() + ".json");
    }
    
    public static MinecraftAccount parse(String content) throws JsonSyntaxException {
        return Tools.GLOBAL_GSON.fromJson(content, MinecraftAccount.class);
    }
    @Nullable
    public static MinecraftAccount load(String name) {
        if(!accountExists(name)) return null;
        try {
            MinecraftAccount acc = parse(Tools.read(Tools.DIR_ACCOUNT_NEW + "/" + name + ".json"));
            acc.storageKey = name;
            if (acc.accessToken == null) {
                acc.accessToken = "0";
            }
            if (acc.clientToken == null) {
                acc.clientToken = "0";
            }
            if (acc.profileId == null) {
                acc.profileId = "00000000-0000-0000-0000-000000000000";
            }
            if (acc.username == null) {
                acc.username = "0";
            }
            if (acc.selectedVersion == null) {
                acc.selectedVersion = "1.7.10";
            }
            if (acc.msaRefreshToken == null) {
                acc.msaRefreshToken = "0";
            }
            if (acc.isBattly() && isDefaultProfileId(acc.profileId)) {
                acc.profileId = getOfflineUuid(acc.username);
            }
            return acc;
        } catch(IOException | RuntimeException e) {
            Log.e(MinecraftAccount.class.getName(), "Caught an exception while loading the profile",e);
            return null;
        }
    }

    public Bitmap getSkinFace(){
        if(isLocal()) return null;

        File skinFaceFile = getSkinFaceFile(storageKey());
        if (!skinFaceFile.exists()) {
            // Legacy version, storing the head inside the json as base 64
            if(skinFaceBase64 == null) return null;
            byte[] faceIconBytes = Base64.decode(skinFaceBase64, Base64.DEFAULT);
            return BitmapFactory.decodeByteArray(faceIconBytes, 0, faceIconBytes.length);
        } else {
            if(mFaceCache == null) {
                mFaceCache = BitmapFactory.decodeFile(skinFaceFile.getAbsolutePath());
            }
        }

        return isUsableSkinFace(mFaceCache) ? mFaceCache : null;
    }

    public static Bitmap getSkinFace(String username) {
        Bitmap bitmap = BitmapFactory.decodeFile(getSkinFaceFile(username).getAbsolutePath());
        return isUsableSkinFace(bitmap) ? bitmap : null;
    }

    /** Rejects decoded but effectively empty faces returned by failed skin renders. */
    public static boolean isUsableSkinFace(Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled() || bitmap.getWidth() < 8 || bitmap.getHeight() < 8) {
            return false;
        }
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int total = width * height;
        int[] pixels = new int[total];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        int minimumVisiblePixels = Math.max(16, total / 10);
        int visiblePixels = 0;
        for (int pixel : pixels) {
            if ((pixel >>> 24) > 32 && ++visiblePixels >= minimumVisiblePixels) {
                return true;
            }
        }
        return false;
    }

    private static File getSkinFaceFile(String username) {
        return new File(Tools.DIR_CACHE, username + ".png");
    }

    private static boolean isDefaultProfileId(String profileId) {
        return profileId == null
                || profileId.isEmpty()
                || "00000000-0000-0000-0000-000000000000".equals(profileId)
                || "00000000000000000000000000000000".equals(profileId);
    }

    private static String getOfflineUuid(String username) {
        String cleanUsername = username == null ? "Steve" : username.replace("Demo.", "");
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + cleanUsername).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private static boolean accountExists(String username){
        return new File(Tools.DIR_ACCOUNT_NEW + "/" + username + ".json").exists();
    }
}
