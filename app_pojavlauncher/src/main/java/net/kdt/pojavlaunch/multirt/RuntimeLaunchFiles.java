package net.kdt.pojavlaunch.multirt;

import java.io.File;

final class RuntimeLaunchFiles {
    private RuntimeLaunchFiles() {}

    static boolean complete(File root, int major, String arch) {
        if (major < 1 || arch == null || !arch.matches("[A-Za-z0-9_]+")) return false;
        return has(root, "bin/java")
                && (major <= 8 ? has(root, "lib/rt.jar") || has(root, "lib/" + arch + "/rt.jar")
                        : has(root, "lib/modules"))
                && (has(root, "lib/server/libjvm.so") || has(root, "lib/client/libjvm.so")
                || has(root, "lib/" + arch + "/server/libjvm.so")
                || has(root, "lib/" + arch + "/client/libjvm.so"));
    }

    private static boolean has(File root, String path) {
        File file = new File(root, path);
        return file.isFile() && file.canRead() && file.length() > 0;
    }
}
