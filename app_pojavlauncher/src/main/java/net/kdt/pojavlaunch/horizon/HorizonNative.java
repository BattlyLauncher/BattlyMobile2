package net.kdt.pojavlaunch.horizon;

import androidx.annotation.Keep;

@Keep
public final class HorizonNative {
    static { System.loadLibrary("horizon_android"); }
    private HorizonNative() {}
    public static native int apiVersion();
    public static native String prepare(String home, Progress callback);
    public static native void input(int kind, int code, double x, double y, String text);
    public static native boolean isCaptured();
    public static native int hotbarSlot(double normalizedX, double normalizedY);
    public static native int fps();
    @Keep public interface Progress { void onProgress(int stage, long done, long total); }
}
