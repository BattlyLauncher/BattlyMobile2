package org.lwjgl.glfw;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Host-only recording source; never packaged in Battly. */
public final class CallbackBridge {
    private static final AtomicInteger NEXT = new AtomicInteger();
    private static final ConcurrentHashMap<Integer, Boolean> INPUTS = new ConcurrentHashMap<>();
    public static String nativeListAndroidAudioInputs() { return "7\t15\tTest microphone"; }
    public static int nativeOpenAndroidAudioInput(int id, int rate, int channels, int size) {
        int handle = NEXT.incrementAndGet(); INPUTS.put(handle, false); return handle;
    }
    public static boolean nativeStartAndroidAudioInput(int handle) { return INPUTS.replace(handle, true) != null; }
    public static void nativeStopAndroidAudioInput(int handle) { INPUTS.replace(handle, false); }
    public static void nativeCloseAndroidAudioInput(int handle) { INPUTS.remove(handle); }
    public static int nativeReadAndroidAudioInput(int handle, byte[] data, int offset, int length) {
        try { Thread.sleep(20); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return 0; }
        if (!Boolean.TRUE.equals(INPUTS.get(handle))) return 0;
        for (int i = 0; i < length; i++) data[offset + i] = (byte) (i % 113);
        return length;
    }
}
