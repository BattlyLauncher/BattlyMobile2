package net.kdt.pojavlaunch.utils;

import android.content.Context;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;

import net.kdt.pojavlaunch.JMinecraftVersionList;
import net.kdt.pojavlaunch.MainActivity;
import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.battlyworlds.BattlyWorldsInvites;
import net.kdt.pojavlaunch.battlyworlds.BattlyWorldsManager;
import net.kdt.pojavlaunch.battlyworlds.BattlyWorldsPreferences;
import net.kdt.pojavlaunch.lifecycle.LifecycleAwareAlertDialog;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.tasks.AsyncMinecraftDownloader;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public final class BattlyQuickPlay {
    private final QuickPlayState state;
    private final QuickPlayState.Target target;
    private final String selection;

    private BattlyQuickPlay(Context context, QuickPlayState state, String selection) {
        this.state = state;
        this.selection = selection;
        this.target = read(context, state);
    }

    private static QuickPlayState.Target read(Context context, QuickPlayState state) {
        return state.read(!BattlyOfflineMode.isOffline(context),
                world -> WorldManager.readInfo(world).versionName);
    }

    private static String selection(Context context) {
        return QuickPlayState.key(PojavProfile.getCurrentProfileName(context),
                LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, ""));
    }

    private static boolean busy(Context context) {
        return BattlyWorldsInvites.hasPendingLaunchVersion() || BattlyWorldsManager.getMode() != null
                || Tools.isValidString(BattlyWorldsPreferences.getActiveRoomCode(context))
                || Tools.isValidString(LauncherPreferences.DEFAULT_PREF.getString("pending_server_host", ""));
    }

    private static QuickPlayState scope(Context context, MinecraftProfile profile, MinecraftAccount account,
                                        String client, JMinecraftVersionList.Version info) throws IOException {
        if (account == null || account.isDemo() || !Tools.isValidString(account.username)
                || !Tools.isValidString(profile.battlyInstanceId) || info == null || info.arguments == null
                || info.minecraftArguments != null || busy(context)) return null;
        String version = Tools.isValidString(info.inheritsFrom) ? info.inheritsFrom : info.id;
        if (!QuickPlayState.supports(version, info.arguments.game)) return null;
        String owner = QuickPlayState.key(selection(context), account.username,
                account.isMicrosoft ? "msa" : account.isLocal() ? "local" : "battly",
                String.valueOf(account.getProfileIdForLaunch()));
        return new QuickPlayState(new File(context.getNoBackupFilesDir(), "battly-quick-play"),
                owner, profile.battlyInstanceId, Tools.getGameDirPath(profile), client, version);
    }

    public static BattlyQuickPlay inspect(Context context, MinecraftProfile profile) {
        try {
            String selected = selection(context);
            String client = AsyncMinecraftDownloader.normalizeVersionId(profile.lastVersionId);
            if (!VersionInstallState.hasLocalMetadata(new File(Tools.DIR_HOME_VERSION), client)) return null;
            QuickPlayState state = scope(context, profile, PojavProfile.getCurrentProfileContent(context, null),
                    client, Tools.getVersionInfo(client));
            return state == null || !selected.equals(selection(context)) ? null
                    : new BattlyQuickPlay(context, state, selected);
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    public boolean current(Context context) {
        return selection.equals(selection(context)) && !busy(context);
    }

    public boolean enabled() { return state.enabled.isFile(); }
    public String destination() { return target == null ? null : target.id; }

    public boolean toggle(Context context, boolean enable) {
        if (!current(context)) return false;
        try {
            if (enable) {
                File root = state.enabled.getParentFile();
                return (root.isDirectory() || root.mkdirs()) && (enabled() || state.enabled.createNewFile());
            }
            clear(context);
            return (!state.enabled.exists() || state.enabled.delete()) && (!state.log.exists() || state.log.delete());
        } catch (IOException | RuntimeException ignored) {
            return false;
        }
    }

    // :game is a separate process. This short-lived ticket can only request a prompt,
    // never grant consent. A normal Play, failed launch or mismatched selection invalidates it.
    private static File prompt(Context context) {
        return new File(context.getCacheDir(), "battly-quick-play.prompt");
    }

    public static void clear(Context context) {
        prompt(context).delete();
    }

    public boolean request(Context context) {
        if (target == null || !enabled() || !current(context)
                || (target.server && BattlyOfflineMode.isOffline(context))) return false;
        try (DataOutputStream output = new DataOutputStream(new FileOutputStream(prompt(context)))) {
            output.writeUTF(state.ticket(target));
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    private static String consume(Context context) throws IOException {
        File file = prompt(context);
        if (!file.isFile()) return null;
        long age = System.currentTimeMillis() - file.lastModified();
        try (DataInputStream input = new DataInputStream(new FileInputStream(file))) {
            return file.delete() && age >= 0 && age < 120000 ? input.readUTF() : null;
        }
    }

    public static void prepare(AppCompatActivity activity, MinecraftProfile profile, MinecraftAccount account,
                               String client, JMinecraftVersionList.Version info, List<String> args)
            throws InterruptedException {
        try {
            String ticket = consume(activity);
            if (activity.getIntent().getBooleanExtra(MainActivity.INTENT_WORLDS_GUEST, false)
                    || QuickPlayState.conflicts(args)) return;
            QuickPlayState state = scope(activity, profile, account, client, info);
            if (state == null || !state.enabled.isFile()) return;
            QuickPlayState.Target target = ticket == null ? null : read(activity, state);
            QuickPlayState.Target confirmed = null;
            if (target != null && ticket.equals(state.ticket(target))
                    && Looper.myLooper() != Looper.getMainLooper()) {
                AtomicBoolean accepted = new AtomicBoolean();
                boolean ended = LifecycleAwareAlertDialog.haltOnDialog(activity.getLifecycle(), activity,
                        (dialog, builder) -> builder.setTitle(R.string.bqp_continue)
                                .setMessage(activity.getString(target.server ? R.string.bqp_server : R.string.bqp_world,
                                        account.username, target.id, state.version))
                                .setPositiveButton(R.string.bqp_continue, (d, w) -> accepted.set(true))
                                .setNegativeButton(R.string.bqp_menu, null));
                if (!ended && accepted.get() && !busy(activity)) {
                    QuickPlayState.Target latest = read(activity, state);
                    if (latest != null && ticket.equals(state.ticket(latest))) confirmed = latest;
                }
            }
            state.append(args, confirmed);
        } catch (IOException | RuntimeException ignored) {
            // Optional history must not prevent a regular launch.
        }
    }
}
