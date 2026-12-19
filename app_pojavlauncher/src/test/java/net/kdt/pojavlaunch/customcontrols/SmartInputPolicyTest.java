package net.kdt.pojavlaunch.customcontrols;

import org.junit.Test;

import static net.kdt.pojavlaunch.customcontrols.SmartInputPolicy.Type.*;
import static org.junit.Assert.*;

public class SmartInputPolicyTest {
    private final SmartInputPolicy policy = new SmartInputPolicy("instance.json");

    @Test public void disabledIgnoresConnectionsAndInput() {
        assertFalse(policy.devices(false, true, true));
        assertFalse(policy.input(TOUCH));
        assertFalse(policy.input(DESKTOP));
        assertNull(policy.active());
        assertEquals("instance.json", policy.target("other.json"));
    }

    @Test public void startupAndHotplugFallBackToRemainingDeviceThenTouch() {
        policy.devices(true, false, false);
        assertEquals(TOUCH, policy.active());
        assertTrue(policy.devices(true, true, false));
        assertEquals(DESKTOP, policy.active());
        assertTrue(policy.devices(true, true, true));
        assertEquals(GAMEPAD, policy.active());
        assertTrue(policy.devices(true, true, false));
        assertEquals(DESKTOP, policy.active());
        assertFalse(policy.input(GAMEPAD));
        assertTrue(policy.devices(true, false, false));
        assertEquals(TOUCH, policy.active());
    }

    @Test public void realUseOverridesStartupWithoutRepeatedReloads() {
        policy.devices(true, true, true);
        assertEquals(DESKTOP, policy.active());
        assertTrue(policy.input(GAMEPAD));
        assertFalse(policy.input(GAMEPAD));
        assertTrue(policy.input(TOUCH));
        assertFalse(policy.devices(true, true, true));
        assertEquals(TOUCH, policy.active());
        assertTrue(policy.input(DESKTOP));
    }

    @Test public void disablingRestoresSessionAndReenablingRescans() {
        policy.devices(true, false, true);
        assertEquals("pad.json", policy.target("pad.json"));
        assertTrue(policy.devices(false, false, true));
        assertEquals("instance.json", policy.target("pad.json"));
        assertTrue(policy.devices(true, false, true));
        assertEquals(GAMEPAD, policy.active());
    }

    @Test public void manualChoiceWinsUntilSwitchAndBecomesFallback() {
        policy.devices(true, true, true);
        policy.manualSelection("manual.json");
        policy.input(DESKTOP);
        assertEquals("manual.json", policy.target("desktop.json"));
        policy.input(GAMEPAD);
        assertEquals("pad.json", policy.target("pad.json"));
        assertEquals("manual.json", policy.target(null));
        policy.devices(false, false, false);
        assertEquals("manual.json", policy.target(null));
    }

    @Test public void stickDriftDoesNotTriggerSwitches() {
        assertFalse(SmartInputPolicy.deliberateAxis(-0.15f));
        assertFalse(SmartInputPolicy.deliberateAxis(Float.NaN));
        assertTrue(SmartInputPolicy.deliberateAxis(-0.5f));
    }

    @Test public void invalidSensitivityInheritsOriginal() {
        for (int value : new int[]{-1, 0, 24, 301}) assertEquals(0, SmartInputPolicy.sensitivity(value));
        for (int value : new int[]{25, 100, 300}) assertEquals(value, SmartInputPolicy.sensitivity(value));
    }
}
