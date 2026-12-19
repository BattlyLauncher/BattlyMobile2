package net.kdt.pojavlaunch.utils;

import android.content.Context;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.AdLoader;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.nativead.NativeAd;
import com.google.android.gms.ads.nativead.NativeAdView;

import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.VoiceChatProbeActivity;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/** Opt-in network check. No account changes and no production ad units. */
public class NativeAdDemoDeviceTest {
    @Test public void demoAdBindsToCatalogCard() throws Exception {
        assumeTrue(BuildConfig.DEBUG && "true".equals(
                InstrumentationRegistry.getArguments().getString("demoAds")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String id = context.getString(R.string.battly_workspace_native_ad_unit_id);
        assertEquals("ca-app-pub-3940256099942544/2247696110", id);
        assertEquals(id, context.getString(R.string.battly_controls_native_ad_unit_id));
        CountDownLatch ready = new CountDownLatch(1);
        CountDownLatch loaded = new CountDownLatch(1);
        AtomicReference<NativeAd> received = new AtomicReference<>();
        AtomicReference<String> failure = new AtomicReference<>();
        MobileAds.initialize(context, status -> ready.countDown());
        assertTrue("Ads initialization timed out", ready.await(30, TimeUnit.SECONDS));
        try (ActivityScenario<VoiceChatProbeActivity> scenario = ActivityScenario.launch(VoiceChatProbeActivity.class)) {
            scenario.onActivity(activity -> new AdLoader.Builder(activity, id)
                    .forNativeAd(ad -> {
                        if (activity.isFinishing() || activity.isDestroyed()) ad.destroy();
                        else received.set(ad);
                        loaded.countDown();
                    })
                    .withAdListener(new AdListener() {
                        @Override public void onAdFailedToLoad(LoadAdError error) {
                            failure.set(error.getDomain() + " " + error.getCode() + ": " + error.getMessage());
                            loaded.countDown();
                        }
                    })
                    .build().loadAd(new AdRequest.Builder().build()));
            assertTrue("Demo ad timed out", loaded.await(30, TimeUnit.SECONDS));
            assertNull(failure.get());
            assertNotNull(received.get());
            scenario.onActivity(activity -> {
                NativeAdView card = BattlyNativeAdHelper.createCatalogCardView(activity, received.get());
                activity.setContentView(card);
                assertNotNull(card.getHeadlineView());
                assertNotNull(card.getCallToActionView());
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        } finally {
            if (received.get() != null) {
                InstrumentationRegistry.getInstrumentation().runOnMainSync(received.get()::destroy);
            }
        }
    }
}
