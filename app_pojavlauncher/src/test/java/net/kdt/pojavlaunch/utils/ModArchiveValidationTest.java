package net.kdt.pojavlaunch.utils;

import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import java.io.File;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import static org.junit.Assert.*;

public class ModArchiveValidationTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void vanillaDoesNotScanUnusedMods() {
        assertTrue(ModArchiveValidation.isVanilla(null, "26.4", null));
        assertTrue(ModArchiveValidation.isVanilla("net.minecraft.client.main.Main", "1.20.1", null));
        assertFalse(ModArchiveValidation.isVanilla(null, "fabric-loader-0.19.5-26.4", null));
        assertFalse(ModArchiveValidation.isVanilla("custom.Client", "1.20.1", null));
        assertFalse(ModArchiveValidation.isVanilla("net.minecraft.client.main.Main", "mod", "26.4"));
        assertFalse(ModArchiveValidation.usesMods("net.minecraft.client.main.Main"));
        assertFalse(ModArchiveValidation.usesMods(null));
        assertTrue(ModArchiveValidation.usesMods("net.fabricmc.loader.impl.launch.knot.KnotClient"));
        assertTrue(ModArchiveValidation.usesMods("cpw.mods.bootstraplauncher.BootstrapLauncher"));
    }

    @Test public void validationAlsoDiscoversNativeDependenciesAndSkipsDisabledMods() throws Exception {
        File game = temporary.newFolder();
        File mods = new File(game, "mods");
        assertTrue(mods.mkdir());
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(new File(mods, "renamed.jar").toPath()))) {
            zip.putNextEntry(new ZipEntry("imgui/moulberry92/ImGui.class"));
            zip.closeEntry();
        }
        Files.write(new File(mods, "incomplete.jar.disabledmod").toPath(), new byte[0]);
        assertEquals(java.util.Collections.singleton(NativeDependencyCatalog.CAPABILITY_IMGUI_MOULBERRY92),
                ModArchiveValidation.checkEnabledMods(game));
    }

    @Test public void reportsExactCorruptModWithoutRemovingIt() throws Exception {
        File game = temporary.newFolder();
        File mods = new File(game, "mods");
        assertTrue(mods.mkdir());
        File broken = new File(mods, "unfinished.jar");
        Files.write(broken.toPath(), new byte[] {80, 75, 3, 4});
        Files.write(new File(mods, "ignored.jar.disabledmod").toPath(), new byte[0]);
        try {
            ModArchiveValidation.checkEnabledMods(game);
            fail("Corrupt JAR accepted");
        } catch (java.io.IOException error) {
            assertTrue(error.getMessage().contains("unfinished.jar"));
            assertTrue(broken.isFile());
        }
    }

    @Test public void acceptsValidJarsAndAbsentMods() throws Exception {
        File game = temporary.newFolder();
        ModArchiveValidation.checkEnabledMods(game);
        File mods = new File(game, "mods");
        assertTrue(mods.mkdir());
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(new File(mods, "healthy.jar").toPath()))) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write("{}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        ModArchiveValidation.checkEnabledMods(game);
    }
}
