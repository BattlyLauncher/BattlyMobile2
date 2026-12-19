package net.kdt.pojavlaunch.utils;

import android.app.Activity;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.kdt.mcgui.BattlyProgressTaskView;
import com.kdt.mcgui.DownloadProgressPanel;
import com.kdt.mcgui.ProgressLayout;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.progresskeeper.ProgressListener;
import net.kdt.pojavlaunch.progresskeeper.ProgressState;

import java.util.concurrent.atomic.AtomicBoolean;

public final class JavaRuntimeInstallDialog {
    private JavaRuntimeInstallDialog() {
    }

    public static boolean isJava8Ready() {
        return JREAutoDownloader.isJavaVersionInstalled(8);
    }

    public static void ensureJava8(Activity activity, Runnable afterInstalled) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        if (isJava8Ready()) {
            String jreName = JREAutoDownloader.getCompatibleInstalledJreName(8);
            if (jreName != null) {
                JREAutoDownloader.promoteDefaultRuntimeIfMissing(jreName);
            }
            if (afterInstalled != null) {
                afterInstalled.run();
            }
            return;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            new Controller(activity, afterInstalled).startInstall();
        } else {
            Tools.runOnUiThread(() -> ensureJava8(activity, afterInstalled));
        }
    }

    private static final class Controller {
        private final Activity mActivity;
        private final Runnable mAfterInstalled;
        private final AlertDialog mDialog;
        private final BattlyProgressTaskView mTaskView;
        private final TextView mStatusText;
        private final TextView mRetryButton;
        private final ProgressListener mListener;
        private final AtomicBoolean mCleanedUp = new AtomicBoolean();
        private boolean mInstalling;

        private Controller(Activity activity, Runnable afterInstalled) {
            mActivity = activity;
            mAfterInstalled = afterInstalled;
            ProgressLayout.setProgressMuted(ProgressLayout.UNPACK_RUNTIME, true);

            DownloadProgressPanel panel = new DownloadProgressPanel(activity,
                    R.string.java_runtime_download_title, R.string.java_runtime_download_message);
            mTaskView = panel.task;
            mTaskView.setTaskIcon(R.drawable.bui_cpu);
            mStatusText = new TextView(activity);
            mStatusText.setTextSize(13);
            mStatusText.setTextColor(0xffffa7a7);
            panel.addFooter(mStatusText, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            mRetryButton = LauncherUi.label(activity, activity.getString(R.string.global_retry), 13, 0xff0b2021);
            mRetryButton.setGravity(Gravity.CENTER);
            mRetryButton.setMaxLines(2);
            mRetryButton.setBackgroundResource(R.drawable.bui_play);
            mRetryButton.setPadding(dp(16), 0, dp(16), 0);
            LauncherMotion.press(mRetryButton);
            mRetryButton.setVisibility(View.GONE);
            mRetryButton.setOnClickListener(v -> {
                if (!mInstalling) {
                    startInstall();
                }
            });
            LinearLayout.LayoutParams retryParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(42));
            retryParams.gravity = Gravity.END;
            retryParams.setMargins(0, dp(12), 0, 0);
            panel.addFooter(mRetryButton, retryParams);
            mDialog = panel.createDialog();

            mListener = new ProgressListener() {
                @Override
                public void onProgressStarted() {
                }

                @Override
                public void onProgressUpdated(int progress, int resid, Object... va) {
                    update();
                }

                @Override
                public void onProgressEnded() {
                }
            };
            mDialog.setOnDismissListener(dialog -> cleanup());
            ProgressKeeper.addListener(ProgressLayout.UNPACK_RUNTIME, mListener);
            mDialog.show();
        }

        private void startInstall() {
            mInstalling = true;
            mRetryButton.setVisibility(View.GONE);
            mStatusText.setVisibility(View.GONE);
            mTaskView.setVisibility(View.VISIBLE);
            mTaskView.update(-1, mActivity.getString(R.string.java_runtime_download_waiting));
            JREAutoDownloader.downloadJREAsync(8, new JREAutoDownloader.DownloadCallback() {
                @Override
                public void onSuccess(String jreName) {
                    JREAutoDownloader.promoteDefaultRuntimeIfMissing(jreName);
                    Tools.runOnUiThread(() -> {
                        mInstalling = false;
                        dismiss();
                        if (mAfterInstalled != null && !mActivity.isFinishing()
                                && !mActivity.isDestroyed()) {
                            mAfterInstalled.run();
                        }
                    });
                }

                @Override
                public void onError(Exception e) {
                    ProgressLayout.clearProgress(ProgressLayout.UNPACK_RUNTIME);
                    Tools.runOnUiThread(() -> {
                        mInstalling = false;
                        mTaskView.setVisibility(View.GONE);
                        mStatusText.setVisibility(View.VISIBLE);
                        mStatusText.setText(mActivity.getString(R.string.java_runtime_download_failed,
                                e == null || e.getMessage() == null
                                        ? mActivity.getString(R.string.global_error)
                                        : e.getMessage()));
                        mRetryButton.setVisibility(View.VISIBLE);
                    });
                }
            });
        }

        private void dismiss() {
            try {
                if (!mActivity.isFinishing() && !mActivity.isDestroyed() && mDialog.isShowing()) {
                    mDialog.dismiss();
                }
            } catch (IllegalArgumentException | IllegalStateException exception) {
                android.util.Log.w("BattlyJavaDialog", "Dialog window was already detached", exception);
            } finally {
                cleanup();
            }
        }

        private void cleanup() {
            if (!mCleanedUp.compareAndSet(false, true)) return;
            ProgressKeeper.removeListener(ProgressLayout.UNPACK_RUNTIME, mListener);
            ProgressLayout.setProgressMuted(ProgressLayout.UNPACK_RUNTIME, false);
        }

        private void update() {
            Tools.runOnUiThread(() -> {
                if (!mInstalling || mCleanedUp.get() || mActivity.isFinishing() || mActivity.isDestroyed()) return;
                ProgressState task = ProgressKeeper.current(ProgressLayout.UNPACK_RUNTIME);
                if (task != null) mTaskView.bind(task);
            });
        }

        private int dp(int value) {
            return Math.round(value * mActivity.getResources().getDisplayMetrics().density);
        }
    }
}
