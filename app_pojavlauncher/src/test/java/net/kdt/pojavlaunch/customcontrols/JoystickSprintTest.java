package net.kdt.pojavlaunch.customcontrols;

import org.junit.Test;

import static org.junit.Assert.*;

public class JoystickSprintTest {
    @Test public void olderLayoutsRemainUnchanged() {
        assertEquals(80, JoystickSprint.DEFAULT_THRESHOLD);
        assertFalse(JoystickSprint.active(false, false, true, 100, 80));
    }

    @Test public void pressesAtThresholdAndReleasesBelowHysteresis() {
        assertFalse(JoystickSprint.active(true, false, true, 79, 80));
        assertTrue(JoystickSprint.active(true, false, true, 80, 80));
        assertTrue(JoystickSprint.active(true, true, true, 70, 80));
        assertFalse(JoystickSprint.active(true, true, true, 69, 80));
        assertFalse(JoystickSprint.active(true, true, false, 100, 80));
        assertFalse(JoystickSprint.active(true, true, true, 0, 80));
    }
}
