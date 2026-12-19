package net.kdt.pojavlaunch.utils;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.*;

public class RuntimeArchiveSourcesTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void correctDigestPassesAndPartialArchiveFails() throws Exception {
        File archive = temp.newFile();
        String expected = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        Files.write(archive.toPath(), "abc".getBytes(StandardCharsets.UTF_8));
        assertTrue(RuntimeArchiveSources.matchesDigest(archive, expected));
        Files.write(archive.toPath(), "ab".getBytes(StandardCharsets.UTF_8));
        assertFalse(RuntimeArchiveSources.matchesDigest(archive, expected));
    }

    @Test public void android25DoesNotAdvertiseUnsupported32BitRuntime() {
        assertFalse(RuntimeArchiveSources.supports("jre25-android-arm.tar.xz"));
        assertTrue(RuntimeArchiveSources.supports("jre25-android-arm64.tar.xz"));
        assertTrue(RuntimeArchiveSources.urls("jre8-android-arm64.tar.xz")[1].startsWith(
                "https://cdn.battlylauncher.com/public/mobile/runtimes/"));
    }
}
