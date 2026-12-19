package net.kdt.pojavlaunch.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** Only packaged supplementary modules belong to a bundled LWJGL channel. */
public final class LwjglComponentClasspath {
    private LwjglComponentClasspath() { }

    public static List<String> supplementaryJars(String[] packagedNames) {
        TreeSet<String> names = new TreeSet<>();
        if (packagedNames != null) for (String name : packagedNames) {
            if (name == null || name.contains("/") || name.contains("\\") || !name.endsWith(".jar")) continue;
            if (name.equals("lwjgl.jar") || name.equals("lwjgl-sdl.jar")
                    || name.equals("lwjgl-android-natives.jar") || name.endsWith("-merged-modules.jar")
                    || name.startsWith("lwjgl-lwjglx")) continue;
            names.add(name);
        }
        return new ArrayList<>(names);
    }
}
