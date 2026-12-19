package com.kdt.mcgui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Build;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.progresskeeper.ProgressState;
import net.kdt.pojavlaunch.progresskeeper.TransferProgress;
import net.kdt.pojavlaunch.utils.LauncherUi;

import java.text.NumberFormat;
import java.util.IllegalFormatException;
import java.util.Objects;

public final class BattlyProgressTaskView extends LinearLayout {
    private final Display mDisplay;
    private final TextView mPending;

    public BattlyProgressTaskView(@NonNull Context context) {
        super(context);
        LayoutInflater.from(context).inflate(R.layout.view_battly_progress_task, this, true);
        mDisplay = new Display(findViewById(R.id.progress_task_icon), findViewById(R.id.progress_task_title),
                findViewById(R.id.progress_task_bar), findViewById(R.id.progress_task_percent),
                findViewById(R.id.progress_task_details));
        mPending = findViewById(R.id.progress_task_pending);
    }

    public void setTaskIcon(@DrawableRes int icon) {
        mDisplay.setIcon(icon);
    }

    public void bind(ProgressState task) {
        if (!mDisplay.bind(task)) return;
        TransferProgress transfer = task.transfer;
        boolean queued = transfer != null && transfer.pending > 0 && !TextUtils.isEmpty(transfer.nextFile);
        mPending.setVisibility(queued ? VISIBLE : GONE);
        if (queued) setTextIfChanged(mPending, getContext().getString(R.string.download_queue_pending,
                transfer.pending, transfer.nextFile));
    }

    @DrawableRes private static int iconFor(ProgressState task) {
        if (ProgressLayout.UNPACK_RUNTIME.equals(task.key)) return R.drawable.bui_cpu;
        if (ProgressLayout.AUTHENTICATE_MICROSOFT.equals(task.key)) return R.drawable.bui_users_round;
        if (ProgressLayout.DOWNLOAD_VERSION_LIST.equals(task.key)) return R.drawable.bui_globe;
        if (task.resid == R.string.modloader_installing || task.resid == R.string.installer_internal_running)
            return R.drawable.bui_wrench;
        if (task.resid == R.string.newdl_extracting_native_libraries
                || ProgressLayout.EXTRACT_COMPONENTS.equals(task.key)
                || ProgressLayout.EXTRACT_SINGLE_FILES.equals(task.key)) return R.drawable.bui_folder_open;
        if (ProgressLayout.INSTALL_MODPACK.equals(task.key)) return R.drawable.bui_boxes;
        if (ProgressLayout.DOWNLOAD_MINECRAFT.equals(task.key)) return R.drawable.bui_gamepad_2;
        return R.drawable.bui_cloud_download;
    }

    static int percent(ProgressState task) {
        // These phases publish fixed milestones, not measured percentages.
        if (task.resid == R.string.global_unpacking || task.resid == R.string.modloader_installing
                || task.resid == R.string.modpack_import_finalizing) return -1;
        if (task.transfer == null && task.progress == 0) return -1;
        return task.progress;
    }

    public void update(int progress, String title) {
        mPending.setVisibility(GONE);
        mDisplay.reset(title, progress);
    }

    private static void setTextIfChanged(TextView view, String text) {
        if (!TextUtils.equals(view.getText(), text)) view.setText(text);
    }

    static String status(Context context, ProgressState task) {
        if (task.resid != -1) {
            try {
                return context.getString(task.resid, task.varArg);
            } catch (IllegalFormatException e) {
                return context.getString(R.string.progresslayout_title);
            }
        }
        if (task.varArg != null && task.varArg.length > 0 && task.varArg[0] != null) {
            return String.valueOf(task.varArg[0]);
        }
        return context.getString(ProgressLayout.AUTHENTICATE_MICROSOFT.equals(task.key)
                ? R.string.launcher_status_microsoft : R.string.global_waiting);
    }

    private static String rate(Context context, TransferProgress transfer) {
        if (transfer == null) return null;
        long speed = transfer.bytesPerSecond();
        if (speed <= 0) return null;
        String rate = context.getString(R.string.download_queue_speed, Formatter.formatShortFileSize(context, speed));
        long remaining = transfer.remainingSeconds();
        return remaining == 0 ? rate : context.getString(R.string.download_queue_eta, rate,
                DateUtils.formatElapsedTime(remaining));
    }

    @Override protected void onDetachedFromWindow() {
        mDisplay.stop();
        super.onDetachedFromWindow();
    }

    /** The folded strip and the rows use the same sample, including its expiry and retry semantics. */
    static final class Display {
        private final ImageView icon;
        private final TextView title, label, details;
        private final ProgressBar bar;
        private final NumberFormat percentFormat = NumberFormat.getPercentInstance();
        private final Runnable expire = this::expireRate;
        private ProgressState task;
        private int currentIcon;

        Display(ImageView icon, TextView title, ProgressBar bar, TextView label, TextView details) {
            this.icon = icon;
            this.title = title;
            this.bar = bar;
            this.label = label;
            this.details = details;
        }

        void setIcon(@DrawableRes int resource) {
            if (currentIcon == resource) return;
            currentIcon = resource;
            int ink = LauncherUi.MINT, tile = 0xff203d3a;
            if (resource == R.drawable.bui_cpu || resource == R.drawable.bui_wrench) {
                ink = 0xffffce89;
                tile = 0xff403327;
            } else if (resource == R.drawable.bui_boxes || resource == R.drawable.bui_folder_open) {
                ink = 0xff9dd6ff;
                tile = 0xff20394c;
            }
            icon.setImageResource(resource);
            icon.setImageTintList(ColorStateList.valueOf(ink));
            icon.setBackgroundTintList(ColorStateList.valueOf(tile));
        }

        boolean bind(ProgressState next) {
            if (task == next) return false;
            boolean samePhase = task != null && task.key.equals(next.key) && task.resid == next.resid
                    && Objects.equals(task.destination, next.destination);
            task = next;
            setIcon(iconFor(next));
            setTextIfChanged(title, status(title.getContext(), next));
            showProgress(percent(next), samePhase);
            showMetrics();
            return true;
        }

        void reset(String text, int progress) {
            task = null;
            setTextIfChanged(title, text);
            showProgress(progress, false);
            showMetrics();
        }

        void showQueueTitle() {
            if (bar.getVisibility() == GONE) return;
            setIcon(R.drawable.bui_download);
            reset(title.getContext().getString(R.string.progresslayout_title), -1);
            bar.setVisibility(GONE);
        }

        private void showProgress(int progress, boolean samePhase) {
            bar.setVisibility(VISIBLE);
            boolean known = progress >= 0 && progress <= 100;
            boolean wasKnown = bar.isEnabled();
            // A disabled track is dashed and static. No indeterminate animator while waiting.
            bar.setEnabled(known);
            label.setVisibility(known ? VISIBLE : GONE);
            if (!known) {
                bar.setProgress(0);
                return;
            }
            int previous = bar.getProgress();
            if (samePhase && wasKnown && previous == progress) return;
            if (Build.VERSION.SDK_INT >= 24 && samePhase && wasKnown && progress > previous && bar.isShown()) {
                bar.setProgress(progress, true);
            } else {
                bar.setProgress(progress);
            }
            setTextIfChanged(label, percentFormat.format(progress / 100d));
        }

        void showMetrics() {
            details.removeCallbacks(expire);
            TransferProgress transfer = task == null ? null : task.transfer;
            if (transfer == null) {
                details.setVisibility(GONE);
                return;
            }
            Context context = details.getContext();
            String amount = Formatter.formatShortFileSize(context, transfer.processed);
            if (transfer.total > 0 && transfer.processed <= transfer.total) {
                amount = context.getString(R.string.download_queue_amount, amount,
                        Formatter.formatShortFileSize(context, transfer.total));
            }
            String rate = rate(context, transfer);
            String metrics = rate == null ? amount : context.getString(R.string.download_queue_metrics, amount, rate);
            if (rate != null && details.getMaxLines() == 1
                    && details.getPaint().measureText(metrics) > details.getMaxWidth()) {
                metrics = rate;
            }
            setTextIfChanged(details, metrics);
            details.setVisibility(VISIBLE);
            if (rate != null) details.postDelayed(expire, 1000);
        }

        private void expireRate() {
            if (task == null || task.transfer == null) return;
            if (task.transfer.bytesPerSecond() > 0) details.postDelayed(expire, 1000);
            else showMetrics();
        }

        void stop() {
            details.removeCallbacks(expire);
            task = null;
        }
    }
}
