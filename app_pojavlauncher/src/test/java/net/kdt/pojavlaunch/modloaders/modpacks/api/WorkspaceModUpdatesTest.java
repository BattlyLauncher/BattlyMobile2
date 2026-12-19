package net.kdt.pojavlaunch.modloaders.modpacks.api;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.kdt.pojavlaunch.modloaders.modpacks.api.WorkspaceModUpdates.Update;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static net.kdt.pojavlaunch.modloaders.modpacks.api.WorkspaceModUpdates.digest;
import static org.junit.Assert.*;

public class WorkspaceModUpdatesTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void onlySameProjectExactLoaderAndMinecraftAndNewerRelease() {
        WorkspaceModUpdates lookup = new WorkspaceModUpdates("1.21.1", "Forge", "");
        JsonObject old = JsonParser.parseString("{'project_id':'abc','id':'first','version_number':'1',"
                + "'date_published':'2024-01-01T00:00:00Z','loaders':['forge'],'game_versions':['1.21.1']}").getAsJsonObject();
        JsonObject next = JsonParser.parseString("{'project_id':'abc','id':'second','version_number':'2',"
                + "'date_published':'2025-01-01T00:00:00Z','loaders':['forge'],'game_versions':['1.21.1'],"
                + "'version_type':'release','status':'listed','files':[{'primary':false},{'primary':true,"
                + "'hashes':{'sha512':'" + String.join("", Collections.nCopies(128, "a"))
                + "'},'filename':'next.jar','url':'https://cdn.modrinth.com/next.jar','size':20}]}").getAsJsonObject();
        File file = new File("a.jar");
        assertEquals("next.jar", lookup.modrinth(file, "old", old, next).filename);
        for (String invalid : Arrays.asList("{'loaders':['neoforge']}", "{'game_versions':['1.21']}",
                "{'version_type':'beta'}", "{'project_id':'wrong'}", "{'date_published':'2023-01-01T00:00:00Z'}")) {
            JsonObject candidate = next.deepCopy();
            JsonParser.parseString(invalid).getAsJsonObject().entrySet().forEach(e -> candidate.add(e.getKey(), e.getValue()));
            assertNull(lookup.modrinth(file, "old", old, candidate));
        }
    }

    @Test public void fingerprintIgnoresOnlyCurseWhitespace() throws Exception {
        File a = temp.newFile();
        File b = temp.newFile();
        Files.write(a.toPath(), new byte[]{1, 2, 3, 4, -1});
        Files.write(b.toPath(), new byte[]{9, 1, 2, 32, 3, 10, 4, 13, -1});
        assertEquals(WorkspaceModUpdates.fingerprint(a), WorkspaceModUpdates.fingerprint(b));
        assertNotEquals(digest(a, "SHA-1"), digest(b, "SHA-1"));
    }

    private Update update(String name, File jar) throws IOException {
        File original = temp.newFile("mods/" + name + ".jar");
        Files.write(original.toPath(), new byte[]{1, 2, 3});
        return new Update(original, digest(original, "SHA-512"), "mr:" + name, "1", "2",
                name + "-2.jar", "", digest(jar, "SHA-512"), jar.length());
    }

    private File jar() throws IOException {
        temp.newFolder("mods");
        File jar = temp.newFile();
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write("{}".getBytes("UTF-8"));
            zip.closeEntry();
        }
        return jar;
    }

    @Test public void capturesBothPathsBeforeSwitch() throws Exception {
        File jar = jar();
        Update update = update("a", jar);
        File target = new File(update.original.getParentFile(), update.filename);
        WorkspaceModBatch.apply(temp.getRoot(), "fabric", Collections.singletonList(update), (game, paths) -> {
            assertEquals(Arrays.asList(update.original, target), paths);
            assertTrue(update.original.exists());
            assertFalse(target.exists());
        }, (item, file) -> Files.copy(jar.toPath(), file.toPath()));
        assertFalse(update.original.exists());
        assertEquals(update.hash, digest(target, "SHA-512"));
    }

    @Test public void failureOnSecondFileRevertsFirstAndPreservesConflict() throws Exception {
        File jar = jar();
        Update first = update("a", jar);
        Update second = update("b", jar);
        File conflict = new File(second.original.getParentFile(), second.filename);
        assertThrows(IOException.class, () -> WorkspaceModBatch.apply(temp.getRoot(), "fabric",
                Arrays.asList(first, second), (game, paths) -> Files.write(conflict.toPath(), new byte[]{42}),
                (item, file) -> Files.copy(jar.toPath(), file.toPath())));
        assertArrayEquals(new byte[]{42}, Files.readAllBytes(conflict.toPath()));
        assertEquals(first.before, digest(first.original, "SHA-512"));
        assertEquals(second.before, digest(second.original, "SHA-512"));
        assertFalse(new File(first.original.getParentFile(), first.filename).exists());
    }

    @Test public void backupFailureInvalidBytesOrWrongLoaderLeaveOriginal() throws Exception {
        File jar = jar();
        Update update = update("a", jar);
        WorkspaceModBatch.Fetch fetch = (item, file) -> Files.copy(jar.toPath(), file.toPath());
        WorkspaceModBatch.Backup unexpected = (game, paths) -> fail("Must validate before backup");
        assertThrows(IOException.class, () -> WorkspaceModBatch.apply(temp.getRoot(), "forge",
                Collections.singletonList(update), unexpected, fetch));
        assertThrows(IOException.class, () -> WorkspaceModBatch.apply(temp.getRoot(), "fabric",
                Collections.singletonList(update), unexpected, (item, file) -> Files.write(file.toPath(), new byte[(int) jar.length()])));
        assertThrows(IOException.class, () -> WorkspaceModBatch.apply(temp.getRoot(), "fabric",
                Collections.singletonList(update), (game, paths) -> { throw new IOException("Full disk"); }, fetch));
        assertEquals(update.before, digest(update.original, "SHA-512"));
    }
}
