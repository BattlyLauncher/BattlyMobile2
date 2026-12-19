package net.kdt.pojavlaunch.multirt;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.file.Files;

import static org.junit.Assert.*;

public class RuntimeLaunchFilesTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void legacyRuntimeNeedsBothCoreJarAndArchitectureSpecificVm() throws Exception {
        File root = temp.newFolder();
        add(root, "bin/java");
        add(root, "lib/rt.jar");
        assertFalse(RuntimeLaunchFiles.complete(root, 8, "amd64"));
        add(root, "lib/amd64/server/libjvm.so");
        assertTrue(RuntimeLaunchFiles.complete(root, 8, "amd64"));
        assertFalse(RuntimeLaunchFiles.complete(root, 8, "aarch64"));
    }

    @Test public void modernRuntimeDoesNotAcceptTruncatedModules() throws Exception {
        File root = temp.newFolder();
        add(root, "bin/java");
        add(root, "lib/server/libjvm.so");
        File modules = new File(root, "lib/modules");
        assertTrue(modules.createNewFile());
        assertFalse(RuntimeLaunchFiles.complete(root, 25, "aarch64"));
        add(root, "lib/modules");
        assertTrue(RuntimeLaunchFiles.complete(root, 25, "aarch64"));
    }

    private static void add(File root, String path) throws Exception {
        File file = new File(root, path);
        Files.createDirectories(file.getParentFile().toPath());
        Files.write(file.toPath(), new byte[]{1});
    }
}
