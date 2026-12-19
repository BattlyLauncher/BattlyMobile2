package net.kdt.pojavlaunch.modloaders.modpacks.api;

import net.kdt.pojavlaunch.utils.SafeFilePaths;
import org.junit.Test;
import java.io.IOException;
import static org.junit.Assert.*;

public class CurseforgeDownloadUrlTest {
    @Test public void encodesFileNamesWithoutChangingTheirMeaning() throws Exception {
        for (String name : new String[]{"Example Mod 1.20.jar", "A+B#1?.jar", "100% mod.jar", "mod-é.jar"}) {
            String url = CurseforgeApi.fallbackDownloadUrl(1234007L, name);
            assertFalse(url.contains(" "));
            assertEquals(name, SafeFilePaths.downloadFileName(url));
            assertEquals("/files/1234/7/" + name, new java.net.URI(url).getPath());
            assertNull(new java.net.URI(url).getQuery());
            assertNull(new java.net.URI(url).getFragment());
        }
    }

    @Test public void rejectsUnsafeNamesInsteadOfLooseningImportProtection() throws Exception {
        for (String name : new String[]{"../outside.jar", "a/b.jar", "a\\b.jar", "..", "", "bad\0.jar"}) {
            try { CurseforgeApi.fallbackDownloadUrl(1234007L, name); fail(name); }
            catch (IOException expected) { }
        }
    }
}
