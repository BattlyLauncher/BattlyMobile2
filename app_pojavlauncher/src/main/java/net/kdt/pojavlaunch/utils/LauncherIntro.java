package net.kdt.pojavlaunch.utils;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

import net.kdt.pojavlaunch.R;

/** A single short overlay. The launcher can populate the home screen behind it. */
public final class LauncherIntro extends View {
    private static final int GOLD = 0xffffe05b;
    private static final int BLUE = 0xff489fed;
    private final Drawable logo;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path sweep = new Path();
    private final ValueAnimator clock = ValueAnimator.ofFloat(0f, 1f);
    private final String title, mobile, generation;
    private final ViewGroup parent;
    private Runnable next;
    private float time;

    public static void show(Activity activity, Runnable next) {
        ViewGroup parent = activity.findViewById(android.R.id.content);
        if (!LauncherMotion.motionAllowed(activity) || parent == null) {
            if (next != null) next.run();
            return;
        }
        for (int i = 0; i < parent.getChildCount(); i++) {
            if (parent.getChildAt(i) instanceof LauncherIntro) return;
        }
        LauncherIntro intro = new LauncherIntro(activity, parent, next);
        parent.addView(intro, new ViewGroup.LayoutParams(-1, -1));
        intro.postOnAnimation(intro::start);
    }

    private LauncherIntro(Activity activity, ViewGroup parent, Runnable next) {
        super(activity);
        this.parent = parent;
        this.next = next;
        logo = activity.getDrawable(R.drawable.logo).mutate();
        logo.setBounds(-78, -78, 78, 78);
        title = getResources().getString(R.string.bui_brand_title);
        mobile = getResources().getString(R.string.bui_brand_mobile);
        generation = getResources().getString(R.string.bui_brand_generation);
        ink.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        ink.setTextSize(51);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setOnClickListener(v -> clock.end());
    }

    private void start() {
        if (!isAttachedToWindow()) return;
        clock.setDuration(860);
        clock.setInterpolator(new LinearInterpolator());
        clock.addUpdateListener(a -> {
            time = a.getAnimatedFraction();
            invalidate();
        });
        clock.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                Runnable action = next;
                parent.removeView(LauncherIntro.this);
                if (action != null) action.run();
            }
        });
        clock.start();
    }

    @Override protected void onDetachedFromWindow() {
        next = null;
        clock.removeAllListeners();
        clock.cancel();
        super.onDetachedFromWindow();
    }

    private float progress(float from, float to) {
        float t = Math.max(0, Math.min(1, (time - from) / (to - from)));
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    @Override protected void onDraw(Canvas canvas) {
        float fade = 1 - Math.max(0, (time - .8f) / .2f);
        canvas.drawColor((Math.round(247 * fade) << 24) | 0x091319);
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        float size = Math.min(getWidth() / 690f, getHeight() / 390f) * (.93f + .07f * progress(0, .45f));
        canvas.scale(size, size);
        float burst = progress(.07f, .56f);
        for (int i = 0; i < 12; i++) {
            canvas.rotate(30);
            ink.setColor(i % 3 == 0 ? GOLD : BLUE);
            ink.setAlpha(Math.round(225 * (1 - burst) * progress(0, .09f)));
            float x = 33 + (i % 2 == 0 ? 135 : 215) * burst;
            canvas.drawRect(x, -2, x + 5 + 32 * (1 - burst), 2, ink);
        }
        float open = progress(.2f, .55f);
        canvas.save();
        canvas.translate(-122 * open, 0);
        float pop = .35f + .76f * progress(0, .23f) - .11f * progress(.23f, .48f);
        canvas.scale(pop, pop);
        canvas.rotate(-28 * (1 - progress(0, .31f)));
        logo.setAlpha(Math.round(255 * fade));
        logo.draw(canvas);
        canvas.restore();
        ink.setColor(GOLD);
        ink.setAlpha(Math.round(255 * open * fade));
        ink.setTextScaleX(1.34f);
        float titleX = -55 + 130 * (1 - open);
        canvas.drawText(title, titleX, -6, ink);
        float slide = progress(.27f, .61f);
        ink.setColor(BLUE);
        ink.setAlpha(Math.round(255 * slide * fade));
        ink.setTextScaleX(1.22f);
        canvas.drawText(mobile, -55 + 46 * (1 - slide), 48, ink);
        float stamp = progress(.42f, .63f);
        canvas.save();
        canvas.translate(-52 + ink.measureText(mobile), 52 - (1 - stamp) * 55);
        canvas.rotate(9 + 35 * (1 - stamp));
        ink.setColor(0xffff4242);
        ink.setAlpha(Math.round(255 * stamp * fade));
        canvas.drawText(generation, 0, 0, ink);
        canvas.restore();
        if (time > .47f && time < .78f) {
            float x = -260 + 510 * (time - .47f) / .31f;
            sweep.rewind();
            sweep.moveTo(x, -65);
            sweep.rLineTo(32, 0);
            sweep.rLineTo(-60, 130);
            sweep.rLineTo(-32, 0);
            sweep.close();
            canvas.clipPath(sweep);
            ink.setColor(0xa6ffffff);
            ink.setTextScaleX(1.34f);
            canvas.drawText(title, titleX, -6, ink);
            ink.setTextScaleX(1.22f);
            canvas.drawText(mobile, -55 + 46 * (1 - slide), 48, ink);
        }
    }
}
