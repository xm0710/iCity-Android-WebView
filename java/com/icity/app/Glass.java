package com.icity.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

/**
 * 界面材质工具：
 * - 原生浏览器风 = 浅色液态玻璃；
 * - 谷歌·推特风 = 深色蓝玻璃；
 * - Material 3（v1.13）= M3 颜色角色：实色 tonal 表面（surface / surfaceContainerLow / primary /
 *   secondaryContainer 等）、M3 圆角尺度（卡片 16dp、输入 12dp、胶囊全圆角）、无玻璃高光叠层，
 *   干净柔和、低干扰。
 * 页面底层用 {@link #page(Context)} 托底，卡片用 {@link #card(Context)}。
 */
public final class Glass {

    private Glass() {
    }

    public static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    public static boolean isGxt(Context c) {
        SharedPreferences sp = c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        return WidgetProvider.THEME_GXT.equals(
                sp.getString(WidgetProvider.KEY_THEME, WidgetProvider.THEME_NATIVE));
    }

    /** v1.13：当前是否为 Material 3 主题。 */
    public static boolean isM3(Context c) {
        SharedPreferences sp = c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        return WidgetProvider.THEME_M3.equals(
                sp.getString(WidgetProvider.KEY_THEME, WidgetProvider.THEME_NATIVE));
    }

    /** 解析主题语义色（?attr/icity*）；v1.16 自定义颜色时优先返回动态推导的强调色组。 */
    public static int attr(Context c, int attrRes, int fallback) {
        int custom = ThemeManager.customAttr(c, attrRes);
        if (custom != 0) return custom;
        return themeAttr(c, attrRes, fallback);
    }

    private static int themeAttr(Context c, int attrRes, int fallback) {
        TypedValue tv = new TypedValue();
        if (c.getTheme().resolveAttribute(attrRes, tv, true)) return tv.data;
        return fallback;
    }

    /**
     * v1.16：XML 里直接写 ?attr/icityAccent 的少数文字 / 图标底 / 进度条无法走 Glass.attr，
     * 自定义颜色时在 inflate 后遍历一次，把旧主题强调色替换为动态推导色（其余颜色不动）。
     */
    public static void tintAccentTree(Context c, View root) {
        if (root == null || !ThemeManager.isCustomColor(c)) return;
        int baseAccent = themeAttr(c, R.attr.icityAccent, 0);
        int baseIconBg = themeAttr(c, R.attr.icityIconBg, 0);
        tintAccentView(c, root, baseAccent, baseIconBg, accent(c));
    }

    private static void tintAccentView(Context c, View v, int baseAccent, int baseIconBg, int accent) {
        if (v == null) return;
        if (v instanceof TextView && baseAccent != 0
                && ((TextView) v).getCurrentTextColor() == baseAccent) {
            ((TextView) v).setTextColor(accent);
        }
        if (v instanceof ProgressBar) {
            ((ProgressBar) v).setIndeterminateTintList(ColorStateList.valueOf(accent));
        }
        if (baseIconBg != 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Drawable bg = v.getBackground();
            if (bg instanceof GradientDrawable) {
                ColorStateList fill = ((GradientDrawable) bg).getColor();
                if (fill != null && fill.getDefaultColor() == baseIconBg) {
                    GradientDrawable g = new GradientDrawable();
                    g.setShape(GradientDrawable.RECTANGLE);
                    g.setColor(accent);
                    g.setCornerRadius(dp(c, 12f));
                    v.setBackground(g);
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                tintAccentView(c, g.getChildAt(i), baseAccent, baseIconBg, accent);
            }
        }
    }

    public static int accent(Context c) {
        return attr(c, R.attr.icityAccent, isM3(c) ? 0xFF415F91 : (isGxt(c) ? 0xFF1D9BF0 : 0xFF1976D2));
    }

    public static int textPrimary(Context c) {
        return attr(c, R.attr.icityTextPrimary, isM3(c) ? 0xFF191C20 : (isGxt(c) ? 0xFFE7E9EA : 0xFF1F1F1F));
    }

    public static int textSecondary(Context c) {
        return attr(c, R.attr.icityTextSecondary, isM3(c) ? 0xFF44474E : (isGxt(c) ? 0xFF8B98A5 : 0xFF5F6368));
    }

    public static int textHint(Context c) {
        return attr(c, R.attr.icityTextHint, isM3(c) ? 0xFF74777F : (isGxt(c) ? 0xFF6E7B88 : 0xFF9AA0A6));
    }

    /** 页面底：M3 = 纯色 surface；玻璃主题 = 柔和冷色渐变。 */
    public static Drawable page(Context c) {
        if (isM3(c)) {
            return solid(attr(c, R.attr.icityPageBg, 0xFFF9F9FF));
        }
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, isGxt(c)
                ? new int[]{0xFF0B121B, 0xFF121D2A, 0xFF182B3D}
                : new int[]{0xFFF1F6FE, 0xFFF8FBFF, 0xFFE7F0FB});
        return g;
    }

    /** 卡片：M3 = surfaceContainerLow 实色 + outlineVariant 细边、16dp 圆角；玻璃 = 24dp 半透明渐变。 */
    public static Drawable card(Context c) {
        if (isM3(c)) {
            return flat(c, 16f,
                    attr(c, R.attr.icityCardBg, 0xFFF3F3FA),
                    attr(c, R.attr.icityOutlineVariant, 0xFFC4C6D0));
        }
        return surface(c, 24f, 0.90f, 0.62f);
    }

    /** 输入框 / 轻量表面：M3 = surfaceContainerHighest 填充、12dp 圆角；玻璃 = 18dp 半透明。 */
    public static Drawable field(Context c) {
        if (isM3(c)) {
            return flat(c, 12f, attr(c, R.attr.icitySurfaceContainerHighest, 0xFFE1E2E9), 0);
        }
        return surface(c, 18f, 0.78f, 0.46f);
    }

    /** 胶囊（标签/次级按钮底）：M3 = secondaryContainer 全圆角；玻璃 = 全圆角半透明。 */
    public static Drawable pill(Context c) {
        if (isM3(c)) {
            return flat(c, 999f, attr(c, R.attr.icitySecondaryContainer, 0xFFDAE2F9), 0);
        }
        return surface(c, 999f, 0.85f, 0.55f);
    }

    private static GradientDrawable solid(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        return g;
    }

    /** M3 实色表面：solid + 可选 1dp 描边。 */
    private static Drawable flat(Context c, float radiusDp, int fillColor, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fillColor);
        g.setCornerRadius(radiusDp >= 900f ? dp(c, 999f) : dp(c, radiusDp));
        if (strokeColor != 0) {
            g.setStroke(Math.max(1, dp(c, 1f)), strokeColor);
        }
        return g;
    }

    private static Drawable surface(Context c, float radiusDp, float topAlpha, float bottomAlpha) {
        boolean gxt = isGxt(c);
        float r = dp(c, radiusDp);
        int top, mid, bottom, rim;
        if (gxt) {
            top = argb(topAlpha, 0x2E4256);
            mid = argb((topAlpha + bottomAlpha) / 2f, 0x1E2C3C);
            bottom = argb(bottomAlpha, 0x16222E);
            rim = 0x33FFFFFF;
        } else {
            top = argb(topAlpha, 0xFFFFFF);
            mid = argb((topAlpha + bottomAlpha) / 2f, 0xFFFFFF);
            bottom = argb(bottomAlpha, 0xF3F8FF);
            rim = 0x99FFFFFF;
        }
        GradientDrawable fill = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{top, mid, bottom});
        fill.setCornerRadius(r);

        // 外层细描边（亮边）：玻璃边缘的反光
        GradientDrawable border = new GradientDrawable();
        border.setShape(GradientDrawable.RECTANGLE);
        border.setCornerRadius(r);
        border.setColor(Color.TRANSPARENT);
        border.setStroke(Math.max(1, dp(c, 1f)), rim);

        // 底部极淡的暗边，给浅色玻璃一点厚度
        GradientDrawable shade = new GradientDrawable();
        shade.setShape(GradientDrawable.RECTANGLE);
        shade.setCornerRadius(r);
        shade.setColor(Color.TRANSPARENT);
        shade.setStroke(Math.max(1, dp(c, 1f)), gxt ? 0x22000000 : 0x14708BB8);

        LayerDrawable ld = new LayerDrawable(new Drawable[]{shade, fill, border});
        ld.setLayerInset(1, dp(c, 1), dp(c, 1), dp(c, 1), dp(c, 1));
        ld.setLayerInset(2, 0, 0, 0, 0);
        return ld;
    }

    /** 主按钮：M3 = filled button（primary 实色、全圆角 20dp、onPrimary 涟漪）；玻璃 = 强调色渐变 + 高光。 */
    public static Drawable button(Context c) {
        if (isM3(c)) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(attr(c, R.attr.icityAccent, 0xFF415F91));
            g.setCornerRadius(dp(c, 20f));
            return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), g, null);
        }
        // v1.15：玻璃态主按钮渐变跟随当前强调色（主题颜色方案），不再写死蓝色
        int base = accent(c);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{mix(base, 0xFFFFFFFF, 0.22f), base, mix(base, 0xFF000000, 0.14f)});
        g.setCornerRadius(dp(c, 26f));
        GradientDrawable sheen = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x55FFFFFF, 0x00FFFFFF});
        sheen.setCornerRadius(dp(c, 26f));
        LayerDrawable content = new LayerDrawable(new Drawable[]{g, sheen});
        return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), content, null);
    }

    /** 次级按钮 / 文字胶囊：M3 = tonal button（secondaryContainer 底、全圆角）；玻璃 = 玻璃胶囊 + ripple。 */
    public static Drawable ghostButton(Context c) {
        if (isM3(c)) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(attr(c, R.attr.icitySecondaryContainer, 0xFFDAE2F9));
            g.setCornerRadius(dp(c, 20f));
            return new RippleDrawable(ColorStateList.valueOf((accent(c) & 0x00FFFFFF) | 0x33000000), g, null);
        }
        Drawable base = pill(c);
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), base, null);
    }

    /** 两色线性混合（weight 为 toward 占比 0..1）。 */
    static int mix(int from, int toward, float weight) {
        float w = Math.max(0f, Math.min(1f, weight));
        int r = Math.round(Color.red(from) + (Color.red(toward) - Color.red(from)) * w);
        int g = Math.round(Color.green(from) + (Color.green(toward) - Color.green(from)) * w);
        int b = Math.round(Color.blue(from) + (Color.blue(toward) - Color.blue(from)) * w);
        return Color.argb(255, r, g, b);
    }

    /** 头像用环形细边（圆形 Outline 用）。 */
    public static Drawable avatarRing(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0x00000000);
        g.setStroke(dp(c, isM3(c) ? 2f : 2.5f), accent(c));
        return g;
    }

    private static int argb(float alpha, int rgb) {
        int a = Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f);
        return Color.argb(a, Color.red(rgb), Color.green(rgb), Color.blue(rgb));
    }
}
