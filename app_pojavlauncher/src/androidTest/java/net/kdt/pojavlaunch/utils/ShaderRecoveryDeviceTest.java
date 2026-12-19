package net.kdt.pojavlaunch.utils;

import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

public class ShaderRecoveryDeviceTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder(
            InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir());

    @Test public void onlyActiveShaderConfigChangesAndSecondAttemptReportsNoChange() throws Exception {
        File game = temp.newFolder();
        assertTrue(new File(game, "config").mkdir());
        assertTrue(new File(game, "mods").mkdir());
        File iris = new File(game, "mods/iris.jar");
        assertTrue(iris.createNewFile());
        File irisConfig = write(game, "config/iris.properties", "enableShaders=true\nshaderPack=Test.zip\n");
        File optifine = write(game, "optionsshaders.txt", "shaderPack=Other.zip\n");
        File vanilla = write(game, "options.txt", "renderDistance:9\n");
        assertTrue(ShaderRuntimeDetector.disableSelectedPack(game));
        assertEquals("enableShaders=false\nshaderPack=Test.zip\n", LogTailReader.readUtf8Tail(irisConfig, 500));
        assertEquals("shaderPack=Other.zip\n", LogTailReader.readUtf8Tail(optifine, 500));
        assertFalse(ShaderRuntimeDetector.disableSelectedPack(game));
        assertTrue(iris.renameTo(new File(game, "mods/iris.jar.disabledmod")));
        assertTrue(ShaderRuntimeDetector.disableSelectedPack(game));
        assertEquals("shaderPack=OFF\n", LogTailReader.readUtf8Tail(optifine, 500));
        assertEquals("renderDistance:9\n", LogTailReader.readUtf8Tail(vanilla, 500));
    }

    private static File write(File game, String name, String content) throws Exception {
        File file = new File(game, name);
        try (FileOutputStream stream = new FileOutputStream(file)) {
            stream.write(content.getBytes(StandardCharsets.UTF_8));
        }
        return file;
    }
}
