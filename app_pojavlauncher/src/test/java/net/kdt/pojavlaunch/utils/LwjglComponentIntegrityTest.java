package net.kdt.pojavlaunch.utils;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

public class LwjglComponentIntegrityTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void usesTheActualAndroidAbi() {
        assertEquals("linux/arm64/org/lwjgl/", LwjglComponentIntegrity.resourceRoot("arm64-v8a"));
        assertEquals("linux/arm32/org/lwjgl/", LwjglComponentIntegrity.resourceRoot("armeabi-v7a"));
        assertEquals("linux/x64/org/lwjgl/", LwjglComponentIntegrity.resourceRoot("x86_64"));
        assertEquals("linux/x86/org/lwjgl/", LwjglComponentIntegrity.resourceRoot("x86"));
    }

    @Test
    public void replacesSameSizeDamageAndDoesNotPublishABadCopy() throws Exception {
        File file = temp.newFile("liblwjgl.so");
        byte[] packaged = {1, 2, 3};
        byte[] wrong = {1, 0, 3};
        Files.write(file.toPath(), wrong);
        long expected = LwjglComponentIntegrity.checksum(new ByteArrayInputStream(packaged));
        LwjglComponentIntegrity.replace(file, new ByteArrayInputStream(packaged), expected);
        assertArrayEquals(packaged, Files.readAllBytes(file.toPath()));
        try {
            LwjglComponentIntegrity.replace(file, new ByteArrayInputStream(wrong), expected);
            fail("Invalid copy should fail");
        } catch (IOException expectedFailure) {
            assertArrayEquals(packaged, Files.readAllBytes(file.toPath()));
            assertEquals(1, temp.getRoot().list().length);
        }
    }
}
