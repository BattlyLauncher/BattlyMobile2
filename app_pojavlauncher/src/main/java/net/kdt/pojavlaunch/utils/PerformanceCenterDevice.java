package net.kdt.pojavlaunch.utils;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;

/** Read on a worker; publish the completed snapshot on the UI thread. */
final class PerformanceCenterDevice {
    long ramMb = -1;
    int batteryPercent = -1;
    int temperatureTenths = Integer.MIN_VALUE;
    int dischargeMa = -1;
    boolean plugged;
    boolean lowMemory;
    boolean hot;

    static PerformanceCenterDevice read(Context context) {
        PerformanceCenterDevice data = new PerformanceCenterDevice();
        try {
            data.ramMb = ProcStatusMemory.readSelf().rssMb;
        } catch (SecurityException ignored) {
            // Access to /proc may be restricted.
        }
        try {
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (manager != null) {
                ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
                manager.getMemoryInfo(info);
                data.lowMemory = info.lowMemory;
            }
        } catch (RuntimeException ignored) {
            // A missing system service should not disable the other readings.
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
                data.hot = power != null && power.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_SEVERE;
            } catch (RuntimeException ignored) {
                // Do not infer thermal throttling from battery temperature.
            }
        }
        try {
            data.readBattery(context);
        } catch (RuntimeException ignored) {
            // Vendor battery services may not expose all properties.
        }
        return data;
    }

    private void readBattery(Context context) {
        // Null receiver reads the sticky snapshot without leaving a subscription behind.
        Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery == null || !battery.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)) return;
        batteryPercent = PerformanceCenterStats.batteryPercent(
                battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
                battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1));
        temperatureTenths = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
        plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                || status == BatteryManager.BATTERY_STATUS_CHARGING;
        if (plugged) return;
        BatteryManager manager = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        if (manager != null) {
            dischargeMa = PerformanceCenterStats.dischargeMa(
                    manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW));
        }
    }

    boolean lowBattery() {
        return !plugged && batteryPercent >= 0 && batteryPercent <= 20;
    }
}
