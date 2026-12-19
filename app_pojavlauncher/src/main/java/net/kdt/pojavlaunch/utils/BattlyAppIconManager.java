package net.kdt.pojavlaunch.utils;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.TestStorageActivity;
public final class BattlyAppIconManager {
    public static final String PREF_APP_ICON = "battly_plus_app_icon";

    public static final String ICON_DEFAULT = "default";

    private static final IconOption[] OPTIONS = {
            new IconOption(ICON_DEFAULT, R.string.battly_plus_app_icon_default,
                    R.drawable.logo, "LauncherDefaultAlias"),
            custom(7, R.string.battly_plus_app_icon_custom_7, R.drawable.ic_launcher_battly_custom_7),
            custom(8, R.string.battly_plus_app_icon_custom_8, R.drawable.ic_launcher_battly_custom_8),
            custom(9, R.string.battly_plus_app_icon_custom_9, R.drawable.ic_launcher_battly_custom_9),
            custom(10, R.string.battly_plus_app_icon_custom_10, R.drawable.ic_launcher_battly_custom_10),
            custom(11, R.string.battly_plus_app_icon_custom_11, R.drawable.ic_launcher_battly_custom_11),
            custom(1, R.string.battly_plus_app_icon_custom_1, R.drawable.ic_launcher_battly_custom_1),
            custom(2, R.string.battly_plus_app_icon_custom_2, R.drawable.ic_launcher_battly_custom_2),
            custom(3, R.string.battly_plus_app_icon_custom_3, R.drawable.ic_launcher_battly_custom_3),
            custom(4, R.string.battly_plus_app_icon_custom_4, R.drawable.ic_launcher_battly_custom_4),
            custom(5, R.string.battly_plus_app_icon_custom_5, R.drawable.ic_launcher_battly_custom_5),
            custom(6, R.string.battly_plus_app_icon_custom_6, R.drawable.ic_launcher_battly_custom_6)
    };

    private static IconOption custom(int number, int title, int icon) {
        return new IconOption("custom_" + number, title, icon, "LauncherCustom" + number + "Alias");
    }

    private BattlyAppIconManager() {
    }

    public static IconOption[] getOptions() {
        return OPTIONS.clone();
    }

    public static String getSelectedIconId(Context context) {
        String iconId = prefs(context).getString(PREF_APP_ICON, ICON_DEFAULT);
        return findOption(iconId) == null ? ICON_DEFAULT : iconId;
    }

    public static boolean applyIcon(Context context, String selectedId) {
        IconOption selected = findOption(selectedId);
        if (context == null || selected == null) return false;
        Context app = context.getApplicationContext();
        PackageManager pm = app.getPackageManager();
        ComponentName target = resolveAliasComponent(app, pm, selected.aliasName);
        if (target == null) return false;

        // Keep a working launcher entry even if a device refuses the new alias.
        try {
            pm.setComponentEnabledSetting(target, PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP);
            for (IconOption option : OPTIONS) {
                if (option == selected) continue;
                ComponentName component = resolveAliasComponent(app, pm, option.aliasName);
                if (component == null) continue;
                int state = pm.getComponentEnabledSetting(component);
                if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                        (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && ICON_DEFAULT.equals(option.id))) {
                    pm.setComponentEnabledSetting(component, PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP);
                }
            }
        } catch (IllegalArgumentException | SecurityException e) {
            android.util.Log.w("BattlyIcon", "Cannot change launcher icon", e);
            return false;
        }
        prefs(app).edit().putString(PREF_APP_ICON, selected.id).apply();
        return true;
    }

    private static ComponentName resolveAliasComponent(Context context, PackageManager packageManager, String aliasName) {
        String namespacePrefix = TestStorageActivity.class.getPackage().getName();
        String appPackage = context.getPackageName();
        String[] candidates = new String[] {
                namespacePrefix + "." + aliasName,
                appPackage + "." + aliasName
        };
        for (String candidate : candidates) {
            ComponentName componentName = new ComponentName(appPackage, candidate);
            try {
                ActivityInfo ignored = packageManager.getActivityInfo(componentName, PackageManager.MATCH_DISABLED_COMPONENTS);
                return componentName;
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        return null;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(BattlyPlusManager.PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static IconOption findOption(String iconId) {
        for (IconOption option : OPTIONS) {
            if (option.id.equals(iconId)) {
                return option;
            }
        }
        return null;
    }

    public static final class IconOption {
        public final String id;
        public final int titleRes;
        public final int iconRes;
        public final String aliasName;

        private IconOption(String id, int titleRes, int iconRes, String aliasName) {
            this.id = id;
            this.titleRes = titleRes;
            this.iconRes = iconRes;
            this.aliasName = aliasName;
        }
    }
}
