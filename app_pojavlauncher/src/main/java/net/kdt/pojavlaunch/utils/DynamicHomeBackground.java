package net.kdt.pojavlaunch.utils;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.ImageView;

import com.bumptech.glide.Glide;

import net.kdt.pojavlaunch.R;

import java.util.Calendar;

/** The image stays in the launcher ImageView; only precipitation moves in its overlay. */
final class DynamicHomeBackground extends Drawable implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnWindowFocusChangeListener, View.OnLayoutChangeListener {
    static final int CLEAR = 0, RAIN = 1, SNOW = 2;
    private static final int[] BULBS = {0xffff6558, 0xffffe39b, 0xff70e5bb, 0xff9ddcff};
    private final ImageView target;
    private int weather;
    private boolean seasonal;
    private final float dp;
    private final Paint paint = new Paint();
    private final Runnable refresh = this::refreshScene;
    private final Runnable frame = this::advance;
    private DynamicHomeSchedule.Holiday holiday = DynamicHomeSchedule.Holiday.NONE;
    private int landscape;
    private long time;

    static void apply(ImageView target, int weather, boolean seasonal) {
        Object layer = target.getTag(R.id.battly_dynamic_home_layer);
        DynamicHomeBackground home = layer instanceof DynamicHomeBackground
                ? (DynamicHomeBackground) layer : new DynamicHomeBackground(target);
        home.weather = weather == RAIN || weather == SNOW ? weather : CLEAR;
        home.seasonal = seasonal;
        if (target.isAttachedToWindow()) home.refreshScene();
    }

    private DynamicHomeBackground(ImageView target) {
        this.target = target;
        dp = target.getResources().getDisplayMetrics().density;
        target.setTag(R.id.battly_dynamic_home_layer, this);
        target.addOnAttachStateChangeListener(this);
        target.addOnLayoutChangeListener(this);
        if (target.isAttachedToWindow()) attach(target);
    }

    static void remove(ImageView target) {
        Object layer = target.getTag(R.id.battly_dynamic_home_layer);
        if (!(layer instanceof DynamicHomeBackground)) return;
        DynamicHomeBackground old = (DynamicHomeBackground) layer;
        if (target.isAttachedToWindow()) old.onViewDetachedFromWindow(target);
        target.removeOnAttachStateChangeListener(old);
        target.removeOnLayoutChangeListener(old);
        target.setTag(R.id.battly_dynamic_home_layer, null);
        Glide.with(target.getContext().getApplicationContext()).clear(target);
    }

    static int landscape(Calendar local) {
        switch (DynamicHomeSchedule.light(local)) {
            case DAWN: return R.drawable.bg_battly_custom_04;
            case DAY: return R.drawable.bg_battly_custom_01;
            case SUNSET: return R.drawable.bg_battly_custom_06;
            default: return R.drawable.bg_battly_custom_05;
        }
    }

    @Override public void onViewAttachedToWindow(View view) {
        attach(view);
        refreshScene();
    }

    private void attach(View view) {
        setBounds(0, 0, view.getWidth(), view.getHeight());
        view.getOverlay().add(this);
        view.getViewTreeObserver().addOnWindowFocusChangeListener(this);
    }

    @Override public void onViewDetachedFromWindow(View view) {
        stopCallbacks();
        view.getViewTreeObserver().removeOnWindowFocusChangeListener(this);
        view.getOverlay().remove(this);
    }

    @Override public void onLayoutChange(View view, int l, int t, int r, int b,
            int oldL, int oldT, int oldR, int oldB) {
        setBounds(0, 0, r - l, b - t);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        if (focused) refreshScene();
        else stopCallbacks();
    }

    private void stopCallbacks() {
        target.removeCallbacks(refresh);
        target.removeCallbacks(frame);
    }

    private void refreshScene() {
        stopCallbacks();
        Calendar local = Calendar.getInstance();
        int next = landscape(local);
        if (next != landscape) {
            landscape = next;
            Glide.with(target).asBitmap().load(next).centerCrop().dontAnimate()
                    .error(R.drawable.background).into(target);
        }
        holiday = DynamicHomeSchedule.holiday(local, seasonal);
        invalidateSelf();
        if (!target.hasWindowFocus()) return;
        target.postDelayed(refresh, DynamicHomeSchedule.untilNextChange(local));
        if (weather == CLEAR) return;
        Context context = target.getContext();
        PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        if (LauncherMotion.motionAllowed(context) && (power == null || !power.isPowerSaveMode())) {
            advance();
        }
    }

    private void advance() {
        if (!target.isShown() || !target.hasWindowFocus() || target.getWindowVisibility() != View.VISIBLE) return;
        time = SystemClock.uptimeMillis();
        invalidateSelf();
        target.postDelayed(frame, weather == RAIN ? 55L : 80L);
    }

    @Override public void draw(Canvas canvas) {
        int width = getBounds().width(), height = getBounds().height();
        if (width <= 0 || height <= 0) return;
        if (holiday != DynamicHomeSchedule.Holiday.NONE) drawGarland(canvas, width);
        if (weather == CLEAR) return;
        boolean rain = weather == RAIN;
        paint.setStrokeWidth(dp);
        paint.setColor(rain ? 0x75b9deff : 0xccf5fbff);
        // Fixed seeds and elapsed time keep particle motion independent of frame rate.
        int count = rain ? 64 : 40;
        for (int i = 0; i < count; i++) {
            int duration = (rain ? 850 : 5500) + (i % 5) * (rain ? 75 : 590);
            float progress = ((time + i * 1723L) % duration) / (float) duration;
            float y = progress * (height + 24 * dp) - 12 * dp;
            float x = ((i * 73 + 19) % 101) * width / 101f;
            if (rain) {
                x += (0.5f - progress) * 55 * dp;
                canvas.drawLine(x, y, x - 1.5f * dp, y + 10 * dp, paint);
            } else {
                x += (float) Math.sin(progress * 6.28f + i) * 10 * dp;
                float radius = dp * (1 + (i % 3) * 0.5f);
                canvas.drawRect(x - radius, y - radius, x + radius, y + radius, paint);
            }
        }
    }

    private void drawGarland(Canvas canvas, int width) {
        boolean halloween = holiday == DynamicHomeSchedule.Holiday.HALLOWEEN;
        canvas.drawColor(halloween ? 0x28a03815 : 0x1e80ddff);
        int steps = Math.max(4, Math.round(width / (dp * (halloween ? 62 : 34))));
        float previous = 1;
        paint.setStrokeWidth(dp);
        for (int i = 1; i <= steps; i++) {
            float x = i * width / (float) steps;
            float y = dp * (2 + 12 * Math.abs((float) Math.sin(i * Math.PI * 2 / steps)));
            paint.setColor(0xa41b2923);
            canvas.drawLine((i - 1) * width / (float) steps, previous, x, y, paint);
            previous = y;
            if (i == steps) continue;
            canvas.drawLine(x, y, x, y + 5 * dp, paint);
            y += 5 * dp;
            if (halloween) {
                paint.setColor(0xffed7622);
                canvas.drawRect(x - 7 * dp, y, x + 7 * dp, y + 10 * dp, paint);
                paint.setColor(0xff402413);
                canvas.drawRect(x - 5 * dp, y + 2 * dp, x - 2 * dp, y + 5 * dp, paint);
                canvas.drawRect(x + 2 * dp, y + 2 * dp, x + 5 * dp, y + 5 * dp, paint);
                canvas.drawRect(x - 3 * dp, y + 7 * dp, x + 3 * dp, y + 9 * dp, paint);
            } else {
                paint.setColor(BULBS[i % BULBS.length]);
                canvas.drawRect(x - 3 * dp, y, x + 3 * dp, y + 7 * dp, paint);
                paint.setColor(0xeaffffff);
                canvas.drawRect(x - dp, y + dp, x + dp, y + 4 * dp, paint);
            }
        }
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
