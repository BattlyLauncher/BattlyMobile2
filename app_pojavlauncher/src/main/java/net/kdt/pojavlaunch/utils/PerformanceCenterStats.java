package net.kdt.pojavlaunch.utils;

import java.util.Arrays;

/** One slot per second. A gap is not evidence that the game rendered zero frames. */
final class PerformanceCenterStats {
    static final int CAPACITY = 30;
    private static final int MIN_SAMPLES = 5;

    enum Advice { THERMAL, MEMORY, LOW_BATTERY, NO_FPS, COLLECTING, LOW_FPS, VARIABLE, STEADY }

    private final int[] fps = new int[CAPACITY];
    private final int[] sorted = new int[CAPACITY];
    private int count;
    private int median;
    private int stability = -1;

    void add(int value) {
        System.arraycopy(fps, 1, fps, 0, CAPACITY - 1);
        fps[CAPACITY - 1] = Math.max(0, value);
        count = 0;
        for (int sample : fps) {
            if (sample > 0) sorted[count++] = sample;
        }
        Arrays.sort(sorted, 0, count);
        if (count == 0) {
            median = 0;
            stability = -1;
            return;
        }
        double center = (sorted[(count - 1) / 2] + (double) sorted[count / 2]) / 2;
        median = (int) Math.round(center);
        int nearMedian = 0;
        for (int i = 0; i < count; i++) {
            if (Math.abs(sorted[i] - center) * 10 <= center) nearMedian++;
        }
        stability = count < MIN_SAMPLES ? -1 : Math.round(100f * nearMedian / count);
    }

    int sample(int index) { return fps[index]; }
    int latest() { return fps[CAPACITY - 1]; }
    int minimum() { return count == 0 ? 0 : sorted[0]; }
    int maximum() { return count == 0 ? 0 : sorted[count - 1]; }
    int median() { return median; }
    int stability() { return stability; }

    Advice advice(boolean hot, boolean lowMemory, boolean lowBattery) {
        if (hot) return Advice.THERMAL;
        if (lowMemory) return Advice.MEMORY;
        if (lowBattery) return Advice.LOW_BATTERY;
        if (latest() == 0) return Advice.NO_FPS;
        if (count < MIN_SAMPLES) return Advice.COLLECTING;
        if (median < 30) return Advice.LOW_FPS;
        if (stability < 80) return Advice.VARIABLE;
        return Advice.STEADY;
    }

    static int batteryPercent(int level, int scale) {
        if (level < 0 || scale <= 0 || level > scale) return -1;
        return Math.round(100f * level / scale);
    }

    static int dischargeMa(int microamps) {
        // Android reports discharge as negative. Some devices return 0 or a sentinel.
        if (microamps == Integer.MIN_VALUE || microamps > -1000) return -1;
        return Math.round(-microamps / 1000f);
    }
}
