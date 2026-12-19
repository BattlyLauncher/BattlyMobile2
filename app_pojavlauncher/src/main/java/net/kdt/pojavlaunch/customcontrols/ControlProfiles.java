package net.kdt.pojavlaunch.customcontrols;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;

final class ControlProfiles {
    private ControlProfiles() {}

    static File[] list(File directory) {
        File[] files = directory.listFiles(file -> file.isFile() && file.getName().endsWith(".json"));
        if (files == null) return new File[0];
        Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        return files;
    }

    static File reserve(File directory, String input) throws IOException {
        String name = input.trim();
        if (name.isEmpty() || name.startsWith(".") || name.endsWith(".")
                || name.length() > 60 || name.matches(".*[\\p{Cntrl}/\\\\:*?\"<>|].*")) return null;
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException(directory.toString());
        File target = new File(directory, name + ".json");
        for (File file : list(directory)) {
            if (file.getName().equalsIgnoreCase(target.getName())) return null;
        }
        return target.createNewFile() ? target : null;
    }
}
