package net.kdt.pojavlaunch.utils;

import static org.junit.Assert.*;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.PatternMatcher;
import android.os.SystemClock;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import android.widget.VideoView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.viewpager2.widget.ViewPager2;

import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.onboarding.OnboardingActivity;

import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public class CreatorDeviceTest {
    private final Instrumentation run = InstrumentationRegistry.getInstrumentation();
    private final Context app = run.getTargetContext();
    private static final String TRAILER = "battly_update_video_seen_2_4_estreno";
    private static final String INVITE = "creator_trailer_seen";

    @Test public void invalidDestinationsAndDisabledCampaignsAreIgnored() throws Exception {
        assertNull(CreatorCampaign.parse("{\"enabled\":false}"));
        assertNull(CreatorCampaign.parse("{\"enabled\":true,\"id\":\"a\",\"channel\":{\"id\":\"https://other.invalid\"}}"));
        assertFalse(CreatorCampaign.videoId("abcdefg?h=1"));
        assertTrue(CreatorCampaign.videoId("PVoqZw3n-Q0"));
        JSONObject title = new JSONObject("{\"title\":{\"es\":\"Uno\",\"en\":\"One\"}}");
        assertEquals("Uno", CreatorCampaign.text(title, "title", new Locale("es", "MX")));
        assertEquals("One", CreatorCampaign.text(title, "title", Locale.JAPAN));
        JSONObject localized = new JSONObject("{\"title\":{\"en\":\"EN\",\"zh-CN\":\"CN\",\"zh-TW\":\"TW\",\"pt\":\"PT\",\"pt-BR\":\"BR\",\"he\":\"HE\",\"id\":\"ID\"}}");
        for (String pair : new String[]{"zh-Hant-HK:TW", "zh-Hans-TW:CN", "zh:CN", "pt-AO:PT",
                "pt-BR:BR", "iw-IL:HE", "in-ID:ID", "ga-IE:EN"}) {
            String[] parts = pair.split(":");
            assertEquals(parts[1], CreatorCampaign.text(localized, "title", Locale.forLanguageTag(parts[0])));
        }
    }

    @Test public void counterLabelsArePackagedForEveryCampaignLanguage() {
        String languages = "es af ar az ba bn ca cs da de el et fa fi fil fr hi hu id it he ja kk ko la lt mn ms nl no pl pt pt-BR ro ru sk sr sv th tr tt uk vi zh-CN zh-TW";
        for (String tag : languages.split(" ")) {
            Locale locale = Locale.forLanguageTag(tag);
            assertEquals(tag, CreatorCampaign.language(locale));
            android.content.res.Configuration config =
                    new android.content.res.Configuration(app.getResources().getConfiguration());
            config.setLocale(locale);
            android.content.Context localized = app.createConfigurationContext(config);
            assertFalse(tag, "subscribers".equals(localized.getString(R.string.creator_subscribers)));
            assertTrue(tag, localized.getString(R.string.creator_approx, "DATE").contains("DATE"));
            assertTrue(tag, localized.getString(R.string.creator_youtube_update, "DATE").contains("DATE"));
        }
    }

    // Supply the public campaign only. The real refresh goes through the app's normal HTTP client.
    @Test @SdkSuppress(minSdkVersion = 29)
    public void liveSubscriberRefresh() throws Exception {
        String encoded = InstrumentationRegistry.getArguments().getString("counterSnapshot");
        Assume.assumeNotNull(encoded);
        JSONObject previous = new JSONObject(new String(Base64.decode(encoded, Base64.DEFAULT), StandardCharsets.UTF_8));
        JSONObject snapshot = previous.getJSONObject("event");
        snapshot.remove("youtubeUpdatedAt");
        snapshot.put("count", 1);
        snapshot.put("asOf", "2020-01-01");
        CreatorCampaign stale = CreatorCampaign.parse(previous.toString());
        Intent home = new Intent(app, LauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try (ActivityScenario<LauncherActivity> scenario = ActivityScenario.launch(home)) {
            scenario.onActivity(a -> {
                CreatorCampaign.accept(stale, 4500);
                a.findViewById(R.id.bui_notifications).performClick();
            });
            waitUntil(() -> findId(R.id.creator_tabs) != null && findId(R.id.creator_tabs).isShown());
            run.runOnMainSync(() -> {
                ViewGroup tabs = (ViewGroup) findId(R.id.creator_tabs);
                tabs.getChildAt(tabs.getChildCount() - 1).performClick();
                assertSame(stale, CreatorCampaign.active(app));
            });
            waitUntil(() -> {
                CreatorCampaign live = CreatorCampaign.active(app);
                return live != null && live != stale && live.event != null && live.event.optLong("youtubeUpdatedAt") > 0;
            });
            scenario.onActivity(a -> {
                JSONObject live = CreatorCampaign.active(a).event;
                long count = live.optLong("count");
                assertTrue(count > 1);
                java.text.NumberFormat fmt = java.text.NumberFormat.getIntegerInstance(LocaleUtils.getCurrentLocale(a));
                String label = fmt.format(count) + " / " + fmt.format(live.optLong("goal"))
                        + " " + a.getString(R.string.creator_subscribers);
                assertNotNull(findText(label));
                assertTrue(a.findViewById(R.id.creator_panel).isShown());
            });
            screenshot("live");
        } finally {
            run.runOnMainSync(() -> CreatorCampaign.accept(null, 0));
        }
    }

    // Opt-in QA run with a base64 response from the local creator.json route on a configured emulator.
    @Test @SdkSuppress(minSdkVersion = 29)
    public void creatorJourney() throws Exception {
        String encoded = InstrumentationRegistry.getArguments().getString("campaign");
        Assume.assumeNotNull(encoded);
        String raw = new String(Base64.decode(encoded, Base64.DEFAULT), StandardCharsets.UTF_8);
        CreatorCampaign campaign = CreatorCampaign.parse(raw);
        assertNotNull(campaign);
        JSONObject reachedData = new JSONObject(raw);
        JSONObject event = reachedData.getJSONObject("event");
        event.put("count", event.getLong("goal"));
        CreatorCampaign reached = CreatorCampaign.parse(reachedData.toString());
        assertEquals(3, campaign.videos(campaign.onboarding).size());
        JSONObject partial = new JSONObject(raw);
        partial.getJSONObject("trailer").getJSONObject("action").remove("en");
        partial.getJSONObject("event").put("goal", 0);
        partial.getJSONObject("onboarding").put("enabled", false);
        CreatorCampaign disabled = CreatorCampaign.parse(partial.toString());
        assertNull(disabled.event);
        assertNull(disabled.trailer);
        assertFalse(disabled.hasOnboarding());
        assertNotNull(disabled.behind);
        SharedPreferences prefs = app.getSharedPreferences(BattlyPlusManager.PREFS_NAME, Context.MODE_PRIVATE);
        boolean seen = prefs.getBoolean(TRAILER, false);
        boolean hasSeen = prefs.contains(TRAILER);
        String invitation = prefs.getString(INVITE, null);
        run.runOnMainSync(() -> CreatorCampaign.accept(campaign, 300_000));
        Intent home = new Intent(app, LauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try (ActivityScenario<LauncherActivity> scenario = ActivityScenario.launch(home)) {
            AtomicInteger returns = new AtomicInteger();
            scenario.onActivity(a -> a.findViewById(R.id.bui_notifications).performClick());
            waitUntil(() -> findId(R.id.creator_tabs) != null && findId(R.id.creator_tabs).isShown());
            run.runOnMainSync(() -> ((ViewGroup) findId(R.id.creator_tabs)).getChildAt(0).performClick());
            screenshot("behind");
            run.runOnMainSync(() -> ((ViewGroup) findId(R.id.creator_tabs)).getChildAt(1).performClick());
            screenshot("event");
            scenario.onActivity(a -> {
                ViewGroup host = a.findViewById(R.id.creator_panel);
                host.removeAllViews();
                host.addView(new CreatorViews(a, reached).event(), -1, -1);
                assertNotNull(findText(CreatorCampaign.text(reached.event, "reachedTitle",
                        LocaleUtils.getCurrentLocale(a))));
            });
            waitUntil(() -> ((ViewGroup) findId(R.id.bui_news_index)).getChildCount() != 0);
            run.runOnMainSync(() -> {
                ((ViewGroup) findId(R.id.bui_news_index)).getChildAt(0).performClick();
                assertEquals(View.VISIBLE, findId(R.id.launcher_news_pager).getVisibility());
                assertEquals(View.GONE, findId(R.id.creator_panel).getVisibility());
            });
            prefs.edit().remove(TRAILER).remove(INVITE).commit();
            scenario.onActivity(a -> BattlyUpdateVideoDialog.showIfNeeded(a, returns::incrementAndGet));
            String skip = app.getString(R.string.onboarding_action_skip);
            waitUntil(() -> findText(skip) != null);
            run.runOnMainSync(() -> findText(skip).performClick());
            waitUntil(() -> returns.get() == 1);
            assertFalse(prefs.contains(INVITE));

            prefs.edit().remove(TRAILER).commit();
            scenario.onActivity(a -> BattlyUpdateVideoDialog.showIfNeeded(a, returns::incrementAndGet));
            waitUntil(() -> video() != null && video().isPlaying() && video().getDuration() > 0);
            run.runOnMainSync(() -> video().seekTo(video().getDuration() - 1500));
            waitUntil(() -> campaign.id.equals(prefs.getString(INVITE, null)));
            screenshot("trailer");
            String subscribe = CreatorCampaign.text(campaign.trailer, "action", LocaleUtils.getCurrentLocale(app));
            checkYouTubeLink("/channel/" + campaign.channelId, () -> findText(subscribe).performClick());
            String later = CreatorCampaign.text(campaign.trailer, "dismiss", LocaleUtils.getCurrentLocale(app));
            run.runOnMainSync(() -> findText(later).performClick());
            waitUntil(() -> returns.get() == 2);
            scenario.onActivity(a -> BattlyUpdateVideoDialog.showIfNeeded(a, returns::incrementAndGet));
            waitUntil(() -> returns.get() == 3);
            assertEquals(3, returns.get());
            try (ActivityScenario<OnboardingActivity> setup = ActivityScenario.launch(OnboardingActivity.class)) {
                setup.onActivity(a -> {
                    ViewPager2 pager = a.findViewById(R.id.onboarding_viewpager);
                    int pages = pager.getAdapter().getItemCount();
                    assertEquals(9, pages);
                    pager.setCurrentItem(pages - 2, false);
                });
                waitUntil(() -> findText(campaign.handle) != null);
                screenshot("setup");
                String firstTitle = CreatorCampaign.text(campaign.videos(campaign.onboarding).get(0),
                        "title", LocaleUtils.getCurrentLocale(app));
                checkYouTubeLink("/watch", () -> ((View) findText(firstTitle).getParent()).performClick());
                setup.onActivity(a -> {
                    for (JSONObject video : campaign.videos(campaign.onboarding)) {
                        View title = findText(CreatorCampaign.text(video, "title", LocaleUtils.getCurrentLocale(a)));
                        android.graphics.Rect visible = new android.graphics.Rect();
                        assertNotNull(title);
                        assertTrue(title.getGlobalVisibleRect(visible));
                        assertEquals(title.getHeight(), visible.height());
                    }
                    a.findViewById(R.id.onboarding_btn_next).performClick();
                    assertEquals(8, ((ViewPager2) a.findViewById(R.id.onboarding_viewpager)).getCurrentItem());
                });
            }
        } finally {
            SharedPreferences.Editor restore = prefs.edit().putString(INVITE, invitation);
            if (hasSeen) restore.putBoolean(TRAILER, seen); else restore.remove(TRAILER);
            restore.commit();
            run.runOnMainSync(() -> CreatorCampaign.accept(null, 0));
        }
    }

    // Intercept the external intent: the emulator must not sign in or change a YouTube account.
    private void checkYouTubeLink(String path, Runnable click) {
        IntentFilter filter = new IntentFilter(Intent.ACTION_VIEW);
        filter.addDataScheme("https");
        filter.addDataAuthority("www.youtube.com", null);
        filter.addDataPath(path, PatternMatcher.PATTERN_LITERAL);
        Instrumentation.ActivityMonitor monitor = run.addMonitor(filter, null, true);
        try {
            run.runOnMainSync(click);
            assertEquals(1, monitor.getHits());
        } finally {
            run.removeMonitor(monitor);
        }
    }

    private interface Condition { boolean ready(); }
    private void waitUntil(Condition condition) {
        long end = SystemClock.uptimeMillis() + 18000;
        AtomicReference<Boolean> ready = new AtomicReference<>();
        do {
            run.runOnMainSync(() -> ready.set(condition.ready()));
            if (ready.get()) return;
            SystemClock.sleep(120);
        } while (SystemClock.uptimeMillis() < end);
        fail("UI did not reach expected state");
    }

    private interface Match { boolean matches(View view); }
    private View findId(int id) { return find(v -> v.getId() == id); }
    private View findText(String text) {
        return find(v -> v instanceof TextView && text.contentEquals(((TextView) v).getText()) && v.isShown());
    }
    private VideoView video() { return (VideoView) find(v -> v instanceof VideoView); }
    private View find(Match match) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            View found = find(root, match);
            if (found != null) return found;
        }
        return null;
    }
    private View find(View view, Match match) {
        if (match.matches(view)) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = find(group.getChildAt(i), match);
                if (found != null) return found;
            }
        }
        return null;
    }
    private void screenshot(String name) throws Exception {
        SystemClock.sleep(2150);
        run.waitForIdleSync();
        Bitmap shot = run.getUiAutomation().takeScreenshot();
        assertNotNull(shot);
        try (FileOutputStream stream = new FileOutputStream(new File(app.getCacheDir(), "creator-" + name + ".png"))) {
            assertTrue(shot.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally {
            shot.recycle();
        }
    }
}
