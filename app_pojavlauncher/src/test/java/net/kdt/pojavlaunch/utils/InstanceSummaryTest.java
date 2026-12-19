package net.kdt.pojavlaunch.utils;

import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;
import org.junit.Test;
import static org.junit.Assert.*;

public class InstanceSummaryTest {
    private InstanceSummary summary(String id) {
        MinecraftProfile profile = new MinecraftProfile();
        profile.lastVersionId = id;
        return new InstanceSummary(profile);
    }

    @Test public void extractsGameVersionRatherThanLoaderBuild() {
        assertEquals("1.20.1", summary("1.20.1-forge-47.4.23").version);
        assertEquals("NeoForge", summary("1.21.1-neoforge-21.1").loader);
        assertEquals("26.4", summary("fabric-loader-0.19.5-26.4").version);
        assertEquals("Fabric", summary("fabric-loader-0.19.5-26.4").loader);
        assertEquals("1.7.10", summary("1.7.10").version);
    }

    @Test public void doesNotInventVersionsForCustomOrEmptyProfiles() {
        assertNull(summary("custom-0.16.0").version);
        assertNull(summary(MinecraftProfile.LATEST_RELEASE).version);
        assertNull(new InstanceSummary(null).version);
    }
}
