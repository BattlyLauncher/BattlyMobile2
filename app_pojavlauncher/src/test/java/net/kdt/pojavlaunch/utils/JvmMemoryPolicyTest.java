package net.kdt.pojavlaunch.utils;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class JvmMemoryPolicyTest {
    @Test
    public void trimRequiresHighFootprintAndKnownDeviceTier() {
        assertFalse(JvmMemoryPolicy.shouldTrimHiddenGame(8000, -1));
        assertFalse(JvmMemoryPolicy.shouldTrimHiddenGame(3199, 4000));
        assertFalse(JvmMemoryPolicy.shouldTrimHiddenGame(18432, 4000));
        int[] tiers = {3200, 4800, 6800, 9216, 14336};
        int[] trigger = {819, 1024, 1228, 1433, 1638};
        for (int i = 0; i < tiers.length; i++) {
            assertFalse(JvmMemoryPolicy.shouldTrimHiddenGame(tiers[i], trigger[i] - 1));
            assertTrue(JvmMemoryPolicy.shouldTrimHiddenGame(tiers[i], trigger[i]));
        }
    }

    @Test
    public void hiddenGcRequiresG1WithConcurrentExplicitCollection() {
        List<String> options = new ArrayList<>();
        assertTrue(JvmMemoryPolicy.configureIdleHeap(options, Collections.emptyList(), 25, 8808, false, 8, 11631));
        assertTrue(options.contains("-XX:+ExplicitGCInvokesConcurrent"));
        assertTrue(options.contains("-XX:+UseG1GC"));
        options.clear();
        assertTrue(JvmMemoryPolicy.configureIdleHeap(options, Collections.singletonList("-XX:+UseG1GC"),
                17, 2048, false, 4, 7800));
        assertFalse(options.contains("-XX:+UseG1GC"));
        for (int[] profile : new int[][]{{8, 2048, 8, 8000}, {21, 1280, 8, 8000},
                {17, 2048, 1, 8000}, {25, 2048, 4, 4000}}) {
            options.clear();
            assertFalse(JvmMemoryPolicy.configureIdleHeap(options, Collections.emptyList(),
                    profile[0], profile[1], false, profile[2], profile[3]));
            assertFalse(options.contains("-XX:+ExplicitGCInvokesConcurrent"));
        }
    }

    @Test
    public void userAndVersionFlagsBothTakePrecedence() {
        for (String flag : new String[]{"-XX:+UseZGC", "-XX:+UseSerialGC", "-XX:-UseG1GC",
                "-XX:+DisableExplicitGC", "-XX:-ExplicitGCInvokesConcurrent", "-XX:MaxHeapFreeRatio=15",
                "-XX:MinHeapFreeRatio=75", "-XX:+AlwaysPreTouch", "-XX:G1PeriodicGCInterval=0", "-Xmn512M"}) {
            for (boolean custom : new boolean[]{true, false}) {
                List<String> user = new ArrayList<>();
                List<String> version = new ArrayList<>();
                (custom ? user : version).add(flag);
                assertFalse(flag, JvmMemoryPolicy.configureIdleHeap(user, version, 21, 2048, false, 8, 8000));
                assertFalse(user.contains("-XX:+ExplicitGCInvokesConcurrent"));
                assertFalse(user.contains("-XX:MaxHeapFreeRatio=40"));
                if (flag.startsWith("-XX:G1PeriodicGC")) assertFalse(user.contains("-XX:G1PeriodicGCInterval=120000"));
            }
        }
    }

    @Test
    public void idleHeapReclamationLeavesCustomGcAndSmallHeapsAlone() {
        assertEquals(true, JvmMemoryPolicy.canReclaimIdleHeap(17, 2048,
                java.util.Collections.emptyList()));
        assertEquals(false, JvmMemoryPolicy.canReclaimIdleHeap(8, 2048,
                java.util.Collections.emptyList()));
        assertEquals(false, JvmMemoryPolicy.canReclaimIdleHeap(21, 1280,
                java.util.Collections.emptyList()));
        assertEquals(false, JvmMemoryPolicy.canReclaimIdleHeap(25, 4096,
                java.util.Collections.singletonList("-XX:+UseZGC")));
        assertEquals(false, JvmMemoryPolicy.canReclaimIdleHeap(21, 2048,
                java.util.Collections.singletonList("-XX:G1PeriodicGCInterval=0")));
    }

    @Test
    public void modern32BitRuntimePreservesNativeAddressSpace() {
        assertEquals(512, JvmMemoryPolicy.maximumHeapMb(696, true, 21));
        assertEquals(384, JvmMemoryPolicy.maximumHeapMb(384, true, 21));
    }

    @Test
    public void heapCapDoesNotAffect64BitOrLegacyJava() {
        assertEquals(4096, JvmMemoryPolicy.maximumHeapMb(4096, false, 21));
        assertEquals(696, JvmMemoryPolicy.maximumHeapMb(696, true, 17));
    }

    @Test
    public void largeMaximumDoesNotBecomeInitialHeap() {
        assertEquals(512, JvmMemoryPolicy.initialHeapMb(8808));
    }

    @Test
    public void commonMaximumUsesProportionalInitialHeap() {
        assertEquals(256, JvmMemoryPolicy.initialHeapMb(2048));
        assertEquals(512, JvmMemoryPolicy.initialHeapMb(4096));
    }

    @Test
    public void smallMaximumIsNeverExceeded() {
        assertEquals(96, JvmMemoryPolicy.initialHeapMb(96));
        assertEquals(128, JvmMemoryPolicy.initialHeapMb(512));
    }

    @Test
    public void modern32BitLowRamDevicesLimitConcurrentWorkers() {
        boolean limited = JvmMemoryPolicy.useLowMemoryWorkerLimits(true, 21, 1794);

        assertEquals(true, limited);
        assertEquals(2, JvmMemoryPolicy.activeProcessorCount(4, limited));
    }

    @Test
    public void modern32BitWorkerLimitsIncludeThreeGbButNotLargerOrUnknownDevices() {
        assertTrue(JvmMemoryPolicy.useLowMemoryWorkerLimits(true, 21, 2816));
        assertTrue(JvmMemoryPolicy.useLowMemoryWorkerLimits(true, 21, 3072));
        assertFalse(JvmMemoryPolicy.useLowMemoryWorkerLimits(true, 21, 3200));
        assertFalse(JvmMemoryPolicy.useLowMemoryWorkerLimits(true, 21, 0));
        assertFalse(JvmMemoryPolicy.useLowMemoryWorkerLimits(false, 21, 2816));
        assertFalse(JvmMemoryPolicy.useLowMemoryWorkerLimits(true, 17, 2816));
    }

    @Test
    public void workerLimitsDoNotAffect64BitDevices() {
        boolean limited = JvmMemoryPolicy.useLowMemoryWorkerLimits(false, 21, 1794);

        assertEquals(false, limited);
        assertEquals(8, JvmMemoryPolicy.activeProcessorCount(8, limited));
    }
}
