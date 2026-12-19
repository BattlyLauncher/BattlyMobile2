package net.kdt.pojavlaunch.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MobileGluesVersionPolicyTest {
    @Test public void atlasPreloadIsRestrictedToTheVerifiedDriverAndLoader() {
        String mg = "opengles_mobileglues";
        String fabric = "fabric-loader-0.19.3-1.20.1";
        String gpu = "ANGLE ((Samsung Xclipse 960) on Vulkan 1.4.304)";
        assertTrue(MobileGluesVersionPolicy.preloadLargeAtlas(fabric, mg, gpu));
        assertFalse(MobileGluesVersionPolicy.preloadLargeAtlas(fabric, mg, "Samsung Xclipse 960"));
        assertFalse(MobileGluesVersionPolicy.preloadLargeAtlas(fabric, mg, "ANGLE Samsung Xclipse 9600"));
        assertFalse(MobileGluesVersionPolicy.preloadLargeAtlas(fabric, mg, "ANGLE Adreno 740"));
        assertFalse(MobileGluesVersionPolicy.preloadLargeAtlas(fabric, "opengles3_ltw", gpu));
        assertFalse(MobileGluesVersionPolicy.preloadLargeAtlas("1.20.1-forge-47.4.10", mg, gpu));
        assertFalse(MobileGluesVersionPolicy.preloadLargeAtlas("fabric-loader-0.19.3-1.21.1", mg, gpu));
        assertFalse(MobileGluesVersionPolicy.preloadLargeAtlas(null, mg, null));
    }

    @Test
    public void inheritedProfilesUseTheBaseMinecraftVersion() {
        assertEquals("26.3", MobileGluesVersionPolicy.resolveMinecraftVersion(
                "fabric-loader-0.19.5-26.3", "26.3"));
        assertEquals("1.20.1", MobileGluesVersionPolicy.resolveMinecraftVersion(
                "1.20.1-forge-47.4.23", "1.20.1"));
    }

    @Test
    public void vanillaProfilesKeepTheirOwnVersion() {
        assertEquals("26.3", MobileGluesVersionPolicy.resolveMinecraftVersion("26.3", null));
        assertEquals("26.3-snapshot-7",
                MobileGluesVersionPolicy.resolveMinecraftVersion("26.3-snapshot-7", " "));
    }

    @Test
    public void workaroundStartsAtSnapshotThreeAndCoversTheRelease() {
        assertFalse(MobileGluesVersionPolicy.requiresShaderErrorWorkaround("26.2"));
        assertFalse(MobileGluesVersionPolicy.requiresShaderErrorWorkaround("26.3-snapshot-2"));
        assertTrue(MobileGluesVersionPolicy.requiresShaderErrorWorkaround("26.3-snapshot-3"));
        assertTrue(MobileGluesVersionPolicy.requiresShaderErrorWorkaround("26.3-snapshot-9"));
        assertTrue(MobileGluesVersionPolicy.requiresShaderErrorWorkaround("26.3"));
        assertTrue(MobileGluesVersionPolicy.requiresShaderErrorWorkaround("26.4"));
    }

    @Test
    public void stagingFallbackDoesNotAffectOtherRenderersGpusOrVersions() {
        String mg = "opengles_mobileglues";
        assertTrue(MobileGluesVersionPolicy.requiresSodiumStagingFallback("26.2", mg, "Mali-G57 MC2"));
        assertFalse(MobileGluesVersionPolicy.requiresSodiumStagingFallback("26.3", mg, "Mali-G57 MC2"));
        assertFalse(MobileGluesVersionPolicy.requiresSodiumStagingFallback("26.2", mg, "Mali-G570"));
        assertFalse(MobileGluesVersionPolicy.requiresSodiumStagingFallback("26.2", "opengles3_ltw", "Mali-G57"));
    }
}
