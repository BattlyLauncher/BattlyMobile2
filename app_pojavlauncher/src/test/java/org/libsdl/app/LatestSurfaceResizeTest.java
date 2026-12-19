package org.libsdl.app;

import org.junit.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class LatestSurfaceResizeTest {
    @Test
    public void pendingResizesCannotOvertakeTextureReplacement() {
        ArrayDeque<Runnable> worker = new ArrayDeque<>();
        List<String> applied = new ArrayList<>();
        LatestSurfaceResize<String> queue = new LatestSurfaceResize<>(worker::add, applied::add);
        queue.offer("obsolete");
        queue.transition(() -> applied.add("destroy"));
        queue.transition(() -> applied.add("attach"));
        queue.offer("small");
        queue.offer("large");
        assertTrue(applied.isEmpty());
        while (!worker.isEmpty()) worker.remove().run();
        assertEquals(Arrays.asList("destroy", "attach", "large"), applied);
    }

    @Test
    public void rapidResizeRequestsDispatchOnlyTheNewestSize() {
        ArrayDeque<Runnable> worker = new ArrayDeque<>();
        List<Integer> applied = new ArrayList<>();
        LatestSurfaceResize<Integer> queue = new LatestSurfaceResize<>(worker::add, applied::add);

        for (int size = 1; size <= 100; size++) queue.offer(size);
        assertEquals(1, worker.size());
        worker.remove().run();
        assertEquals(Collections.singletonList(100), applied);
        queue.offer(101);
        worker.remove().run();
        assertEquals(Arrays.asList(100, 101), applied);
    }

    @Test
    public void blockedNativeResizeDoesNotHoldTheProducerLock() throws Exception {
        CountDownLatch inFirstResize = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(1);
        List<Integer> applied = new ArrayList<>();
        LatestSurfaceResize<Integer> queue = new LatestSurfaceResize<>(runnable -> {
            Thread worker = new Thread(runnable);
            worker.setDaemon(true);
            worker.start();
        }, size -> {
            applied.add(size);
            if (size == 1) {
                inFirstResize.countDown();
                try {
                    if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("Resize already blocked");
                } catch (InterruptedException error) {
                    throw new AssertionError(error);
                }
            }
            if (size == 3) done.countDown();
        });

        queue.offer(1);
        try {
            assertTrue(inFirstResize.await(5, TimeUnit.SECONDS));
            queue.offer(2);
            queue.offer(3);
        } finally {
            release.countDown();
        }
        assertTrue(done.await(5, TimeUnit.SECONDS));
        assertEquals(Arrays.asList(1, 3), applied);
    }
}
