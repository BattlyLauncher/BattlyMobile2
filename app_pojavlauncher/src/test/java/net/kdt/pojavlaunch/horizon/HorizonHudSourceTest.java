package net.kdt.pojavlaunch.horizon;

import net.kdt.pojavlaunch.customcontrols.PerformanceHudStats;
import org.junit.Test;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.assertEquals;

public class HorizonHudSourceTest {
    @Test public void nativeFramesUseTheirOwnCounterWithoutLoadingTheJvmRenderer() {
        AtomicInteger frames = new AtomicInteger(0);
        PerformanceHudStats.setNativeFpsSource(frames::get);
        try {
            assertEquals(0, PerformanceHudStats.getFps());
            frames.set(93);
            assertEquals(93, PerformanceHudStats.getFps());
        } finally { PerformanceHudStats.setNativeFpsSource(null); }
    }
}
