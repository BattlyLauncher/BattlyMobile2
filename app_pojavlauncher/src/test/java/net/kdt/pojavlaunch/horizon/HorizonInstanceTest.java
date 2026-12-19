package net.kdt.pojavlaunch.horizon;

import org.junit.Test;
import java.io.File;
import static org.junit.Assert.*;

public class HorizonInstanceTest {
    private static final String FIRST = "5ce90c38-337a-4023-b306-1066c2181925";
    private static final String SECOND = "857bc9c6-e7a3-4f51-8cef-fe11954fa10b";

    @Test public void dataIsStableAndIsolatedPerInstance() {
        File files = new File("app-files");
        assertEquals(new File(files, "horizon/" + FIRST), HorizonInstance.directory(files, FIRST));
        assertEquals(HorizonInstance.directory(files, FIRST), HorizonInstance.directory(files, FIRST));
        assertNotEquals(HorizonInstance.directory(files, FIRST), HorizonInstance.directory(files, SECOND));
    }
    @Test public void rejectsPathsAndMalformedIdentifiers() {
        for (String value : new String[]{null, "", "../worlds", "/sdcard", "1-1-1-1-1", FIRST + "/.."}) {
            try {
                HorizonInstance.directory(new File("app-files"), value);
                fail("Accepted unsafe instance: " + value);
            } catch (IllegalArgumentException expected) { }
        }
    }
    @Test public void matchesThePackagedEngineAbisAndAndroidFloor() {
        assertTrue(HorizonInstance.supports("arm64-v8a", 28));
        assertFalse(HorizonInstance.supports("arm64-v8a", 27));
        assertTrue(HorizonInstance.supports("x86_64", 36));
        assertFalse(HorizonInstance.supports("armeabi-v7a", 36));
        assertFalse(HorizonInstance.supports("x86", 36));
        assertFalse(HorizonInstance.supports("riscv64", 36));
    }
}
