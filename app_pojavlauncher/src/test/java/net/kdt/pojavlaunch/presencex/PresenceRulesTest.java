package net.kdt.pojavlaunch.presencex;

import org.junit.Test;
import static org.junit.Assert.*;

public class PresenceRulesTest {
    @Test public void returningFromGameDoesNotReplaceTheRestoredPresenceWithLauncher() {
        assertTrue(PresenceRules.mayPublishLauncher(true, false));
        assertFalse(PresenceRules.mayPublishLauncher(true, true));
        assertFalse(PresenceRules.mayPublishLauncher(false, false));
    }
    @Test public void loaderUsesSelectedMetadataAndKnownLegacyIdentifiers() {
        assertEquals("NeoForge", PresenceRules.loader(null, "neoforge-21.1.1"));
        assertEquals("Fabric", PresenceRules.loader("fabric", "1.21.1"));
        assertEquals("Forge", PresenceRules.loader(null, "1.20.1-forge-47.2.0"));
        assertEquals("Vanilla", PresenceRules.loader(null, "1.21.1"));
        assertEquals("Quilt", PresenceRules.loader("Quilt", "fabric-1.21.1"));
    }
    @Test public void launcherCannotOverrideGameLease() {
        assertFalse(PresenceRules.mayTakeOver(false, false, "game", 45000, 15000));
        assertTrue(PresenceRules.mayTakeOver(true, false, "launcher", 45000, 15000));
        assertTrue(PresenceRules.mayTakeOver(false, false, "game", 45000, 45000));
        assertTrue(PresenceRules.mayTakeOver(false, false, "game", 999999, 100));
    }
    @Test public void privateByDefaultAndSeparateSwitches() {
        assertFalse(PresenceRules.mayShare("world", "Home", false, false));
        assertFalse(PresenceRules.mayShare("server", "secret.example", true, false));
        assertTrue(PresenceRules.mayShare("world", "Home", true, false));
        assertFalse(PresenceRules.mayShare("world", null, true, true));
        assertFalse(PresenceRules.mayShare("other", "Home", true, true));
    }
    @Test public void variantsNeverMix() {
        assertEquals("com.tecnobros.tecnorpc.debug", PresenceRules.targetPackage(true));
        assertEquals("com.tecnobros.tecnorpc", PresenceRules.targetPackage(false));
    }
}
