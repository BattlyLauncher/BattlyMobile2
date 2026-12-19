package net.kdt.pojavlaunch.utils;

import static net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_FORCE_ENGLISH;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.LocaleList;

import java.util.Locale;

public final class LocaleUtils {
    private LocaleUtils() {}

    // Keep only the language override when Android reapplies orientation or screen size.
    private static Configuration english() {
        Configuration override = new Configuration();
        override.setLocale(Locale.ENGLISH);
        return override;
    }

    public static void configureActivity(Activity activity) {
        if (PREF_FORCE_ENGLISH) activity.applyOverrideConfiguration(english());
    }

    public static Resources applicationResources(Context base) {
        // Services and background tasks don't have an Activity. A separate resource
        // context keeps their strings in sync even after system configuration changes.
        Resources resources = PREF_FORCE_ENGLISH
                ? base.createConfigurationContext(english()).getResources()
                : base.getResources();
        Configuration config = resources.getConfiguration();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            LocaleList.setDefault(config.getLocales());
        } else {
            Locale.setDefault(config.locale);
        }
        return resources;
    }

    public static Locale getCurrentLocale(Context context) {
        if (PREF_FORCE_ENGLISH) return Locale.ENGLISH;
        Configuration config = context.getResources().getConfiguration();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            LocaleList locales = config.getLocales();
            if (!locales.isEmpty()) return locales.get(0);
        }
        return config.locale != null ? config.locale : Locale.getDefault();
    }
}
