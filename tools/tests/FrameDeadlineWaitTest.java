package org.lwjgl.glfw;

import java.util.concurrent.TimeUnit;

public final class FrameDeadlineWaitTest {
    public static void main(String[] args) throws Exception {
        FrameDeadlineWait wait = new FrameDeadlineWait();
        long start = System.nanoTime();
        wait.waitFor(0.02);
        if (System.nanoTime() - start < TimeUnit.MILLISECONDS.toNanos(19)) {
            throw new AssertionError("Frame limiter returned early");
        }
        Thread render = new Thread(() -> wait.waitFor(10));
        render.setDaemon(true);
        render.start();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (render.getState() != Thread.State.TIMED_WAITING && System.nanoTime() < deadline) {
            Thread.sleep(1);
        }
        if (render.getState() != Thread.State.TIMED_WAITING) throw new AssertionError("Render thread did not park");
        wait.wake();
        render.join(1500);
        if (render.isAlive()) throw new AssertionError("Posted event did not wake the render thread");
        wait.waitFor(Double.NaN);
        wait.waitFor(Double.POSITIVE_INFINITY);
        Thread.currentThread().interrupt();
        wait.waitFor(10);
        if (!Thread.interrupted()) throw new AssertionError("Wait cleared the interruption flag");
        System.out.println("FrameDeadlineWait: deadline, park, wake and interrupt passed");
    }
}
