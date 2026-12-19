package org.libsdl.app;

import java.util.concurrent.Executor;
import java.util.function.Consumer;

final class LatestSurfaceResize<T> {
    private final Executor worker;
    private final Consumer<T> apply;
    private Batch pending;

    LatestSurfaceResize(Executor worker, Consumer<T> apply) {
        this.worker = worker;
        this.apply = apply;
    }

    synchronized void offer(T resize) {
        if (pending == null) {
            pending = new Batch(resize);
            worker.execute(pending);
        } else {
            pending.size = resize;
        }
    }

    // The single-thread worker must never take a new surface's resize ahead of
    // the previous surface's destruction. Only sizes can be coalesced.
    synchronized void transition(Runnable action) {
        pending = null;
        worker.execute(action);
    }

    private final class Batch implements Runnable {
        private T size;

        Batch(T size) { this.size = size; }

        @Override public void run() {
            T value;
            synchronized (LatestSurfaceResize.this) {
                if (pending != this) return;
                value = size;
                pending = null;
            }
            apply.accept(value);
        }
    }
}
