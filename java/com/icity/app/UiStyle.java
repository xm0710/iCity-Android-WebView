package com.icity.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * v0.48 UI 风格皮肤系统：动作接口统一，只换外观（配色 / 形状 / 字体 / 图标容器 / 底栏材质）。
 * - expressive：1 号 M3 Expressive（默认）
 * - editorial：3 号 极简杂志（已柔化圆角、改用清爽无衬线字体）
 * - bento：4 号 Bento 便当盒（已柔化配色与边框）
 * - journal：5 号 手账治愈
 * - icity：6 号 iCity 原版（贴近 iOS 风格）
 * v0.50：移除 2 号「液态玻璃」风格；旧偏好 glass 自动回落到 M3 Expressive。
 */
public final class UiStyle {
    private UiStyle() {
    }

    public static final String KEY = "icity_ui_style";
    public static final String EXPRESSIVE = "expressive";
    /** v0.50 已从风格列表移除，仅保留常量兼容旧偏好迁移。 */
    public static final String GLASS = "glass";
    public static final String EDITORIAL = "editorial";
    public static final String BENTO = "bento";
    public static final String JOURNAL = "journal";
    /** 6 号：iCity 原版应用风（v0.50 起更接近 iOS 版 iCity：浅灰底、白卡片、iOS 蓝强调）。 */
    public static final String ICITY = "icity";
    public static final String DEFAULT = EXPRESSIVE;

    /** v0.50：移除 2 号液态玻璃，保留 1/3/4/5/6 号原有编号。 */
    public static final String[] IDS = {EXPRESSIVE, EDITORIAL, BENTO, JOURNAL, ICITY};
    public static final String[] LABELS = {
            "1号 · M3 Expressive", "3号 · 极简杂志", "4号 · Bento 便当盒", "5号 · 手账治愈",
            "6号 · iCity 原版"
    };
    public static final String[] SHORT = {
            "1号 M3 Expressive", "3号 极简杂志", "4号 Bento", "5号 手账治愈",
            "6号 iCity"
    };
    public static final String[] DESCS = {
            "M3 Expressive：活力配色、大圆角、粗体标题、彩色卡片与胶囊按钮",
            "极简杂志：暖纸底色、清爽无衬线字体、柔和圆角与细线描边",
            "Bento 便当盒：柔和奶油底、粉彩便当块卡片与圆角图块",
            "手账治愈：奶油纸张、暖棕强调色、虚线贴纸卡片与手绘感图标",
            "iCity 原版：贴近 iOS 版 iCity——浅灰底、白色分组卡片、iOS 蓝强调色与毛玻璃感底栏"
    };

    public static String normalize(String id) {
        if (GLASS.equals(id)) return DEFAULT;
        for (String s : IDS) {
            if (s.equals(id)) return s;
        }
        return DEFAULT;
    }

    public static String current(Context c) {
        SharedPreferences sp = c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        return normalize(sp.getString(KEY, DEFAULT));
    }

    public static boolean is(Context c, String id) {
        return id != null && id.equals(current(c));
    }

    public static boolean isExpressive(Context c) {
        return is(c, EXPRESSIVE);
    }

    public static boolean isGlass(Context c) {
        return is(c, GLASS);
    }

    public static boolean isEditorial(Context c) {
        return is(c, EDITORIAL);
    }

    public static boolean isBento(Context c) {
        return is(c, BENTO);
    }

    public static boolean isJournal(Context c) {
        return is(c, JOURNAL);
    }

    public static boolean isIcity(Context c) {
        return is(c, ICITY);
    }

    public static String label(Context c) {
        return LABELS[indexOf(current(c))];
    }

    public static String shortLabel(Context c) {
        return SHORT[indexOf(current(c))];
    }

    public static String desc(Context c) {
        return DESCS[indexOf(current(c))];
    }

    public static int indexOf(String id) {
        String s = normalize(id);
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i].equals(s)) return i;
        }
        return 0;
    }

    /** 只写入风格偏好（不触发界面刷新）。 */
    public static void set(Context c, String id) {
        c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY, normalize(id)).apply();
    }

    /**
     * 选择风格：同步写入底层主题偏好，保证旧主题对话框、小部件、网页皮肤都能拿到一致的基底。
     * 注意：调用方随后需要触发主题变更（SettingsPage.Host#onThemeChanged）并刷新小部件。
     */
    public static void select(Context c, String id) {
        String s = normalize(id);
        SharedPreferences.Editor e = c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY, s);
        if (EXPRESSIVE.equals(s) || BENTO.equals(s)) {
            e.putString(WidgetProvider.KEY_THEME, WidgetProvider.THEME_M3);
        } else if (GLASS.equals(s)) {
            e.putString(WidgetProvider.KEY_THEME, WidgetProvider.THEME_NATIVE);
        } else {
            e.putString(WidgetProvider.KEY_THEME, WidgetProvider.THEME_NATIVE);
        }
        e.apply();
    }

    /** v0.50：已移除液态玻璃风格与液态玻璃底栏，所有风格都使用稳定实体/半透明材质。 */
    public static boolean usesGlassNav(Context c) {
        return false;
    }

    /** 当前风格下是否浅色页面（决定状态栏图标明暗）。 */
    public static boolean isLight(Context c) {
        return !Glass.isGxt(c);
    }

    /** 页面底色（纯色，用于状态栏 / 根背景）。 */
    public static int pageColor(Context c) {
        int fallback = 0xFFF1ECFF;
        if (isEditorial(c)) fallback = 0xFFFAF8F4;
        else if (isJournal(c)) fallback = 0xFFFBF4E7;
        else if (isBento(c)) fallback = 0xFFFFF8F0;
        else if (isIcity(c)) fallback = 0xFFF2F2F7;
        return Glass.attr(c, R.attr.icityPageBg, fallback);
    }

    /** 悬浮加号底色：1 号保持纯黑，其余风格各用自己的强调色。 */
    public static int plusBg(Context c) {
        if (isEditorial(c)) return 0xFF1B1A17;
        if (isBento(c)) return Glass.accent(c);
        if (isJournal(c)) return 0xFF9A5B34;
        if (isIcity(c)) return Glass.accent(c);
        return 0xFF000000;
    }

    public static int plusFg(Context c) {
        return 0xFFFFFFFF;
    }

    /** 各风格字体：v0.50 全部使用清爽系统无衬线（除 5 号手账标题保留衬线），不再用宋体/衬线或过黑字重。 */
    public static Typeface typeface(Context c, boolean heading, boolean medium) {
        if (isEditorial(c)) {
            // 极简杂志：改为干净的现代无衬线，标题略粗、正文常规
            if (heading) return Typeface.create("sans-serif-medium", Typeface.NORMAL);
            return Typeface.create("sans-serif", Typeface.NORMAL);
        }
        if (isJournal(c)) {
            if (heading) return Typeface.create("serif", Typeface.BOLD);
            return Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL);
        }
        if (isBento(c)) {
            if (heading) return Typeface.create("sans-serif", Typeface.BOLD);
            return Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL);
        }
        if (isExpressive(c)) {
            // M3 Expressive：粗体标题强调层级，避免过黑中文字重发糊
            if (heading) return Typeface.create("sans-serif", Typeface.BOLD);
            return Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL);
        }
        return Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL);
    }

    /** 给设置页行的图标底块套当前风格（圆角双色图块 / 无底细线 / 便当彩色块 / 手账虚线贴纸）。 */
    public static void styleIconTile(Context c, ImageView icon, int index) {
        if (icon == null) return;
        int fg;
        Drawable bg;
        if (isEditorial(c)) {
            // 极简杂志：去掉色块，只留墨色细线图标
            icon.setBackground(null);
            icon.setPadding(dp(c, 5), dp(c, 5), dp(c, 5), dp(c, 5));
            fg = Glass.textPrimary(c);
        } else if (isBento(c)) {
            // 便当盒：彩色圆角小方块，浅底深色图标
            int[] fills = {0xFFDCE4FF, 0xFFFFF1CC, 0xFFD9F5E5, 0xFFEDE3FF, 0xFFDDF1FF};
            int[] inks = {0xFF2B47B8, 0xFF7A5300, 0xFF0E6B47, 0xFF5B34A8, 0xFF0B5C8A};
            int k = Math.abs(index) % fills.length;
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.RECTANGLE);
            g.setCornerRadius(dp(c, 11));
            g.setColor(fills[k]);
            bg = g;
            fg = inks[k];
            icon.setBackground(bg);
            icon.setPadding(dp(c, 7), dp(c, 7), dp(c, 7), dp(c, 7));
        } else if (isJournal(c)) {
            // 手账治愈：奶油虚线贴纸
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.RECTANGLE);
            g.setCornerRadius(dp(c, 12));
            g.setColor(0xFFF6E7CE);
            g.setStroke(Math.max(1, dp(c, 1)), 0xFFC9A678, dp(c, 3), dp(c, 2));
            bg = g;
            fg = 0xFF8A5530;
            icon.setBackground(bg);
            icon.setPadding(dp(c, 7), dp(c, 7), dp(c, 7), dp(c, 7));
        } else if (isIcity(c)) {
            // iCity 原版风：淡天蓝圆角小方块 + 天蓝细线图标
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.RECTANGLE);
            g.setCornerRadius(dp(c, 10));
            g.setColor(Glass.attr(c, R.attr.icityPrimaryContainer, 0xFFDDEEFD));
            bg = g;
            fg = Glass.accent(c);
            icon.setBackground(bg);
            icon.setPadding(dp(c, 7), dp(c, 7), dp(c, 7), dp(c, 7));
        } else if (isExpressive(c) || isGlass(c)) {
            // Expressive / 玻璃：主题色容器 + onPrimaryContainer 图标（更柔和的 M3 tonal 风）
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.RECTANGLE);
            g.setCornerRadius(dp(c, isBento(c) ? 12 : 11));
            int fill = Glass.attr(c, R.attr.icityPrimaryContainer,
                    isGlass(c) ? ((Glass.accent(c) & 0x00FFFFFF) | 0x33000000) : 0xFFDCE1FF);
            g.setColor(isGlass(c) ? ((Glass.accent(c) & 0x00FFFFFF) | 0x33000000) : fill);
            if (isGlass(c)) {
                g.setStroke(Math.max(1, dp(c, 1)), 0x66FFFFFF);
            }
            bg = g;
            fg = isGlass(c) ? 0xFFFFFFFF
                    : Glass.attr(c, R.attr.icityOnPrimaryContainer, 0xFFFFFFFF);
            if (isGlass(c)) {
                fg = 0xFFFFFFFF;
            } else if (!hasAttr(c, R.attr.icityOnPrimaryContainer)) {
                fg = 0xFFFFFFFF;
            }
            icon.setBackground(bg);
            icon.setPadding(dp(c, 7), dp(c, 7), dp(c, 7), dp(c, 7));
        } else {
            fg = 0xFFFFFFFF;
        }
        icon.setColorFilter(fg);
    }

    private static boolean hasAttr(Context c, int attr) {
        android.util.TypedValue tv = new android.util.TypedValue();
        return c.getTheme().resolveAttribute(attr, tv, true);
    }

    /** 图标在底栏中的风格化尺寸微调（dp）：默认 23dp，手账/杂志略小显精致。 */
    public static int navIconDp(Context c) {
        if (isEditorial(c)) return 21;
        if (isJournal(c)) return 22;
        return 23;
    }

    private static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }
}