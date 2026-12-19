package net.kdt.pojavlaunch.utils;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public class CrashModRecoveryTest {
    @Rule public TemporaryFolder game = new TemporaryFolder();

    private static CrashModDiagnosis detect(String log) {
        return CrashModDiagnosis.detect(log, ModCompatibilityAnalyzer.analyze(log));
    }

    @Test public void fabricDistinguishesMissingFromWrongVersionAndRuntime() {
        String base = "Incompatible mods found!\n - Mod 'Maps' (maps) 1.0 requires version 3 or later of ";
        CrashModDiagnosis missing = detect(base + "'Cloth Config' (cloth-config), which is missing!");
        assertEquals("maps", missing.modId);
        assertEquals("cloth-config", missing.missingDependency);
        assertEquals("version 3 or later", missing.requirement);
        assertNull(detect(base + "'Fabric Loader' (fabricloader), which is missing!").missingDependency);
        assertNull(detect(base + "'Library' (library), but only the wrong version is present: 2!").missingDependency);
        assertEquals("library", detect("El mod 'Maps' (maps) 1.0 necesita la versión 3 de "
                + "'Library' (library), pero no está instalado!").missingDependency);
    }

    @Test public void forgeDoesNotReverseTheDependency() {
        String log = "Missing mandatory dependencies:\nMod ID: 'libcore', Requested by: 'maps', "
                + "Expected range: '[3,)', Actual version: '[MISSING]'";
        assertEquals("maps", detect(log).modId);
        assertEquals("libcore", detect(log).missingDependency);
        assertEquals("libcore", detect("Mod maps requires libcore 3 or above\n"
                + "Currently, libcore is not installed").missingDependency);
        assertNull(detect(log.replace("[MISSING]", "1.0")));
    }

    @Test public void ignoresWeakOrAmbiguousSignals() {
        assertNull(detect("Loaded from mod random.jar\nMixinTweaker\nMap requires version 1"));
        assertNull(detect("Mod 'Maps' (maps) 1.0 recommends any version of libcore, which is missing!"));
        assertNull(detect("Mixin apply for mod maps failed\nMixin apply for mod roads failed"));
        assertNull(detect("Mixin apply for mod ../outside failed"));
        assertEquals("maps", detect("Mixin apply for mod maps failed\nLoaded from mod other.jar").modId);
        assertNull(detect("InvalidInjectionException sodium.mixins.json merged by net.vulkanmod.mixin\n"
                + "Mixin apply for mod sodium failed"));
    }

    @Test public void renamedArchiveIsReversibleAndBackedUp() throws Exception {
        File jar = archive("unrelated.jar", "fabric.mod.json", "{\"id\":\"maps\"}");
        byte[] before = Files.readAllBytes(jar.toPath());
        RestorePoints.setEnabled(game.getRoot(), true);
        CrashModTrial trial = CrashModTrial.resolve(game.getRoot(), "maps");
        assertEquals(jar.getName(), trial.fileName());
        assertTrue(trial.change(true, "disable"));
        assertFalse(jar.exists());
        assertTrue(new File(jar.getParent(), "unrelated.disabledmod").isFile());
        assertEquals(1, RestorePoints.list(game.getRoot()).size());
        assertTrue(trial.change(false, "undo"));
        assertArrayEquals(before, Files.readAllBytes(jar.toPath()));
    }

    @Test public void noFilenameGuessOrDependencyTableMatch() throws Exception {
        archive("incomplete.jar", "META-INF/mods.toml",
                "[[mods]]\n  [[dependencies.roads]]\nmodId=\"maps\"");
        archive("maps-extra.jar", "META-INF/neoforge.mods.toml",
                "[[mods]]\nmodId=\"roads\"\n[[dependencies.roads]]\nmodId=\"maps\"");
        assertNull(CrashModTrial.resolve(game.getRoot(), "maps"));
        assertNotNull(CrashModTrial.resolve(game.getRoot(), "roads"));
        archive("duplicate.jar", "quilt.mod.json", "{\"quilt_loader\":{\"id\":\"roads\"}}");
        assertNull(CrashModTrial.resolve(game.getRoot(), "roads"));
    }

    @Test public void undoRefusesToReplaceANewInstall() throws Exception {
        File jar = archive("original.jar", "fabric.mod.json", "{\"id\":\"maps\"}");
        CrashModTrial trial = CrashModTrial.resolve(game.getRoot(), "maps");
        assertTrue(trial.change(true, "disable"));
        Files.write(jar.toPath(), new byte[]{42});
        assertFalse(trial.change(false, "undo"));
        assertArrayEquals(new byte[]{42}, Files.readAllBytes(jar.toPath()));
        assertTrue(new File(jar.getParent(), "original.disabledmod").isFile());
    }

    @Test public void rechecksBothPathsAfterConfirmation() throws Exception {
        File jar = archive("trial.jar", "fabric.mod.json", "{\"id\":\"maps\"}");
        CrashModTrial trial = CrashModTrial.resolve(game.getRoot(), "maps");
        assertTrue(new File(jar.getParent(), "trial.disabledmod").createNewFile());
        assertFalse(trial.change(true, "disable"));
        assertTrue(jar.isFile());
        assertNull(CrashModTrial.resolve(game.getRoot(), "maps"));
        File other = archive("second.jar", "fabric.mod.json", "{\"id\":\"roads\"}");
        CrashModTrial second = CrashModTrial.resolve(game.getRoot(), "roads");
        Files.write(other.toPath(), new byte[]{1});
        assertFalse(second.change(true, "disable"));
    }

    private File archive(String name, String entry, String metadata) throws IOException {
        File mods = new File(game.getRoot(), "mods");
        if (!mods.exists()) assertTrue(mods.mkdir());
        File jar = new File(mods, name);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(metadata.getBytes(StandardCharsets.UTF_8));
        }
        return jar;
    }
}
