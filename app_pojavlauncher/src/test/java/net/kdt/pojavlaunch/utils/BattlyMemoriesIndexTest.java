package net.kdt.pojavlaunch.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

public class BattlyMemoriesIndexTest {
    private static final String NAME = "2026-12-15_10.20.30.png";
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=");

    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private final Map<File, String> instances = new LinkedHashMap<>();

    private File instance(String dir, String name) throws IOException {
        File game = new File(temp.getRoot().getCanonicalFile(), dir);
        assertTrue(new File(game, "screenshots").mkdirs());
        instances.put(game, name);
        return game;
    }

    private List<BattlyMemoriesIndex.Shot> scan() throws IOException {
        File home = temp.getRoot().getCanonicalFile();
        return BattlyMemoriesIndex.scan(home, new File(home, "private"), new File(home, ".minecraft"), instances);
    }

    private File shot(File game, String name, String metadata) throws IOException {
        File image = new File(new File(game, "screenshots"), name);
        try (DataOutputStream out = new DataOutputStream(new FileOutputStream(image))) {
            out.write(PNG, 0, 33);
            if (metadata != null) {
                byte[] chunk = ("tEXt" + metadata).getBytes(StandardCharsets.ISO_8859_1);
                CRC32 crc = new CRC32();
                crc.update(chunk);
                out.writeInt(chunk.length - 4);
                out.write(chunk);
                out.writeInt((int) crc.getValue());
            }
            out.write(PNG, 33, PNG.length - 33);
        }
        return image;
    }

    @Test public void groupsByInstanceDayAndExplicitWorldOnly() throws Exception {
        File other = instance(".minecraft", "Z");
        shot(other, NAME, null);
        File game = instance("custom_instances/pack", "A");
        shot(game, NAME, "World\0Valle");
        shot(game, "2026-12-15_11.20.30_2.png", "WorldName\0Valle");
        shot(game, "2026-12-15_12.20.30.png", "Comment\0Another world");
        shot(game, "2026-12-14_11.20.30.png", "World\0Valle");
        List<BattlyMemoriesIndex.Shot> shots = scan();
        assertEquals(5, shots.size());
        assertEquals("", shots.get(0).world);
        assertEquals("Valle", shots.get(1).world);
        assertEquals(11, shots.get(1).date.getHour());
        assertTrue(shots.get(1).sameGroup(shots.get(2)));
        assertFalse(shots.get(0).sameGroup(shots.get(1)));
        assertFalse(shots.get(2).sameGroup(shots.get(3)));
        assertEquals(14, shots.get(3).date.getDayOfMonth());
        assertEquals("Z", shots.get(4).instance);
    }

    @Test public void ignoresForeignFilesInvalidDatesAndUnregisteredFolders() throws Exception {
        File game = instance(".minecraft", "Default");
        shot(game, "photo.png", null);
        shot(game, "2026-02-29_10.20.30.png", null);
        shot(game, "2026-12-15_25.20.30.png", null);
        Files.write(new File(game, "screenshots/" + NAME).toPath(), new byte[128]);
        Files.write(new File(game, NAME).toPath(), PNG);
        shot(instance("private/photos", "External"), NAME, null);
        shot(instance("custom_instances/sub/other", "Nested"), NAME, null);
        File unknown = instance("custom_instances/unused", "Unknown");
        instances.remove(unknown);
        shot(unknown, NAME, null);
        instances.put(new File(temp.getRoot(), "custom_instances/../private/photos"), "Traversal");
        assertTrue(scan().isEmpty());
    }

    @Test public void rejectsReplacementBetweenDiscoveryAndPreview() throws Exception {
        File file = shot(instance(".minecraft", "Default"), NAME, null);
        BattlyMemoriesIndex.Shot shot = scan().get(0);
        Files.write(file.toPath(), new byte[256]);
        assertThrows(IOException.class, shot::open);
    }

    @Test public void includesDotPrefixedLauncherInstancesOnce() throws Exception {
        File game = instance("./custom_instances/fabric-97c6263f", "Fabric");
        shot(game, NAME, null);
        assertEquals(1, scan().size());
        instances.put(game.getCanonicalFile(), "Fabric");
        assertEquals(1, scan().size());
    }

    @Test public void ignoresSymbolicLinksWhenSupported() throws Exception {
        File dir = instance(".minecraft", "Default");
        File outside = shot(instance("elsewhere", "Foreign"), NAME, null);
        try {
            Files.createSymbolicLink(new File(dir, "screenshots/" + NAME).toPath(), outside.toPath());
            File linked = new File(temp.getRoot(), "custom_instances/linked");
            assertTrue(linked.mkdirs());
            instances.put(linked, "Linked");
            Files.createSymbolicLink(new File(linked, "screenshots").toPath(), outside.getParentFile().toPath());
        } catch (IOException | UnsupportedOperationException e) {
            Assume.assumeNoException(e);
        }
        assertTrue(scan().isEmpty());
    }
}
