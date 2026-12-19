package net.kdt.pojavlaunch.progresskeeper;

import org.junit.Test;

import java.io.File;
import java.util.List;

import static org.junit.Assert.*;

public class DownloadQueueTest {
    @Test public void cacheHitsAreNotNetworkSpeed() {
        TransferProgress transfer = new TransferProgress.Meter().sample(512, 1024, 0, 3, "next.jar");
        assertEquals(50, transfer.percent());
        assertEquals(0, transfer.bytesPerSecond());
        assertEquals(0, transfer.remainingSeconds());
        assertEquals(3, transfer.pending);
        assertEquals("next.jar", transfer.nextFile);
    }

    @Test public void retryAndCompletionAreNotHiddenByThrottling() {
        TransferProgress.Meter meter = new TransferProgress.Meter();
        assertEquals(80, meter.sample(800, 1000).percent());
        TransferProgress retry = meter.sample(5, 1000);
        assertEquals(0, retry.percent());
        assertEquals(0, retry.bytesPerSecond());
        TransferProgress done = meter.sample(1000, 1000);
        assertEquals(100, done.percent());
        assertEquals(0, done.remainingSeconds());
    }

    @Test public void unknownSizeDoesNotInventProgress() {
        assertEquals(-1, new TransferProgress.Meter().sample(500, -1).percent());
        assertEquals(-1, new TransferProgress.Meter().sample(0, 0).percent());
    }

    @Test public void simultaneousBatchesStayDistinctUntilBothFinish() {
        String key = "test_queue";
        int initial = ProgressKeeper.getTaskCount();
        DownloaderProgressWrapper first = new DownloaderProgressWrapper(1, key);
        DownloaderProgressWrapper second = new DownloaderProgressWrapper(1, key);
        try {
            first.updateBatch(3, 10, 3, 1, "a.jar", new File("first/mods"));
            second.updateBatch(4, 10, 4, 1, "b.jar", new File("second/mods"));
            List<ProgressState> rows = ProgressKeeper.snapshot();
            assertEquals(initial + 1, ProgressKeeper.getTaskCount());
            assertEquals(new File("first/mods"), rows.get(rows.size() - 2).destination);
            assertEquals(new File("second/mods"), rows.get(rows.size() - 1).destination);
            first.endBatch();
            ProgressKeeper.submitProgress(key, -1, -1);
            assertEquals(40, ProgressKeeper.current(key).progress);
            assertEquals(rows.size() - 1, ProgressKeeper.snapshot().size());
            second.endBatch();
            ProgressKeeper.submitProgress(key, -1, -1);
            assertNull(ProgressKeeper.current(key));
            assertEquals(initial, ProgressKeeper.getTaskCount());
        } finally {
            first.endBatch();
            second.endBatch();
            ProgressKeeper.submitProgress(key, -1, -1);
        }
    }
}
