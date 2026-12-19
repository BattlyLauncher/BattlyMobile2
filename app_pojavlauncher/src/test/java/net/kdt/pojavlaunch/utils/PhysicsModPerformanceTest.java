package net.kdt.pojavlaunch.utils;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;

import static net.kdt.pojavlaunch.utils.PhysicsModPerformance.applyDefaults;
import static net.kdt.pojavlaunch.utils.PhysicsModPerformance.matchesConfig;
import static net.kdt.pojavlaunch.utils.PhysicsModPerformance.seedVanillaCape;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeNoException;
import static org.junit.Assume.assumeTrue;

public class PhysicsModPerformanceTest {
    private static final String CLIENT = "net/diebuddies/config/ConfigClient.class";
    private static final String MOD = "net/diebuddies/physics/PhysicsMod.class";
    private static final String CONFIG = "config/physicsmod/physics_client_config.json";
    private static final String CAPE = "cloth_local/Vanilla Cape.dae";
    private static final String CAPE_ENTRY = "assets/physicsmod/cloth/Vanilla Cape.dae";

    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void scalesOnlyClientLoadWithoutNeedingAModsDirectory() throws Exception {
        checkProfile(2048, 400, 24, 4);
        checkProfile(4096, 400, 24, 4);
        checkProfile(4097, 800, 32, 6);
        checkProfile(6144, 800, 32, 6);
        checkProfile(6145, 1600, 48, 8);
        checkProfile(16384, 1600, 48, 8);
    }

    private void checkProfile(int ram, int objects, int range, int ragdolls) throws IOException {
        File game = temp.newFolder();
        assertTrue(applyDefaults(game, ram));
        byte[] bytes = Files.readAllBytes(game.toPath().resolve(CONFIG));
        JsonObject values = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(3, values.size());
        assertEquals(objects, values.get("maxPhysicsObjects").getAsInt());
        assertEquals(range, values.get("blockPhysicsRange").getAsInt());
        assertEquals(ragdolls, values.get("mobRagdollLimit").getAsInt());
    }

    @Test public void rejectsUnknownReaderAndClosedJarWithoutThrowing() throws Exception {
        assertFalse(matchesConfig(null));
        File fake = temp.newFile("physics-mod-3.0.14.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(fake.toPath()))) {
            out.putNextEntry(new JarEntry(MOD));
            out.putNextEntry(new JarEntry(CLIENT));
            out.write("maxPhysicsObjects blockPhysicsRange mobRagdollLimit".getBytes(StandardCharsets.UTF_8));
        }
        JarFile closed;
        try (JarFile jar = new JarFile(fake, false)) {
            assertFalse(matchesConfig(jar));
            assertNotNull(jar.getJarEntry(MOD));
            closed = jar;
        }
        assertFalse(matchesConfig(closed));
    }

    @Test public void acceptsRelativeDotInAnAbsoluteProfilePath() throws Exception {
        File game = temp.newFolder();
        assertTrue(applyDefaults(new File(game, "."), 4096));
        assertTrue(new File(game, CONFIG).isFile());
    }

    @Test public void createsOnceInSelectedInstanceOnly() throws Exception {
        File game = temp.newFolder();
        File other = temp.newFolder();
        Path file = game.toPath().resolve(CONFIG);
        assertFalse(applyDefaults(null, 4096));
        assertFalse(applyDefaults(game, 0));
        assertFalse(applyDefaults(game, -1));
        assertFalse(applyDefaults(new File(other, "../" + game.getName()), 4096));
        assertFalse(new File(game, "config").exists());
        assertTrue(applyDefaults(game, 4096));
        byte[] initial = Files.readAllBytes(file);
        assertFalse(applyDefaults(game, 8192));
        assertArrayEquals(initial, Files.readAllBytes(file));
        assertFalse(new File(other, "config").exists());
        assertEquals(1, file.getParent().toFile().list().length);
    }

    @Test public void preservesEvenEmptyPartialAndMalformedConfigs() throws Exception {
        File game = temp.newFolder();
        Path file = game.toPath().resolve(CONFIG);
        Files.createDirectories(file.getParent());
        for (String value : new String[]{"", "{", "{}", "{\"maxPhysicsObjects\":10000,\"other\":1}"}) {
            byte[] original = value.getBytes(StandardCharsets.UTF_8);
            Files.write(file, original);
            assertFalse(applyDefaults(game, 4096));
            assertArrayEquals(original, Files.readAllBytes(file));
        }
    }

    @Test public void rejectsLinkedParentsAndDanglingDestination() throws Exception {
        File game = temp.newFolder();
        Path root = game.toPath();
        Path other = temp.newFolder().toPath();
        Path alias = other.resolve("game");
        link(alias, root);
        try {
            assertFalse(applyDefaults(alias.toFile(), 4096));
        } finally {
            Files.delete(alias);
        }
        for (String name : new String[]{"config", "config/physicsmod", CONFIG}) {
            Path path = root.resolve(name);
            Files.createDirectories(path.getParent());
            link(path, name.equals(CONFIG) ? other.resolve("missing") : other);
            try {
                assertFalse(applyDefaults(game, 4096));
                assertTrue(Files.isSymbolicLink(path));
                assertEquals(0, other.toFile().list().length);
            } finally {
                Files.delete(path);
            }
        }
        assertTrue(applyDefaults(game, 4096));
    }

    @Test public void rejectsUnverifiedCapeWithoutCreatingDirectories() throws Exception {
        File game = temp.newFolder();
        File fake = Files.createDirectory(game.toPath().resolve("mods")).resolve("2.12.5.jar").toFile();
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(fake.toPath()))) {
            out.putNextEntry(new JarEntry(CAPE_ENTRY));
            out.write(new byte[36561]);
        }
        assertFalse(seedVanillaCape(null, fake));
        assertFalse(seedVanillaCape(game, null));
        assertFalse(seedVanillaCape(game, fake));
        assertFalse(new File(game, "cloth_local").exists());
    }

    @Test public void seedsOnlyTheBundledCapeAndPreservesEdits() throws Exception {
        File game = temp.newFolder();
        File jar = localCapeFixture(game);
        File other = temp.newFolder();
        assertFalse(seedVanillaCape(other, jar));
        assertFalse(new File(other, "cloth_local").exists());
        assertFalse(seedVanillaCape(game, new File(game, "mods/../mods/" + jar.getName())));
        assertTrue(seedVanillaCape(new File(game, "."), jar));
        Path cape = game.toPath().resolve(CAPE);
        assertEquals(36561, Files.size(cape));
        try (JarFile source = new JarFile(jar, false);
             InputStream in = source.getInputStream(source.getJarEntry(CAPE_ENTRY))) {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) != -1;) bytes.write(buffer, 0, n);
            assertArrayEquals(bytes.toByteArray(), Files.readAllBytes(cape));
        }
        assertEquals(1, cape.getParent().toFile().list().length);
        assertFalse(new File(game, "config").exists());
        for (byte[] edit : new byte[][]{new byte[0], new byte[]{1, 2, 3}}) {
            Files.write(cape, edit);
            assertFalse(seedVanillaCape(game, jar));
            assertArrayEquals(edit, Files.readAllBytes(cape));
        }
        Files.delete(cape);
        // Change only a timestamp in the temporary copy. The cape itself is still genuine.
        try (RandomAccessFile copy = new RandomAccessFile(jar, "rw")) {
            copy.seek(10);
            int value = copy.readUnsignedByte();
            copy.seek(10);
            copy.writeByte(value ^ 1);
        }
        assertFalse(seedVanillaCape(game, jar));
        assertFalse(Files.exists(cape));
    }

    @Test public void rejectsLinkedCapeSourceDirectoryAndDestination() throws Exception {
        File game = temp.newFolder();
        File jar = localCapeFixture(game);
        Path root = game.toPath();
        Path other = temp.newFolder().toPath();
        Path alias = root.resolve("mods/linked.jar");
        link(alias, jar.toPath());
        try {
            assertFalse(seedVanillaCape(game, alias.toFile()));
        } finally {
            Files.delete(alias);
        }
        Path cloth = root.resolve("cloth_local");
        link(cloth, other);
        try {
            assertFalse(seedVanillaCape(game, jar));
            assertEquals(0, other.toFile().list().length);
        } finally {
            Files.delete(cloth);
        }
        Files.createDirectory(cloth);
        Path cape = root.resolve(CAPE);
        link(cape, other.resolve("missing"));
        try {
            assertFalse(seedVanillaCape(game, jar));
            assertTrue(Files.isSymbolicLink(cape));
            assertEquals(0, other.toFile().list().length);
        } finally {
            Files.delete(cape);
        }
        assertTrue(seedVanillaCape(game, jar));
    }

    private static File localCapeFixture(File game) throws IOException {
        File project = new File("app_pojavlauncher").isDirectory() ? new File(".") : new File("..");
        File sample = new File(project, "build/physx-perf/forge-1192.jar");
        assumeTrue("Optional local Physics Mod 2.12.5 fixture", sample.isFile());
        Path mods = Files.createDirectory(game.toPath().resolve("mods"));
        return Files.copy(sample.toPath(), mods.resolve("renamed.jar")).toFile();
    }

    private static void link(Path link, Path target) {
        try {
            Files.createSymbolicLink(link, target);
        } catch (UnsupportedOperationException | IOException e) {
            assumeNoException(e); // Windows hosts may require Developer Mode.
        }
    }
}
