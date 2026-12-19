package org.lwjgl.glfw;

import java.util.ArrayDeque;
import java.util.concurrent.Executor;

final class SdlInputQueue {
    interface MotionSink {
        void send(int buttons, float x, float y, boolean relative);
    }

    private static final int MAX_PENDING_MOTION = 64;
    private final Executor executor;
    private final MotionSink motionSink;
    private final ArrayDeque<Runnable> pending = new ArrayDeque<>();
    private boolean draining;

    SdlInputQueue(Executor executor, MotionSink motionSink) {
        this.executor = executor;
        this.motionSink = motionSink;
    }

    synchronized void event(Runnable event) {
        pending.addLast(event);
        schedule();
    }

    synchronized void motion(int buttons, float x, float y, boolean relative) {
        Runnable tail = pending.peekLast();
        if (tail instanceof Motion) {
            Motion last = (Motion) tail;
            if (last.buttons == buttons && last.relative == relative) {
                last.x = relative ? last.x + x : x;
                last.y = relative ? last.y + y : y;
                return;
            }
        }
        if (pending.size() >= MAX_PENDING_MOTION) return;
        pending.addLast(new Motion(buttons, x, y, relative));
        schedule();
    }

    private void schedule() {
        if (draining) return;
        draining = true;
        executor.execute(this::drain);
    }

    private void drain() {
        while (true) {
            Runnable next;
            synchronized (this) {
                next = pending.pollFirst();
                if (next == null) {
                    draining = false;
                    return;
                }
            }
            next.run();
        }
    }

    private final class Motion implements Runnable {
        final int buttons;
        final boolean relative;
        float x;
        float y;

        Motion(int buttons, float x, float y, boolean relative) {
            this.buttons = buttons;
            this.x = x;
            this.y = y;
            this.relative = relative;
        }

        @Override public void run() {
            motionSink.send(buttons, x, y, relative);
        }
    }
}
