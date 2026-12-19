package net.kdt.pojavlaunch.fragments;

final class LastPlayedTime {
    private static final long MINUTE_MS = 60_000L;

    final boolean justNow;
    final long refreshInMillis;

    LastPlayedTime(long lastPlayedAt, long now) {
        long elapsed = now - lastPlayedAt;
        justNow = elapsed < MINUTE_MS;
        // A log can be ahead of the device clock after a clock change or an import.
        refreshInMillis = elapsed < 0
                ? Math.min(-elapsed, MINUTE_MS)
                : MINUTE_MS - elapsed % MINUTE_MS;
    }
}
