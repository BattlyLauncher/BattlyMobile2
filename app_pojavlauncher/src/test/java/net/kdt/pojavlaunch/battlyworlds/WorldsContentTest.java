package net.kdt.pojavlaunch.battlyworlds;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.json.JSONObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.UUID;

import static org.junit.Assert.*;

public class WorldsContentTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private File put(File folder, String name, byte... data) throws Exception {
        File file = new File(folder, name);
        Files.write(file.toPath(), data);
        return file;
    }

    @Test public void scansOnlyEnabledJarsAndZipsAndPreservesPackOrder() throws Exception {
        File mods = temp.newFolder("mods"), packs = temp.newFolder("resourcepacks");
        put(mods, "private.jar", (byte) 1);
        put(mods, "ignore.jar.disabled", (byte) 2);
        put(packs, "a.zip", (byte) 3);
        put(packs, "z.zip", (byte) 4);
        put(packs, "off.zip", (byte) 5);
        put(temp.getRoot(), "options.txt", "resourcePacks:[\"vanilla\",\"file/z.zip\",\"file/a.zip\"]\n".getBytes("UTF-8"));
        WorldsContent.Inventory inventory = WorldsContent.scan(temp.getRoot());
        assertEquals(4, inventory.files.length());
        assertFalse(inventory.json().toString().contains("private"));
        assertFalse(inventory.files.getJSONObject(1).getBoolean("enabled"));
        assertEquals("z.zip", inventory.names.get(2));
        assertTrue(inventory.files.getJSONObject(2).getBoolean("enabled"));
        assertEquals("a.zip", inventory.names.get(3));
    }

    private JsonObject room() throws Exception {
        File mods = temp.newFolder("mods");
        put(mods, "test.jar", (byte) 42);
        JSONObject item = WorldsContent.scan(temp.getRoot()).files.getJSONObject(0);
        item.put("name", "test.jar").put("provider", "modrinth")
                .put("url", "https://cdn.modrinth.com/data/project/versions/id/test.jar")
                .put("digest", item.getString("sha512"));
        JSONObject content = new JSONObject().put("version", 1).put("id", UUID.randomUUID().toString())
                .put("files", new org.json.JSONArray().put(item));
        return JsonParser.parseString(new JSONObject().put("sharedContent", content).toString()).getAsJsonObject();
    }

    @Test public void guestRejectsAlteredTruncatedAndExtraFilesWithoutTouchingPersonalMods() throws Exception {
        WorldsContent content = WorldsContent.parse(room());
        WorldsContent.Artifact item = content.files.get(0);
        File guest = BattlyWorldsGuestProfile.sharedDirectory(temp.getRoot(), content.id);
        File installed = item.target(guest);
        assertTrue(installed.getParentFile().mkdirs());
        assertTrue(new File(guest, "resourcepacks").mkdir());
        Files.write(installed.toPath(), new byte[]{42});
        content.verifyInstalled(guest);
        put(installed.getParentFile(), "extra.jar", (byte) 13);
        assertThrows(IOException.class, () -> content.verifyInstalled(guest));
        for (byte[] bytes : new byte[][]{{}, {41}, {42, 0}}) {
            assertThrows(IOException.class, () -> item.verify(new ByteArrayInputStream(bytes), null));
        }
        item.sha256 = item.digest.substring(0, 64);
        assertThrows(IOException.class, () -> item.verify(new ByteArrayInputStream(new byte[]{42}), null));
        assertArrayEquals(new byte[]{42}, Files.readAllBytes(new File(temp.getRoot(), "mods/test.jar").toPath()));
    }

    @Test public void validatesEveryOriginAndRoomDirectory() throws Exception {
        JsonObject room = room();
        WorldsContent.Artifact file = WorldsContent.parse(room).files.get(0);
        for (String url : new String[]{"http://cdn.modrinth.com/data/1", "https://cdn.modrinth.com.example.org/data/1",
                "https://edge.forgecdn.net/files/1234/567/example.jar", "https://example.org/data/test.jar"}) {
            assertThrows(IOException.class, () -> file.checkedUrl(url));
        }
        file.provider = "curseforge";
        assertEquals("edge.forgecdn.net", file.checkedUrl("https://edge.forgecdn.net/files/1234/567/example.jar").getHost());
        room.getAsJsonObject("sharedContent").addProperty("id", "../mods");
        assertThrows(IOException.class, () -> WorldsContent.parse(room));
        assertThrows(IllegalArgumentException.class, () -> BattlyWorldsGuestProfile.sharedDirectory(temp.getRoot(), "../"));
    }

    @Test public void interruptedInstallLeavesNoRunnableGuest() throws Exception {
        WorldsContent content = WorldsContent.parse(room());
        File guest = BattlyWorldsGuestProfile.sharedDirectory(temp.getRoot(), content.id);
        assertThrows(IOException.class, () -> content.install(guest, (i, name) -> { throw new IOException("cancelled"); }));
        assertFalse(guest.exists());
        assertEquals(0, guest.getParentFile().list().length);
    }
}
