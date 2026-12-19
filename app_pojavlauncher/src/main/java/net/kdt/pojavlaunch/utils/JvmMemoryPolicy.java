package net.kdt.pojavlaunch.utils;

import java.util.List;

/** Launch-time JVM heap sizing that leaves Android room for native and graphics memory. */
public final class JvmMemoryPolicy {
    private static final int MIN_INITIAL_HEAP_MB = 128;
    private static final int MAX_INITIAL_HEAP_MB = 512;
    private static final int MODERN_32_BIT_MAX_HEAP_MB = 512;

    private JvmMemoryPolicy() {
    }

    public static int initialHeapMb(int maximumHeapMb) {
        if (maximumHeapMb <= 0) return MIN_INITIAL_HEAP_MB;
        int proportional = maximumHeapMb / 8;
        int initial = Math.max(MIN_INITIAL_HEAP_MB,
                Math.min(MAX_INITIAL_HEAP_MB, proportional));
        return Math.min(maximumHeapMb, initial);
    }

    public static int maximumHeapMb(int configuredHeapMb, boolean is32Bit, int javaVersion) {
        if (is32Bit && javaVersion >= 21) {
            return Math.min(configuredHeapMb, MODERN_32_BIT_MAX_HEAP_MB);
        }
        return configuredHeapMb;
    }

    // Include the 3 GB tier: Android reports usable RAM after hardware reservations.
    static boolean isLowMemory32Bit(boolean is32Bit, long totalMemoryMb) {
        return is32Bit && totalMemoryMb > 0 && totalMemoryMb < 3200;
    }

    public static boolean useLowMemoryWorkerLimits(boolean is32Bit, int javaVersion,
                                                   int totalMemoryMb) {
        return javaVersion >= 21 && isLowMemory32Bit(is32Bit, totalMemoryMb);
    }

    public static int activeProcessorCount(int availableProcessors, boolean lowMemoryWorkerLimits) {
        int available = Math.max(1, availableProcessors);
        return lowMemoryWorkerLimits ? Math.min(2, available) : available;
    }

    static boolean canReclaimIdleHeap(int javaVersion, int maximumHeapMb, List<String> arguments) {
        if (javaVersion < 17 || maximumHeapMb <= 1280) return false;
        for (String arg : arguments) {
            if (arg.startsWith("-XX:G1PeriodicGC")
                    || arg.startsWith("-XX:+G1PeriodicGC") || arg.startsWith("-XX:-G1PeriodicGC")
                    || arg.startsWith("-XX:-UseG1GC")
                    || (arg.startsWith("-XX:+Use") && arg.endsWith("GC") && !arg.equals("-XX:+UseG1GC"))) {
                return false;
            }
        }
        return true;
    }

    // Review both the user's flags and the version's flags before choosing G1 defaults.
    static boolean configureIdleHeap(List<String> args, List<String> versionArgs,
                                     int javaVersion, int heapMb, boolean is32Bit,
                                     int processors, int totalMb) {
        if (!canReclaimIdleHeap(javaVersion, heapMb, args)
                || !canReclaimIdleHeap(javaVersion, heapMb, versionArgs)) return false;
        args.add("-XX:G1PeriodicGCInterval=120000");
        if (is32Bit || processors < 2 || totalMb < 4800
                || hasCustomHeapPolicy(args) || hasCustomHeapPolicy(versionArgs)) return false;

        if (!args.contains("-XX:+UseG1GC") && !versionArgs.contains("-XX:+UseG1GC")) {
            args.add("-XX:+UseG1GC");
        }
        args.add("-XX:+ExplicitGCInvokesConcurrent");
        args.add("-XX:MinHeapFreeRatio=20");
        args.add("-XX:MaxHeapFreeRatio=40");
        return true;
    }

    private static boolean hasCustomHeapPolicy(List<String> args) {
        for (String arg : args) {
            if (arg.startsWith("-XX:MinHeapFreeRatio=") || arg.startsWith("-XX:MaxHeapFreeRatio=")
                    || arg.endsWith("ExplicitGCInvokesConcurrent") || arg.endsWith("DisableExplicitGC")
                    || arg.equals("-XX:+AlwaysPreTouch") || arg.startsWith("-Xmn")) return true;
        }
        return false;
    }

    // Leave room for short-lived allocations below the service budget. Not an Xmx cap.
    static boolean shouldTrimHiddenGame(int totalMb, long anonAndSwapMb) {
        if (totalMb < 3200 || totalMb >= 18432 || anonAndSwapMb < 0) return false;
        int budgetMb = totalMb < 4800 ? 1024 : totalMb < 6800 ? 1280
                : totalMb < 9216 ? 1536 : totalMb < 14336 ? 1792 : 2048;
        return anonAndSwapMb >= budgetMb * 4 / 5;
    }
}
