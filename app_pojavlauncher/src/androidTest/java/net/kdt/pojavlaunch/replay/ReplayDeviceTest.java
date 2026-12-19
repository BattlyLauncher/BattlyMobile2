package net.kdt.pojavlaunch.replay;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.os.SystemClock;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.File;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

@SdkSuppress(minSdkVersion = 24)
public class ReplayDeviceTest {
    private final Instrumentation device = InstrumentationRegistry.getInstrumentation();

    @Test public void onlyGame15s() throws Exception { record(false, false, 15, 0); }
    @Test public void longClip60fps() throws Exception { record(false, true, 180, 3); }
    @Test public void minute60fps() throws Exception { record(false, false, 60, 3); }
    @Test public void textureWithOverlay30s() throws Exception { record(true, true, 30, 1); }

    private void record(boolean texture, boolean overlay, int seconds, int level) throws Exception {
        Intent intent = new Intent(device.getTargetContext(), ReplayProbeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("texture", texture);
        ReplayProbeActivity probe = (ReplayProbeActivity) device.startActivitySync(intent);
        AtomicReference<ReplaySession> session = new AtomicReference<>();
        AtomicReference<ReplayEncoder.Clip> result = new AtomicReference<>();
        CountDownLatch saved = new CountDownLatch(1);
        AtomicBoolean failed = new AtomicBoolean();
        AtomicInteger redraws = new AtomicInteger();
        AtomicInteger revision = new AtomicInteger();
        Paint paint = new Paint();
        paint.setColor(Color.GREEN);
        ReplaySession.Listener listener = new ReplaySession.Listener() {
            @Override public int controlsRevision() { return revision.get(); }
            @Override public void drawControls(Bitmap frame) {
                redraws.incrementAndGet();
                int x = revision.get() == 0 ? 0 : 140;
                new Canvas(frame).drawRect(x, 0, x + 128, 128, paint);
            }
            @Override public void snapshot(ReplayEncoder.Clip clip) { result.set(clip); saved.countDown(); }
            @Override public void failed() { failed.set(true); saved.countDown(); }
        };
        try {
            device.waitForIdleSync();
            SystemClock.sleep(450);
            device.runOnMainSync(() -> {
                session.set(ReplayController.forView(probe.source, overlay, level, seconds, listener));
                if (session.get() != null) session.get().begin();
            });
            assertNotNull(session.get());
            long end = SystemClock.elapsedRealtime() + 1000L * seconds + 2100;
            int n = 0;
            while (!failed.get() && SystemClock.elapsedRealtime() < end) {
                int color = Color.rgb(n++ % 120, 10, 230);
                if (texture) {
                    TextureView v = (TextureView) probe.source;
                    Canvas c = v.lockCanvas();
                    assertNotNull(c);
                    c.drawColor(color);
                    v.unlockCanvasAndPost(c);
                } else {
                    SurfaceHolder h = ((SurfaceView) probe.source).getHolder();
                    Canvas c = h.lockCanvas();
                    assertNotNull(c);
                    c.drawColor(color);
                    h.unlockCanvasAndPost(c);
                }
                if (SystemClock.elapsedRealtime() >= end - 3000) revision.set(1);
                SystemClock.sleep(level == 3 ? 9 : 80);
            }
            assertFalse("capture stopped", failed.get());
            device.runOnMainSync(() -> session.get().save());
            assertTrue(saved.await(5, TimeUnit.SECONDS));
            ReplayEncoder.Clip clip = result.get();
            assertNotNull(clip);
            assertTrue(clip.frames.get(0).key);
            assertTrue(clip.frames.size() > seconds * 2);
            long duration = clip.frames.get(clip.frames.size() - 1).time - clip.frames.get(0).time;
            assertTrue("duration=" + duration, duration <= seconds * 1000000L && duration > (seconds - 4) * 1000000L);
            if (level == 3) {
                double rate = (clip.frames.size() - 1) * 1_000_000.0 / duration;
                assertTrue("fps=" + rate, rate > 58 && rate < 61);
            }
            File file = File.createTempFile("replay", ".mp4", probe.getCacheDir());
            MediaMetadataRetriever video = new MediaMetadataRetriever();
            try {
                ReplayFiles.mux(new MediaMuxer(file.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4), clip);
                video.setDataSource(file.getPath());
                Bitmap frame = video.getFrameAtTime(0);
                assertNotNull(frame);
                assertTrue(Color.blue(frame.getPixel(frame.getWidth() / 2, frame.getHeight() / 2)) > 175);
                assertEquals(overlay, Color.green(frame.getPixel(30, 30)) > 175);
                if (overlay) {
                    assertTrue(redraws.get() < clip.frames.size());
                    Bitmap last = video.getFrameAtTime(duration - 800000, MediaMetadataRetriever.OPTION_CLOSEST);
                    assertNotNull(last);
                    assertTrue(Color.green(last.getPixel(30, 30)) < 100);
                    assertTrue(Color.green(last.getPixel(160, 30)) > 175);
                } else assertEquals(0, redraws.get());
                android.util.Log.i("BattlyReplay", "Decoded: " + frame.getWidth() + "x" + frame.getHeight()
                        + " durationUs=" + duration + " frames=" + clip.frames.size() + " controls=" + overlay);
            } finally {
                video.release();
                file.delete();
            }
        } finally {
            if (result.get() != null) result.get().close();
            device.runOnMainSync(() -> {
                if (session.get() != null) session.get().stop();
                probe.finish();
            });
        }
    }
}
