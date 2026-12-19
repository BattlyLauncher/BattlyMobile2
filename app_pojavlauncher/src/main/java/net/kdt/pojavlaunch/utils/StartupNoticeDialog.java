package net.kdt.pojavlaunch.utils;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.Window;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import androidx.appcompat.app.AppCompatDialog;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.bumptech.glide.Glide;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;

public final class StartupNoticeDialog extends AppCompatDialog {
    private final Activity host;
    private final ImageView poster;
    private final VideoView video;
    private final View play, loading;
    private final boolean withMedia;
    private boolean started;
    private Runnable onVisible;

    void onVisible(Runnable callback) { onVisible = callback; }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && onVisible != null && isShowing() && !host.isFinishing() && !host.isDestroyed()) {
            onVisible.run();
            onVisible = null;
        }
    }

    StartupNoticeDialog(Activity activity, StartupNotices.Notice item) {
        super(activity);
        host = activity;
        supportRequestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_startup_notice);
        setCanceledOnTouchOutside(true);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        getWindow().setDimAmount(0.7f);
        TextView title = findViewById(R.id.notice_title);
        TextView message = findViewById(R.id.notice_message);
        TextView action = findViewById(R.id.notice_action);
        title.setText(item.title);
        message.setText(item.message);
        findViewById(R.id.notice_close).setOnClickListener(v -> dismiss());
        if (item.link.isEmpty() || item.action.isEmpty()) {
            action.setVisibility(View.GONE);
        } else {
            action.setText(item.action);
            action.setOnClickListener(v -> {
                try {
                    Tools.openURL(host, item.link);
                    dismiss();
                } catch (ActivityNotFoundException | SecurityException unavailable) {
                    Toast.makeText(host, item.link, Toast.LENGTH_LONG).show();
                }
            });
        }
        poster = findViewById(R.id.notice_image);
        video = findViewById(R.id.notice_video);
        play = findViewById(R.id.notice_play);
        loading = findViewById(R.id.notice_loading);
        withMedia = !item.image.isEmpty() || !item.video.isEmpty();
        if (!withMedia) {
            findViewById(R.id.notice_media).setVisibility(View.GONE);
            return;
        }
        if (item.image.isEmpty()) {
            Glide.with(host).asBitmap().load(R.drawable.battly_valley).centerCrop().into(poster);
            poster.setColorFilter(0x44081319);
        } else {
            Glide.with(host).asBitmap().load(item.image).fitCenter().error(R.drawable.logo).into(poster);
        }
        if (!item.video.isEmpty()) setupPlayer(item.video);
    }

    private void setupPlayer(String url) {
        play.setVisibility(View.VISIBLE);
        play.setOnClickListener(v -> {
            play.setVisibility(View.GONE);
            if (!started) {
                started = true;
                loading.setVisibility(View.VISIBLE);
                video.setVisibility(View.VISIBLE);
                video.setVideoURI(Uri.parse(url));
            }
            video.start();
        });
        video.setOnPreparedListener(player -> {
            loading.setVisibility(View.GONE);
            poster.setVisibility(View.GONE);
        });
        video.setOnClickListener(v -> pausePlayback());
        video.setOnCompletionListener(mp -> resetPlayback());
        video.setOnErrorListener((mp, what, extra) -> {
            resetPlayback();
            Toast.makeText(host, R.string.battly_update_video_error, Toast.LENGTH_SHORT).show();
            return true;
        });
    }

    public void pausePlayback() {
        if (!started) return;
        video.pause();
        play.setVisibility(View.VISIBLE);
    }

    private void resetPlayback() {
        started = false;
        video.stopPlayback();
        video.setVisibility(View.GONE);
        loading.setVisibility(View.GONE);
        poster.setVisibility(View.VISIBLE);
        play.setVisibility(View.VISIBLE);
    }

    @Override protected void onStart() {
        super.onStart();
        Window window = getWindow();
        DisplayMetrics dm = host.getResources().getDisplayMetrics();
        int width = Math.min(LauncherUi.dp(host, withMedia ? 770 : 476), (int) (dm.widthPixels * 0.9f));
        int height = Math.min(LauncherUi.dp(host, withMedia ? 326 : 268), (int) (dm.heightPixels * 0.86f));
        window.setLayout(width, height);
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
        controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        controller.hide(WindowInsetsCompat.Type.systemBars());
    }

    @Override protected void onStop() {
        video.stopPlayback();
        if (!host.isDestroyed()) Glide.with(host).clear(poster);
        super.onStop();
    }
}
