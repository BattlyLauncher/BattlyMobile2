package net.kdt.pojavlaunch.horizon;

import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;
import org.junit.Test;
import static org.junit.Assert.*;

public class HorizonRoutingTest {
    @Test public void vanillaAndFabric263StillUseTheJvm() {
        MinecraftProfile profile = MinecraftProfile.createTemplate();
        profile.lastVersionId = "26.3";
        assertFalse(HorizonRuntime.isHorizon(profile));
        profile.loaderName = "fabric";
        assertFalse(HorizonRuntime.isHorizon(profile));
        assertFalse(HorizonRuntime.isHorizon(null));
    }
    @Test public void copyingNativeProfilesPreservesTheirEngineAndDirectory() {
        MinecraftProfile profile = MinecraftProfile.createTemplate();
        profile.lastVersionId = HorizonInstance.VERSION;
        profile.loaderName = HorizonInstance.LOADER;
        profile.gameDir = "/private/horizon/instance";
        MinecraftProfile copy = new MinecraftProfile(profile);
        assertTrue(HorizonRuntime.isHorizon(copy));
        assertEquals(profile.gameDir, copy.gameDir);
        assertEquals(profile.lastVersionId, copy.lastVersionId);
    }
}
