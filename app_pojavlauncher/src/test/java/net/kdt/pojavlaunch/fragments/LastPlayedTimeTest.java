package net.kdt.pojavlaunch.fragments;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LastPlayedTimeTest {
    private static final long LAST_PLAYED = 1_700_000_012_345L;

    @Test
    public void justNowEndsExactlyOneMinuteAfterPlaying() {
        LastPlayedTime initial = new LastPlayedTime(LAST_PLAYED, LAST_PLAYED);
        assertTrue(initial.justNow);
        assertEquals(60_000L, initial.refreshInMillis);

        LastPlayedTime before = new LastPlayedTime(LAST_PLAYED, LAST_PLAYED + 59_999L);
        assertTrue(before.justNow);
        assertEquals(1L, before.refreshInMillis);

        LastPlayedTime minute = new LastPlayedTime(LAST_PLAYED, LAST_PLAYED + 60_000L);
        assertFalse(minute.justNow);
        assertEquals(60_000L, minute.refreshInMillis);
    }

    @Test
    public void lateRefreshStillTargetsNextElapsedMinute() {
        LastPlayedTime time = new LastPlayedTime(LAST_PLAYED, LAST_PLAYED + 3_585_000L);
        assertFalse(time.justNow);
        assertEquals(15_000L, time.refreshInMillis);
    }

    @Test
    public void futureLogsNeverShowAFutureTimeOrSuspendRefresh() {
        LastPlayedTime near = new LastPlayedTime(LAST_PLAYED, LAST_PLAYED - 500L);
        assertTrue(near.justNow);
        assertEquals(500L, near.refreshInMillis);
        LastPlayedTime far = new LastPlayedTime(LAST_PLAYED, LAST_PLAYED - 86_400_000L);
        assertTrue(far.justNow);
        assertEquals(60_000L, far.refreshInMillis);
    }
}
