package net.kdt.pojavlaunch.utils;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.util.Base64;
import android.view.View;
import android.widget.TextView;
import android.widget.VideoView;

import androidx.test.platform.app.InstrumentationRegistry;

import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.fragments.MainMenuFragment;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.onboarding.OnboardingActivity;
import androidx.preference.PreferenceManager;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

public class StartupNoticesDeviceTest {
    private final Instrumentation runner = InstrumentationRegistry.getInstrumentation();

    @Test public void filtersInvalidExpiredAndUnsafeContent() throws Exception {
        JSONObject item = new JSONObject().put("id", UUID.randomUUID().toString()).put("title", "Echo")
                .put("message", "Welcome").put("link", "intent://invalid").put("action", "Open")
                .put("image", "https://cdn.battlylauncher.com@invalid.com/banner.jpg")
                .put("video","https://invalid.com/video.mp4");
        JSONObject expired = new JSONObject(item.toString()).put("expiresAt", 1);
        JSONArray items = new JSONArray().put(new JSONObject()).put(expired).put(item);
        StartupNotices feed = new StartupNotices(new JSONObject().put("items", items).toString());
        SharedPreferences prefs = runner.getTargetContext().getSharedPreferences("startup_notices", Context.MODE_PRIVATE);
        StartupNotices.Notice next = feed.next(prefs, "test");
        assertEquals(0, next.link.length() + next.video.length() + next.image.length());
        assertNull(new StartupNotices("{\"items\":[" + expired + "]}").next(prefs, "test"));
    }

    @Test public void shownOncePerAccountEvenAfterLanguageOrCopyChanges() throws Exception {
        String payload = InstrumentationRegistry.getArguments().getString("notice");
        String variants = InstrumentationRegistry.getArguments().getString("noticeLocales");
        String language = CreatorCampaign.language(LocaleUtils.getCurrentLocale(runner.getTargetContext()));
        if (variants != null) {
            JSONObject feeds = new JSONObject(new String(Base64.decode(variants, Base64.DEFAULT), StandardCharsets.UTF_8));
            payload = feeds.getString(language);
        }
        boolean checkHome = payload != null;
        String raw = payload == null ? new JSONObject().put("items", new JSONArray().put(new JSONObject()
                .put("id", UUID.randomUUID().toString()).put("title", "Echo").put("message", "Test"))).toString()
                : new String(Base64.decode(payload, Base64.DEFAULT), StandardCharsets.UTF_8);
        StartupNotices feed = new StartupNotices(raw);
        String account = UUID.randomUUID().toString();
        SharedPreferences prefs = runner.getTargetContext().getSharedPreferences("startup_notices", Context.MODE_PRIVATE);
        StartupNotices.Notice item = feed.next(prefs, account);
        assertNotNull(item);
        SharedPreferences defaults = PreferenceManager.getDefaultSharedPreferences(runner.getTargetContext());
        String setup = "battly_setup_2_4_completed";
        String news = OnboardingActivity.getWhatsNewSeenPreferenceKey();
        SharedPreferences.Editor restore = defaults.edit();
        for (String key : new String[]{setup, news}) {
            if (defaults.contains(key)) restore.putBoolean(key, defaults.getBoolean(key, false));
            else restore.remove(key);
        }
        defaults.edit().putBoolean(setup, true).putBoolean(news, true).commit();
        AtomicReference<StartupNoticeDialog> window = new AtomicReference<>();
        AtomicReference<Activity> current = new AtomicReference<>();
        try {
            Activity activity = runner.startActivitySync(new Intent(runner.getTargetContext(), LauncherActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            current.set(activity);
            runner.waitForIdleSync();
            SystemClock.sleep(2200);
            assertTrue("launcher should be in foreground", activity.hasWindowFocus());
            runner.runOnMainSync(() -> {
                if (checkHome) {
                    if (variants != null) assertEquals(language, CreatorCampaign.language(LocaleUtils.getCurrentLocale(activity)));
                    LauncherActivity launcher = (LauncherActivity) activity;
                    assertTrue(launcher.getSupportFragmentManager().findFragmentById(R.id.container_fragment)
                            instanceof MainMenuFragment);
                }
                window.set(feed.showNext(activity, account));
            });
            runner.waitForIdleSync();
            StartupNoticeDialog dialog = window.get();
            assertNotNull(dialog);
            SystemClock.sleep(200);
            assertTrue(dialog.isShowing());
            assertEquals(item.title, ((TextView) dialog.findViewById(R.id.notice_title)).getText().toString());
            assertEquals(item.message, ((TextView) dialog.findViewById(R.id.notice_message)).getText().toString());
            if (!item.link.isEmpty()) assertEquals(item.action, ((TextView) dialog.findViewById(R.id.notice_action)).getText().toString());
            assertEquals(item.link.isEmpty() ? View.GONE : View.VISIBLE, dialog.findViewById(R.id.notice_action).getVisibility());
            if (payload != null) {
                capture("notice");
                if (!item.video.isEmpty()) {
                    runner.runOnMainSync(() -> dialog.findViewById(R.id.notice_play).performClick());
                    VideoView player = dialog.findViewById(R.id.notice_video);
                    long deadline = SystemClock.elapsedRealtime() + 20000;
                    while (player.getCurrentPosition() < 250 && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(150);
                    assertTrue("video did not start", player.getCurrentPosition() >= 250);
                    capture("playing");
                    runner.runOnMainSync(dialog::pausePlayback);
                    assertFalse(player.isPlaying());
                }
            }
            runner.runOnMainSync(() -> dialog.findViewById(R.id.notice_close).performClick());
            assertFalse(dialog.isShowing());
            assertNull(feed.next(prefs, account));
            assertNull(new StartupNotices(raw.replace(item.title, "New title")).next(prefs, account));
            assertNotNull(feed.next(prefs, "another-account"));
            assertNotNull(new StartupNotices(raw.replace(item.id, UUID.randomUUID().toString())).next(prefs, account));
        } finally {
            runner.runOnMainSync(() -> {
                if (window.get() != null) window.get().dismiss();
                if (current.get() != null) current.get().finish();
            });
            restore.commit();
            prefs.edit().remove(account + ":" + item.id).apply();
        }
    }

    private void capture(String name) throws Exception {
        SystemClock.sleep(800);
        Bitmap frame = runner.getUiAutomation().takeScreenshot();
        try (FileOutputStream stream = new FileOutputStream(new File(runner.getTargetContext().getCacheDir(), name + ".png"))) {
            frame.compress(Bitmap.CompressFormat.PNG, 100, stream);
        } finally {
            frame.recycle();
        }
    }
}
