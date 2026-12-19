package org.lwjgl.glfw;

import org.junit.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class SdlInputQueueTest {
    @Test
    public void coalescesMotionWithoutReorderingButtonsOrKeys() {
        ArrayDeque<Runnable> worker = new ArrayDeque<>();
        List<String> delivered = new ArrayList<>();
        SdlInputQueue queue = new SdlInputQueue(worker::add,
                (buttons, x, y, relative) -> delivered.add(buttons + ":" + x + ":" + y + ":" + relative));

        queue.motion(0, 1, 2, false);
        queue.motion(0, 7, 9, false);
        queue.event(() -> delivered.add("down"));
        queue.motion(1, 3, 5, true);
        queue.motion(1, -2, 1, true);
        queue.event(() -> delivered.add("up"));

        assertEquals(1, worker.size());
        worker.remove().run();
        assertEquals(Arrays.asList("0:7.0:9.0:false", "down", "1:1.0:6.0:true", "up"), delivered);
        queue.event(() -> delivered.add("next"));
        assertEquals(1, worker.size());
    }

    @Test
    public void keepsReleasesWhenMotionBacklogIsFull() {
        ArrayDeque<Runnable> worker = new ArrayDeque<>();
        List<String> delivered = new ArrayList<>();
        SdlInputQueue queue = new SdlInputQueue(worker::add,
                (buttons, x, y, relative) -> delivered.add("move"));
        for (int i = 0; i < 500; i++) queue.motion(i & 1, i, 0, true);
        queue.event(() -> delivered.add("release"));
        worker.remove().run();
        assertEquals(65, delivered.size());
        assertEquals("release", delivered.get(64));
    }
}
