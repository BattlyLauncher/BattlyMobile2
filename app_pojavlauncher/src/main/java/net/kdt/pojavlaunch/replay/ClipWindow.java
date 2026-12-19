package net.kdt.pojavlaunch.replay;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Only complete groups of AVC pictures can be dropped from the front. */
final class ClipWindow implements AutoCloseable {
    static final class Sample {
        final long time;
        final boolean key;
        final byte[] data;
        final int length;
        final ReplaySegment segment;
        final int offset;
        Sample(long time, boolean key, byte[] data, int length, ReplaySegment segment, int offset) {
            this.segment = segment;
            this.offset = offset;
            if (segment != null) segment.retain();
            this.length = length;
            this.time = time;
            this.key = key;
            this.data = data;
        }
    }

    private final long durationUs;
    private final int budget;
    private final File cache;
    private ReplaySegment current;
    private final ArrayDeque<Sample> samples = new ArrayDeque<>();
    private static final int MAX_SPARES = 48;
    private static final int MAX_SPARE_BYTES = 512 * 1024;
    private final ArrayDeque<byte[]> spares = new ArrayDeque<>();
    private int bytes, spareBytes;
    private long pinnedThrough = Long.MIN_VALUE;

    ClipWindow(int seconds, int budget) {
        this(seconds, budget, null);
    }

    ClipWindow(int seconds, int budget, File cache) {
        this.cache = cache;
        this.durationUs = seconds * 1_000_000L;
        this.budget = budget;
    }

    void push(long us, boolean key, ByteBuffer input) throws IOException {
        int length = input.remaining();
        if (length == 0 || (!samples.isEmpty() && us <= samples.getLast().time)) return;
        while (!samples.isEmpty() && (length > budget - bytes
                || us - samples.getFirst().time > durationUs || !samples.getFirst().key)) {
            Sample old = samples.removeFirst();
            if (old.segment != null) {
                bytes -= old.length;
                old.segment.close();
                continue;
            }
            bytes -= old.data.length;
            if (old.time > pinnedThrough && spares.size() < MAX_SPARES
                    && old.data.length <= MAX_SPARE_BYTES - spareBytes) {
                spares.addLast(old.data);
                spareBytes += old.data.length;
            }
        }
        if (length > budget || (samples.isEmpty() && !key)) return;
        if (cache != null) {
            if (current == null || !current.fits(length)) {
                ReplaySegment fresh = new ReplaySegment(cache);
                if (current != null) current.close();
                current = fresh;
            }
            int offset = current.append(input);
            samples.addLast(new Sample(us, key, null, length, current, offset));
            bytes += length;
            return;
        }
        byte[] data = take(length);
        input.get(data, 0, length);
        samples.addLast(new Sample(us, key, data, length, null, 0));
        bytes += data.length;
    }

    // A GOP expires at once. Reuse its buffers gradually, within the same byte budget.
    private byte[] take(int length) {
        int count = spares.size();
        for (int i = 0; i < count; i++) {
            byte[] data = spares.removeFirst();
            if (data.length >= length && data.length - length <= length / 8) {
                spareBytes -= data.length;
                return data;
            }
            spares.addLast(data);
        }
        // Round to the next 128 bytes only when the padding is small and fits the budget.
        int padding = (-length) & 127;
        int capacity = padding <= length / 16 && length + padding <= budget - bytes ? length + padding : length;
        while (capacity > budget - bytes - spareBytes) spareBytes -= spares.removeFirst().length;
        return new byte[capacity];
    }

    List<Sample> snapshot() {
        // A background muxer may still hold these exact arrays after the ring advances.
        if (!samples.isEmpty()) pinnedThrough = samples.getLast().time;
        spares.clear();
        spareBytes = 0;
        return new ArrayList<>(samples);
    }

    @Override public void close() {
        for (Sample sample : samples) if (sample.segment != null) sample.segment.close();
        samples.clear();
        if (current != null) current.close();
        current = null;
    }

    boolean ready() {
        return samples.size() > 1 && samples.getLast().time - samples.getFirst().time >= 500_000L;
    }
}
