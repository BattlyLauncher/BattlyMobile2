package net.kdt.pojavlaunch.customcontrols;

public final class JoystickSprint {
    public static final int MIN_THRESHOLD = 40;
    public static final int DEFAULT_THRESHOLD = 80;

    private JoystickSprint() {}

    public static int clamp(int threshold) {
        return Math.max(MIN_THRESHOLD, Math.min(100, threshold));
    }

    public static boolean active(boolean enabled, boolean wasActive,
                                 boolean forward, int strength, int threshold) {
        int trigger = clamp(threshold);
        if (wasActive) trigger = Math.max(MIN_THRESHOLD - 5, trigger - 10);
        return enabled && forward && strength >= trigger;
    }
}
