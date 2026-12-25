package com.kaelthr.xinxia;

import android.app.UiModeManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;

public class ThemePrefs {
    public static final String PREFS = "settings";
    public static final String KEY = "theme";
    public static final String SYSTEM = "system";
    public static final String LIGHT = "light";
    public static final String DARK = "dark";
    private static boolean appNightOverrideCleared = false;

    public static String mode(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String m = p.getString(KEY, SYSTEM);
        if (LIGHT.equals(m) || DARK.equals(m)) {
            return m;
        }
        return SYSTEM;
    }

    public static boolean isDark(Context context) {
        String m = mode(context);
        if (DARK.equals(m)) {
            return true;
        }
        if (LIGHT.equals(m)) {
            return false;
        }
        return systemDark();
    }

    public static void saveMode(Context context, String mode) {
        if (!LIGHT.equals(mode) && !DARK.equals(mode)) {
            mode = SYSTEM;
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY, mode)
                .apply();
    }

    public static void apply(Context context) {
        String m = mode(context);
        if (Build.VERSION.SDK_INT >= 31) {
            UiModeManager um = (UiModeManager) context.getSystemService(Context.UI_MODE_SERVICE);
            if (um != null) {
                int night;
                if (DARK.equals(m)) {
                    night = UiModeManager.MODE_NIGHT_YES;
                } else if (LIGHT.equals(m)) {
                    night = UiModeManager.MODE_NIGHT_NO;
                } else {
                    night = UiModeManager.MODE_NIGHT_AUTO;
                }
                um.setApplicationNightMode(night);
            }
        } else {
            boolean dark;
            if (SYSTEM.equals(m)) {
                dark = (Resources.getSystem().getConfiguration().uiMode
                        & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            } else {
                dark = DARK.equals(m);
            }
            Configuration cfg = new Configuration(context.getResources().getConfiguration());
            cfg.uiMode = (cfg.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                    | (dark ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
            context.getResources().updateConfiguration(cfg, context.getResources().getDisplayMetrics());
        }
    }

    public static Context wrap(Context base) {
        if (Build.VERSION.SDK_INT >= 31 && !appNightOverrideCleared) {
            UiModeManager um = (UiModeManager) base.getApplicationContext()
                    .getSystemService(Context.UI_MODE_SERVICE);
            if (um != null) {
                um.setApplicationNightMode(UiModeManager.MODE_NIGHT_AUTO);
            }
            appNightOverrideCleared = true;
        }
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        String m = mode(base);
        boolean dark;
        if (DARK.equals(m)) {
            dark = true;
        } else if (LIGHT.equals(m)) {
            dark = false;
        } else {
            dark = systemDark();
        }
        cfg.uiMode = (cfg.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (dark ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        return base.createConfigurationContext(cfg);
    }

    private static boolean systemDark() {
        return (Resources.getSystem().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }
}
