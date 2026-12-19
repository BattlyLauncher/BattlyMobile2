package net.kdt.pojavlaunch.battlyworlds;

import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public class BattlyWorldsGuestProfileTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void directoryAndSettingsAreIndependentOfSelectedInstance() throws Exception {
        File active = temp.newFolder("my-instance");
        File options = new File(active, "options.txt");
        Files.write(options.toPath(), "resourcePacks:[test]".getBytes(StandardCharsets.UTF_8));
        MinecraftProfile current = new MinecraftProfile();
        current.lastVersionId = "1.8.9";
        current.gameDir = active.getAbsolutePath();

        MinecraftProfile guest = BattlyWorldsGuestProfile.create(temp.getRoot(), "1.8.9");
        File guestFolder = new File(guest.gameDir);
        assertTrue(guestFolder.mkdirs());
        Files.write(new File(guestFolder, "options.txt").toPath(), new byte[]{1, 2});

        assertEquals("1.8.9", current.lastVersionId);
        assertEquals(active.getAbsolutePath(), current.gameDir);
        assertEquals("resourcePacks:[test]", new String(Files.readAllBytes(options.toPath()), StandardCharsets.UTF_8));
        assertEquals(guest.gameDir, BattlyWorldsGuestProfile.create(temp.getRoot(), "1.8.9").gameDir);
        assertNotEquals(guest.gameDir, BattlyWorldsGuestProfile.create(temp.getRoot(), "1.20.1").gameDir);
    }
}
