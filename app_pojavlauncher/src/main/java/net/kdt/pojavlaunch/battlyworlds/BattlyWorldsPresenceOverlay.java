package net.kdt.pojavlaunch.battlyworlds;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.utils.LauncherUi;

import static net.kdt.pojavlaunch.utils.LauncherUi.dp;

import java.util.WeakHashMap;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.Queue;

final class BattlyWorldsPresenceOverlay {
    private static final long DISPLAY_MS = 5000L;
    private static final int MAX_VISIBLE = 2;
    private static final Map<Activity, Queue<String>> PENDING = new WeakHashMap<>();
    private static final Map<Activity, Boolean> CONNECTION_IN_PROGRESS = new WeakHashMap<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static void showJoined(Activity activity, String username) {
        if (activity == null || activity.isFinishing() || username == null || username.trim().isEmpty()) return;
        activity.runOnUiThread(() -> {
            if (Boolean.TRUE.equals(CONNECTION_IN_PROGRESS.get(activity))) {
                Queue<String> pending = PENDING.computeIfAbsent(activity, ignored -> new ArrayDeque<>());
                if (pending.contains(username)) return;
                if (pending.size() >= MAX_VISIBLE) pending.poll();
                pending.offer(username);
                return;
            }
            addCard(activity, username);
        });
    }

    static void setConnectionInProgress(Activity activity, boolean inProgress) {
        if (activity == null || activity.isFinishing()) return;
        activity.runOnUiThread(() -> {
            CONNECTION_IN_PROGRESS.put(activity, inProgress);
            BattlyWorldsVoiceOverlay.setConnectionBlocked(activity, inProgress);
            if (inProgress) return;
            Queue<String> pending = PENDING.remove(activity);
            if (pending == null || pending.isEmpty()) return;
            MAIN.postDelayed(() -> {
                String username;
                while ((username = pending.poll()) != null) addCard(activity, username);
            }, 350L);
        });
    }

    static boolean isConnectionInProgress(Activity activity) {
        return activity != null && Boolean.TRUE.equals(CONNECTION_IN_PROGRESS.get(activity));
    }

    private static void addCard(Activity activity, String username) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        LinearLayout container = decor.findViewById(R.id.worlds_join_stack);
        if (container == null) {
            container = new LinearLayout(activity);
            container.setId(R.id.worlds_join_stack);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setClipChildren(false);
            // Minecraft reserves the top right for tutorials and server notices, even in RTL.
            int width = decor.getWidth() > 0 ? decor.getWidth() : activity.getResources().getDisplayMetrics().widthPixels;
            WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(decor);
            Insets safe = insets == null ? Insets.NONE : insets.getInsetsIgnoringVisibility(
                    WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.systemBars());
            int available = width - safe.left - safe.right - dp(activity, 24);
            int desired = Math.min(dp(activity, 238), Math.max(dp(activity, 192), available * 38 / 100));
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    Math.max(1, Math.min(available, desired)), ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.LEFT);
            params.topMargin = safe.top + dp(activity, 8);
            params.leftMargin = safe.left + dp(activity, 12);
            decor.addView(container, params);
        }

        for (int i = 0; i < container.getChildCount(); i++) {
            TextView name = container.getChildAt(i).findViewById(R.id.worlds_join_name);
            if (username.contentEquals(name.getText())) return;
        }
        if (container.getChildCount() >= MAX_VISIBLE) container.removeViewAt(MAX_VISIBLE - 1);

        View card = activity.getLayoutInflater().inflate(R.layout.view_worlds_join, container, false);
        card.setBackground(LauncherUi.shape(activity, 0xff101a21, 0xff2e4347, 8));
        ImageView face = card.findViewById(R.id.worlds_join_face);
        face.setBackground(LauncherUi.shape(activity, 0xff213139, 0, 5));
        face.setClipToOutline(true);
        BattlyWorldsAvatarLoader.load(face, username);
        card.findViewById(R.id.worlds_join_check).setBackground(
                LauncherUi.shape(activity, LauncherUi.MINT, 0xff101a21, 8));
        ((TextView) card.findViewById(R.id.worlds_join_name)).setText(username);
        container.addView(card, 0);
        card.setAlpha(0f);
        card.setTranslationX(-dp(activity, 18));
        card.animate().alpha(1f).translationX(0f).setDuration(180).start();

        Runnable dismiss = () -> dismiss(card);
        card.findViewById(R.id.worlds_join_close).setOnClickListener(v -> {
            MAIN.removeCallbacks(dismiss);
            dismiss.run();
        });
        MAIN.postDelayed(dismiss, DISPLAY_MS);
    }

    private static void dismiss(View card) {
        if (card.getParent() == null || Boolean.TRUE.equals(card.getTag())) return;
        card.setTag(Boolean.TRUE);
        card.animate().cancel();
        card.animate().alpha(0f).translationX(-dp(card.getContext(), 18)).setDuration(160)
                .withEndAction(() -> {
                    if (card.getParent() instanceof ViewGroup) {
                        ((ViewGroup) card.getParent()).removeView(card);
                    }
                }).start();
    }

    private BattlyWorldsPresenceOverlay() {
    }
}
