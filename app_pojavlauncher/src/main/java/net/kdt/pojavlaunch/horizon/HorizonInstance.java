package net.kdt.pojavlaunch.horizon;

import java.io.File;
import java.util.UUID;

/** Separate native-engine data; never reuses a JVM instance's saves or options. */
public final class HorizonInstance {
    public static final String VERSION = "26.3";
    public static final String LOADER = "horizon";

    private HorizonInstance() {}

    public static File directory(File files, String id) {
        if (id == null || !UUID.fromString(id).toString().equals(id)) {
            throw new IllegalArgumentException("Invalid Horizon instance id");
        }
        return new File(new File(files, "horizon"), id);
    }

    public static boolean supports(String abi, int api) {
        return api >= 28 && ("arm64-v8a".equals(abi) || "x86_64".equals(abi));
    }
}
