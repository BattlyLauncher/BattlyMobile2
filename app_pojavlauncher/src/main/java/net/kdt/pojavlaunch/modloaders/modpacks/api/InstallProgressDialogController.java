package net.kdt.pojavlaunch.modloaders.modpacks.api;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Button;

import androidx.appcompat.app.AlertDialog;

import com.kdt.mcgui.BattlyProgressTaskView;
import com.kdt.mcgui.DownloadProgressPanel;
import com.kdt.mcgui.ProgressLayout;
import com.google.android.gms.ads.nativead.NativeAd;
import com.google.android.gms.ads.nativead.NativeAdView;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.BattlyNativeAdHelper;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.progresskeeper.ProgressListener;
import net.kdt.pojavlaunch.progresskeeper.ProgressState;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class InstallProgressDialogController {
    private final Activity mActivity;
    private final AlertDialog mDialog;
    private final BattlyProgressTaskView mTaskView;
    private final ProgressListener mListener;
    private final AtomicBoolean mCleanedUp = new AtomicBoolean();
    private NativeAd mNativeAd;

    public static InstallProgressDialogController show(Context context, boolean showNativeAd) {
        if (!(context instanceof Activity)) {
            return null;
        }
        Activity activity = (Activity) context;
        if (activity.isFinishing() || activity.isDestroyed()) {
            return null;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return new InstallProgressDialogController(activity, showNativeAd);
        }
        InstallProgressDialogController[] holder = new InstallProgressDialogController[1];
        CountDownLatch latch = new CountDownLatch(1);
        Tools.runOnUiThread(() -> {
            if (!activity.isFinishing() && !activity.isDestroyed()) {
                holder[0] = new InstallProgressDialogController(activity, showNativeAd);
            }
            latch.countDown();
        });
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                return null;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return holder[0];
    }

    private InstallProgressDialogController(Activity activity, boolean showNativeAd) {
        mActivity = activity;
        ProgressLayout.setProgressMuted(ProgressLayout.INSTALL_MODPACK, true);

        DownloadProgressPanel panel = new DownloadProgressPanel(activity,
                R.string.battly_plus_install_block_title, R.string.battly_plus_install_block_message);
        mTaskView = panel.task;
        mTaskView.setTaskIcon(R.drawable.bui_boxes);
        mTaskView.update(-1, activity.getString(R.string.global_waiting));

        LinearLayout adContainer = new LinearLayout(activity);
        adContainer.setVisibility(android.view.View.GONE);
        LinearLayout.LayoutParams adParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        adParams.topMargin = dp(14);
        panel.addFooter(adContainer, adParams);
        mDialog = panel.createDialog();

        mListener = new ProgressListener() {
            private boolean mStarted;

            @Override
            public void onProgressStarted() {
                mStarted = true;
            }

            @Override
            public void onProgressUpdated(int progress, int resid, Object... va) {
                update();
            }

            @Override
            public void onProgressEnded() {
                if (mStarted) {
                    dismiss();
                }
            }
        };
        mDialog.setOnDismissListener(dialog -> cleanup());
        ProgressKeeper.addListener(ProgressLayout.INSTALL_MODPACK, mListener);
        mDialog.show();
        if (showNativeAd) {
            loadNativeAd(adContainer);
        }
    }

    private void loadNativeAd(LinearLayout container) {
        BattlyNativeAdHelper.load(mActivity, mActivity.getString(R.string.battly_modpack_native_ad_unit_id),
                () -> !mCleanedUp.get(), new BattlyNativeAdHelper.Callback() {
                    @Override public void onLoaded(NativeAd nativeAd) {
                        if (!mDialog.isShowing()) {
                            nativeAd.destroy();
                            return;
                        }
                        if (mNativeAd != null) mNativeAd.destroy();
                        mNativeAd = nativeAd;
                        container.removeAllViews();
                        container.addView(createNativeAdView(nativeAd));
                        container.setVisibility(android.view.View.VISIBLE);
                    }

                    @Override public void onFailed() {
                        if (mDialog.isShowing()) container.setVisibility(android.view.View.GONE);
                    }
                });
    }

    private NativeAdView createNativeAdView(NativeAd nativeAd) {
        NativeAdView adView = new NativeAdView(mActivity);
        adView.setBackgroundResource(R.drawable.download_queue_surface);
        LinearLayout row = new LinearLayout(mActivity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(9), dp(12), dp(9));
        adView.addView(row, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        ImageView icon = new ImageView(mActivity);
        if (nativeAd.getIcon() != null) {
            icon.setImageDrawable(nativeAd.getIcon().getDrawable());
        }
        row.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));
        adView.setIconView(icon);

        LinearLayout copy = new LinearLayout(mActivity);
        copy.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        copyParams.setMargins(dp(10), 0, dp(10), 0);
        row.addView(copy, copyParams);

        TextView headline = text(nativeAd.getHeadline(), 14, true, 0xFFFFFFFF);
        headline.setMaxLines(1);
        headline.setEllipsize(android.text.TextUtils.TruncateAt.END);
        copy.addView(headline);
        adView.setHeadlineView(headline);

        TextView body = text(nativeAd.getBody(), 12, false, 0xFFC4CFD5);
        body.setMaxLines(2);
        body.setEllipsize(android.text.TextUtils.TruncateAt.END);
        copy.addView(body);
        adView.setBodyView(body);

        String label = nativeAd.getCallToAction();
        if (label != null && !label.trim().isEmpty()) {
            Button action = new Button(mActivity);
            action.setMinWidth(dp(88));
            action.setMaxWidth(dp(144));
            action.setMinHeight(dp(44));
            action.setMaxLines(2);
            action.setEllipsize(android.text.TextUtils.TruncateAt.END);
            action.setLetterSpacing(0);
            action.setAllCaps(false);
            action.setText(label);
            action.setBackgroundTintList(null);
            action.setTextSize(12);
            action.setTextColor(0xFF0E1B24);
            action.setBackgroundResource(R.drawable.bui_play);
            action.setPadding(dp(12), dp(6), dp(12), dp(6));
            row.addView(action, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            adView.setCallToActionView(action);
        }
        adView.setNativeAd(nativeAd);
        return adView;
    }

    public void dismiss() {
        Tools.runOnUiThread(() -> {
            try {
                if (!mActivity.isFinishing() && !mActivity.isDestroyed() && mDialog.isShowing()) {
                    mDialog.dismiss();
                }
            } catch (IllegalArgumentException | IllegalStateException exception) {
                android.util.Log.w("BattlyInstallDialog", "Dialog window was already detached", exception);
            } finally {
                cleanup();
            }
        });
    }

    private void cleanup() {
        if (!mCleanedUp.compareAndSet(false, true)) return;
        ProgressKeeper.removeListener(ProgressLayout.INSTALL_MODPACK, mListener);
        ProgressLayout.setProgressMuted(ProgressLayout.INSTALL_MODPACK, false);
        if (mNativeAd != null) {
            mNativeAd.destroy();
            mNativeAd = null;
        }
    }

    private void update() {
        Tools.runOnUiThread(() -> {
            if (mCleanedUp.get() || mActivity.isFinishing() || mActivity.isDestroyed()) return;
            ProgressState task = ProgressKeeper.current(ProgressLayout.INSTALL_MODPACK);
            if (task != null) mTaskView.bind(task);
        });
    }

    private TextView text(String value, int sp, boolean bold, int color) {
        TextView textView = new TextView(mActivity);
        textView.setText(value);
        textView.setTextSize(sp);
        textView.setTextColor(color);
        if (bold) {
            textView.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return textView;
    }

    private int dp(int value) {
        return Math.round(value * mActivity.getResources().getDisplayMetrics().density);
    }
}
