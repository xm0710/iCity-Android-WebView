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
 * v0.48 UI 风格皮肤系统：1~5 号风格共用同一套动作接口，只换外观（配色 / 形状 / 字体 / 图标容器 / 底栏材质）。
 * - expressive：1 号 Material 3 Expressive（默认，beta 首发）
 * - glass：2 号 液态玻璃
 * - editorial：3 号 极简杂志
 * - bento：4 号 Bento Grid 便当盒
 * - journal：5 号 手账治愈
 * 旧「主题（原生 / 推特 / M3）」仍保留兼容：切到风格时同步底层主题偏好，切旧主题时反推风格（native/gxt → 液态玻璃，m3 → Expressive）。
 */
public final class UiStyle {
    private UiStyle() {
    }

    public static final String KEY = "icity_ui_style";
    public static final String EXPRESSIVE = "expressive";
    public static final String GLASS = "glass";
    public static final String EDITORIAL = "editorial";
    public static final String BENTO = "bento";
    public static final String JOURNAL = "journal";
    /** 6 号（替代旧「原生浏览器风」）：iCity 原版应用风 —— 浅灰蓝底、白卡片、细分割线、清爽天蓝强调。 */
    public static final String ICITY = "icity";
    public static final String DEFAULT = EXPRESSIVE;

    public static final String[] IDS = {EXPRESSIVE, GLASS, EDITORIAL, BENTO, JOURNAL, ICITY};
    public static final String[] LABELS = {
            "1号 · Expressive", "2号 · 液态玻璃", "3号 · 极简杂志", "4号 · Bento 便当盒", "5号 · 手账治愈",
            "iCity 原版风"
    };
    public static final String[] SHORT = {
            "1号 Expressive", "2号 液态玻璃", "3号 极简杂志", "4号 Bento", "5号 手账治愈",
            "iCity 原版"
    };
    public static final String[] DESCS = {
            "Material 3 Expressive：活力配色、大圆角、弹性反馈与圆角双色图标",
            "Liquid Glass：半透明玻璃表面、折射高光与模糊底栏",
            "极简杂志：暖纸底色、衬线标题、细线描边与黑白墨色",
            "Bento Grid：彩色便当盒卡片、粗字重与圆角图块",
            "手账治愈：奶油纸张、暖棕强调色、虚线贴纸卡片与手绘感图标",
            "iCity 原版风：还原 iCity 应用原本的浅灰蓝底、白色卡片、细分隔线与天蓝强调色"
    };

    public static String normalize(String id) {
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

    /** 是否使用液态玻璃底栏（采样后方内容 + 模糊）；3/4/5 号改用各自的实体/虚线材质，不再采样。 */
    public static boolean usesGlassNav(Context c) {
        if (!BottomNavBar.STYLE_GLASS.equals(BottomNavBar.styleOf(c))) return false;
        return isExpressive(c) || isGlass(c);
    }

    /** 当前风格下是否浅色页面（决定状态栏图标明暗）。 */
    public static boolean isLight(Context c) {
        return !Glass.isGxt(c);
    }

    /** 页面底色（纯色，用于状态栏 / 根背景）。 */
    public static int pageColor(Context c) {
        int fallback = 0xFFF9FAFF;
        if (isEditorial(c)) fallback = 0xFFFAF7F1;
        else if (isJournal(c)) fallback = 0xFFFBF4E7;
        else if (isBento(c)) fallback = 0xFFF4F6FB;
        else if (isIcity(c)) fallback = 0xFFF2F4F8;
        else if (isGlass(c)) {
            if (Glass.isGxt(c)) fallback = 0xFF0B121B;
            else if (Glass.isM3(c)) fallback = 0xFFF9F9FF;
            else fallback = 0xFFF1F6FE;
        }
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

    /** M3.type 使用的字体家族：杂志风用衬线做标题，手账风标题用衬线、正文保持无衬线，Bento 用粗黑体。 */
    public static Typeface typeface(Context c, boolean heading, boolean medium) {
        if (isEditorial(c)) {
            if (heading) return Typeface.create("serif", medium ? Typeface.BOLD : Typeface.NORMAL);
            return Typeface.create("sans-serif", Typeface.NORMAL);
        }
        if (isJournal(c)) {
            if (heading) return Typeface.create("serif", Typeface.BOLD);
            return Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL);
        }
        if (isBento(c)) {
            if (heading) return Typeface.create("sans-serif-black", Typeface.NORMAL);
            return Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL);
        }
        if (isExpressive(c)) {
            // Material 3 Expressive：大标题用粗黑字重强调层级，正文/标签用中等字重
            if (heading) return Typeface.create("sans-serif-black", Typeface.NORMAL);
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