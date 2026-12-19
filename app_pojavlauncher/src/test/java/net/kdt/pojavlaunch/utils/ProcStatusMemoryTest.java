package net.kdt.pojavlaunch.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ProcStatusMemoryTest {
    @Test
    public void parsesKernelMemoryCounters() {
        ProcStatusMemory memory = ProcStatusMemory.parse(
                "Name:\tjava\n"
                        + "VmRSS:\t 5033164 kB\n"
                        + "RssAnon:\t 4718592 kB\n"
                        + "RssFile:\t 314572 kB\n"
                        + "VmSwap:\t 131072 kB\n");

        assertEquals(4915, memory.rssMb);
        assertEquals(4608, memory.rssAnonMb);
        assertEquals(307, memory.rssFileMb);
        assertEquals(128, memory.swapMb);
        assertEquals(4736, memory.anonAndSwapMb);
    }

    @Test
    public void vitalsAddsOnlyAnonymousAndSwapBeforeRounding() {
        assertEquals(2, ProcStatusMemory.parse(
                "VmRSS: 7000 kB\nRssFile: 4000 kB\nRssAnon: 1536 kB\nVmSwap: 512 kB\n").anonAndSwapMb);
        assertEquals(-1, ProcStatusMemory.parse("RssAnon: 524288 kB\n").anonAndSwapMb);
        assertEquals(-1, ProcStatusMemory.parse("VmSwap: 0 kB\n").anonAndSwapMb);
    }

    @Test
    public void missingCountersRemainUnavailable() {
        ProcStatusMemory memory = ProcStatusMemory.parse("Name:\tjava\nVmRSS:\tn/a kB\n");

        assertEquals(-1, memory.rssMb);
        assertEquals(-1, memory.rssAnonMb);
        assertEquals(-1, memory.swapMb);
    }
}
