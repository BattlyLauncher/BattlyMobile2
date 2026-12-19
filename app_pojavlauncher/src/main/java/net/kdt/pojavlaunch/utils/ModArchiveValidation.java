package net.kdt.pojavlaunch.utils;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.jar.JarFile;

/** Checks central directories without extracting or modifying user mods. */
public final class ModArchiveValidation {
    private ModArchiveValidation() { }

    public static boolean usesMods(String mainClass) {
        if (mainClass == null) return false;
        return mainClass.startsWith("net.fabricmc.") || mainClass.startsWith("org.quiltmc.")
                || mainClass.startsWith("net.ornithemc.loader.")
                || mainClass.startsWith("cpw.mods.") || mainClass.startsWith("net.minecraftforge.")
                || mainClass.startsWith("net.neoforged.")
                || mainClass.equals("net.minecraft.launchwrapper.Launch");
    }

    public static boolean isVanilla(String mainClass, String versionId, String parent) {
        if (parent != null && !parent.isEmpty()) return false;
        // Mojang's release catalog has an id but no mainClass until the JSON is downloaded.
        return "net.minecraft.client.main.Main".equals(mainClass)
                || (mainClass == null && versionId != null && versionId.matches("[0-9]+(\\.[0-9]+){1,2}"));
    }

    public static Set<String> checkEnabledMods(File gameDirectory) throws IOException {
        return checkEnabledMods(gameDirectory, null);
    }

    public static Set<String> checkEnabledMods(File gameDirectory, PhysicsModSupport physics) throws IOException {
        File mods = new File(gameDirectory, "mods");
        File[] jars = mods.listFiles(file -> file.isFile()
                && file.getName().toLowerCase(Locale.ROOT).endsWith(".jar"));
        if (jars == null) return Collections.emptySet();
        Set<String> required = new LinkedHashSet<>();
        for (File jar : jars) {
            try (JarFile archive = new JarFile(jar, false)) {
                if (archive.size() == 0) throw new IOException("Empty JAR");
                if (physics != null) physics.inspect(archive);
                required.addAll(AndroidNativeModDetector.requiredCapabilities(jar, archive));
            } catch (IOException | RuntimeException invalid) {
                throw new IOException("Corrupted or unreadable mod JAR: " + jar.getAbsolutePath()
                        + ". Reinstall this mod; Battly has not deleted it.", invalid);
            }
        }
        return Collections.unmodifiableSet(required);
    }
}
