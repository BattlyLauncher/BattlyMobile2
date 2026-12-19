package net.kdt.pojavlaunch.utils;

import java.util.Calendar;

final class DynamicHomeSchedule {
    enum Light { DAWN, DAY, SUNSET, NIGHT }
    enum Holiday { NONE, HALLOWEEN, CHRISTMAS }

    private DynamicHomeSchedule() {}

    static Light light(Calendar local) {
        int hour = local.get(Calendar.HOUR_OF_DAY);
        if (hour < 6 || hour >= 21) return Light.NIGHT;
        if (hour < 9) return Light.DAWN;
        if (hour < 18) return Light.DAY;
        return Light.SUNSET;
    }

    static Holiday holiday(Calendar local, boolean enabled) {
        if (!enabled) return Holiday.NONE;
        switch (local.get(Calendar.MONTH)) {
            case Calendar.OCTOBER: return Holiday.HALLOWEEN;
            case Calendar.DECEMBER: return Holiday.CHRISTMAS;
            default: return Holiday.NONE;
        }
    }

    static long untilNextChange(Calendar local) {
        Calendar next = (Calendar) local.clone();
        int hour = local.get(Calendar.HOUR_OF_DAY);
        if (hour >= 21) next.add(Calendar.DAY_OF_MONTH, 1);
        int boundary = hour >= 21 ? 0 : hour >= 18 ? 21 : hour >= 9 ? 18 : hour >= 6 ? 9 : 6;
        next.set(Calendar.HOUR_OF_DAY, boundary);
        next.set(Calendar.MINUTE, 0);
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);
        return Math.max(1000L, next.getTimeInMillis() - local.getTimeInMillis());
    }
}
