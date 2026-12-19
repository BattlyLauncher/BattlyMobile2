package net.kdt.pojavlaunch.lifecycle;

import static net.kdt.pojavlaunch.MainActivity.INTENT_MINECRAFT_VERSION;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;

import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.MainActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.lifecycle.ContextExecutor;
import net.kdt.pojavlaunch.lifecycle.ContextExecutorTask;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.tasks.AsyncMinecraftDownloader;
import net.kdt.pojavlaunch.tasks.MinecraftDownloader;
import net.kdt.pojavlaunch.utils.NotificationUtils;

public class ContextAwareDoneListener implements AsyncMinecraftDownloader.DoneListener, ContextExecutorTask {
    private final String mErrorString;
    private final String mNormalizedVersionid;
    private final boolean mWorldsGuest;
    private final String mWorldsContent;

    public ContextAwareDoneListener(Context baseContext, String versionId) {
        this(baseContext, versionId, false);
    }

    public ContextAwareDoneListener(Context baseContext, String versionId, boolean worldsGuest) {
        this(baseContext, versionId, worldsGuest ? "" : null);
    }

    public ContextAwareDoneListener(Context baseContext, String versionId, String guestContent) {
        this.mErrorString = baseContext.getString(R.string.mc_download_failed);
        this.mNormalizedVersionid = versionId;
        this.mWorldsGuest = guestContent != null;
        this.mWorldsContent = guestContent;
    }

    private Intent createGameStartIntent(Context context) {
        Intent mainIntent = new Intent(context, MainActivity.class);
        mainIntent.putExtra(INTENT_MINECRAFT_VERSION, mNormalizedVersionid);
        mainIntent.putExtra(MainActivity.INTENT_WORLDS_GUEST, mWorldsGuest);
        mainIntent.putExtra(MainActivity.INTENT_WORLDS_CONTENT, mWorldsContent);
        mainIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return mainIntent;
    }

    @Override
    public void onDownloadDone() {
        ProgressKeeper.waitUntilDone(()->ContextExecutor.execute(this));
    }

    @Override
    public void onDownloadFailed(Throwable throwable) {
        ExtraCore.setValue(ExtraConstants.LAUNCH_GAME_UI_RESET, true);
        if (throwable instanceof MinecraftDownloader.OfflineVersionUnavailable) {
            Tools.showErrorRemote(throwable);
        } else {
            Tools.showErrorRemote(mErrorString, throwable);
        }
    }

    @Override
    public void executeWithActivity(Activity activity) {
        try {
            Intent gameStartIntent = createGameStartIntent(activity);
            LauncherActivity.markGameSessionStarting(activity, mNormalizedVersionid);
            activity.startActivity(gameStartIntent);
            // Keep the launcher Activity in the task. Minecraft runs in :game, so Android can
            // reclaim the launcher process while the game is active and recreate it afterwards.
            // Finishing and killing it here left users on the system home screen whenever the
            // JVM terminated through System.exit(), before JREUtils could report the exit code.
        } catch (Throwable e) {
            Tools.showError(activity.getBaseContext(), e);
        }
    }

    @Override
    public void executeWithApplication(Context context) {
        Intent gameStartIntent = createGameStartIntent(context);
        // Since the game is a separate process anyway, it does not matter if it gets invoked
        // from somewhere other than the launcher activity.
        // The only problem may arise if the launcher starts doing something when the user starts the notification.
        // So, the notification is automatically removed once there are tasks ongoing in the ProgressKeeper
        NotificationUtils.sendBasicNotification(context,
                R.string.notif_download_finished,
                R.string.notif_download_finished_desc,
                gameStartIntent,
                NotificationUtils.PENDINGINTENT_CODE_GAME_START,
                NotificationUtils.NOTIFICATION_ID_GAME_START
        );
        // You should keep yourself safe, NOW!
        // otherwise android does weird things...
    }
}
