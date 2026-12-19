package net.kdt.pojavlaunch.services;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.Process;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.kdt.mcgui.ProgressLayout;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.progresskeeper.ProgressState;
import net.kdt.pojavlaunch.progresskeeper.TaskCountListener;
import net.kdt.pojavlaunch.utils.NotificationUtils;

import java.util.List;

/**
 * Lazy service which allows the process not to get killed.
 * Can be created from context, can be killed statically
 */
public class ProgressService extends Service implements TaskCountListener {

    private NotificationManagerCompat notificationManagerCompat;

    /** Simple wrapper to start the service */
    public static void startService(Context context){
        Intent intent = new Intent(context, ProgressService.class);
        ContextCompat.startForegroundService(context, intent);
    }

    private NotificationCompat.Builder mNotificationBuilder;

    @Override
    public void onCreate() {
        Tools.buildNotificationChannel(getApplicationContext());
        notificationManagerCompat = NotificationManagerCompat.from(getApplicationContext());
        Intent killIntent = new Intent(getApplicationContext(), ProgressService.class);
        killIntent.putExtra("kill", true);
        PendingIntent pendingKillIntent = PendingIntent.getService(this, NotificationUtils.PENDINGINTENT_CODE_KILL_PROGRESS_SERVICE
                , killIntent, Build.VERSION.SDK_INT >=23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        mNotificationBuilder = new NotificationCompat.Builder(this, getString(R.string.notif_channel_id))
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.launcher_progress_close), pendingKillIntent)
                .setSmallIcon(R.drawable.notif_icon)
                .setNotificationSilent();
    }

    private void updateNotificationText(int taskCount) {
        List<ProgressState> tasks = ProgressKeeper.snapshot();
        if (taskCount == 0 || tasks.isEmpty()) {
            mNotificationBuilder.setContentTitle(getString(R.string.battly_in_app_title))
                    .setContentText(getString(R.string.launcher_progress_finished));
            return;
        }
        // Only task count changes trigger updates, so avoid transient filenames and percentages.
        mNotificationBuilder.setContentTitle(getString(taskTitle(tasks.get(0).key)))
                .setContentText(getResources().getQuantityString(
                        R.plurals.launcher_progress_close_warning, taskCount, taskCount));
    }

    @StringRes
    private static int taskTitle(String key) {
        if (ProgressLayout.DOWNLOAD_MINECRAFT.equals(key)) return R.string.launcher_starting_hint;
        if (ProgressLayout.INSTALL_MODPACK.equals(key)) return R.string.battly_plus_install_block_title;
        if (ProgressLayout.UNPACK_RUNTIME.equals(key)) return R.string.launcher_progress_java;
        if (ProgressLayout.DOWNLOAD_VERSION_LIST.equals(key)) return R.string.launcher_progress_versions;
        if (ProgressLayout.AUTHENTICATE_MICROSOFT.equals(key)) return R.string.launcher_progress_sign_in;
        if (ProgressLayout.EXTRACT_COMPONENTS.equals(key) || ProgressLayout.EXTRACT_SINGLE_FILES.equals(key))
            return R.string.launcher_progress_files;
        return R.string.battly_in_app_title;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if(intent != null) {
            if(intent.getBooleanExtra("kill", false)) {
                stopSelf(); // otherwise Android tries to restart the service since it "crashed"
                Process.killProcess(Process.myPid());
                return START_NOT_STICKY;
            }
        }
        Log.d("ProgressService", "Started!");
        updateNotificationText(ProgressKeeper.getTaskCount());
        Notification notification = mNotificationBuilder.build();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NotificationUtils.NOTIFICATION_ID_PROGRESS_SERVICE, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(NotificationUtils.NOTIFICATION_ID_PROGRESS_SERVICE, notification);
        }
        if(ProgressKeeper.getTaskCount() < 1) stopSelf();
        else ProgressKeeper.addTaskCountListener(this, false);

        return START_NOT_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        ProgressKeeper.removeTaskCountListener(this);
    }

    @Override
    public void onUpdateTaskCount(int taskCount) {
        Tools.MAIN_HANDLER.post(()->{
            if(taskCount > 0) {
                updateNotificationText(taskCount);
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                        || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                        == PackageManager.PERMISSION_GRANTED) {
                    notificationManagerCompat.notify(NotificationUtils.NOTIFICATION_ID_PROGRESS_SERVICE,
                            mNotificationBuilder.build());
                }
            }else{
                stopSelf();
            }
        });
    }
}
