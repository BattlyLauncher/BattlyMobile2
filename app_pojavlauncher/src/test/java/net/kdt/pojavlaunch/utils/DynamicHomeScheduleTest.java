package net.kdt.pojavlaunch.utils;

import static net.kdt.pojavlaunch.utils.DynamicHomeSchedule.Holiday;
import static net.kdt.pojavlaunch.utils.DynamicHomeSchedule.Light;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.TimeZone;

public class DynamicHomeScheduleTest {
    private static Calendar at(int month, int day, int hour, int minute) {
        Calendar local = new GregorianCalendar(TimeZone.getTimeZone("Europe/Madrid"));
        local.clear();
        local.set(2026, month, day, hour, minute);
        return local;
    }

    @Test public void changesAtLocalBoundaries() {
        Light[] before = {Light.NIGHT, Light.DAWN, Light.DAY, Light.SUNSET};
        Light[] after = {Light.DAWN, Light.DAY, Light.SUNSET, Light.NIGHT};
        int[] hours = {6, 9, 18, 21};
        for (int i = 0; i < hours.length; i++) {
            Calendar local = at(Calendar.JUNE, 1, hours[i] - 1, 59);
            assertEquals(before[i], DynamicHomeSchedule.light(local));
            assertEquals(60000L, DynamicHomeSchedule.untilNextChange(local));
            local.add(Calendar.MINUTE, 1);
            assertEquals(after[i], DynamicHomeSchedule.light(local));
        }
    }

    @Test public void sameInstantUsesDeviceZone() {
        Calendar local = at(Calendar.JUNE, 1, 6, 0);
        assertEquals(Light.DAWN, DynamicHomeSchedule.light(local));
        local.setTimeZone(TimeZone.getTimeZone("UTC"));
        assertEquals(Light.NIGHT, DynamicHomeSchedule.light(local));
    }

    @Test public void decorationsRequireOptInAndChangeAtMidnight() {
        Calendar local = at(Calendar.OCTOBER, 31, 23, 59);
        assertEquals(Holiday.NONE, DynamicHomeSchedule.holiday(local, false));
        assertEquals(Holiday.HALLOWEEN, DynamicHomeSchedule.holiday(local, true));
        assertEquals(60000L, DynamicHomeSchedule.untilNextChange(local));
        local.add(Calendar.MINUTE, 1);
        assertEquals(Holiday.NONE, DynamicHomeSchedule.holiday(local, true));
        local = at(Calendar.DECEMBER, 31, 23, 59);
        assertEquals(Holiday.NONE, DynamicHomeSchedule.holiday(local, false));
        assertEquals(Holiday.CHRISTMAS, DynamicHomeSchedule.holiday(local, true));
        local.add(Calendar.MINUTE, 1);
        assertEquals(Holiday.NONE, DynamicHomeSchedule.holiday(local, true));
    }

    @Test public void clockChangesDoNotShiftDawn() {
        assertEquals(5 * 3600000L, DynamicHomeSchedule.untilNextChange(at(Calendar.MARCH, 29, 0, 0)));
        assertEquals(7 * 3600000L, DynamicHomeSchedule.untilNextChange(at(Calendar.OCTOBER, 25, 0, 0)));
    }
}
