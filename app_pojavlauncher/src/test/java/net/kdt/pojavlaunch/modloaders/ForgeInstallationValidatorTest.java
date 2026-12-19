package net.kdt.pojavlaunch.modloaders;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class ForgeInstallationValidatorTest {
    private static final File UNUSED_MINECRAFT_DIRECTORY = new File("unused");
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private static JsonObject modern(String version) {
        return JsonParser.parseString("{\"libraries\":[{\"name\":\"net.minecraftforge:fmlloader:1.20.1-47.4.29\"}],"
                + "\"arguments\":{\"game\":[\"--launchTarget\",\"forgeclient\","
                + "\"--fml.forgeGroup\",\"net.minecraftforge\",\"--fml.mcVersion\",\"1.20.1\","
                + "\"--fml.forgeVersion\",\"" + version + "\",\"--fml.mcpVersion\",\"20230612.114412\"]}}")
                .getAsJsonObject();
    }

    private static void writeJar(File target, boolean overlay) throws IOException {
        target.getParentFile().mkdirs();
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(target))) {
            for (String name : new String[]{"net/minecraft/client/Minecraft.class",
                    "net/minecraft/client/gui/screens/LoadingOverlay.class",
                    "net/minecraftforge/client/loading/ForgeLoadingOverlay.class",
                    "assets/minecraft/lang/en_us.json"}) {
                if (!overlay && name.endsWith("/LoadingOverlay.class")) continue;
                zip.putNextEntry(new ZipEntry(name));
                zip.write(new byte[]{-54, -2, -70, -66, 0, 0, 0, 61, 0, 1});
                zip.closeEntry();
            }
        }
    }

    @Test
    public void checksForge4729WithoutForgeMavenEntryAndDetectsDamageAfterSuccess() throws Exception {
        File game = temp.newFolder();
        File cache = temp.newFolder();
        JsonObject profile = modern("47.4.29");
        ForgeInstallationValidator.Status initial = ForgeInstallationValidator.inspectJson(game, profile, cache);
        assertEquals("1.20.1-47.4.29", initial.forgeCoordinate);
        assertEquals(8, initial.missingFiles.size());
        for (String path : initial.missingFiles) writeJar(new File(path), true);
        assertTrue(ForgeInstallationValidator.inspectJson(game, profile, cache).complete);
        File srg = new File(game, initial.generated.get(0));
        writeJar(srg, false);
        assertEquals(java.util.Collections.singletonList(srg.getAbsolutePath()),
                ForgeInstallationValidator.inspectJson(game, profile, cache).missingFiles);
        writeJar(srg, true);
        try (RandomAccessFile broken = new RandomAccessFile(srg, "rw")) {
            broken.setLength(broken.length() / 2);
        }
        assertFalse(ForgeInstallationValidator.inspectJson(game, profile, cache).complete);
    }

    @Test
    public void detectsSameSizeCrcDamageEvenWithUnchangedTimestamp() throws Exception {
        File jar = temp.newFile("example.jar");
        File cache = temp.newFolder();
        writeJar(jar, true);
        assertTrue(ForgeArtifactVerifier.valid(jar, false, cache));
        long time = jar.lastModified();
        try (RandomAccessFile content = new RandomAccessFile(jar, "rw")) {
            long offset = 30 + "net/minecraft/client/Minecraft.class".length() + 2;
            content.seek(offset);
            int current = content.read();
            content.seek(offset);
            content.write(current ^ 1);
        }
        jar.setLastModified(time);
        assertFalse(ForgeArtifactVerifier.valid(jar, false, cache));
    }

    @Test
    public void limitsProfileRestorationToExistingStandardVersionFolders() throws Exception {
        File versions = temp.newFolder();
        String forge = "1.20.1-forge-47.4.29";
        assertFalse(ForgeInstallationValidator.canRestoreMetadata(versions, forge));
        assertTrue(new File(versions, forge).mkdir());
        assertTrue(ForgeInstallationValidator.canRestoreMetadata(versions, forge));
        assertFalse(ForgeInstallationValidator.canRestoreMetadata(versions, "custom-" + forge));
        assertFalse(ForgeInstallationValidator.readableProfile("{\"id\":"));
        assertFalse(ForgeInstallationValidator.readableProfile(""));
        assertTrue(ForgeInstallationValidator.readableProfile("{\"id\":\"custom\",\"inheritsFrom\":\"1.20.1\"}"));
    }

    @Test
    public void neverResolvesTraversalAsARepairTarget() {
        ForgeInstallationValidator.Status status = ForgeInstallationValidator.inspectJson(
                UNUSED_MINECRAFT_DIRECTORY, modern("../../outside"));
        assertFalse(status.complete);
        assertTrue(status.generated.isEmpty());
        assertTrue(status.forgeCoordinate == null);
    }

    @Test
    public void ignoresNeoForgeProfilesUsingForgeClientLaunchTarget() {
        JsonObject profile = JsonParser.parseString("{"
                + "\"libraries\":[{\"name\":\"net.neoforged:neoforge:21.1.0\"}],"
                + "\"arguments\":{\"game\":[\"--launchTarget\",\"forgeclient\"]}"
                + "}").getAsJsonObject();

        ForgeInstallationValidator.Status status =
                ForgeInstallationValidator.inspectJson(UNUSED_MINECRAFT_DIRECTORY, profile);

        assertFalse(status.forge);
        assertTrue(status.complete);
    }

    @Test
    public void validatesOnlyActualMinecraftForgeProfiles() {
        JsonObject profile = JsonParser.parseString("{"
                + "\"libraries\":[{\"name\":\"net.minecraftforge:forge:1.20.1-47.3.0\"}],"
                + "\"arguments\":{\"game\":["
                + "\"--launchTarget\",\"forgeclient\","
                + "\"--fml.mcVersion\",\"1.20.1\","
                + "\"--fml.forgeVersion\",\"47.3.0\","
                + "\"--fml.mcpVersion\",\"20230612.114412\""
                + "]}}").getAsJsonObject();

        ForgeInstallationValidator.Status status =
                ForgeInstallationValidator.inspectJson(UNUSED_MINECRAFT_DIRECTORY, profile);

        assertTrue(status.forge);
        assertFalse(status.complete);
    }
}
