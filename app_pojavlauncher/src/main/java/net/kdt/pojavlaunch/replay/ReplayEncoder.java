package net.kdt.pojavlaunch.replay;

import android.graphics.Bitmap;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.os.Build;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;

final class ReplayEncoder implements AutoCloseable {
    private static final String AVC = MediaFormat.MIMETYPE_VIDEO_AVC;
    private static native boolean convert(Bitmap frame, ByteBuffer y, int ys,
            ByteBuffer u, int us, ByteBuffer v, int vs, int step);

    static final class Clip implements AutoCloseable {
        final MediaFormat format;
        final List<ClipWindow.Sample> frames;
        Clip(MediaFormat format, List<ClipWindow.Sample> frames) {
            this.format = format;
            this.frames = frames;
            for (ClipWindow.Sample frame : frames) if (frame.segment != null) frame.segment.retain();
        }

        @Override public void close() {
            for (ClipWindow.Sample frame : frames) if (frame.segment != null) frame.segment.close();
        }
    }

    private final ClipWindow window;
    private final MediaCodec codec;
    private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    private MediaFormat output;
    private final int size;
    private int stalls;

    ReplayEncoder(int w, int h, int fps, int bitrate, int seconds, File cache) throws IOException {
        System.loadLibrary("battly_replay");
        size = w * h * 3 / 2;
        // Reserve headroom for variable bitrate bursts without retaining minutes of AVC on the heap.
        int nominal = bitrate / 8 * (seconds + 4);
        int limit = 20 * 1024 * 1024;
        int budget = nominal * 5 / 4;
        window = nominal > limit ? new ClipWindow(seconds, budget, cache)
                : new ClipWindow(seconds, Math.min(budget, limit));
        MediaFormat format = MediaFormat.createVideoFormat(AVC, w, h);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
        format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
        format.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
        if (Build.VERSION.SDK_INT >= 29) format.setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0);
        codec = MediaCodec.createEncoderByType(AVC);
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
        } catch (RuntimeException | Error e) {
            codec.release();
            throw e;
        }
    }

    String name() { return codec.getName(); }

    // Most codecs already return a zero-based plane. Preserve offsets on devices that do not.
    private static ByteBuffer plane(Image.Plane plane) {
        ByteBuffer b = plane.getBuffer();
        return b.position() == 0 && b.limit() == b.capacity() ? b : b.slice();
    }

    // Never queue a backlog if the encoder falls behind the game.
    boolean encode(Bitmap frame, long timestampUs) throws IOException {
        drain();
        int slot = codec.dequeueInputBuffer(0);
        if (slot < 0) {
            if (++stalls > 50) throw new IOException("AVC input stalled");
            return false;
        }
        stalls = 0;
        Image image = codec.getInputImage(slot);
        if (image == null) throw new IOException("AVC flexible input unavailable");
        Image.Plane[] p = image.getPlanes();
        if (p.length != 3 || p[0].getPixelStride() != 1
                || p[1].getPixelStride() != p[2].getPixelStride()
                || !convert(frame, plane(p[0]), p[0].getRowStride(),
                    plane(p[1]), p[1].getRowStride(), plane(p[2]), p[2].getRowStride(), p[1].getPixelStride()))
            throw new IOException("Unsupported YUV layout");
        codec.queueInputBuffer(slot, 0, size, timestampUs, 0);
        return true;
    }

    private void drain() throws IOException {
        for (;;) {
            int slot = codec.dequeueOutputBuffer(info, 0);
            if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                output = codec.getOutputFormat();
                continue;
            }
            if (slot < 0) return;
            try {
                if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    ByteBuffer buffer = codec.getOutputBuffer(slot);
                    buffer.position(info.offset);
                    buffer.limit(info.offset + info.size);
                    window.push(info.presentationTimeUs, (info.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0, buffer);
                }
            } finally {
                codec.releaseOutputBuffer(slot, false);
            }
        }
    }

    Clip snapshot() throws IOException {
        drain();
        return output == null || !window.ready() ? null : new Clip(output, window.snapshot());
    }

    @Override public void close() {
        window.close();
        codec.release();
    }
}
