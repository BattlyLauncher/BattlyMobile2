package net.kdt.pojavlaunch.utils;

import androidx.annotation.RequiresApi;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static java.nio.file.StandardOpenOption.WRITE;

/** First-launch client settings only. Never edit server rules, block types or existing configs. */
public final class PhysicsModPerformance {
    private static final String CLIENT = "net/diebuddies/config/ConfigClient.class";
    private static final String MOD = "net/diebuddies/physics/PhysicsMod.class";
    // Physics Mod 2.12.5, Forge 1.19.2, physx-jni 1.1.0. Pin the whole build, not its name.
    private static final long CAPE_JAR_SIZE = 59315517L;
    private static final String CAPE_JAR_SHA256 =
            "85acefc8ffe621533b898f4fa4ea5a13944e743418e3f9be4a3c522e5cbf9a1d";
    private static final String CAPE_NAME = "Vanilla Cape.dae";
    private static final int CAPE_SIZE = 36561;
    private static final String CAPE_SHA256 =
            "055ea139d567c715f18344f063f2450f57e8890c91f3e9852683a4982b8e1fb7";

    private PhysicsModPerformance() { }

    // ConfigClient reads each key independently. The rest keep their mod defaults.
    @RequiresApi(26)
    public static boolean applyDefaults(File gameDir, int totalRamMb) {
        if (gameDir == null || !gameDir.isAbsolute() || totalRamMb <= 0) return false;
        try {
            Path root = normalizedPath(gameDir);
            if (!directDirectory(root)) return false;
            Path config = root.resolve("config");
            Path folder = config.resolve("physicsmod");
            if (!ensureDirectory(config) || !ensureDirectory(folder)) return false;
            Path file = folder.resolve("physics_client_config.json");
            // CREATE_NEW also rejects dangling links and concurrent creators.
            if (!Files.notExists(file, NOFOLLOW_LINKS) || !directDirectory(folder)) return false;
            Files.write(file, defaults(totalRamMb).getBytes(StandardCharsets.UTF_8),
                    WRITE, CREATE_NEW, NOFOLLOW_LINKS);
            return true;
        } catch (IOException | RuntimeException ignored) {
            return false;
        }
    }

    /**
     * Called by the launcher on API 26+ with the selected 1.1.0 bridge. This build reads
     * the default cape from cloth_local even when its bundled copy was never extracted.
     * Returns true only for a newly created file in the selected instance.
     */
    @RequiresApi(26)
    public static boolean seedVanillaCape(File gameDir, File modJar) {
        if (gameDir == null || modJar == null) return false;
        try {
            Path root = normalizedPath(gameDir);
            Path source = normalizedPath(modJar);
            Path mods = root.resolve("mods");
            if (!mods.equals(source.getParent()) || !directDirectory(mods)
                    || !Files.isRegularFile(source, NOFOLLOW_LINKS)) return false;

            Path folder = root.resolve("cloth_local");
            Path file = folder.resolve(CAPE_NAME);
            if (!Files.notExists(folder, NOFOLLOW_LINKS) && !plainDirectory(folder)) return false;
            if (!Files.notExists(file, NOFOLLOW_LINKS)) return false;

            byte[] cape = verifiedCape(source);
            if (cape == null || !directDirectory(root) || !ensureDirectory(folder)
                    || !directDirectory(folder)) return false;
            Files.write(file, cape, WRITE, CREATE_NEW, NOFOLLOW_LINKS);
            return true;
        } catch (IOException | NoSuchAlgorithmException | RuntimeException ignored) {
            return false;
        }
    }

    @RequiresApi(26)
    private static byte[] verifiedCape(Path source) throws IOException, NoSuchAlgorithmException {
        if (Files.size(source) != CAPE_JAR_SIZE) return null;
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (InputStream input = Files.newInputStream(source, NOFOLLOW_LINKS)) {
            byte[] buffer = new byte[65536];
            long remaining = CAPE_JAR_SIZE;
            for (int n; (n = input.read(buffer)) != -1;) {
                remaining -= n;
                if (remaining < 0) return null;
                sha.update(buffer, 0, n);
            }
            if (remaining != 0 || !CAPE_JAR_SHA256.equals(hex(sha.digest()))) return null;
        }
        if (!directDirectory(source.getParent()) || !Files.isRegularFile(source, NOFOLLOW_LINKS)) return null;
        try (JarFile jar = new JarFile(source.toFile(), false)) {
            JarEntry entry = jar.getJarEntry("assets/physicsmod/cloth/" + CAPE_NAME);
            if (entry == null || entry.getSize() != CAPE_SIZE) return null;
            byte[] cape = new byte[CAPE_SIZE];
            try (DataInputStream input = new DataInputStream(jar.getInputStream(entry))) {
                input.readFully(cape);
                if (input.read() != -1) return null;
            }
            return CAPE_SHA256.equals(hex(sha.digest(cape))) ? cape : null;
        }
    }

    private static String hex(byte[] digest) {
        return String.format(Locale.ROOT, "%064x", new BigInteger(1, digest));
    }

    @RequiresApi(26)
    private static Path normalizedPath(File file) throws IOException {
        Path path = file.toPath();
        if (!path.isAbsolute()) throw new IOException("Expected an absolute path");
        for (Path part : path) {
            if ("..".equals(part.toString())) throw new IOException("Parent path not allowed");
        }
        return path.normalize();
    }

    @RequiresApi(26)
    private static boolean directDirectory(Path path) throws IOException {
        Path current = path.getRoot();
        for (Path part : path) {
            current = current.resolve(part);
            if (!plainDirectory(current)) return false;
        }
        return true;
    }

    @RequiresApi(26)
    private static boolean plainDirectory(Path path) throws IOException {
        BasicFileAttributes attrs = Files.readAttributes(path, BasicFileAttributes.class, NOFOLLOW_LINKS);
        return attrs.isDirectory() && !attrs.isOther() && !attrs.isSymbolicLink();
    }

    @RequiresApi(26)
    private static boolean ensureDirectory(Path path) throws IOException {
        if (Files.notExists(path, NOFOLLOW_LINKS)) Files.createDirectory(path);
        return plainDirectory(path);
    }

    /** Checks the open archive without loading code or closing the caller's JarFile. */
    public static boolean matchesConfig(JarFile jar) {
        if (jar == null) return false;
        try {
            if (jar.getJarEntry(MOD) == null) return false;
            return knownReader(PhysicsModSupport.classDigest(jar, jar.getJarEntry(CLIENT)));
        } catch (IllegalStateException closedArchive) {
            return false;
        }
    }

    private static boolean knownReader(String digest) {
        switch (digest) {
            case "590cc89f66b01c93e99708980973cc8f0ab411d8ea9c6ca1cb44a1fb71bc30b6": // Fabric 3.0.14/16/20 (MC 1.20.1, 1.20.4)
            case "8439a0525bc5442011507ae55c78d72094a7905722c284d935ce3f7a9297e8d0": // Forge 3.0.14/18/20 (MC 1.20.1)
            case "06c2c6c6157ef639a4a2501ad94291d0f6910fc8afe284fab515381e94f052c8": // Fabric 3.0.14/15 (MC 1.20.6, 1.21)
            case "f0c01c26f1a821fbbdfaeafaee1e09dd4cdbfd861345c5fb8bd2cada28f0bf52": // Forge 3.0.14/16; NeoForge 3.0.14/18/20/22/25/29/32
            case "288c1b0fcbc5f7ef40edafb769f9fcb4076d524adf36af6ed01533538e58e4a5": // NeoForge 3.0.33/37
            case "c9775336c12e94820e776b8d8944e3acc2d20ceb58f67b048aa832f8b6df3fea": // Fabric 3.1.21
            case "8da21ca5d4650c3a539858c2e7043424812683988d88a4ea79120b10528db8ea": // Fabric 3.1.41
            case "8e81e6407c97ea302fe26a7cf75337865388c8aad8649aa08a20515b2536b022": // NeoForge 3.1.44
            case "ec6d95782d456a8edcd548281467dc62270b18d162f256ee0b214ef257a00546": // Fabric 3.2.8
                return true;
            default:
                return false;
        }
    }

    // Stock: 10000 objects, 96 blocks, 16 ragdolls. PhysicsUpdater uses fewer fragments
    // above 40% of the budget and reduces spawn chance again above 70%. It is a soft limit.
    private static String defaults(int ramMb) {
        if (ramMb <= 4096) return clientJson(400, 24, 4);
        if (ramMb <= 6144) return clientJson(800, 32, 6);
        return clientJson(1600, 48, 8);
    }

    private static String clientJson(int objects, int range, int ragdolls) {
        return "{\n  \"maxPhysicsObjects\": " + objects
                + ",\n  \"blockPhysicsRange\": " + range
                + ",\n  \"mobRagdollLimit\": " + ragdolls + "\n}\n";
    }
}
