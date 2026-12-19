package net.kdt.pojavlaunch.utils;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.viewpager2.widget.ViewPager2;
import androidx.test.platform.app.InstrumentationRegistry;
import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.onboarding.OnboardingActivity;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import org.junit.Test;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.Assert.*;

public class ReleaseNotesDeviceTest {
    @Test public void currentReleaseHasVisibleNativePanelAndIndependentSeenKey() throws Exception {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        assertEquals("battly_whats_new_seen_" + BuildConfig.VERSION_CODE,
                OnboardingActivity.getWhatsNewSeenPreferenceKey());
        Activity activity = instrumentation.startActivitySync(new Intent(
                instrumentation.getTargetContext(), OnboardingActivity.class)
                .putExtra(OnboardingActivity.EXTRA_WHATS_NEW, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> {
                String title = activity.getString(R.string.battly_whats_new_title);
                assertTrue(title.contains(BuildConfig.VERSION_NAME));
                assertNotNull(findVisibleText(activity.getWindow().getDecorView(), title));
                assertNotNull(activity.findViewById(R.id.onboarding_viewpager));
            });
            int[] descriptions = {R.string.battly_whats_new_desc,
                    Build.VERSION.SDK_INT >= 24 ? R.string.battly_whats_new_replay_desc
                            : R.string.battly_whats_new_studio_desc,
                    R.string.battly_whats_new_worlds_desc, R.string.battly_whats_new_workspace_desc,
                    R.string.battly_whats_new_controllers_desc, R.string.battly_whats_new_native_desc};
            ViewPager2 pager = activity.findViewById(R.id.onboarding_viewpager);
            assertEquals(descriptions.length, pager.getAdapter().getItemCount());
            for (int i = 0; i < descriptions.length; i++) {
                final int index = i;
                awaitPage(instrumentation, pager, index);
                boolean last = index == descriptions.length - 1;
                instrumentation.runOnMainSync(() -> {
                    RecyclerView list = (RecyclerView) pager.getChildAt(0);
                    View page = list.findViewHolderForAdapterPosition(index).itemView;
                    TextView text = page.findViewById(R.id.onboarding_slide_desc);
                    assertEquals(activity.getString(descriptions[index]), text.getText().toString());
                    assertTrue(text.isShown());
                    View copy = page.findViewById(R.id.onboarding_news_copy);
                    boolean rtl = page.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                    assertEquals("News text must stay over the dark side of the art",
                            rtl, copy.getLeft() + copy.getRight() > page.getWidth());
                    assertEquals(index > 0, activity.findViewById(R.id.onboarding_btn_back).isShown());
                    assertEquals(!last, activity.findViewById(R.id.onboarding_btn_skip).isShown());
                    TextView next = activity.findViewById(R.id.onboarding_btn_next);
                    assertEquals(activity.getString(last ? R.string.battly_update_video_continue
                            : R.string.onboarding_action_next), next.getText().toString());
                });
                capture(instrumentation, index);
                if (!last) instrumentation.runOnMainSync(() ->
                        activity.findViewById(R.id.onboarding_btn_next).performClick());
            }
        } finally {
            instrumentation.runOnMainSync(activity::finish);
        }
    }

    private static void awaitPage(Instrumentation device, ViewPager2 pager, int index) {
        AtomicBoolean loaded = new AtomicBoolean();
        long deadline = SystemClock.uptimeMillis() + 8000;
        do {
            device.runOnMainSync(() -> {
                if (pager.getCurrentItem() != index || pager.getScrollState() != ViewPager2.SCROLL_STATE_IDLE) return;
                RecyclerView list = (RecyclerView) pager.getChildAt(0);
                RecyclerView.ViewHolder holder = list.findViewHolderForAdapterPosition(index);
                if (holder == null) return;
                ImageView art = holder.itemView.findViewById(R.id.onboarding_news_art);
                loaded.set(art != null && art.getDrawable() != null && !art.isLayoutRequested());
            });
            if (loaded.get()) return;
            SystemClock.sleep(50);
        } while (SystemClock.uptimeMillis() < deadline);
        fail("News page did not load: " + index);
    }

    private static void capture(Instrumentation device, int index) throws Exception {
        Bitmap screenshot = device.getUiAutomation().takeScreenshot();
        assertNotNull(screenshot);
        String suffix = index == 0 ? "" : "-" + (index + 1);
        File file = new File(device.getTargetContext().getExternalFilesDir(null),
                "release-notes-" + BuildConfig.VERSION_NAME + suffix + ".png");
        try (FileOutputStream stream = new FileOutputStream(file)) {
            assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally {
            screenshot.recycle();
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 24)
    public void replayStartsEnabledAndRemembersOptOutOnNextWelcome() {
        Instrumentation device = InstrumentationRegistry.getInstrumentation();
        SharedPreferences prefs = LauncherPreferences.DEFAULT_PREF;
        String key = LauncherPreferences.REPLAY_AUTO;
        boolean hadValue = prefs.contains(key);
        boolean previous = prefs.getBoolean(key, true);
        try {
            prefs.edit().remove(key).apply();
            for (boolean firstRun : new boolean[]{true, false}) {
                Activity setup = device.startActivitySync(new Intent(device.getTargetContext(), OnboardingActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                try {
                    device.runOnMainSync(() -> {
                        ViewPager2 pager = setup.findViewById(R.id.onboarding_viewpager);
                        pager.setCurrentItem(1, false);
                    });
                    device.waitForIdleSync();
                    device.runOnMainSync(() -> {
                        CompoundButton replay = (CompoundButton) findVisibleText(setup.getWindow().getDecorView(),
                                setup.getString(R.string.replay_auto));
                        assertNotNull(replay);
                        assertEquals(firstRun, replay.isChecked());
                        if (firstRun) replay.performClick();
                        assertFalse(prefs.getBoolean(key, true));
                    });
                } finally {
                    device.runOnMainSync(setup::finish);
                }
            }
        } finally {
            if (hadValue) prefs.edit().putBoolean(key, previous).apply();
            else prefs.edit().remove(key).apply();
        }
    }

    private static TextView findVisibleText(View view, String text) {
        if (view instanceof TextView && view.isShown()
                && text.contentEquals(((TextView) view).getText())) return (TextView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView child = findVisibleText(group.getChildAt(i), text);
                if (child != null) return child;
            }
        }
        return null;
    }
}
