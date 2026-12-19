package net.kdt.pojavlaunch.replay;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.SurfaceTexture;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.Surface;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.RequiresApi;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.customcontrols.ControlLayout;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.utils.BattlyPlusManager;
import net.kdt.pojavlaunch.utils.LauncherUi;

import java.io.IOException;

@RequiresApi(24)
public final class ReplayController implements ReplaySession.Listener {
    private final Activity host;
    private final ControlLayout controls;
    private final FrameLayout root;
    private final SharedPreferences prefs;
    private final Canvas overlay = new Canvas();
    private final boolean cacheControls;
    private ReplaySession session;
    private TextView saveButton;
    private boolean pending, writing;
    private boolean resumeWanted;
    private View pendingSource;
    private int retries;
    private final Runnable retry = this::tryResume;
    private int activeQuality, activeSeconds;
    private boolean activeControls;

    public ReplayController(Activity host, ControlLayout controls, FrameLayout root) {
        this.host = host;
        this.controls = controls;
        this.root = root;
        android.app.ActivityManager am = (android.app.ActivityManager) host.getSystemService(Context.ACTIVITY_SERVICE);
        cacheControls = android.os.Build.VERSION.SDK_INT >= 26 && am != null && !am.isLowRamDevice();
        prefs = host.getSharedPreferences("battly_replay", Context.MODE_PRIVATE);
        resumeWanted = LauncherPreferences.DEFAULT_PREF.getBoolean(LauncherPreferences.REPLAY_AUTO, true);
    }

    private String preset(int n) {
        return host.getString(R.string.replay_preset, ReplaySession.WIDTHS[n], ReplaySession.FPS[n]);
    }

    private static final int[] DURATIONS = {15, 30, 45, 60, 120, 180};

    static int durationIndex(int seconds, boolean plus) {
        for (int i = plus ? 5 : 3; i >= 0; --i) if (DURATIONS[i] <= seconds) return i;
        return 0;
    }

    private String lengthLabel(int seconds) {
        return seconds < 60 ? host.getString(R.string.replay_seconds, seconds)
                : host.getString(R.string.replay_minutes, seconds / 60);
    }

    private int qualityIndex() {
        return Math.max(0, Math.min(ReplaySession.FPS.length - 1, prefs.getInt("quality", 0)));
    }

    private int lengthIndex(boolean plus) {
        return durationIndex(prefs.getInt("seconds", prefs.getBoolean("long", false) ? 30 : 15), plus);
    }

    public void resume(View view) {
        if (!resumeWanted || session != null || pendingSource != null) return;
        pendingSource = view;
        retries = 0;
        view.post(retry);
    }

    private void tryResume() {
        View view = pendingSource;
        if (view == null) return;
        pendingSource = null;
        if (!resumeWanted || host.isDestroyed() || host.isFinishing() || session != null) return;
        // On return from the background Android can recreate the surface after onResume.
        boolean needsPlus = prefs.getInt("seconds", 15) > 60;
        int seconds = DURATIONS[lengthIndex(needsPlus && BattlyPlusManager.isPlus(host))];
        start(view, prefs.getBoolean("controls", false), qualityIndex(), seconds,
                prefs.getBoolean("floatingSave", false), true);
    }

    public void show(View view) {
        if (session != null) {
            Tools.showStyledDialog(Tools.createStyledDialogBuilder(host).setTitle(R.string.replay_title)
                    .setMessage(host.getString(R.string.replay_active, host.getString(activeControls ?
                            R.string.replay_controls : R.string.replay_game), activeSeconds, preset(activeQuality)))
                    .setNeutralButton(R.string.replay_stop, (d, w) -> close())
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.replay_save, (d, w) -> save()));
            return;
        }
        ScrollView scroll = new ScrollView(host);
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = LauncherUi.dp(host, 18);
        box.setPadding(pad, 0, pad, pad / 2);
        scroll.addView(box);
        boolean plus = BattlyPlusManager.isPlus(host);
        String[] durations = new String[plus ? DURATIONS.length : 4];
        for (int i = 0; i < durations.length; ++i) durations[i] = lengthLabel(DURATIONS[i]);
        RadioGroup duration = group(box, R.string.replay_length, lengthIndex(plus), durations);
        RadioGroup mode = group(box, R.string.replay_layer, prefs.getBoolean("controls", false) ? 1 : 0,
                host.getString(R.string.replay_game), host.getString(R.string.replay_controls));
        String[] presets = new String[ReplaySession.FPS.length];
        for (int i = 0; i < presets.length; ++i) presets[i] = preset(i);
        RadioGroup level = group(box, R.string.replay_quality, qualityIndex(), presets);
        CheckBox shortcut = new CheckBox(host);
        shortcut.setButtonDrawable(R.drawable.bui_option_multi_mark);
        shortcut.setButtonTintList(host.getColorStateList(R.color.bui_mark_tint));
        shortcut.setPaddingRelative(LauncherUi.dp(host, 8), 0, 0, 0);
        shortcut.setMinHeight(LauncherUi.dp(host, 44));
        shortcut.setTextSize(13);
        shortcut.setTextColor(0xFFF3F7F9);
        shortcut.setText(R.string.replay_toggle);
        shortcut.setChecked(prefs.getBoolean("floatingSave", false));
        box.addView(shortcut);
        String hint = host.getString(R.string.replay_note);
        if (!plus) hint += " " + host.getString(R.string.replay_plus);
        TextView note = LauncherUi.label(host, hint, 12, 0xFFB4C7CC);
        note.setMaxLines(Integer.MAX_VALUE);
        note.setEllipsize(null);
        box.addView(note);
        Tools.showStyledDialog(Tools.createStyledDialogBuilder(host).setTitle(R.string.replay_title)
                .setView(scroll).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.replay_start, (d, w) -> {
                    if (session != null || host.isFinishing() || host.isDestroyed()) return;
                    boolean include = selected(mode) == 1;
                    int index = selected(level);
                    int length = DURATIONS[selected(duration)];
                    if (length > 60 && !BattlyPlusManager.isPlus(host)) {
                        Toast.makeText(host, R.string.replay_plus, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    prefs.edit().putInt("seconds", length).remove("long").putBoolean("controls", include)
                            .putInt("quality", index).putBoolean("floatingSave", shortcut.isChecked()).apply();
                    resumeWanted = true;
                    start(view, include, index, length, shortcut.isChecked(), false);
                }));
    }

    private RadioGroup group(LinearLayout box, int title, int checked, String... options) {
        TextView heading = LauncherUi.label(host, host.getString(title), 13, LauncherUi.MINT);
        heading.setMaxLines(Integer.MAX_VALUE);
        box.addView(heading);
        RadioGroup group = new RadioGroup(host);
        group.setOrientation(LinearLayout.HORIZONTAL);
        int gap = LauncherUi.dp(host, 6);
        group.setPadding(0, gap, 0, gap);
        for (String option : options) {
            RadioButton radio = new RadioButton(host, null, 0, R.style.BuiToggle);
            radio.setId(View.generateViewId());
            radio.setText(option);
            RadioGroup.LayoutParams params = new RadioGroup.LayoutParams(0, RadioGroup.LayoutParams.MATCH_PARENT, 1);
            if (group.getChildCount() != 0) params.setMarginStart(gap);
            group.addView(radio, params);
        }
        group.check(group.getChildAt(checked).getId());
        box.addView(group);
        return group;
    }

    private int selected(RadioGroup group) {
        return Math.max(0, group.indexOfChild(group.findViewById(group.getCheckedRadioButtonId())));
    }

    static ReplaySession forView(View view, boolean include, int quality, int seconds, ReplaySession.Listener listener) {
        if (view == null || !view.isShown() || view.getWidth() == 0 || view.getHeight() == 0) return null;
        Surface source;
        boolean owned = false;
        if (view instanceof SurfaceView) {
            source = ((SurfaceView) view).getHolder().getSurface();
        } else if (view instanceof TextureView) {
            SurfaceTexture texture = ((TextureView) view).getSurfaceTexture();
            if (texture == null) return null;
            source = new Surface(texture);
            owned = true;
        } else return null;
        if (!source.isValid()) {
            if (owned) source.release();
            return null;
        }
        return new ReplaySession(source, owned, include, view.getWidth(), view.getHeight(), quality,
                seconds, view.getContext().getCacheDir(), listener);
    }

    private void start(View view, boolean include, int quality, int seconds, boolean shortcut, boolean automatic) {
        try {
            session = forView(view, include, quality, seconds, this);
            if (session == null) {
                if (automatic && retries++ < 15) {
                    pendingSource = view;
                    view.postDelayed(retry, 200);
                } else failed();
                return;
            }
            activeControls = include;
            activeQuality = quality;
            activeSeconds = seconds;
            session.begin();
            if (!shortcut) return;
            saveButton = LauncherUi.label(host, lengthLabel(seconds), 12, LauncherUi.MINT);
            saveButton.setGravity(Gravity.CENTER);
            saveButton.setContentDescription(host.getString(R.string.replay_save));
            saveButton.setCompoundDrawablesRelative(LauncherUi.icon(host, R.drawable.bui_history, 16, LauncherUi.MINT),
                    null, null, null);
            int pad = LauncherUi.dp(host, 8);
            saveButton.setPaddingRelative(pad, 0, pad, 0);
            saveButton.setCompoundDrawablePadding(pad / 2);
            saveButton.setBackground(LauncherUi.shape(host, 0xCE101F25, 0x806EF0CA, 7));
            saveButton.setOnClickListener(v -> save());
            saveButton.setOnTouchListener(new ShortcutDrag());
            root.addView(saveButton, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                    LauncherUi.dp(host, 40), Gravity.START | Gravity.TOP));
            saveButton.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                v.setX(prefs.getFloat("x", 0.02f) * Math.max(0, root.getWidth() - v.getWidth()));
                v.setY(prefs.getFloat("y", 0.15f) * Math.max(0, root.getHeight() - v.getHeight()));
            });
        } catch (RuntimeException | OutOfMemoryError e) {
            android.util.Log.w("BattlyReplay", "Starting capture", e);
            failed();
        }
    }

    private final class ShortcutDrag implements View.OnTouchListener {
        private final int slop = ViewConfiguration.get(host).getScaledTouchSlop();
        private float startX, startY, originX, originY;
        private boolean moved;

        @Override public boolean onTouch(View view, MotionEvent event) {
            float dx = event.getRawX() - startX;
            float dy = event.getRawY() - startY;
            int width = Math.max(1, root.getWidth() - view.getWidth());
            int height = Math.max(1, root.getHeight() - view.getHeight());
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    startX = event.getRawX();
                    startY = event.getRawY();
                    originX = view.getX();
                    originY = view.getY();
                    moved = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (Math.abs(dx) > slop || Math.abs(dy) > slop) moved = true;
                    if (moved) {
                        view.setX(Math.max(0, Math.min(width, originX + dx)));
                        view.setY(Math.max(0, Math.min(height, originY + dy)));
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (moved) {
                        prefs.edit().putFloat("x", view.getX() / width)
                                .putFloat("y", view.getY() / height).apply();
                    } else view.performClick();
                    break;
                case MotionEvent.ACTION_CANCEL:
                    view.setX(originX);
                    view.setY(originY);
                    break;
            }
            return true;
        }
    }

    private void save() {
        if (session == null || pending || writing) return;
        pending = true;
        session.save();
    }

    @Override public int gameFps() {
        return net.kdt.pojavlaunch.customcontrols.PerformanceHudStats.getFps();
    }

    @Override public int controlsRevision() {
        return cacheControls ? controls.replayRevision() : -1;
    }

    @Override public void drawControls(Bitmap frame) {
        overlay.setBitmap(frame);
        try {
            controls.drawReplayControls(overlay);
        } finally {
            overlay.setBitmap(null);
        }
    }

    @Override public void snapshot(ReplayEncoder.Clip clip) {
        pending = false;
        if (clip == null) {
            Toast.makeText(host, R.string.replay_waiting, Toast.LENGTH_SHORT).show();
            return;
        }
        writing = true;
        Context app = host.getApplicationContext();
        PojavApplication.sExecutorService.execute(() -> {
            String result;
            try {
                result = app.getString(R.string.replay_saved, ReplayFiles.save(app, clip));
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                android.util.Log.w("BattlyReplay", "Saving clip", e);
                result = app.getString(R.string.replay_save_failed);
            } finally {
                clip.close();
            }
            String message = result;
            host.runOnUiThread(() -> {
                writing = false;
                Toast.makeText(app, message, Toast.LENGTH_SHORT).show();
            });
        });
    }

    @Override public void failed() {
        close();
        Toast.makeText(host, R.string.replay_failed, Toast.LENGTH_LONG).show();
    }

    @Override public void gameClosed() {
        close();
    }

    public void close() {
        resumeWanted = false;
        pause();
    }

    public void pause() {
        if (pendingSource != null) pendingSource.removeCallbacks(retry);
        pendingSource = null;
        if (session != null) session.stop();
        session = null;
        pending = false;
        if (saveButton != null) root.removeView(saveButton);
        saveButton = null;
    }
}
