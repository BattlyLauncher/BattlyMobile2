package net.kdt.pojavlaunch.utils;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

import androidx.core.content.res.ResourcesCompat;

import net.kdt.pojavlaunch.R;

import java.util.Locale;

/** One transient view on the owning window. A tap skips straight to the next prompt. */
final class BattlyPlusCelebration extends View {
    private static final int GOLD = 0xffffe05b;
    private static final int MINT = 0xff92efd2;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable logo;
    private final String brand, status;
    private final ValueAnimator clock = ValueAnimator.ofFloat(0, 1);
    private final float statusSize;
    private float time;

    static void show(ViewGroup host, String username, boolean newPurchase, Runnable next) {
        if (host == null || !host.isAttachedToWindow() || username == null || username.trim().isEmpty()) {
            if (next != null) next.run();
            return;
        }
        Context context = host.getContext();
        SharedPreferences prefs = context.getSharedPreferences("battly_plus_intro", Context.MODE_PRIVATE);
        String key = username.trim().toLowerCase(Locale.ROOT);
        if (!newPurchase && prefs.getBoolean(key, false)) {
            if (next != null) next.run();
            return;
        }
        prefs.edit().putBoolean(key, true).apply();
        if (!LauncherMotion.motionAllowed(context)) {
            if (next != null) next.run();
            return;
        }
        BattlyPlusCelebration view = new BattlyPlusCelebration(context);
        host.addView(view, new ViewGroup.LayoutParams(-1, -1));
        view.clock.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                host.removeView(view);
                if (next != null) next.run();
            }
        });
        view.clock.start();
    }

    private BattlyPlusCelebration(Context context) {
        super(context);
        logo = context.getDrawable(R.drawable.logo).mutate();
        logo.setBounds(-68, -68, 68, 68);
        brand = context.getString(R.string.battly_plus_title);
        status = context.getString(R.string.battly_plus_status_active);
        setContentDescription(brand + ". " + status);
        setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        ink.setTypeface(ResourcesCompat.getFont(context, R.font.poppins_bold));
        ink.setTextAlign(Paint.Align.CENTER);
        ink.setTextSize(17);
        statusSize = 17 * Math.min(1f, 450f / Math.max(1f, ink.measureText(status)));
        clock.setDuration(2120);
        clock.setInterpolator(new LinearInterpolator());
        clock.addUpdateListener(a -> {
            time = a.getAnimatedFraction();
            invalidate();
        });
        setOnClickListener(v -> clock.end());
    }

    @Override protected void onDetachedFromWindow() {
        clock.removeAllListeners();
        clock.cancel();
        super.onDetachedFromWindow();
    }

    private float ease(float start, float end) {
        float x = Math.max(0, Math.min(1, (end - time) / (end - start)));
        return 1 - x * x * x;
    }

    @Override protected void onDraw(Canvas canvas) {
        float opacity = ease(0, .13f) * (1 - ease(.89f, 1));
        canvas.drawColor((Math.round(247 * opacity) << 24) | 0x09161c);
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        float scale = Math.min(getWidth() / 550f, getHeight() / 330f);
        canvas.scale(scale, scale);

        float lift = ease(.18f, .4f);
        canvas.translate(0, -46 * lift);
        float burst = ease(.13f, .92f);
        canvas.save();
        for (int i = 0; i < 36; i++) {
            canvas.rotate(10);
            float x = 56 + (64 + i * 41 % 173) * burst;
            float size = 1.4f + i % 4;
            ink.setColor(i % 3 == 0 ? MINT : GOLD);
            ink.setAlpha(Math.round(225 * opacity * ease(.13f, .24f) * (1 - ease(.42f, .95f))));
            canvas.drawRect(x - size, -1, x + size, 1, ink);
            canvas.drawRect(x - 1, -size, x + 1, size, ink);
        }
        canvas.restore();

        float reveal = ease(0, .2f);
        canvas.save();
        float pop = .1f + 1.06f * reveal - .16f * lift;
        canvas.scale(pop, pop);
        canvas.rotate(-30 * (1 - reveal));
        canvas.save();
        canvas.rotate(45);
        ink.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 3; i++) {
            float ring = ease(.12f + i * .06f, .67f + i * .06f);
            float r = 62 + 79 * ring;
            ink.setStrokeWidth(1 + 3 * (1 - ring));
            ink.setColor(i == 1 ? MINT : GOLD);
            ink.setAlpha(Math.round(190 * opacity * (1 - ring)));
            canvas.drawRoundRect(-r, -r, r, r, 13, 13, ink);
        }
        ink.setStyle(Paint.Style.FILL);
        canvas.restore();
        logo.setAlpha(Math.round(255 * opacity));
        logo.draw(canvas);
        canvas.restore();

        float title = ease(.22f, .44f);
        ink.setTextSize(51);
        ink.setColor(GOLD);
        ink.setAlpha(Math.round(255 * opacity * title));
        float y = 116 + 22 * (1 - title);
        canvas.drawText(brand, 0, y, ink);
        if (time > .37f && time < .68f) {
            canvas.save();
            float x = -170 + (time - .37f) * 950;
            canvas.skew(-.28f, 0);
            canvas.clipRect(x, 58, x + 32, 135);
            canvas.skew(.28f, 0);
            ink.setColor(0xfffffbe4);
            canvas.drawText(brand, 0, y, ink);
            canvas.restore();
        }
        float caption = ease(.33f, .52f);
        ink.setTextSize(statusSize);
        ink.setColor(MINT);
        ink.setAlpha(Math.round(255 * caption * opacity));
        canvas.drawText(status, 0, 148 + 12 * (1 - caption), ink);
    }
}
