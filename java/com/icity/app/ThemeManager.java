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
 * v1.16：支持 custom 自定义颜色（ARGB 存在 theme_color_custom），无静态 overlay，
 * 由 customAttr 把推导出的调色板动态提供给 Glass.attr / 网页皮肤 / 小部件 / 存为图片。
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

    /** 当前颜色方案 id（默认 blue = 海蓝；或预设 / 自定义槽位）。读取时同步所有自定义槽位色到 ThemeColors。 */
    public static String colorOf(Context c) {
        SharedPreferences sp = c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        for (int slot = 0; slot < ThemeColors.CUSTOM_COUNT; slot++) {
            ThemeColors.setCustomAt(slot, sp.getInt(ThemeColors.prefKeyForSlot(slot),
                    ThemeColors.defaultCustomAt(slot)));
        }
        return ThemeColors.normalize(sp.getString(ThemeColors.PREF_KEY, ThemeColors.DEFAULT));
    }

    /** 是否正在使用自定义颜色（同时把自定义色值读进 ThemeColors）。 */
    public static boolean isCustomColor(Context c) {
        return ThemeColors.isCustom(colorOf(c));
    }

    /** 主题 + 颜色的变化签名（如 "expressive:m3:blue"；自定义含色值），用于判断是否需要重绘界面。 */
    public static String signatureOf(Context c) {
        String color = colorOf(c);
        String base = UiStyle.current(c) + ":" + themeOf(c) + ":" + color;
        if (ThemeColors.isCustom(color)) {
            return base + ":" + Integer.toHexString(ThemeColors.customOf(color));
        }
        return base;
    }

    public static boolean isGxt(Context c) {
        return WidgetProvider.THEME_GXT.equals(themeOf(c)) && UiStyle.isGlass(c);
    }

    /** v1.13：是否 Material 3 主题（1 号 Expressive / 4 号 Bento 共用 M3 字阶与反馈；2 号玻璃可叠加 M3）。 */
    public static boolean isM3(Context c) {
        boolean m3Theme = WidgetProvider.THEME_M3.equals(themeOf(c));
        if (UiStyle.isExpressive(c) || UiStyle.isBento(c)) return true;
        if (UiStyle.isGlass(c)) return m3Theme;
        return false;
    }

    /** 必须在 setContentView 之前调用（通常在 onCreate 最前面）；运行时再次调用可在重绘前换新主题/颜色。 */
    public static void apply(Activity activity) {
        String t = themeOf(activity);
        boolean gxt = WidgetProvider.THEME_GXT.equals(t) && UiStyle.isGlass(activity);
        int base;
        if (UiStyle.isExpressive(activity)) {
            base = R.style.AppTheme_Expressive;
        } else if (UiStyle.isEditorial(activity)) {
            base = R.style.AppTheme_Editorial;
        } else if (UiStyle.isBento(activity)) {
            base = R.style.AppTheme_Bento;
        } else if (UiStyle.isJournal(activity)) {
            base = R.style.AppTheme_Journal;
        } else if (gxt) {
            base = R.style.AppTheme_Gxt;
        } else if (WidgetProvider.THEME_M3.equals(t)) {
            base = R.style.AppTheme_M3;
        } else {
            base = R.style.AppTheme_Native;
        }
        // setTheme 对同一资源是空操作：先切到占位主题，才能清掉之前颜色方案 applyStyle 叠加的静态 overlay
        // （否则松绿切回海蓝 / 自定义后仍残留旧 overlay 的底栏与按钮色）
        activity.setTheme(android.R.style.Theme_DeviceDefault);
        activity.setTheme(base);
        int overlay = overlayOf(colorOf(activity), gxt);
        if (overlay != 0) {
            activity.getTheme().applyStyle(overlay, true);
        }
    }

    /** 颜色方案 → 主题 overlay 样式（默认海蓝 / 自定义返回 0，不叠加静态样式）。 */
    static int overlayOf(String colorId, boolean gxt) {
        String c = ThemeColors.normalize(colorId);
        if (ThemeColors.DEFAULT.equals(c) || ThemeColors.usesDerivedPalette(c)) return 0;
        if (ThemeColors.IDS[1].equals(c)) return gxt ? R.style.AppColorGreenGxt : R.style.AppColorGreen;
        if (ThemeColors.IDS[2].equals(c)) return gxt ? R.style.AppColorTealGxt : R.style.AppColorTeal;
        if (ThemeColors.IDS[3].equals(c)) return gxt ? R.style.AppColorPurpleGxt : R.style.AppColorPurple;
        if (ThemeColors.IDS[4].equals(c)) return gxt ? R.style.AppColorOrangeGxt : R.style.AppColorOrange;
        if (ThemeColors.IDS[5].equals(c)) return gxt ? R.style.AppColorRoseGxt : R.style.AppColorRose;
        return 0;
    }

    /**
     * v1.16：自定义颜色的动态语义色（静态 overlay 无法运行时生成，改由代码解析）。
     * 返回 0 表示当前不是自定义颜色或该 attr 不由颜色方案覆盖（走原主题 attr）。
     */
    public static int customAttr(Context c, int attrRes) {
        String id = colorOf(c);
        if (!ThemeColors.usesDerivedPalette(id)) return 0;
        boolean gxt = isGxt(c);
        if (attrRes == R.attr.icityAccent || attrRes == R.attr.icityIconBg) {
            return gxt ? ThemeColors.darkAccent(id) : ThemeColors.primary(id);
        }
        if (attrRes == R.attr.icityPrimaryContainer) {
            return gxt ? ThemeColors.darkPrimaryContainer(id) : ThemeColors.primaryContainer(id);
        }
        if (attrRes == R.attr.icityOnPrimaryContainer) {
            return gxt ? ThemeColors.darkOnPrimaryContainer(id) : ThemeColors.onPrimaryContainer(id);
        }
        if (attrRes == R.attr.icitySecondaryContainer) {
            return gxt ? ThemeColors.darkSecondaryContainer(id) : ThemeColors.secondaryContainer(id);
        }
        if (attrRes == R.attr.icityOnSecondaryContainer) {
            return gxt ? ThemeColors.darkOnSecondaryContainer(id) : ThemeColors.onSecondaryContainer(id);
        }
        if (attrRes == R.attr.icityTertiaryContainer) {
            return gxt ? ThemeColors.darkTertiaryContainer(id) : ThemeColors.tertiaryContainer(id);
        }
        if (attrRes == R.attr.icityOnTertiaryContainer) {
            return gxt ? ThemeColors.darkOnTertiaryContainer(id) : ThemeColors.onTertiaryContainer(id);
        }
        return 0;
    }
}