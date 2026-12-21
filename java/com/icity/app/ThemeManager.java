package com.icity.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

/**
 * 主题选择：读取设置里保存的主题（native / gxt / m3），在 Activity 创建前套用对应主题。
 * - native：原生浏览器风（默认，保持原有视觉）
 * - gxt：谷歌 · 推特风（深色）
 * - m3：Material 3（v1.13 新增：M3 颜色角色 / 字阶 / 圆角 / Expressive 反馈）
 * 首页（MainActivity）与设置页、日记页、二级页共用同一套偏好，切换后由用户手动选择生效。
 */
public final class ThemeManager {
    private ThemeManager() {
    }

    /** 当前主题 id（默认 native）。 */
    public static String themeOf(Context c) {
        SharedPreferences sp = c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        String t = sp.getString(WidgetProvider.KEY_THEME, WidgetProvider.THEME_NATIVE);
        if (WidgetProvider.THEME_GXT.equals(t) || WidgetProvider.THEME_M3.equals(t)) return t;
        return WidgetProvider.THEME_NATIVE;
    }

    public static boolean isGxt(Context c) {
        return WidgetProvider.THEME_GXT.equals(themeOf(c));
    }

    /** v1.13：是否 Material 3 主题。 */
    public static boolean isM3(Context c) {
        return WidgetProvider.THEME_M3.equals(themeOf(c));
    }

    /** 必须在 setContentView 之前调用（通常在 onCreate 最前面） */
    public static void apply(Activity activity) {
        String t = themeOf(activity);
        if (WidgetProvider.THEME_GXT.equals(t)) {
            activity.setTheme(R.style.AppTheme_Gxt);
        } else if (WidgetProvider.THEME_M3.equals(t)) {
            activity.setTheme(R.style.AppTheme_M3);
        } else {
            activity.setTheme(R.style.AppTheme_Native);
        }
    }
}
