package net.kdt.pojavlaunch.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import androidx.appcompat.content.res.AppCompatResources;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.FutureTarget;
import com.bumptech.glide.signature.ObjectKey;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.value.MinecraftAccount;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Loads public skin textures without holding an Activity or copying any login credentials. */
public final class HomeSkinLoader {
    private static volatile float[][][] rig;
    private static final long REFRESH_MS = 15 * 60_000L;
    private HomeSkinLoader() {}

    public interface Listener {
        void loaded(Bitmap texture, boolean slim, float[][][] geometry);
    }

    public static String key(MinecraftAccount account) {
        if (account.isMicrosoft) return "msa:" + account.profileId;
        return (account.isBattly() ? "battly:" : "local:") + account.username.toLowerCase(Locale.ROOT);
    }

    public static void onLibraryLoaded(Context context, BattlySkinApi.SkinLibrary library) {
        String key = "battly:" + library.username.toLowerCase(Locale.ROOT);
        SharedPreferences prefs = cache(context);
        String id = library.establishedSkinId;
        SharedPreferences.Editor edit = prefs.edit().putBoolean(key + ".slim", library.slim);
        if (!id.equals(prefs.getString(key + ".id", null))) {
            edit.putString(key + ".id", id).remove(key + ".attempt").remove(key + ".revision");
        }
        edit.apply();
    }

    private static SharedPreferences cache(Context context) {
        return context.getSharedPreferences("portraitTextures", Context.MODE_PRIVATE);
    }

    private static void loadRig(Context app) throws IOException {
        if (rig != null) return;
        try (InputStreamReader input = new InputStreamReader(
                app.getAssets().open("skinview3d/portrait.json"), StandardCharsets.UTF_8)) {
            rig = Tools.GLOBAL_GSON.fromJson(input, float[][][].class);
        }
    }

    // A public creator portrait must never fall back to the signed-in player's skin.
    static void loadCreator(Context context, String name, Listener listener) {
        Context app = context.getApplicationContext();
        if (!name.matches("[a-zA-Z0-9_]{3,16}") || BattlyOfflineMode.isOffline(app)) return;
        PojavApplication.sExecutorService.execute(() -> {
            try {
                loadRig(app);
                Bitmap skin = fetch(app, BattlySkinApi.currentSkinEndpoint(name),
                        System.currentTimeMillis() / 86_400_000L, false);
                if (skin != null) deliver(app, listener, skin, false);
            } catch (IOException | RuntimeException ignored) {
                // The channel avatar is already visible.
            }
        });
    }

    public static void load(Context context, MinecraftAccount account, Listener listener) {
        Context app = context.getApplicationContext();
        String key = key(account);
        String name = account.username;
        boolean battly = account.isBattly();
        boolean microsoft = account.isMicrosoft && !account.isDemo();
        String uuid = account.profileId;
        PojavApplication.sExecutorService.execute(() -> {
            try {
                loadRig(app);
                SharedPreferences prefs = cache(app);
                long revision = prefs.getLong(key + ".revision", 0);
                String url = null;
                if (battly) url = BattlySkinApi.currentSkinEndpoint(name);
                else if (microsoft && uuid.matches("[0-9a-fA-F-]{32,36}"))
                    url = "https://mc-heads.net/skin/" + uuid.replace("-", "");
                Bitmap local = null;
                if (url != null && revision > 0) local = fetch(app, url, revision, true);
                if (local == null && !microsoft) local = readLocal(OfflineSkinManager.getSkinFile(name));
                boolean slim = prefs.getBoolean(key + ".slim", false);
                deliver(app, listener, local, slim);
                if (url == null || BattlyOfflineMode.isOffline(app)) return;
                long now = System.currentTimeMillis();
                long age = now - revision;
                if (local != null && revision > 0 && age >= 0 && age < REFRESH_MS) return;
                long sinceAttempt = now - prefs.getLong(key + ".attempt", 0);
                if (sinceAttempt >= 0 && sinceAttempt < 60_000) return;
                prefs.edit().putLong(key + ".attempt", now).apply();
                Bitmap fresh = fetch(app, url, now, false);
                if (fresh == null || prefs.getLong(key + ".attempt", 0) != now) return;
                prefs.edit().putLong(key + ".revision", now).apply();
                deliver(app, listener, fresh, slim);
            } catch (IOException | RuntimeException e) {
                android.util.Log.w("HomeSkin", "Could not load portrait", e);
            }
        });
    }

    private static Bitmap fetch(Context context, String url, long revision, boolean cached) {
        FutureTarget<Bitmap> task = Glide.with(context).asBitmap().load(url)
                .diskCacheStrategy(DiskCacheStrategy.DATA).signature(new ObjectKey(revision))
                .onlyRetrieveFromCache(cached).dontTransform().disallowHardwareConfig()
                .downsample(com.bumptech.glide.load.resource.bitmap.DownsampleStrategy.AT_MOST)
                .submit(512, 512);
        try {
            Bitmap skin = task.get();
            if (valid(skin.getWidth(), skin.getHeight())) return skin.copy(Bitmap.Config.ARGB_8888, false);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException ignored) {
            // Cache miss or unavailable texture. Keep the last visible portrait.
        } finally {
            Glide.with(context).clear(task);
        }
        return null;
    }

    private static boolean valid(int w, int h) {
        return w >= 64 && w <= 512 && w % 64 == 0 && (w == h || w == 2 * h);
    }

    private static Bitmap readLocal(File file) {
        if (!file.isFile()) return null;
        BitmapFactory.Options size = new BitmapFactory.Options();
        size.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), size);
        return valid(size.outWidth, size.outHeight) ? BitmapFactory.decodeFile(file.getPath()) : null;
    }

    private static void deliver(Context context, Listener listener, Bitmap skin, boolean slim) {
        if (skin == null) {
            skin = placeholder(context);
            slim = false;
        }
        int w = skin.getWidth();
        boolean legacy = skin.getHeight() == w / 2;
        if (legacy) skin = expandLegacy(skin);
        boolean thin = !legacy && (slim || (skin.getPixel(54*w/64, 20*w/64) >>> 24) == 0
                && (skin.getPixel(55*w/64, 31*w/64) >>> 24) == 0);
        // Pre-scale without filtering; newer Android canvases otherwise blur the texels.
        Bitmap pixels = android.os.Build.VERSION.SDK_INT >= 33 ? skin : Bitmap.createScaledBitmap(skin, 512, 512, false);
        Tools.runOnUiThread(() -> listener.loaded(pixels, thin, rig));
    }

    private static Bitmap expandLegacy(Bitmap source) {
        int w = source.getWidth();
        Bitmap modern = Bitmap.createBitmap(w, w, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(modern);
        canvas.drawBitmap(source, 0, 0, null);
        int s = w / 64;
        canvas.scale(-1, 1, 48*s, 0);
        // Mirror the original right sleeve into the six left-arm UV rectangles.
        for (int[] face : new int[][]{{44,16,56,4}, {48,16,52,4}, {40,20,52,12},
                {44,20,56,12}, {48,20,60,12}, {52,20,48,12}}) {
            int x = face[0], y = face[1], to = face[2], h = face[3];
            canvas.drawBitmap(source, new Rect(x*s, y*s, (x+4)*s, (y+h)*s),
                    new Rect(to*s, (y+32)*s, (to+4)*s, (y+32+h)*s), null);
        }
        return modern;
    }

    public static String placeholderDataUri(Context context) {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        placeholder(context).compress(Bitmap.CompressFormat.PNG, 100, bytes);
        return "data:image/png;base64," + android.util.Base64.encodeToString(
                bytes.toByteArray(), android.util.Base64.NO_WRAP);
    }

    private static Bitmap placeholder(Context context) {
        Bitmap bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint();
        paint.setColor(0xff35231d);
        canvas.drawRect(0, 8, 32, 16, paint);
        canvas.drawRect(8, 0, 24, 8, paint);
        paint.setColor(0xffb98263);
        canvas.drawRect(0, 13, 24, 16, paint);
        canvas.drawRect(40, 16, 56, 32, paint);
        canvas.drawRect(32, 48, 48, 64, paint);
        paint.setColor(0xff176c76);
        canvas.drawRect(16, 16, 40, 32, paint);
        canvas.drawRect(40, 16, 56, 25, paint);
        canvas.drawRect(32, 48, 48, 57, paint);
        paint.setColor(0xffb98263);
        canvas.drawRect(48, 16, 52, 20, paint);
        canvas.drawRect(40, 48, 44, 52, paint);
        paint.setColor(0xff2a8386);
        canvas.drawRect(40, 23, 56, 24, paint);
        canvas.drawRect(32, 55, 48, 56, paint);
        paint.setColor(0xff123c48);
        canvas.drawRect(22, 20, 26, 21, paint);
        canvas.drawRect(23, 21, 25, 22, paint);
        canvas.drawRect(40, 24, 56, 25, paint);
        canvas.drawRect(32, 56, 48, 57, paint);
        canvas.drawRect(20, 20, 21, 32, paint);
        canvas.drawRect(27, 20, 28, 32, paint);
        // The wardrobe also shows the lower half of the same offline model.
        paint.setColor(0xff443d92);
        canvas.drawRect(0, 16, 16, 32, paint);
        canvas.drawRect(16, 48, 32, 64, paint);
        paint.setColor(0xff36347d);
        canvas.drawRect(4, 25, 8, 27, paint);
        canvas.drawRect(20, 57, 24, 59, paint);
        paint.setColor(0xff434247);
        canvas.drawRect(0, 30, 16, 32, paint);
        canvas.drawRect(16, 62, 32, 64, paint);
        Drawable face = AppCompatResources.getDrawable(context, R.drawable.ic_steve_face);
        face.setBounds(8, 8, 16, 16);
        face.draw(canvas);
        return bitmap;
    }
}
