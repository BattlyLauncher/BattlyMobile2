package net.kdt.pojavlaunch.tasks;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class JnaNativeArtifactTest {
    @Test
    public void usesThePublishedAndroidArchiveForTheMojangBuild() {
        assertEquals("net/java/dev/jna/jna/5.19.1/jna-5.19.1.aar",
                JnaNativeArtifact.androidPath("net.java.dev.jna:jna:5.19.1-mojang", "unpublished.aar"));
    }

    @Test
    public void leavesOlderAndUnknownVersionsAlone() {
        assertEquals("original.aar",
                JnaNativeArtifact.androidPath("net.java.dev.jna:jna:5.13.0", "original.aar"));
        assertFalse(JnaNativeArtifact.usesOfficialAndroidAar("net.java.dev.jna:jna-platform:5.19.1"));
        assertFalse(JnaNativeArtifact.usesOfficialAndroidAar("net.java.dev.jna:jna:5.20.0-mojang"));
    }
}
