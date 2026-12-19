package net.kdt.pojavlaunch.progresskeeper;

/** A transfer sample. Processed bytes can include cached files, network bytes cannot. */
public final class TransferProgress {
    private static final long SECOND = 1_000_000_000L;
    public final long processed, total;
    public final int pending;
    public final String nextFile;
    private final long rate, sampledAt;

    private TransferProgress(long processed, long total, long rate, long sampledAt,
                             int pending, String nextFile) {
        this.processed = processed;
        this.total = total;
        this.rate = rate;
        this.sampledAt = sampledAt;
        this.pending = pending;
        this.nextFile = nextFile;
    }

    public int percent() {
        return total > 0 && processed <= total ? (int) (processed * 100d / total) : -1;
    }

    public long bytesPerSecond() {
        return System.nanoTime() - sampledAt < 3 * SECOND ? rate : 0;
    }

    public long remainingSeconds() {
        long speed = bytesPerSecond();
        if (speed <= 0 || total <= processed) return 0;
        return (long) Math.ceil((total - processed) / (double) speed);
    }

    /** One meter per transfer. Restart sampling if a retry moves the offset backwards. */
    public static final class Meter {
        private long baselineTime, baselineBytes = -1, lastBytes, lastChange, speed;
        private long lastReport, lastProcessed;

        public TransferProgress sample(long current, long total) {
            return sample(current, total, current, 0, null);
        }

        public TransferProgress sample(long current, long total, long network, int pending, String nextFile) {
            long now = System.nanoTime();
            if (baselineBytes < 0 || network < lastBytes || current < lastProcessed || now - lastChange >= 3 * SECOND) {
                baselineTime = lastChange = now;
                baselineBytes = network;
                speed = 0;
                lastReport = 0;
            }
            boolean justCompleted = total > 0 && current >= total && lastProcessed < total;
            lastProcessed = current;
            if (network != lastBytes) lastChange = now;
            lastBytes = network;
            long elapsed = now - baselineTime;
            if (elapsed >= SECOND && network > baselineBytes) {
                long measured = Math.round((network - baselineBytes) * (double) SECOND / elapsed);
                speed = speed == 0 ? measured : (speed + measured) / 2;
                baselineTime = now;
                baselineBytes = network;
            }
            // Avoid dispatching a UI event for each buffer read. Always publish the last sample.
            if (!justCompleted && lastReport != 0 && now - lastReport < SECOND / 5) return null;
            lastReport = now;
            return new TransferProgress(current, total, total > 0 && current >= total ? 0 : speed,
                    lastChange, pending, nextFile);
        }
    }
}
