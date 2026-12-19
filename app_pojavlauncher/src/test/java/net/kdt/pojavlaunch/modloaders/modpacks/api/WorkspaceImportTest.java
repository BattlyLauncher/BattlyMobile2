package net.kdt.pojavlaunch.modloaders.modpacks.api;

import static net.kdt.pojavlaunch.modloaders.modpacks.models.SearchFilters.*;
import static org.junit.Assert.*;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class WorkspaceImportTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void routesOnlyToSelectedInstanceAndPreservesPackBytes() throws Exception {
        File selected = temp.newFolder("selected");
        int[] types = { TYPE_MOD, TYPE_RESOURCEPACK, TYPE_SHADER, TYPE_DATAPACK };
        String[] dirs = { "mods", "resourcepacks", "shaderpacks", "datapacks" };
        String[] entries = { "fabric.mod.json", "assets/minecraft/a.png", "shaders/a.fsh", "data/demo/a.json" };
        for (int i = 0; i < types.length; i++) {
            WorkspaceImport batch = new WorkspaceImport(selected, types[i]);
            String name = i == 0 ? "test.jar" : "test.zip";
            byte[] bytes = archive("pack.mcmeta", entries[i]);
            File result = batch.plan("../provider\\" + name.toUpperCase(java.util.Locale.ROOT))
                    .install(new ByteArrayInputStream(bytes), false);
            assertEquals(new File(selected, dirs[i] + "/TEST" + name.substring(4)).getCanonicalFile(), result);
            assertArrayEquals(bytes, Files.readAllBytes(result.toPath()));
            assertFalse(new File(temp.getRoot(), dirs[i]).exists());
        }
        assertThrows(IllegalArgumentException.class, () -> new WorkspaceImport(selected, TYPE_MODPACK));
        assertThrows(IllegalArgumentException.class, () -> new WorkspaceImport(selected, -1));
    }

    @Test public void rejectsWrongExtensionsHiddenNamesAndDuplicateSelections() throws Exception {
        WorkspaceImport mods = new WorkspaceImport(temp.getRoot(), TYPE_MOD);
        for (String invalid : new String[]{null, "", "../", "/.jar", ".hidden.jar", "a.zip", "a.jar.zip"}) {
            assertThrows(IOException.class, () -> mods.plan(invalid));
        }
        assertEquals("a_b.jar", mods.plan("shared/a\u0000b.jar").name());
        assertThrows(IOException.class, () -> mods.plan("A_b.JAR"));
        WorkspaceImport packs = new WorkspaceImport(temp.getRoot(), TYPE_RESOURCEPACK);
        assertThrows(IOException.class, () -> packs.plan("mod.jar"));
        assertThrows(IOException.class, () -> packs.plan("textures.zip.exe"));
        assertThrows(IOException.class, () -> packs.plan("textures.mrpack"));
    }

    @Test public void failedEntryDoesNotBlockNextDocumentOrLeaveTemps() throws Exception {
        WorkspaceImport batch = new WorkspaceImport(temp.getRoot(), TYPE_SHADER);
        assertThrows(IOException.class, () -> batch.plan("bad.zip").install(stream("assets/a"), false));
        assertThrows(IOException.class, () -> batch.plan("empty.zip").install(stream(), false));
        assertThrows(IOException.class, () -> batch.plan("bad-read.zip").install(new InputStream() {
            @Override public int read() throws IOException { throw new IOException("provider failure"); }
        }, false));
        File result = batch.plan("good.zip").install(stream("shaders/composite.fsh"), false);
        assertArrayEquals(new String[]{"good.zip"}, result.getParentFile().list());
    }

    @Test public void distinguishesPacksByRootAndMetadata() throws Exception {
        WorkspaceImport data = new WorkspaceImport(temp.getRoot(), TYPE_DATAPACK);
        WorkspaceImport textures = new WorkspaceImport(temp.getRoot(), TYPE_RESOURCEPACK);
        assertThrows(IOException.class, () -> data.plan("a.zip").install(stream("pack.mcmeta", "assets/a"), false));
        assertThrows(IOException.class, () -> textures.plan("a.zip").install(stream("pack.mcmeta", "data/a"), false));
        assertThrows(IOException.class, () -> data.plan("b.zip").install(stream("data/a"), false));
        assertThrows(IOException.class, () -> textures.plan("b.zip").install(stream("outer/pack.mcmeta", "outer/assets/a"), false));
        assertThrows(IOException.class, () -> data.plan("c.zip").install(stream("pack.mcmeta"), false));
        assertThrows(IOException.class, () -> data.plan("d.zip").install(stream("pack.mcmeta", "data/"), false));
    }

    @Test public void rejectsBrokenPackMetadata() throws Exception {
        WorkspaceImport batch = new WorkspaceImport(temp.getRoot(), TYPE_DATAPACK);
        for (String value : new String[]{"{", "{}", "{\"pack\":42}", "[]"}) {
            byte[] zip = packWithMetadata(value.getBytes(StandardCharsets.UTF_8));
            assertThrows(IOException.class, () -> batch.plan("test" + value.length() + value.hashCode() + ".zip")
                    .install(new ByteArrayInputStream(zip), false));
        }
        assertEquals(0, new File(temp.getRoot(), "datapacks").list().length);
    }

    @Test public void boundsInflatedMetadataAndPathDepth() throws Exception {
        WorkspaceImport batch = new WorkspaceImport(temp.getRoot(), TYPE_DATAPACK);
        byte[] metadata = new byte[1024 * 1024 + 1];
        java.util.Arrays.fill(metadata, (byte) ' ');
        byte[] prefix = "{\"pack\":{}}".getBytes(StandardCharsets.UTF_8);
        System.arraycopy(prefix, 0, metadata, 0, prefix.length);
        byte[] zip = packWithMetadata(metadata);
        assertThrows(IOException.class, () -> batch.plan("large.zip")
                .install(new ByteArrayInputStream(zip), false));
        String deep = "data/" + String.join("", java.util.Collections.nCopies(64, "dir/")) + "a";
        assertThrows(IOException.class, () -> batch.plan("deep.zip").install(stream("pack.mcmeta", deep), false));
        assertEquals(0, new File(temp.getRoot(), "datapacks").list().length);
    }

    @Test public void replacementsNeedConsentAndValidationEvenInAMixedBatch() throws Exception {
        File original = temp.newFile("old");
        Files.write(original.toPath(), new byte[]{5, 6, 7});
        File mods = temp.newFolder("mods");
        File target = new File(mods, "example.jar");
        Files.copy(original.toPath(), target.toPath());
        File previousBackup = new File(mods, ".example.jar.battly-backup");
        Files.copy(original.toPath(), previousBackup.toPath());
        WorkspaceImport batch = new WorkspaceImport(temp.getRoot(), TYPE_MOD);
        WorkspaceImport.Item replace = batch.plan("example.jar");
        assertTrue(replace.replacement);
        assertThrows(IOException.class, () -> replace.install(stream("example.class"), false));
        assertThrows(IOException.class, () -> replace.install(new ByteArrayInputStream(new byte[]{1}), true));
        assertArrayEquals(Files.readAllBytes(original.toPath()), Files.readAllBytes(target.toPath()));
        WorkspaceImport.Item fresh = batch.plan("fresh.jar");
        assertFalse(fresh.replacement);
        Files.write(new File(mods, "fresh.jar").toPath(), new byte[]{9});
        assertThrows(IOException.class, () -> fresh.install(stream("example.class"), true));
        assertArrayEquals(new byte[]{9}, Files.readAllBytes(new File(mods, "fresh.jar").toPath()));
        byte[] replacement = archive("example.class");
        replace.install(new ByteArrayInputStream(replacement), true);
        assertArrayEquals(replacement, Files.readAllBytes(target.toPath()));
        assertArrayEquals(Files.readAllBytes(original.toPath()), Files.readAllBytes(previousBackup.toPath()));
        assertEquals(3, mods.list().length);
    }

    @Test public void refusesChangedDestinationsAndDirectories() throws Exception {
        File mods = temp.newFolder("mods");
        File target = new File(mods, "example.jar");
        Files.write(target.toPath(), new byte[]{1});
        WorkspaceImport batch = new WorkspaceImport(temp.getRoot(), TYPE_MOD);
        WorkspaceImport.Item item = batch.plan("example.jar");
        Files.write(target.toPath(), new byte[]{2, 3});
        assertThrows(IOException.class, () -> item.install(stream("example.class"), true));
        assertArrayEquals(new byte[]{2, 3}, Files.readAllBytes(target.toPath()));
        assertTrue(new File(mods, "directory.jar").mkdir());
        assertThrows(IOException.class, () -> batch.plan("directory.jar"));
    }

    @Test public void installsRootAndWrappedWorldsWithoutMergingOrReplacing() throws Exception {
        File old = temp.newFolder("saves", "Island");
        Files.write(new File(old, "level.dat").toPath(), new byte[]{42});
        WorkspaceImport batch = new WorkspaceImport(temp.getRoot(), TYPE_WORLD);
        File first = batch.plan("Island.zip").install(stream("level.dat", "region/r.mca"), false);
        File second = batch.plan("Island.zip").install(stream("outer/world/level.dat", "outer/world/data/map.dat"), false);
        assertNotEquals(first, second);
        assertEquals(old.getParentFile().getCanonicalFile(), first.getParentFile());
        assertTrue(new File(first, "region/r.mca").isFile());
        assertTrue(new File(second, "data/map.dat").isFile());
        assertArrayEquals(new byte[]{42}, Files.readAllBytes(new File(old, "level.dat").toPath()));
        assertEquals(3, old.getParentFile().list().length);
    }

    @Test public void rejectsAmbiguousWorldsUnsafePathsAndIncompleteArchives() throws Exception {
        WorkspaceImport worlds = new WorkspaceImport(temp.getRoot(), TYPE_WORLD);
        assertThrows(IOException.class, () -> worlds.plan("missing.zip").install(stream("icon.png"), false));
        assertThrows(IOException.class, () -> worlds.plan("two.zip").install(stream("A/level.dat", "B/level.dat"), false));
        for (String path : new String[]{"../outside", "a/../../outside", "..\\outside", "/absolute",
                "C:/absolute", "a/../outside", "a//b", "a/./b", "a\u0000b"}) {
            assertThrows(IOException.class, () -> worlds.plan("bad.zip").install(stream("level.dat", path), false));
        }
        byte[] valid = archive("level.dat");
        assertThrows(IOException.class, () -> worlds.plan("short.zip")
                .install(new ByteArrayInputStream(valid, 0, valid.length / 2), false));
        assertFalse(new File(temp.getRoot(), "outside").exists());
        assertEquals(0, new File(temp.getRoot(), "saves").list().length);
    }

    @Test public void offersOnlySavesOfSelectedInstanceAndDoesNotUseDisplayNamesAsPaths() throws Exception {
        File selected = temp.newFolder("selected");
        assertTrue(WorkspaceWorldTarget.list(selected).isEmpty());
        File world = temp.newFolder("selected", "saves", "Island 2");
        temp.newFolder("selected", "saves", "unfinished");
        temp.newFile("selected/saves/Island 2/level.dat");
        temp.newFolder("selected", "saves", ".battly-world");
        temp.newFile("selected/saves/.battly-world/level.dat");
        File other = temp.newFolder("other");
        temp.newFolder("other", "saves", "Island 2");
        temp.newFile("other/saves/Island 2/level.dat");
        assertEquals(1, WorkspaceWorldTarget.list(selected).size());
        WorkspaceWorldTarget target = WorkspaceWorldTarget.list(selected).get(0);
        assertEquals("Home · Island 2", target.label("Home"));
        assertEquals("Island 2", target.label("Island 2"));
        assertEquals("Island 2", target.label(""));
        assertEquals(world.getCanonicalFile(), target.world);
        assertThrows(WorkspaceWorldTarget.Unavailable.class, () -> new WorkspaceImport(other, TYPE_DATAPACK, target));
        assertThrows(IllegalArgumentException.class, () -> new WorkspaceImport(selected, TYPE_MOD, target));
    }

    @Test public void keepsGeneralAndWorldDatapacksSeparateAfterRestoringSelection() throws Exception {
        File game = temp.getRoot();
        File world = temp.newFolder("saves", "Survival");
        File level = new File(world, "level.dat");
        Files.write(level.toPath(), new byte[]{1, 2, 3});
        WorkspaceWorldTarget chosen = WorkspaceWorldTarget.list(game).get(0);
        ByteArrayOutputStream saved = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(saved)) {
            out.writeObject(chosen);
        }
        WorkspaceWorldTarget restored;
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(saved.toByteArray()))) {
            restored = (WorkspaceWorldTarget) in.readObject();
        }
        String name = "test.zip";
        File general = new WorkspaceImport(game, TYPE_DATAPACK).plan(name)
                .install(stream("pack.mcmeta", "data/a"), false);
        assertEquals(new File(game, "datapacks/test.zip").getCanonicalFile(), general);
        byte[] before = Files.readAllBytes(general.toPath());
        WorkspaceImport selected = new WorkspaceImport(game, TYPE_DATAPACK, restored);
        assertThrows(IOException.class, () -> selected.plan("bad.zip").install(stream("assets/a"), false));
        assertFalse(new File(world, "datapacks").exists());
        File pack = selected.plan(name).install(stream("pack.mcmeta", "data/b"), false);
        assertEquals(new File(world, "datapacks/test.zip").getCanonicalFile(), pack);
        assertArrayEquals(before, Files.readAllBytes(general.toPath()));
        WorkspaceImport.Item conflict = new WorkspaceImport(game, TYPE_DATAPACK, restored).plan(name);
        assertTrue(conflict.replacement);
        assertThrows(IOException.class, () -> conflict.install(stream("pack.mcmeta", "data/c"), false));
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(level.toPath()));
        assertEquals(2, world.list().length);
    }

    @Test public void rechecksWorldAfterPickerAndAgainAfterReadingDocument() throws Exception {
        File game = temp.getRoot();
        File world = temp.newFolder("saves", "Map");
        File level = temp.newFile("saves/Map/level.dat");
        WorkspaceWorldTarget first = WorkspaceWorldTarget.list(game).get(0);
        Files.write(level.toPath(), new byte[]{42});
        assertThrows(WorkspaceWorldTarget.Unavailable.class,
                () -> new WorkspaceImport(game, TYPE_DATAPACK, first));
        WorkspaceWorldTarget second = WorkspaceWorldTarget.list(game).get(0);
        WorkspaceImport.Item item = new WorkspaceImport(game, TYPE_DATAPACK, second).plan("content.zip");
        File moved = new File(game, "moved");
        InputStream input = new java.io.FilterInputStream(stream("pack.mcmeta", "data/demo")) {
            @Override public int read(byte[] b, int off, int len) throws IOException {
                if (world.exists()) Files.move(world.toPath(), moved.toPath());
                return super.read(b, off, len);
            }
        };
        assertThrows(WorkspaceWorldTarget.Unavailable.class, () -> item.install(input, false));
        assertFalse(world.exists());
        assertFalse(new File(moved, "datapacks").exists());
        assertFalse(new File(game, "datapacks").exists());
        assertEquals(0, new File(game, "saves").list().length);
        assertArrayEquals(new byte[]{42}, Files.readAllBytes(new File(moved, "level.dat").toPath()));
    }

    @Test public void rejectsCrcMismatchBeforeReplacement() throws Exception {
        File dir = temp.newFolder("shaderpacks");
        File target = new File(dir, "pack.zip");
        Files.write(target.toPath(), new byte[]{7});
        WorkspaceImport batch = new WorkspaceImport(temp.getRoot(), TYPE_SHADER);
        byte[] bytes = archive("shaders/a.fsh");
        int central = bytes.length - 22 - 46 - "shaders/a.fsh".length();
        bytes[central + 16] ^= 1;
        assertThrows(IOException.class, () -> batch.plan("pack.zip").install(new ByteArrayInputStream(bytes), true));
        assertArrayEquals(new byte[]{7}, Files.readAllBytes(target.toPath()));
        assertEquals(1, dir.list().length);
    }

    private static byte[] packWithMetadata(byte[] metadata) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("pack.mcmeta"));
            zip.write(metadata);
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("data/demo/example.json"));
            zip.write("{}".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }

    private static InputStream stream(String... paths) throws IOException {
        return new ByteArrayInputStream(archive(paths));
    }

    private static byte[] archive(String... paths) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (String path : paths) {
                zip.putNextEntry(new ZipEntry(path));
                if (!path.endsWith("/")) {
                    String value = path.equals("pack.mcmeta") ? "{\"pack\":{\"pack_format\":8}}" : "test";
                    zip.write(value.getBytes(StandardCharsets.UTF_8));
                }
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }
}
