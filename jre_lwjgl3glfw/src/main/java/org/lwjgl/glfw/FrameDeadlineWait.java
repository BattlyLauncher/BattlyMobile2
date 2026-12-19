package org.lwjgl.glfw;

import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;

final class FrameDeadlineWait {
    private final AtomicReference<Thread> waiter = new AtomicReference<>();
    private volatile long wakeup;

    void waitFor(double seconds) {
        if (!(seconds > 0) || Double.isInfinite(seconds)) return;
        long nanos = (long) Math.min(seconds * 1_000_000_000d, Long.MAX_VALUE / 2);
        if (nanos == 0) return;
        long deadline = System.nanoTime() + nanos;
        long snapshot = wakeup;
        Thread thread = Thread.currentThread();
        if (!waiter.compareAndSet(null, thread)) return;
        try {
            long remaining;
            while (wakeup == snapshot && !thread.isInterrupted()
                    && (remaining = deadline - System.nanoTime()) > 0) {
                LockSupport.parkNanos(remaining);
            }
        } finally {
            waiter.compareAndSet(thread, null);
        }
    }

    synchronized void wake() {
        wakeup++;
        Thread thread = waiter.get();
        if (thread != null) LockSupport.unpark(thread);
    }
}
