package net.kdt.pojavlaunch.utils;

import android.animation.AnimatorInflater;
import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;

import androidx.core.view.OneShotPreDrawListener;
import androidx.recyclerview.widget.RecyclerView;

import net.kdt.pojavlaunch.R;

/** Short, event-driven transitions confined to the launcher window. */
public final class LauncherMotion {
    private static final PathInterpolator ENTER = new PathInterpolator(0.16f, 0.85f, 0.28f, 1f);
    private static final PathInterpolator MOVE = new PathInterpolator(0.3f, 0f, 0.12f, 1f);

    private static final OvershootInterpolator SWING = new OvershootInterpolator(2.5f);

    private LauncherMotion() {}

    public static void resume(View window) {
        window.setTag(R.id.bui_motion_enabled, motionAllowed(window.getContext()));
    }

    static boolean motionAllowed(Context context) {
        ActivityManager memory = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        return (memory == null || !memory.isLowRamDevice())
                && (Build.VERSION.SDK_INT >= 26 ? ValueAnimator.areAnimatorsEnabled()
                : Settings.Global.getFloat(context.getContentResolver(),
                        Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f);
    }

    private static boolean enabled(View view) {
        return view.isAttachedToWindow() && view.isShown()
                && Boolean.TRUE.equals(view.getRootView().getTag(R.id.bui_motion_enabled));
    }

    public static void press(View view) {
        view.setStateListAnimator(AnimatorInflater.loadStateListAnimator(view.getContext(), R.animator.bui_press));
    }

    public static void accent(View icon) {
        if (!enabled(icon)) return;
        boolean bell = icon.getId() == R.id.bui_notifications;
        icon.animate().cancel();
        icon.setRotation(bell ? -18f : -50f);
        icon.animate().rotation(0f).setInterpolator(bell ? SWING : ENTER)
                .setDuration(bell ? 340 : 285).start();
    }

    public static void profileChanged(View name, View details) {
        if (!name.isLaidOut() || !enabled(name)) return;
        rise(name, 10, 0);
        rise(details, 8, 28);
    }

    public static void marker(View marker, View selected) {
        if (marker.getWidth() == 0) return;
        marker.animate().cancel();
        boolean animate = enabled(marker);
        if (selected == null) {
            if (marker.getAlpha() == 0f) return;
            if (animate) marker.animate().alpha(0f).setDuration(105).start();
            else marker.setAlpha(0f);
            return;
        }
        int inset = LauncherUi.dp(marker.getContext(), 7);
        float width = Math.max(1, selected.getWidth() - 2 * inset) / (float) marker.getWidth();
        float left = selected.getLeft() + inset;
        if (marker.getTranslationX() == left && marker.getScaleX() == width && marker.getAlpha() == 1f) return;
        marker.setPivotX(0f);
        if (!animate || marker.getAlpha() == 0f) {
            marker.setTranslationX(left);
            marker.setScaleX(width);
            marker.setAlpha(1f);
        } else {
            marker.animate().translationX(left).scaleX(width).alpha(1f)
                    .setDuration(230).setInterpolator(MOVE).start();
        }
    }

    public static void select(View view) {
        if (!enabled(view) || !view.isLaidOut()) return;
        view.animate().cancel();
        view.setTranslationX(LauncherUi.dp(view.getContext(), view.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? 5 : -5));
        view.animate().translationX(0f).setInterpolator(ENTER).setDuration(185).start();
    }

    public static void enter(View page) {
        OneShotPreDrawListener.add(page, () -> {
            if (!enabled(page)) return;
            if (page.getId() == R.id.fragment_menu_main) {
                rise(page.findViewById(R.id.bui_last), 9, 0);
                rise(page.findViewById(R.id.bui_instance_name), 14, 18);
                rise(page.findViewById(R.id.selected_version_label), 12, 36);
                rise(page.findViewById(R.id.bui_home_actions), 14, 52);
                rise(page.findViewById(R.id.skin_button), 18, 68);
                rise(page.findViewById(R.id.bui_appearance), 18, 94);
                rise(page.findViewById(R.id.bui_news_card), 18, 120);
                return;
            }
            ViewGroup cards = page.findViewById(R.id.bui_action_cards);
            if (cards != null) {
                revealCards(cards);
                View cover = page.findViewById(R.id.bui_action_cover);
                // Skip only the large cover zoom in battery saver. Keep navigation
                // and pose feedback unless Android has disabled animations.
                PowerManager power = (PowerManager) page.getContext().getSystemService(Context.POWER_SERVICE);
                if (cover != null && (power == null || !power.isPowerSaveMode())) {
                    cover.setScaleX(1.055f);
                    cover.setScaleY(1.055f);
                    cover.animate().scaleX(1f).scaleY(1f).setDuration(410).setInterpolator(ENTER).start();
                }
                return;
            }
            // Keep the frame of the launcher still; never fade or cache an entire screen.
            View sidebar = page.findViewById(R.id.bui_sidebar);
            if (sidebar != null) {
                slide(sidebar, -13);
                View heading = page.findViewById(R.id.bui_heading);
                if (heading != null) rise(heading, 8, 24);
                return;
            }
            slide(page, 16);
        });
    }

    public static void section(View section) {
        if (enabled(section)) slide(section, 12);
    }

    private static void slide(View view, int offset) {
        int direction = view.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? -1 : 1;
        view.animate().cancel();
        view.setTranslationX(LauncherUi.dp(view.getContext(), offset * direction));
        view.animate().translationX(0f).setDuration(205).setInterpolator(ENTER).start();
    }

    // Only small, non-recycled views are faded. Stagger delays are bounded.
    private static void rise(View view, int distance, int delay) {
        view.animate().cancel();
        view.setTranslationY(LauncherUi.dp(view.getContext(), distance));
        view.setAlpha(0f);
        view.animate().alpha(1f).translationY(0f).setStartDelay(delay)
                .setDuration(245).setInterpolator(ENTER).start();
    }

    public static void cards(ViewGroup group) {
        if (!enabled(group)) return;
        OneShotPreDrawListener.add(group, () -> {
            if (!enabled(group)) return;
            revealCards(group);
        });
    }

    private static void revealCards(ViewGroup group) {
        for (int i = 0; i < Math.min(6, group.getChildCount()); i++) {
            View item = group.getChildAt(i);
            if (item.getVisibility() == View.VISIBLE) rise(item, 12, i * 22);
        }
    }

    public static void results(RecyclerView list) {
        if (list == null || !enabled(list)) return;
        OneShotPreDrawListener.add(list, () -> {
            if (!enabled(list) || list.getScrollState() != RecyclerView.SCROLL_STATE_IDLE
                    || list.canScrollVertically(-1)) return;
            // RecyclerView owns its rows' alpha and translation. Move the viewport, not holders.
            list.animate().cancel();
            list.setTranslationY(LauncherUi.dp(list.getContext(), 12));
            list.animate().translationY(0f).setInterpolator(ENTER).setDuration(205).start();
        });
    }
}
