package net.kdt.pojavlaunch.modloaders.modpacks.api;

import net.kdt.pojavlaunch.utils.AndroidNativeModDetector;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.Assert.*;

public class ModpackRepairTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private static final String FORGE = "1.20.1-forge-47.4.10";
    private static final String FABRIC = "fabric-loader-0.19.3-1.20.1";

    private File jar(String name, int elfMachine, String... classes) throws Exception {
        File file = temp.newFile(name);
        try (JarOutputStream out = new JarOutputStream(new FileOutputStream(file))) {
            for (String entry : classes) {
                out.putNextEntry(new JarEntry(entry));
                out.closeEntry();
            }
            if (elfMachine != 0) {
                out.putNextEntry(new JarEntry("de/fabmax/physxjni/linux/libPhysXJniBindings_64.so"));
                byte[] header = {127,69,76,70,2,1,1,0,0,0,0,0,0,0,0,0,3,0,(byte)elfMachine,0};
                out.write(header);
            }
        }
        return file;
    }

    private ModpackRepair scan(String version, boolean arm64, File... jars) {
        ModpackRepair repair = new ModpackRepair(temp.getRoot(), version, version, null, arm64);
        for (File jar : jars) AndroidNativeModDetector.inspectCapabilities(jar, repair::inspect);
        return repair;
    }

    @Test public void onlyOffersForgeAddonWhenDesktopPhysxWouldRunOnArm64() throws Exception {
        String[] classes = {"META-INF/mods.toml","net/diebuddies/physics/PhysicsMod.class",
                "de/fabmax/physxjni/Loader.class"};
        File desktop = jar("renamed.jar",62,classes);
        File android = jar("arm.jar",183,classes);
        File adapter = jar("other.jar",0,"META-INF/mods.toml",
                "ca/dnamobile/physicsdroid/PhysicsDroidBootstrap.class");
        assertTrue(scan(FORGE,true,desktop).prepare());
        assertFalse(scan(FORGE,false,desktop).prepare());
        assertFalse(scan(FABRIC,true,desktop).prepare());
        assertFalse(scan(FORGE,true,adapter,desktop).prepare());
        assertFalse(scan(FORGE,true,android).prepare());
        assertFalse(scan("1.21.1-neoforge-21.1.1",true,desktop).prepare());
    }

    @Test public void onlyActiveCheckerWithSpecificMissingFilesPrompts() throws Exception {
        File mods = temp.newFolder("mods");
        File packs = temp.newFolder("resourcepacks");
        File config = new File(temp.newFolder("config"), "missing_mods_checker.json");
        String prefix = "https://www.curseforge.com/minecraft/";
        String json = "[{\"pattern\":\"fabrication-3.6.5+1.20.jar\",\"url\":\"" + prefix
                + "mc-mods/fabrication/download/7051719\"},"
                + "{\"destination\":\"resourcepacks\",\"pattern\":\"Stay Clear [1.20.1].zip\",\"url\":\""
                + prefix + "texture-packs/stay-clear/download/6612027\"},"
                + "{\"pattern\":\"test.jar\",\"url\":\"https://other.example/download/123\"}]";
        Files.write(config.toPath(),json.getBytes(StandardCharsets.UTF_8));
        File checker = jar("renamed.jar",0,"fabric.mod.json","toni/missingmodschecker/Bootstrap.class",
                "toni/missingmodschecker/MissingModsWindow.class");
        assertFalse(scan(FABRIC,true).prepare());
        assertFalse(scan(FORGE,true,checker).prepare());
        ModpackRepair repair = scan(FABRIC,true,checker);
        assertTrue(repair.prepare());
        assertEquals(2,repair.count());
        assertTrue(repair.fileList().contains("test.jar"));
        assertTrue(new File(mods,"fabrication-3.6.5+1.20.jar").createNewFile());
        assertTrue(new File(packs,"Stay Clear [1.20.1].zip").createNewFile());
        assertTrue(repair.prepare());
        assertFalse(repair.canDownload());
        assertTrue(new File(mods,"test.jar").createNewFile());
        assertFalse(repair.prepare());
    }
}
