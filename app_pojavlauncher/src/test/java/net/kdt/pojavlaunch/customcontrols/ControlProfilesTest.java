package net.kdt.pojavlaunch.customcontrols;

import java.io.File;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class ControlProfilesTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Test public void existingLayoutsRemainAvailableAndCannotBeOverwritten() throws Exception {
        File original = folder.newFile("Sword PvP.json");
        folder.newFile("ignore.png");
        folder.newFolder("folder.json");
        File root = folder.getRoot();
        File copy = ControlProfiles.reserve(root, "  Cart PvP  ");
        assertEquals("Cart PvP.json", copy.getName());
        assertNull(ControlProfiles.reserve(root, "sword PVP"));
        assertNull(ControlProfiles.reserve(root, "Cart PvP"));
        assertArrayEquals(new File[]{copy, original}, ControlProfiles.list(root));
    }

    @Test public void rejectsPathsAndEmptyNames() throws Exception {
        for (String invalid : new String[]{"  ", "../old", "a/b", "a\\b", ".hidden", "a:b"}) {
            assertNull(ControlProfiles.reserve(folder.getRoot(), invalid));
        }
        assertEquals(0, ControlProfiles.list(folder.getRoot()).length);
    }
}
