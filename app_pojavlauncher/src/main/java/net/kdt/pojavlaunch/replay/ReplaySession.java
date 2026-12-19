package net.kdt.pojavlaunch.replay;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.PixelCopy;
import android.view.Surface;

import androidx.annotation.RequiresApi;

import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.LogTailReader;

import java.io.File;
import java.io.IOException;
import java.util.regex.Pattern;

/** One in-flight frame. Never touches the game's EGL context, window chrome or microphone. */
@RequiresApi(24)
final class ReplaySession {
    static final int[] WIDTHS = {640, 960, 1280, 1280};
    static final int[] FPS = {15, 24, 30, 60};
    private static final int[] BITRATES = {1_200_000, 2_500_000, 4_000_000, 7_000_000};

    // Reserve headroom for the game when the renderer is already struggling.
    static int captureRate(int target, int rendered) {
        if (rendered <= 0 || rendered >= target) return target;
        return Math.min(target, Math.max(5, rendered * 4 / 5));
    }

    interface Listener {
        default int gameFps() { return 0; }
        default int controlsRevision() { return -1; }
        void drawControls(Bitmap frame);
        void failed();
        default void gameClosed() {}
        void snapshot(ReplayEncoder.Clip clip);
    }

    // A server message or leaving a world isn't a client shutdown.
    private static final Pattern CLIENT_STOP = Pattern.compile(
            "(?m)^(?:\\[[^\\]\\r\\n]+] )?\\[(?:Render thread|Client thread)/INFO](?: \\[[^\\]\\r\\n]+])?: Stopping!\\s*$");

    static boolean clientStopped(String tail) {
        return CLIENT_STOP.matcher(tail).find();
    }

    private boolean closingSource(int result) {
        if (count == 0 || (result != PixelCopy.ERROR_SOURCE_NO_DATA
                && result != PixelCopy.ERROR_SOURCE_INVALID)) return false;
        try {
            return clientStopped(LogTailReader.readUtf8Tail(
                    new File(Tools.DIR_GAME_HOME, "latestlog.txt"), 16 * 1024));
        } catch (IOException | SecurityException ignored) {
            return false;
        }
    }

    // PixelCopy can share Android's RenderThread with the UI. Leave time for
    // drawing when copies repeatedly take most of the capture budget.
    static final class CopyBudget {
        private int slow;
        private long until, cooldown;

        long interval(long now, long period, long cost) {
            if (cost > period * 3 / 4) {
                if (++slow >= 3) {
                    cooldown = Math.min(200_000_000L, cost * 2);
                    until = now + 2_000_000_000L;
                    slow = 0;
                }
            } else {
                slow = 0;
            }
            return now < until ? Math.max(period, cooldown) : period;
        }
    }

    // Anchor deadlines to the previous slot, not to the scheduler's (rounded) wake-up.
    static long nextDeadline(long now, long previous, long period) {
        if (previous == 0 || now - previous >= period) return now + period;
        return previous + period;
    }

    private final HandlerThread thread;
    private final File cache;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Surface surface;
    private final boolean owned, controls;
    private final int w, h, fps, rate, seconds;
    private final Listener listener;
    private Handler worker;
    private ReplayEncoder encoder;
    private Bitmap frame, overlay;
    private Canvas composite;
    private long redrawAt;
    private int revision;
    private int redraws;
    private volatile boolean stopped;
    private long next, start, capturedUs, inputNanos, sampleTime;
    private long intervalNanos;
    private final CopyBudget budget = new CopyBudget();
    private long copyStarted;
    private int errors, count, skipped;

    ReplaySession(Surface surface, boolean owned, boolean controls, int width, int height,
                  int preset, int seconds, File cache, Listener listener) {
        this.cache = cache;
        this.surface = surface;
        this.owned = owned;
        this.controls = controls;
        this.listener = listener;
        this.seconds = seconds;
        int target = WIDTHS[preset];
        float ratio = Math.min(1f, (float) target / Math.max(width, height));
        w = Math.max(16, Math.round(width * ratio / 16) * 16);
        h = Math.max(16, Math.round(height * ratio / 16) * 16);
        fps = FPS[preset];
        rate = BITRATES[preset];
        thread = new HandlerThread("Battly Replay", fps == 60 ?
                android.os.Process.THREAD_PRIORITY_DEFAULT : android.os.Process.THREAD_PRIORITY_BACKGROUND);
    }

    void begin() {
        thread.start();
        worker = new Handler(thread.getLooper());
        worker.post(() -> {
            if (stopped) return;
            try {
                encoder = new ReplayEncoder(w, h, fps, rate, seconds, cache);
                frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                if (controls && listener.controlsRevision() != -1) {
                    try {
                        overlay = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                        composite = new Canvas(frame);
                    } catch (OutOfMemoryError ignored) {
                        overlay = null; // Drawing directly also works on memory-constrained devices.
                    }
                }
                start = System.nanoTime();
                Log.i("BattlyReplay", encoder.name() + " " + w + "x" + h + " @" + fps + " controls=" + controls);
                capture();
            } catch (IOException | RuntimeException | LinkageError | OutOfMemoryError e) {
                fail(e);
            }
        });
    }

    private final Runnable tick = this::capture;
    private final PixelCopy.OnPixelCopyFinishedListener copyCallback = this::copied;
    private final Runnable draw = this::drawControls;
    private final Runnable submit = this::encode;

    private void capture() {
        if (stopped) return;
        try {
            long now = System.nanoTime();
            if (now >= sampleTime) {
                int rendered = 0;
                try {
                    rendered = listener.gameFps();
                } catch (RuntimeException | LinkageError ignored) {
                    // Older renderers may not expose a frame counter.
                }
                intervalNanos = 1_000_000_000L / captureRate(fps, rendered);
                sampleTime = now + 1_000_000_000L;
            }
            next = nextDeadline(now, next, intervalNanos);
            // PTS belongs to the source image, not to the varying time spent drawing controls.
            capturedUs = (now - start) / 1000;
            copyStarted = now;
            PixelCopy.request(surface, frame, copyCallback, worker);
        } catch (RuntimeException | OutOfMemoryError e) {
            fail(e);
        }
    }

    private void copied(int result) {
        if (stopped) return;
        if (result != PixelCopy.SUCCESS) {
            // Some SurfaceView backends signal readiness while the JVM is still loading.
            if (result == PixelCopy.ERROR_SOURCE_NO_DATA && count == 0
                    && System.nanoTime() - start < 60_000_000_000L) {
                worker.postDelayed(tick, 250);
                return;
            }
            if (++errors < 8) {
                worker.postDelayed(tick, 100);
            } else if (closingSource(result)) {
                main.post(() -> {
                    if (stopped) return;
                    stop();
                    listener.gameClosed();
                });
            } else {
                fail(new IOException("Surface copy: " + result));
            }
            return;
        }
        errors = 0;
        long now = System.nanoTime();
        long period = budget.interval(now, intervalNanos, now - copyStarted);
        if (period > intervalNanos) next = Math.max(next, copyStarted + period);
        if (!controls || (overlay != null && revision == listener.controlsRevision()
                && SystemClock.uptimeMillis() < redrawAt)) {
            encode();
        } else {
            main.post(draw);
        }
    }

    private void drawControls() {
        if (stopped) return;
        try {
            // Only one frame is in flight: the worker never reads the layer while UI draws.
            if (overlay != null) {
                revision = listener.controlsRevision();
                redrawAt = SystemClock.uptimeMillis() + 250;
                overlay.eraseColor(0);
            }
            listener.drawControls(overlay != null ? overlay : frame);
            redraws++;
            worker.post(submit);
        } catch (RuntimeException | OutOfMemoryError e) {
            fail(e);
        }
    }

    private void encode() {
        if (stopped) return;
        try {
            if (overlay != null) composite.drawBitmap(overlay, 0f, 0f, null);
            long before = SystemClock.elapsedRealtimeNanos();
            if (encoder.encode(frame, capturedUs)) count++;
            else skipped++;
            inputNanos += SystemClock.elapsedRealtimeNanos() - before;
            // Under pressure let frames go rather than competing with Minecraft to catch up.
            long remaining = next - System.nanoTime();
            if (remaining <= 0) {
                next = 0;
                worker.postDelayed(tick, 1);
            } else {
                worker.postDelayed(tick, (remaining + 500_000) / 1_000_000);
            }
        } catch (IOException | RuntimeException | LinkageError | OutOfMemoryError e) {
            fail(e);
        }
    }

    void save() {
        worker.post(() -> {
            if (stopped) return;
            try {
                ReplayEncoder.Clip copy = encoder.snapshot();
                main.post(() -> {
                    if (!stopped) listener.snapshot(copy);
                    else if (copy != null) copy.close();
                });
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                fail(e);
            }
        });
    }

    private void fail(Throwable error) {
        Log.w("BattlyReplay", "Capture stopped", error);
        main.post(() -> {
            if (stopped) return;
            stop();
            listener.failed();
        });
    }

    void stop() {
        if (stopped) return;
        stopped = true;
        if (worker == null) {
            if (owned) surface.release();
            return;
        }
        main.removeCallbacks(draw);
        worker.removeCallbacks(tick);
        worker.post(() -> {
            try {
                if (encoder != null) encoder.close();
            } catch (RuntimeException e) {
                Log.w("BattlyReplay", "Closing codec", e);
            } finally {
                if (owned) surface.release();
                encoder = null;
                // PixelCopy may still own the bitmap. Do not recycle it under the copier.
                frame = overlay = null;
                composite = null;
                if (count > 0) Log.i("BattlyReplay", "frames=" + count + " skipped=" + skipped
                        + " redraws=" + redraws + " inputUs=" + inputNanos / (count * 1000L)
                        + " elapsedMs=" + (System.nanoTime() - start) / 1000000);
                thread.quitSafely();
            }
        });
    }
}
