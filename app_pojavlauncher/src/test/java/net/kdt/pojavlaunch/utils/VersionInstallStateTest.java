package net.kdt.pojavlaunch.utils;

import com.google.gson.Gson;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class VersionInstallStateTest {
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void loaderProfilesAreNotVanillaCatalogEntries() {
        assertTrue(VersionInstallState.isLoaderVersion("1.12.2-forge-14.23.5.2847"));
        assertTrue(VersionInstallState.isLoaderVersion("fabric-loader-0.19.5-26.3"));
        assertFalse(VersionInstallState.isLoaderVersion("26.3"));
        assertFalse(VersionInstallState.isLoaderVersion(null));
    }

    @Test
    public void missingOrEmptyMetadataIsNotInstalled() throws Exception {
        File versions = temporaryFolder.newFolder("versions");
        assertFalse(VersionInstallState.hasLocalMetadata(versions, "1.12.2"));

        File versionDirectory = new File(versions, "1.12.2");
        assertTrue(versionDirectory.mkdirs());
        assertTrue(new File(versionDirectory, "1.12.2.json").createNewFile());
        assertFalse(VersionInstallState.hasLocalMetadata(versions, "1.12.2"));
    }

    @Test
    public void readableNonEmptyMetadataIsInstalled() throws Exception {
        File versions = temporaryFolder.newFolder("versions");
        File versionDirectory = new File(versions, "26.3");
        assertTrue(versionDirectory.mkdirs());
        File metadata = new File(versionDirectory, "26.3.json");
        try (FileOutputStream output = new FileOutputStream(metadata)) {
            output.write("{}".getBytes(StandardCharsets.UTF_8));
        }

        assertTrue(VersionInstallState.hasLocalMetadata(versions, "26.3"));
    }

    @Test
    public void invalidVersionIdIsNotInstalled() throws Exception {
        File versions = temporaryFolder.newFolder("versions");
        assertFalse(VersionInstallState.hasLocalMetadata(versions, null));
        assertFalse(VersionInstallState.hasLocalMetadata(versions, "  "));
    }

    @Test
    public void missingVanillaMetadataReportsTheSelectedVersion() throws Exception {
        File versions = temporaryFolder.newFolder("versions");
        assertUnavailable(versions, "1.20.1", "1.20.1");
    }

    @Test
    public void reportsMissingOrEmptyParentWithoutChangingTheModdedProfile() throws Exception {
        File versions = temporaryFolder.newFolder("versions");
        String forge = "1.20.1-forge-47.4.23";
        File child = writeMetadata(versions, forge, "{\"inheritsFrom\":\"1.20.1\"}");
        assertUnavailable(versions, forge, "1.20.1");
        File parent = writeMetadata(versions, "1.20.1", "");
        assertUnavailable(versions, forge, "1.20.1");
        assertTrue(child.isFile());
        assertEquals(0, parent.length());
        writeMetadata(versions, "1.20.1", "{\"mainClass\":\"net.minecraft.client.main.Main\"}");
        VersionInstallState.requireLocalMetadataChain(versions, forge, new Gson());
    }

    @Test
    public void rejectsBrokenJsonAndInheritanceCycles() throws Exception {
        File versions = temporaryFolder.newFolder("versions");
        writeMetadata(versions, "1.20.1", "{");
        assertUnavailable(versions, "1.20.1", "1.20.1");
        writeMetadata(versions, "1.20.1", "null");
        assertUnavailable(versions, "1.20.1", "1.20.1");
        writeMetadata(versions, "1.20.1", "{\"inheritsFrom\":\"custom\"}");
        writeMetadata(versions, "custom", "{\"inheritsFrom\":\"1.20.1\"}");
        assertUnavailable(versions, "1.20.1", "1.20.1");
    }

    private static File writeMetadata(File versions, String version, String json) throws Exception {
        File directory = new File(versions, version);
        assertTrue(directory.isDirectory() || directory.mkdirs());
        File metadata = new File(directory, version + ".json");
        try (FileOutputStream stream = new FileOutputStream(metadata)) {
            stream.write(json.getBytes(StandardCharsets.UTF_8));
        }
        return metadata;
    }

    private static void assertUnavailable(File versions, String selected, String expected) {
        VersionInstallState.LocalMetadataException exception = assertThrows(
                VersionInstallState.LocalMetadataException.class,
                () -> VersionInstallState.requireLocalMetadataChain(versions, selected, new Gson()));
        assertEquals(expected, exception.versionId);
    }
}
