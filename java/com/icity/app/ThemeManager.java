package com.icity.app;

import android.app.Activity;
import android.content.SharedPreferences;

/**
 * 主题选择：读取设置里保存的主题（native / gxt），在 Activity 创建前套用对应主题。
 * 首页（MainActivity）与设置页（AppSettingsActivity）共用同一套偏好，切换后立即生效。
 */
public final class ThemeManager {
    private ThemeManager() {
    }

    public static boolean isGxt(Activity activity) {
        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Activity.MODE_PRIVATE);
        return WidgetProvider.THEME_GXT.equals(
                sp.getString(WidgetProvider.KEY_THEME, WidgetProvider.THEME_NATIVE));
    }

    /** 必须在 setContentView 之前调用（通常在 onCreate 最前面） */
    public static void apply(Activity activity) {
        activity.setTheme(isGxt(activity) ? R.style.AppTheme_Gxt : R.style.AppTheme_Native);
    }
}
