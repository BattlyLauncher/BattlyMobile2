package net.kdt.pojavlaunch.utils;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.VideoView;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;

import java.util.Locale;

public final class BattlyUpdateVideoDialog {
    private static final String PREF_UPDATE_VIDEO_SEEN = "battly_update_video_seen_2_4_estreno";
    private static final long ACTION_AUTO_HIDE_MS = 2600L;
    private static final String VIDEO_PREFIX =
            "https://cdn.battlylauncher.com/public/mobile/onboarding/battly-mobile-v2.4-estreno-";

    private BattlyUpdateVideoDialog() {
    }

    static String videoUrl(Locale systemLocale) {
        return VIDEO_PREFIX + (systemLocale != null && "es".equals(systemLocale.getLanguage())
                ? "es.mp4" : "en.mp4");
    }

    public static void showIfNeeded(Activity activity) {
        showIfNeeded(activity, null);
    }

    public static boolean pending(Activity activity) {
        return !BattlyOfflineMode.isOffline(activity)
                && !activity.getSharedPreferences(BattlyPlusManager.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(PREF_UPDATE_VIDEO_SEEN, false);
    }

    public static void showIfNeeded(Activity activity, Runnable afterDone) {
        if (activity == null || activity.isFinishing()) {
            runAfterDone(afterDone);
            return;
        }
        if (!pending(activity)) {
            runAfterDone(afterDone);
            return;
        }
        SharedPreferences prefs = activity.getSharedPreferences(BattlyPlusManager.PREFS_NAME, Context.MODE_PRIVATE);
        Tools.runOnUiThread(() -> show(activity, prefs, afterDone));
    }

    private static void show(Activity activity, SharedPreferences prefs, Runnable afterDone) {
        if (activity.isFinishing()) {
            runAfterDone(afterDone);
            return;
        }
        if (prefs.getBoolean(PREF_UPDATE_VIDEO_SEEN, false)) {
            runAfterDone(afterDone);
            return;
        }

        FrameLayout root = new FrameLayout(activity);
        root.setBackgroundColor(Color.BLACK);

        VideoView videoView = new VideoView(activity);
        root.addView(videoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        ProgressBar progressBar = new ProgressBar(activity);
        progressBar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(LauncherUi.MINT));
        root.addView(progressBar, new FrameLayout.LayoutParams(
                dp(activity, 32), dp(activity, 32), Gravity.CENTER));

        Button actions = skipButton(activity);
        FrameLayout.LayoutParams placement = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        placement.topMargin = dp(activity, 12);
        placement.setMarginEnd(dp(activity, 20));
        root.addView(actions, placement);

        Dialog dialog = new Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dialog.setContentView(root);
        dialog.setCanceledOnTouchOutside(false);

        Handler handler = new Handler(Looper.getMainLooper());
        Runnable hideActions = () -> hideActions(actions);
        Runnable showActions = () -> {
            showActions(actions);
            handler.removeCallbacks(hideActions);
            handler.postDelayed(hideActions, ACTION_AUTO_HIDE_MS);
        };
        View.OnTouchListener revealActions = (v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                showActions.run();
                hideSystemUi(dialog);
            }
            return false;
        };
        root.setOnTouchListener(revealActions);
        videoView.setOnTouchListener(revealActions);

        final boolean[] dismissing = {false};
        actions.setOnClickListener(v -> closeVideoDialog(dialog, root, dismissing, false));

        Runnable abort = () -> closeVideoDialog(dialog, root, dismissing, false);
        videoView.setOnPreparedListener(mp -> {
            if (dismissing[0] || !dialog.isShowing()) return;
            handler.removeCallbacks(abort);
            progressBar.setVisibility(View.GONE);
            videoView.start();
            showActions.run();
        });
        videoView.setOnCompletionListener(mp -> {
            if (dismissing[0] || !dialog.isShowing() || activity.isFinishing() || activity.isDestroyed()) return;
            CreatorCampaign campaign = CreatorCampaign.active(activity);
            if (campaign == null || campaign.trailer == null
                    || prefs.getString("creator_trailer_seen", "").equals(campaign.id)) {
                closeVideoDialog(dialog, root, dismissing, true);
                return;
            }
            dismissing[0] = true;
            handler.removeCallbacksAndMessages(null);
            videoView.stopPlayback();
            root.setOnTouchListener(null);
            root.removeAllViews();
            LauncherMotion.resume(root.getRootView());
            View invitation = new CreatorViews(activity, campaign).invitation(
                    () -> dismissOnReturn(activity, dialog), dialog::dismiss);
            root.addView(invitation, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            LauncherMotion.section(invitation);
            prefs.edit().putString("creator_trailer_seen", campaign.id).apply();
        });
        videoView.setOnErrorListener((mp, what, extra) -> {
            abort.run();
            return true;
        });

        dialog.setOnShowListener(d -> {
            Window window = dialog.getWindow();
            if (window != null) {
                window.setBackgroundDrawable(new ColorDrawable(Color.BLACK));
                window.getDecorView().setPadding(0, 0, 0, 0);
                window.setGravity(Gravity.CENTER);
                window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            }
            hideSystemUi(dialog);
        });
        dialog.setOnDismissListener(d -> {
            handler.removeCallbacksAndMessages(null);
            videoView.stopPlayback();
            if (!activity.isFinishing() && !activity.isDestroyed()) runAfterDone(afterDone);
        });
        if (activity.isDestroyed()) return;
        dialog.show();
        hideSystemUi(dialog);
        prefs.edit().putBoolean(PREF_UPDATE_VIDEO_SEEN, true).apply();
        handler.postDelayed(abort, 10000L);
        try {
            videoView.setVideoURI(android.net.Uri.parse(videoUrl(LocaleUtils.getCurrentLocale(activity))));
        } catch (RuntimeException unavailable) {
            abort.run();
        }
    }

    // Let YouTube come to the foreground before continuing with the next startup activity.
    private static void dismissOnReturn(Activity activity, Dialog dialog) {
        if (!(activity instanceof androidx.lifecycle.LifecycleOwner)) {
            dialog.dismiss();
            return;
        }
        androidx.lifecycle.Lifecycle lifecycle = ((androidx.lifecycle.LifecycleOwner) activity).getLifecycle();
        lifecycle.addObserver(new androidx.lifecycle.DefaultLifecycleObserver() {
            private boolean left;
            @Override public void onPause(androidx.lifecycle.LifecycleOwner owner) {
                left = true;
            }
            @Override public void onResume(androidx.lifecycle.LifecycleOwner owner) {
                if (!left) return;
                lifecycle.removeObserver(this);
                if (dialog.isShowing()) dialog.dismiss();
            }
        });
    }

    private static void hideSystemUi(Dialog dialog) {
        if (dialog == null || dialog.getWindow() == null) {
            return;
        }
        View decorView = dialog.getWindow().getDecorView();
        decorView.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    private static void closeVideoDialog(Dialog dialog, View root, boolean[] dismissing, boolean fade) {
        if (dismissing[0]) {
            return;
        }
        dismissing[0] = true;
        if (!fade) {
            dialog.dismiss();
            return;
        }
        root.animate()
                .alpha(0f)
                .setDuration(520)
                .withEndAction(dialog::dismiss)
                .start();
    }

    private static void hideActions(View actions) {
        if (actions.getVisibility() != View.VISIBLE) {
            return;
        }
        actions.animate()
                .alpha(0f)
                .setDuration(220)
                .withEndAction(() -> actions.setVisibility(View.INVISIBLE))
                .start();
    }

    private static void showActions(View actions) {
        actions.animate().cancel();
        actions.setVisibility(View.VISIBLE);
        actions.animate().alpha(1f).setDuration(160).start();
    }


    private static void runAfterDone(Runnable afterDone) {
        if (afterDone != null) {
            Tools.runOnUiThread(afterDone);
        }
    }

    private static Button skipButton(Activity activity) {
        Button button = new Button(activity);
        button.setText(R.string.onboarding_action_skip);
        button.setAllCaps(false);
        button.setSingleLine(false);
        button.setTextSize(13);
        button.setTextColor(Color.WHITE);
        button.setBackgroundTintList(null);
        button.setBackground(LauncherUi.shape(activity, 0xb010191f, 0x55ffffff, 6));
        button.setMinWidth(dp(activity, 96));
        button.setMinimumHeight(0);
        button.setMinHeight(dp(activity, 42));
        button.setPadding(dp(activity, 14), dp(activity, 8), dp(activity, 14), dp(activity, 8));
        LauncherMotion.press(button);
        return button;
    }

    private static int dp(Activity activity, int value) {
        return LauncherUi.dp(activity, value);
    }
}
