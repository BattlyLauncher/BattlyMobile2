package net.kdt.pojavlaunch.utils;

import org.junit.Test;

import static net.kdt.pojavlaunch.utils.PerformanceCenterStats.Advice;
import static org.junit.Assert.assertEquals;

public class PerformanceCenterStatsTest {
    private final PerformanceCenterStats stats = new PerformanceCenterStats();

    private void samples(int... values) {
        for (int value : values) stats.add(value);
    }

    private Advice advice() {
        return stats.advice(false, false, false);
    }

    @Test public void waitsForFiveValidSamplesAndKeepsGaps() {
        samples(60, -1, 0, 60, 59, 61);
        assertEquals(Advice.COLLECTING, advice());
        assertEquals(-1, stats.stability());
        assertEquals(0, stats.sample(PerformanceCenterStats.CAPACITY - 4));
        samples(60);
        assertEquals(100, stats.stability());
        assertEquals(59, stats.minimum());
        assertEquals(61, stats.maximum());
        assertEquals(Advice.STEADY, advice());
        samples(0);
        assertEquals(Advice.NO_FPS, advice());
    }

    @Test public void includesBothTenPercentBoundaries() {
        samples(54, 60, 60, 66, 67);
        assertEquals(60, stats.median());
        assertEquals(80, stats.stability());
        assertEquals(Advice.STEADY, advice());
        samples(53);
        assertEquals(67, stats.stability());
        assertEquals(Advice.VARIABLE, advice());
    }

    @Test public void usesUnroundedMedianForStability() {
        samples(54, 60, 60, 61, 61, 67);
        assertEquals(61, stats.median());
        assertEquals(67, stats.stability());
    }

    @Test public void oldSamplesExpireEvenWhenTheCounterStops() {
        samples(3, 120);
        for (int i = 0; i < PerformanceCenterStats.CAPACITY - 1; i++) stats.add(60);
        assertEquals(60, stats.minimum());
        assertEquals(120, stats.maximum());
        stats.add(60);
        assertEquals(60, stats.maximum());
        assertEquals(100, stats.stability());
        for (int i = 0; i < PerformanceCenterStats.CAPACITY; i++) stats.add(0);
        assertEquals(0, stats.maximum());
        assertEquals(0, stats.minimum());
        assertEquals(0, stats.median());
        assertEquals(-1, stats.stability());
        assertEquals(Advice.NO_FPS, advice());
    }

    @Test public void sustainedLowFpsAndDeviceWarningsHavePriority() {
        samples(22, 23, 24, 23, 100);
        assertEquals(Advice.LOW_FPS, advice());
        assertEquals(Advice.LOW_BATTERY, stats.advice(false, false, true));
        assertEquals(Advice.MEMORY, stats.advice(false, true, true));
        assertEquals(Advice.THERMAL, stats.advice(true, true, true));
    }

    @Test public void oneSlowSampleDoesNotTriggerLowFpsAdvice() {
        samples(60, 60, 60, 60, 1);
        assertEquals(Advice.STEADY, advice());
    }

    @Test public void neverReportsChargingOrMissingCurrentAsDrain() {
        assertEquals(-1, PerformanceCenterStats.dischargeMa(Integer.MIN_VALUE));
        assertEquals(-1, PerformanceCenterStats.dischargeMa(0));
        assertEquals(-1, PerformanceCenterStats.dischargeMa(600000));
        assertEquals(1701, PerformanceCenterStats.dischargeMa(-1700600));
    }

    @Test public void rejectsInvalidBatteryLevels() {
        assertEquals(-1, PerformanceCenterStats.batteryPercent(1, 0));
        assertEquals(-1, PerformanceCenterStats.batteryPercent(-1, 100));
        assertEquals(-1, PerformanceCenterStats.batteryPercent(101, 100));
        assertEquals(0, PerformanceCenterStats.batteryPercent(0, 100));
        assertEquals(75, PerformanceCenterStats.batteryPercent(3, 4));
    }
}
