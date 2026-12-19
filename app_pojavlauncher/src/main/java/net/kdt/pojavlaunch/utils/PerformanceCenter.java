package net.kdt.pojavlaunch.utils;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.customcontrols.PerformanceHudStats;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static net.kdt.pojavlaunch.utils.LauncherUi.MINT;
import static net.kdt.pojavlaunch.utils.LauncherUi.MUTED;

/** In-game monitor. The popup does not take keyboard focus away from Minecraft. */
public final class PerformanceCenter implements Application.ActivityLifecycleCallbacks {
    private final Activity activity;
    private final View anchor;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final PerformanceCenterStats stats = new PerformanceCenterStats();
    private PerformanceCenterDevice device = new PerformanceCenterDevice();
    private final PopupWindow window;
    private final TextView title, fps, summary, stability, ram, temperature, drain, advice;
    private final ImageButton toggle;
    private final ScrollView scroll;
    private final LinearLayout readings, headline;
    private final PerformanceCenterGraph graph;
    private boolean compact;
    private boolean reading;
    private int ticks;

    public static void show(Activity activity) {
        activity.runOnUiThread(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            View anchor = activity.getWindow().getDecorView();
            if (!anchor.isAttachedToWindow() || anchor.getTag(R.id.performance_center_window) != null) return;
            new PerformanceCenter(activity, anchor).open();
        });
    }

    private PerformanceCenter(Activity activity, View anchor) {
        this.activity = activity;
        this.anchor = anchor;
        LinearLayout panel = column();
        panel.setBackgroundResource(R.drawable.bg_battly_popup);
        panel.setPadding(dp(14), dp(2), dp(14), dp(12));
        window = new PopupWindow(panel, width(), WRAP_CONTENT, false);
        window.setElevation(dp(6));
        window.setAnimationStyle(0);

        LinearLayout header = row(panel);
        title = label(16, 0xffffffff);
        title.setText(R.string.performance_center_title);
        LauncherUi.title(title);
        header.addView(title, weighted());
        toggle = button(header, R.drawable.bui_chevron_down, R.string.performance_center_collapse);
        toggle.setRotation(180);
        toggle.setOnClickListener(v -> toggleSize());
        button(header, R.drawable.ic_close_white, R.string.performance_center_close)
                .setOnClickListener(v -> window.dismiss());

        scroll = new ScrollView(activity);
        panel.addView(scroll, new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, 1));
        LinearLayout body = column();
        scroll.addView(body, MATCH_PARENT, WRAP_CONTENT);
        headline = row(body);
        fps = label(20, MINT);
        LauncherUi.title(fps);
        headline.addView(fps, WRAP_CONTENT, WRAP_CONTENT);
        summary = label(12, MUTED);
        summary.setGravity(Gravity.END);
        summary.setPaddingRelative(dp(8), 0, 0, 0);
        headline.addView(summary, weighted());
        graph = new PerformanceCenterGraph(activity, stats);
        body.addView(graph, MATCH_PARENT, dp(68));

        readings = column();
        readings.setPadding(0, dp(6), 0, 0);
        body.addView(readings, MATCH_PARENT, WRAP_CONTENT);
        stability = metric(R.string.performance_center_stability, R.drawable.bui_monitor);
        ram = metric(R.string.performance_center_ram, R.drawable.bui_cpu);
        temperature = metric(R.string.performance_center_battery, R.drawable.bui_thermometer);
        drain = metric(R.string.performance_center_drain, R.drawable.bui_zap);
        advice = label(13, MINT);
        advice.setPadding(0, dp(6), 0, 0);
        readings.addView(advice, MATCH_PARENT, WRAP_CONTENT);
    }

    private void open() {
        try {
            window.showAtLocation(anchor, Gravity.TOP | Gravity.END, dp(10), dp(8));
        } catch (WindowManager.BadTokenException ignored) {
            worker.shutdownNow();
            return;
        }
        anchor.setTag(R.id.performance_center_window, window);
        activity.getApplication().registerActivityLifecycleCallbacks(this);
        window.setOnDismissListener(() -> {
            ui.removeCallbacksAndMessages(null);
            worker.shutdownNow();
            activity.getApplication().unregisterActivityLifecycleCallbacks(this);
            anchor.setTag(R.id.performance_center_window, null);
        });
        tick();
    }

    private void tick() {
        if (!window.isShowing()) return;
        if (!anchor.isAttachedToWindow() || activity.isFinishing() || activity.isDestroyed()) {
            window.dismiss();
            return;
        }
        int value;
        try {
            // acquire() is for the ping widget. This panel only reads the local FPS counter.
            value = PerformanceHudStats.getFps();
        } catch (RuntimeException | LinkageError unavailable) {
            value = 0;
        }
        stats.add(value);
        if (!compact && ticks++ % 4 == 0 && !reading) {
            reading = true;
            Context context = activity.getApplicationContext();
            worker.execute(() -> {
                PerformanceCenterDevice next = PerformanceCenterDevice.read(context);
                ui.post(() -> {
                    if (!window.isShowing()) return;
                    reading = false;
                    device = next;
                    renderDevice();
                    renderAdvice();
                });
            });
        }
        renderFps();
        renderAdvice();
        ui.postDelayed(this::tick, 1000);
    }

    private void renderFps() {
        String current = activity.getString(R.string.performance_center_fps, number(stats.latest()));
        if (compact) {
            title.setText(current);
        } else {
            fps.setText(current);
            summary.setText(activity.getString(R.string.performance_center_summary,
                    PerformanceCenterStats.CAPACITY, number(stats.minimum()), number(stats.median())));
            stability.setText(stats.stability() < 0 ? unavailable()
                    : activity.getString(R.string.performance_center_percent, stats.stability()));
        }
        graph.invalidate();
    }

    private void renderDevice() {
        ram.setText(device.ramMb <= 0 ? unavailable()
                : activity.getString(R.string.performance_center_mb, device.ramMb));
        String degrees = device.temperatureTenths == Integer.MIN_VALUE ? unavailable()
                : activity.getString(R.string.performance_center_celsius, device.temperatureTenths / 10f);
        temperature.setText(device.batteryPercent < 0 ? degrees
                : activity.getString(R.string.performance_center_level, device.batteryPercent, degrees));
        if (device.plugged) {
            drain.setText(R.string.performance_center_plugged);
        } else {
            drain.setText(device.dischargeMa < 0 ? unavailable()
                    : activity.getString(R.string.performance_center_ma, device.dischargeMa));
        }
    }

    private void renderAdvice() {
        PerformanceCenterStats.Advice result = stats.advice(device.hot, device.lowMemory, device.lowBattery());
        int text;
        switch (result) {
            case THERMAL: text = R.string.performance_center_hot; break;
            case MEMORY: text = R.string.performance_center_low_memory; break;
            case LOW_BATTERY: text = R.string.performance_center_low_battery; break;
            case NO_FPS: text = R.string.performance_center_no_fps; break;
            case COLLECTING: text = R.string.performance_center_wait; break;
            case LOW_FPS: text = R.string.performance_center_slow; break;
            case VARIABLE: text = R.string.performance_center_variable; break;
            default: text = R.string.performance_center_steady;
        }
        if (text == R.string.performance_center_low_battery) {
            advice.setText(activity.getString(R.string.performance_center_low_battery, 20));
        }
        else advice.setText(text);
        advice.setTextColor(device.hot || device.lowMemory || device.lowBattery() ? 0xffffce80 : MINT);
    }

    private void toggleSize() {
        compact = !compact;
        if (!compact) ticks = 0;
        headline.setVisibility(compact ? View.GONE : View.VISIBLE);
        readings.setVisibility(compact ? View.GONE : View.VISIBLE);
        toggle.setRotation(compact ? 0 : 180);
        toggle.setContentDescription(activity.getString(compact
                ? R.string.performance_center_expand : R.string.performance_center_collapse));
        title.setText(R.string.performance_center_title);
        renderFps();
        scroll.scrollTo(0, 0);
        window.update(width(), WRAP_CONTENT);
    }

    private int width() {
        return Math.min(dp(compact ? 208 : 364), Math.max(1, anchor.getWidth() - dp(20)));
    }

    private int dp(int value) { return LauncherUi.dp(activity, value); }
    private String unavailable() { return activity.getString(R.string.performance_center_unavailable); }
    private String number(int value) { return value > 0 ? Integer.toString(value) : unavailable(); }

    private LinearLayout.LayoutParams weighted() {
        return new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1);
    }

    private TextView label(int size, int color) {
        TextView view = LauncherUi.label(activity, "", size, color);
        view.setMaxLines(Integer.MAX_VALUE);
        view.setEllipsize(null);
        return view;
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(row, MATCH_PARENT, WRAP_CONTENT);
        return row;
    }

    private ImageButton button(LinearLayout parent, int icon, int description) {
        ImageButton button = new ImageButton(activity);
        button.setImageDrawable(LauncherUi.icon(activity, icon, 20, MUTED));
        button.setContentDescription(activity.getString(description));
        button.setBackground(LauncherUi.shape(activity, 0, 0, 6));
        button.setPadding(dp(12), dp(12), dp(12), dp(12));
        parent.addView(button, dp(48), dp(48));
        return button;
    }

    private TextView metric(int name, int icon) {
        LinearLayout row = row(readings);
        row.setMinimumHeight(dp(26));
        TextView caption = label(13, MUTED);
        if (name == R.string.performance_center_stability) {
            caption.setText(activity.getString(R.string.performance_center_stability, 10));
        }
        else caption.setText(name);
        caption.setCompoundDrawablesRelative(LauncherUi.icon(activity, icon, 16, MUTED), null, null, null);
        row.addView(caption, weighted());
        TextView value = label(13, 0xffffffff);
        value.setText(unavailable());
        value.setPaddingRelative(dp(6), 0, 0, 0);
        row.addView(value, WRAP_CONTENT, WRAP_CONTENT);
        return value;
    }

    @Override public void onActivityPaused(Activity host) { if (host == activity) window.dismiss(); }
    @Override public void onActivityDestroyed(Activity host) { if (host == activity) window.dismiss(); }
    @Override public void onActivityStopped(Activity host) { if (host == activity) window.dismiss(); }
    @Override public void onActivityCreated(Activity host, Bundle state) {}
    @Override public void onActivitySaveInstanceState(Activity host, Bundle state) {}
    @Override public void onActivityStarted(Activity host) {}
    @Override public void onActivityResumed(Activity host) {}
}
