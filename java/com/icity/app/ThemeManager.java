package com.icity.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

/**
 * 主题选择：读取设置里保存的主题（native / gxt / m3）与颜色方案（ThemeColors），在 Activity 创建前套用。
 * - native：原生浏览器风（默认，保持原有视觉）
 * - gxt：谷歌 · 推特风（深色）
 * - m3：Material 3（v1.13 新增：M3 颜色角色 / 字阶 / 圆角 / Expressive 反馈）
 * v1.15：主题之外还可选强调色（海蓝默认 / 松绿 / 青碧 / 靛紫 / 暖橙 / 玫红）。
 * 颜色通过主题 overlay（AppColor.* 样式，applyStyle）覆盖 icityAccent / icityPrimaryContainer 等语义色 attr；
 * 默认「海蓝」不叠加，保持各主题原有配色不变。首页（MainActivity）与设置页、日记页、二级页共用同一套偏好。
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

    /** 当前颜色方案 id（默认 blue = 海蓝）。 */
    public static String colorOf(Context c) {
        SharedPreferences sp = c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        return ThemeColors.normalize(sp.getString(ThemeColors.PREF_KEY, ThemeColors.DEFAULT));
    }

    /** 主题 + 颜色的变化签名（如 "m3:blue"），用于判断是否需要重绘界面。 */
    public static String signatureOf(Context c) {
        return themeOf(c) + ":" + colorOf(c);
    }

    public static boolean isGxt(Context c) {
        return WidgetProvider.THEME_GXT.equals(themeOf(c));
    }

    /** v1.13：是否 Material 3 主题。 */
    public static boolean isM3(Context c) {
        return WidgetProvider.THEME_M3.equals(themeOf(c));
    }

    /** 必须在 setContentView 之前调用（通常在 onCreate 最前面）；运行时再次调用可在重绘前换新主题/颜色。 */
    public static void apply(Activity activity) {
        String t = themeOf(activity);
        boolean gxt = WidgetProvider.THEME_GXT.equals(t);
        if (gxt) {
            activity.setTheme(R.style.AppTheme_Gxt);
        } else if (WidgetProvider.THEME_M3.equals(t)) {
            activity.setTheme(R.style.AppTheme_M3);
        } else {
            activity.setTheme(R.style.AppTheme_Native);
        }
        int overlay = overlayOf(colorOf(activity), gxt);
        if (overlay != 0) {
            activity.getTheme().applyStyle(overlay, true);
        }
    }

    /** 颜色方案 → 主题 overlay 样式（默认海蓝返回 0，不叠加）。 */
    static int overlayOf(String colorId, boolean gxt) {
        String c = ThemeColors.normalize(colorId);
        if (ThemeColors.DEFAULT.equals(c)) return 0;
        if (ThemeColors.IDS[1].equals(c)) return gxt ? R.style.AppColorGreenGxt : R.style.AppColorGreen;
        if (ThemeColors.IDS[2].equals(c)) return gxt ? R.style.AppColorTealGxt : R.style.AppColorTeal;
        if (ThemeColors.IDS[3].equals(c)) return gxt ? R.style.AppColorPurpleGxt : R.style.AppColorPurple;
        if (ThemeColors.IDS[4].equals(c)) return gxt ? R.style.AppColorOrangeGxt : R.style.AppColorOrange;
        return gxt ? R.style.AppColorRoseGxt : R.style.AppColorRose;
    }
}