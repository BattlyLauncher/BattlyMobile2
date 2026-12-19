package net.kdt.pojavlaunch.presencex;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.Logger;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.util.Objects;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** Per-process sender; the locked lease prevents launcher/game ownership races. */
public final class PresenceX {
    public static final String PACKAGE = PresenceRules.targetPackage(BuildConfig.DEBUG);
    public static final Uri URI = Uri.parse("content://" + PACKAGE + ".battly");
    private static final ScheduledExecutorService WORKER = Executors.newSingleThreadScheduledExecutor();
    private static ScheduledFuture<?> heartbeat;
    private static String session;
    private static String enabledGeneration;
    private static long sequence, startedAt;
    private static String phase = "launcher", version = "", loader = "", instance = "", kind, location;
    private static byte[] icon;
    private static boolean game;
    private static Logger.eventLogListener listener;

    private interface LockedAction { void run(Properties p) throws Exception; }
    private static synchronized void locked(Context c, LockedAction action) throws Exception {
        try (RandomAccessFile file = new RandomAccessFile(new File(c.getFilesDir(), "presencex.properties"), "rw");
             FileLock lock = file.getChannel().lock()) {
            Properties p = new Properties();
            if (file.length() > 0 && file.length() < 16384) {
                byte[] bytes = new byte[(int) file.length()]; file.readFully(bytes);
                p.load(new ByteArrayInputStream(bytes));
            }
            action.run(p);
            ByteArrayOutputStream out = new ByteArrayOutputStream(); p.store(out, null);
            file.seek(0); file.write(out.toByteArray()); file.setLength(out.size());
        }
    }
    public static Bundle status(Context c) {
        Bundle b = c.getContentResolver().call(URI, "status", null, null);
        if (b == null || b.getInt("version") != 1) throw new IllegalStateException("PresenceX protocol");
        return b;
    }
    // Queue reads behind pending changes, including link results from the companion app.
    public static void loadSettings(Context c, androidx.core.util.Consumer<Bundle> callback) {
        Context app = c.getApplicationContext();
        WORKER.execute(() -> {
            Bundle result = new Bundle();
            try {
                boolean installed = app.getPackageManager().getLaunchIntentForPackage(PACKAGE) != null;
                result.putBoolean("installed", installed);
                if (installed) {
                    result.putBoolean("linked", status(app).getBoolean("linked"));
                    result.putBoolean("available", true);
                }
            } catch (RuntimeException ignored) {
                // Older companion versions may launch but not implement the link provider.
            }
            try {
                locked(app, properties -> {
                    for (String key : new String[]{"enabled", "world", "server", "error"}) {
                        result.putBoolean(key, Boolean.parseBoolean(properties.getProperty(key, "false")));
                    }
                });
            } catch (Exception e) {
                android.util.Log.w("PresenceX", "Could not read settings", e);
                result.putBoolean("available", false);
            }
            net.kdt.pojavlaunch.Tools.runOnUiThread(() -> callback.accept(result));
        });
    }

    public static boolean preference(Context c, String key) {
        boolean[] result = {false};
        try { locked(c, p -> result[0] = Boolean.parseBoolean(p.getProperty(key, "false"))); }
        catch (Exception ignored) { }
        return result[0];
    }
    public static void preference(Context c, String key, boolean value) {
        Context app = c.getApplicationContext();
        WORKER.execute(() -> {
            try { locked(app, p -> {
                if (key.equals("enabled") && !value) stopOwner(app, p);
                p.setProperty(key, Boolean.toString(value));
                if (key.equals("enabled") && value) {
                    p.setProperty("generation", UUID.randomUUID().toString());
                    p.remove("gameEnded");
                }
            }); tick(app); }
            catch (Exception e) { android.util.Log.w("PresenceX", "Preference unavailable", e); }
        });
    }
    public static void unlink(Context c) {
        unlink(c, null);
    }
    public static void unlink(Context c, Runnable afterDone) {
        Context app = c.getApplicationContext();
        WORKER.execute(() -> {
            try { locked(app, p -> {
                stopOwner(app, p); p.setProperty("enabled", "false");
                try { app.getContentResolver().call(URI, "unlink", null, null); p.setProperty("error", "false"); }
                catch (RuntimeException e) { p.setProperty("error", "true"); }
            }); } catch (Exception e) { android.util.Log.w("PresenceX", "Unlink unavailable", e); }
            finally {
                if (afterDone != null) new android.os.Handler(android.os.Looper.getMainLooper()).post(afterDone);
            }
        });
    }
    public static void launcher(Context c, boolean foreground) {
        Context app = c.getApplicationContext();
        WORKER.execute(() -> {
            if (game) return;
            if (foreground) {
                boolean[] returningFromGame = {true};
                try { locked(app, p -> returningFromGame[0] = Boolean.parseBoolean(p.getProperty("gameEnded", "false"))); }
                catch (Exception e) { android.util.Log.w("PresenceX", "Launcher state unavailable", e); }
                if (!PresenceRules.mayPublishLauncher(true, returningFromGame[0])) {
                    cancelHeartbeat(); stopLocal(app); return;
                }
                if (session == null) newSession();
                icon = makeIcon(app, null);
                phase = "launcher"; startHeartbeat(app);
            } else {
                cancelHeartbeat(); stopLocal(app);
                try { locked(app, p -> p.remove("gameEnded")); }
                catch (Exception e) { android.util.Log.w("PresenceX", "Launcher state unavailable", e); }
            }
        });
    }
    public static void game(Context c, String v, String launchVersion, MinecraftProfile profile) {
        Context app = c.getApplicationContext();
        WORKER.execute(() -> {
            game = true; newSession(); phase = "starting"; kind = location = null;
            try { locked(app, p -> p.remove("gameEnded")); }
            catch (Exception e) { android.util.Log.w("PresenceX", "Game state unavailable", e); }
            version = bounded(v); loader = PresenceRules.loader(profile == null ? null : profile.loaderName, launchVersion);
            instance = profile == null ? "" : bounded(profile.name);
            if (listener == null) {
                GameLogParser.Stream stream = new GameLogParser.Stream();
                listener = (Logger.RawLogListener) text -> stream.accept(text,
                        event -> WORKER.execute(() -> applyGameEvent(app, event)));
                Logger.addLogListener(listener);
            }
            icon = makeIcon(app, profile);
            startHeartbeat(app);
        });
    }
    private static byte[] makeIcon(Context c, MinecraftProfile p) {
        try {
            net.kdt.pojavlaunch.profiles.ProfileIconCache.dropIcon("presencex");
            Drawable d = p != null && (p.icon == null || p.icon.length() < 350000)
                    ? net.kdt.pojavlaunch.profiles.ProfileIconCache.fetchProfileIcon(c.getResources(), "presencex", p)
                    : c.getResources().getDrawable(R.drawable.logo, c.getTheme());
            if (d == null) d = c.getResources().getDrawable(R.drawable.logo, c.getTheme());
            if (d.getConstantState() != null) d = d.getConstantState().newDrawable(c.getResources()).mutate();
            Bitmap b = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
            int width = Math.max(1, d.getIntrinsicWidth()), height = Math.max(1, d.getIntrinsicHeight());
            float scale = Math.min(128f / width, 128f / height);
            int w = Math.round(width * scale), h = Math.round(height * scale);
            d.setBounds((128 - w) / 2, (128 - h) / 2, (128 + w) / 2, (128 + h) / 2); d.draw(new Canvas(b));
            ByteArrayOutputStream out = new ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.PNG, 100, out); b.recycle();
            return out.size() <= 131072 ? out.toByteArray() : null;
        } catch (Exception ignored) { return null; }
    }
    private static void applyGameEvent(Context c, GameLogParser.Event event) {
        if (!game || (event.startupOnly && !"starting".equals(phase))) return;
        String nextLocation = "world".equals(event.kind) && event.kind.equals(kind)
                && event.location == null ? location : event.location;
        if (phase.equals(event.phase) && Objects.equals(kind, event.kind)
                && Objects.equals(location, nextLocation)) return;
        phase = event.phase;
        kind = event.kind;
        location = nextLocation;
        if (BuildConfig.DEBUG) android.util.Log.d("PresenceX", "Minecraft activity: " + phase + " (" + kind + ")");
        tick(c);
    }
    private static void newSession() {
        session = UUID.randomUUID().toString(); sequence = 0; startedAt = System.currentTimeMillis();
    }
    private static void startHeartbeat(Context c) {
        cancelHeartbeat(); heartbeat = WORKER.scheduleAtFixedRate(() -> tick(c), 0, 15, TimeUnit.SECONDS);
    }
    private static void cancelHeartbeat() { if (heartbeat != null) { heartbeat.cancel(false); heartbeat = null; } }
    private static void tick(Context c) {
        try { locked(c, p -> {
            if (!Boolean.parseBoolean(p.getProperty("enabled", "false"))) return;
            if (!game && !PresenceRules.mayPublishLauncher(true, Boolean.parseBoolean(p.getProperty("gameEnded", "false")))) {
                cancelHeartbeat(); return;
            }
            String generation = p.getProperty("generation", "");
            if (session == null || !generation.equals(enabledGeneration)) {
                newSession(); enabledGeneration = generation;
            }
            long now = SystemClock.elapsedRealtime();
            long lease = Long.parseLong(p.getProperty("lease", "0"));
            boolean other = !session.equals(p.getProperty("session"));
            if (!game && other && "game".equals(p.getProperty("owner")) && !ownerAlive(c, p)) {
                stopOwner(c, p); p.setProperty("gameEnded", "true"); cancelHeartbeat(); session = null; return;
            }
            if (!PresenceRules.mayTakeOver(game, !other, p.getProperty("owner", ""), lease, now)) return;
            if (other) {
                startedAt = Math.max(System.currentTimeMillis(), Long.parseLong(p.getProperty("startedAt", "0")) + 1);
                stopOwner(c, p);
            }
            p.setProperty("session", session); p.setProperty("owner", game ? "game" : "launcher");
            p.setProperty("pid", Integer.toString(android.os.Process.myPid()));
            p.setProperty("lease", Long.toString(now + 45000));
            Bundle b = bundle(p, phase); p.setProperty("sequence", Long.toString(sequence));
            p.setProperty("startedAt", Long.toString(startedAt));
            try {
                Bundle result = c.getContentResolver().call(URI, "publish", null, b);
                boolean accepted = result != null && result.getBoolean("accepted");
                p.setProperty("error", Boolean.toString(!accepted));
                if (!accepted) android.util.Log.w("PresenceX", "Publish declined");
            } catch (RuntimeException e) {
                p.setProperty("error", "true"); android.util.Log.w("PresenceX", "Publish unavailable", e);
            }
        }); } catch (Exception e) { android.util.Log.w("PresenceX", "Publish unavailable", e); }
    }
    private static boolean ownerAlive(Context c, Properties p) {
        android.app.ActivityManager manager = (android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        if (manager == null) return true;
        java.util.List<android.app.ActivityManager.RunningAppProcessInfo> processes = manager.getRunningAppProcesses();
        if (processes == null) return true;
        int pid = Integer.parseInt(p.getProperty("pid", "0"));
        for (android.app.ActivityManager.RunningAppProcessInfo process : processes) {
            if (process.pid == pid && process.uid == android.os.Process.myUid()) return true;
        }
        return false;
    }
    private static Bundle bundle(Properties p, String state) {
        Bundle b = new Bundle(); b.putInt("protocol", 1); b.putString("sessionId", session);
        b.putLong("sequence", ++sequence); b.putString("phase", state); b.putLong("startedAt", startedAt);
        b.putString("version", version); b.putString("loader", loader); b.putString("instance", instance);
        if (PresenceRules.mayShare(kind, location, Boolean.parseBoolean(p.getProperty("world", "false")),
                Boolean.parseBoolean(p.getProperty("server", "false")))) {
            b.putString("locationKind", kind); b.putString("location", location);
        }
        if (icon != null) b.putByteArray("icon", icon);
        return b;
    }
    private static void stopOwner(Context c, Properties p) {
        String owner = p.getProperty("session");
        if (owner == null) return;
        Bundle b = new Bundle(); b.putInt("protocol", 1); b.putString("sessionId", owner);
        b.putLong("sequence", Long.parseLong(p.getProperty("sequence", "0")) + 1);
        b.putString("phase", "stopped"); b.putLong("startedAt", Long.parseLong(p.getProperty("startedAt", "0")));
        b.putString("version", ""); b.putString("loader", ""); b.putString("instance", "");
        try { c.getContentResolver().call(URI, "publish", null, b); }
        catch (Exception e) { android.util.Log.w("PresenceX", "Stop unavailable", e); }
        p.remove("session"); p.remove("owner"); p.remove("lease");
        if (owner.equals(session)) { session = null; }
    }
    private static void stopLocal(Context c) {
        try { locked(c, p -> { if (session != null && session.equals(p.getProperty("session"))) stopOwner(c, p); }); }
        catch (Exception e) { android.util.Log.w("PresenceX", "Stop unavailable", e); }
        session = null;
    }
    /** Called before process termination; waits for queued publications and the final stop. */
    public static void stopGame(Context c) {
        try { WORKER.submit(() -> {
            Context app = c.getApplicationContext();
            cancelHeartbeat();
            if (game) {
                try { locked(app, p -> p.setProperty("gameEnded", "true")); }
                catch (Exception e) { android.util.Log.w("PresenceX", "Game exit state unavailable", e); }
            }
            stopLocal(app); game = false;
            if (listener != null) { Logger.removeLogListener(listener); listener = null; }
            kind = location = null;
        }).get(3, TimeUnit.SECONDS); }
        catch (Exception e) { android.util.Log.w("PresenceX", "Stop deadline exceeded", e); }
    }
    private static String bounded(String s) { return s == null ? "" : s.substring(0, Math.min(128, s.length())); }
    private PresenceX() {}
}
