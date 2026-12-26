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

    /** v0.49.11：全 App 统一圆角梯度（小控件 12dp / 卡片 20dp / 面板 28dp / 胶囊圆形全圆角）。 */
    public static final float RADIUS_SMALL_DP = 12f;
    public static final float RADIUS_CARD_DP = 20f;
    public static final float RADIUS_SHEET_DP = 28f;
    public static final float RADIUS_CAPSULE_DP = 999f;

    private Glass() {
    }

    public static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    public static boolean isGxt(Context c) {
        // v0.48：仅 2 号液态玻璃风格叠加「谷歌·推特风」时启用深色底
        return ThemeManager.isGxt(c);
    }

    /** v1.13：当前是否为 Material 3 主题（1 号 Expressive / 4 号 Bento 共用 M3 字阶与反馈）。 */
    public static boolean isM3(Context c) {
        return ThemeManager.isM3(c);
    }

    /** 当前 UI 风格 id（1 号 Expressive / 2 号液态玻璃 / 3 号极简杂志 / 4 号 Bento / 5 号手账治愈）。 */
    public static String style(Context c) {
        return UiStyle.current(c);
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

    /** 页面底：各 UI 风格一套底色（杂志暖纸 / 手账奶油 / Bento 冷白 / Expressive 薰衣草 / 玻璃渐变）。 */
    public static Drawable page(Context c) {
        if (UiStyle.isEditorial(c)) {
            return solid(attr(c, R.attr.icityPageBg, 0xFFFAF7F1));
        }
        if (UiStyle.isJournal(c)) {
            return new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFFFBF4E7, 0xFFFFF9EE, 0xFFF8EEDB});
        }
        if (UiStyle.isBento(c)) {
            return new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFFF1F4FC, 0xFFF7F9FE, 0xFFECF0FA});
        }
        if (UiStyle.isExpressive(c)) {
            return new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFFF6F4FF, 0xFFFBFAFF, 0xFFEDEFFF});
        }
        if (UiStyle.isIcity(c)) {
            // 6 号 iCity 原版：干净的浅灰蓝纯色页面底
            return solid(attr(c, R.attr.icityPageBg, 0xFFF2F4F8));
        }
        if (isM3(c)) {
            return solid(attr(c, R.attr.icityPageBg, 0xFFF9F9FF));
        }
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, isGxt(c)
                ? new int[]{0xFF0B121B, 0xFF121D2A, 0xFF182B3D}
                : new int[]{0xFFF1F6FE, 0xFFF8FBFF, 0xFFE7F0FB});
        return g;
    }

    /** 卡片：各风格专属表面（Expressive 22dp 大圆角 / 杂志 6dp 墨线 / 手账虚线贴纸 / Bento 24dp / 玻璃 24dp 半透明）。 */
    public static Drawable card(Context c) {
        if (UiStyle.isEditorial(c)) {
            return flat(c, RADIUS_CARD_DP,
                    attr(c, R.attr.icityCardBg, 0xFFFFFDF8),
                    attr(c, R.attr.icityCardStroke, 0xFFD8CFBE));
        }
        if (UiStyle.isJournal(c)) {
            return dashed(c, RADIUS_CARD_DP,
                    attr(c, R.attr.icityCardBg, 0xFFFFFDF7),
                    attr(c, R.attr.icityCardStroke, 0xFFE6D5B8), 1.2f, 6f, 4f);
        }
        if (UiStyle.isBento(c)) {
            return flat(c, RADIUS_CARD_DP,
                    attr(c, R.attr.icityCardBg, 0xFFFFFFFF),
                    attr(c, R.attr.icityCardStroke, 0xFFDEE4F0));
        }
        if (UiStyle.isExpressive(c)) {
            return flat(c, RADIUS_CARD_DP,
                    attr(c, R.attr.icityCardBg, 0xFFFFFFFF),
                    attr(c, R.attr.icityCardStroke, 0xFFD9DDEA));
        }
        if (UiStyle.isIcity(c)) {
            // 6 号 iCity 原版：白色实色卡片 + 细灰蓝描边（12dp 小圆角）
            return flat(c, RADIUS_CARD_DP,
                    attr(c, R.attr.icityCardBg, 0xFFFFFFFF),
                    attr(c, R.attr.icityCardStroke, 0xFFE4E8EF));
        }
        if (isM3(c)) {
            return flat(c, RADIUS_CARD_DP,
                    attr(c, R.attr.icityCardBg, 0xFFF3F3FA),
                    attr(c, R.attr.icityOutlineVariant, 0xFFC4C6D0));
        }
        return surface(c, RADIUS_CARD_DP, 0.90f, 0.62f);
    }

    /** 输入框 / 轻量表面：各风格圆角与填充不同；杂志为白底墨线，手账为奶油虚线。 */
    public static Drawable field(Context c) {
        if (UiStyle.isEditorial(c)) {
            return flat(c, RADIUS_SMALL_DP, 0xFFFFFFFF, attr(c, R.attr.icityCardStroke, 0xFFD8CFBE));
        }
        if (UiStyle.isJournal(c)) {
            return dashed(c, RADIUS_SMALL_DP, 0xFFF7EDDB,
                    attr(c, R.attr.icityCardStroke, 0xFFE6D5B8), 1.1f, 5f, 3f);
        }
        if (UiStyle.isBento(c)) {
            return flat(c, RADIUS_SMALL_DP, attr(c, R.attr.icitySurfaceContainerHighest, 0xFFDEE3EF), 0);
        }
        if (UiStyle.isExpressive(c)) {
            return flat(c, RADIUS_SMALL_DP, attr(c, R.attr.icitySurfaceContainerHighest, 0xFFE2E4F0), 0);
        }
        if (UiStyle.isIcity(c)) {
            // 6 号 iCity 原版：浅灰输入框，8dp 圆角无描边
            return flat(c, RADIUS_SMALL_DP, attr(c, R.attr.icitySurfaceContainerHighest, 0xFFECEFF3), 0);
        }
        if (isM3(c)) {
            return flat(c, RADIUS_SMALL_DP, attr(c, R.attr.icitySurfaceContainerHighest, 0xFFE1E2E9), 0);
        }
        return surface(c, RADIUS_SMALL_DP, 0.78f, 0.46f);
    }

    /** 胶囊（标签/次级按钮底）：Expressive / Bento 全圆角 tonal；杂志小圆角；手账虚线贴纸。 */
    public static Drawable pill(Context c) {
        if (UiStyle.isEditorial(c)) {
            return flat(c, RADIUS_SMALL_DP, attr(c, R.attr.icitySecondaryContainer, 0xFFEFE9DC),
                    attr(c, R.attr.icityOutlineVariant, 0xFFDCD4C4));
        }
        if (UiStyle.isJournal(c)) {
            return dashed(c, 999f, 0xFFF3E4CB,
                    attr(c, R.attr.icityCardStroke, 0xFFE6D5B8), 1.1f, 5f, 3f);
        }
        if (UiStyle.isBento(c)) {
            return flat(c, 999f, attr(c, R.attr.icitySecondaryContainer, 0xFFFFF0C7), 0);
        }
        if (UiStyle.isExpressive(c)) {
            return flat(c, 999f, attr(c, R.attr.icitySecondaryContainer, 0xFFE6E9F8), 0);
        }
        if (UiStyle.isIcity(c)) {
            // 6 号 iCity 原版：淡天蓝小标签
            return flat(c, RADIUS_CAPSULE_DP, attr(c, R.attr.icitySecondaryContainer, 0xFFEAF3FD), 0);
        }
        if (isM3(c)) {
            return flat(c, 999f, attr(c, R.attr.icitySecondaryContainer, 0xFFDAE2F9), 0);
        }
        return surface(c, 999f, 0.85f, 0.55f);
    }

    /** 底部弹出的发布/选择面板表面（v0.48：随风格变化）。 */
    public static Drawable sheet(Context c) {
        if (UiStyle.isEditorial(c)) {
            return flat(c, RADIUS_SHEET_DP, 0xFFFFFDF8, 0xFF1B1A17);
        }
        if (UiStyle.isJournal(c)) {
            return dashed(c, RADIUS_SHEET_DP, 0xFFFFFBF1, 0xFFD9C3A0, 1.4f, 7f, 4f);
        }
        if (UiStyle.isBento(c)) {
            return flat(c, RADIUS_SHEET_DP, 0xFFFFFFFF, attr(c, R.attr.icityOutlineVariant, 0xFFDCE2EE));
        }
        if (UiStyle.isExpressive(c)) {
            return flat(c, RADIUS_SHEET_DP, 0xFFFDFCFF, attr(c, R.attr.icityOutlineVariant, 0xFFD9DDEA));
        }
        if (UiStyle.isIcity(c)) {
            // 6 号 iCity 原版：白色面板 + 细边 + 16dp 圆角
            return flat(c, RADIUS_SHEET_DP, 0xFFFFFFFF, attr(c, R.attr.icityOutlineVariant, 0xFFE4E8EF));
        }
        return surface(c, RADIUS_SHEET_DP, 0.92f, 0.78f);
    }

    private static GradientDrawable solid(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        return g;
    }

    /** 实色 / 可选细描边表面（M3、Expressive、Bento、杂志共用）。 */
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

    /** 虚线描边表面（手账风贴纸边）。 */
    private static Drawable dashed(Context c, float radiusDp, int fillColor, int strokeColor,
                                   float strokeDp, float dashDp, float gapDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fillColor);
        g.setCornerRadius(radiusDp >= 900f ? dp(c, 999f) : dp(c, radiusDp));
        g.setStroke(Math.max(1, dp(c, strokeDp)), strokeColor, dp(c, dashDp), dp(c, gapDp));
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

    /** 主按钮：各风格专属（Expressive 胶囊实色 / 杂志墨黑小圆角 / Bento 皇家蓝圆角 / 手账暖棕胶囊 / 玻璃渐变）。 */
    public static Drawable button(Context c) {
        if (UiStyle.isEditorial(c)) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(0xFF1B1A17);
            g.setCornerRadius(dp(c, 4f));
            return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), g, null);
        }
        if (UiStyle.isJournal(c)) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(accent(c));
            g.setCornerRadius(dp(c, 999f));
            g.setStroke(Math.max(1, dp(c, 1f)), 0x33FFFFFF);
            return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), g, null);
        }
        if (UiStyle.isBento(c)) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(accent(c));
            g.setCornerRadius(dp(c, 18f));
            GradientDrawable sheen = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x33FFFFFF, 0x00FFFFFF});
            sheen.setCornerRadius(dp(c, 18f));
            LayerDrawable content = new LayerDrawable(new Drawable[]{g, sheen});
            return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), content, null);
        }
        if (UiStyle.isExpressive(c)) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(accent(c));
            g.setCornerRadius(dp(c, 999f));
            return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), g, null);
        }
        if (UiStyle.isIcity(c)) {
            // iCity 原版：天蓝实色圆角按钮（10dp，扁平无渐变）
            GradientDrawable g = new GradientDrawable();
            g.setColor(accent(c));
            g.setCornerRadius(dp(c, 10f));
            return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), g, null);
        }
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

    /** 次级按钮 / 文字胶囊：各风格 tonal 胶囊 / 墨线 / 虚线贴纸 / 玻璃胶囊。 */
    public static Drawable ghostButton(Context c) {
        if (UiStyle.isEditorial(c)) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(0xFFFFFDF8);
            g.setCornerRadius(dp(c, 4f));
            g.setStroke(Math.max(1, dp(c, 1f)), 0xFF1B1A17);
            return new RippleDrawable(ColorStateList.valueOf(0x22000000), g, null);
        }
        if (UiStyle.isJournal(c)) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(0xFFF7ECDA);
            g.setCornerRadius(dp(c, 999f));
            g.setStroke(Math.max(1, dp(c, 1.1f)), 0xFFD9C3A0, dp(c, 5f), dp(c, 3f));
            return new RippleDrawable(ColorStateList.valueOf(0x22000000), g, null);
        }
        if (UiStyle.isBento(c)) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(attr(c, R.attr.icitySecondaryContainer, 0xFFFFF0C7));
            g.setCornerRadius(dp(c, 999f));
            return new RippleDrawable(ColorStateList.valueOf((accent(c) & 0x00FFFFFF) | 0x33000000), g, null);
        }
        if (UiStyle.isExpressive(c)) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(attr(c, R.attr.icitySecondaryContainer, 0xFFE6E9F8));
            g.setCornerRadius(dp(c, 999f));
            return new RippleDrawable(ColorStateList.valueOf((accent(c) & 0x00FFFFFF) | 0x33000000), g, null);
        }
        if (UiStyle.isIcity(c)) {
            // iCity 原版：淡蓝底无描边次级按钮
            GradientDrawable g = new GradientDrawable();
            g.setColor(attr(c, R.attr.icitySecondaryContainer, 0xFFEAF3FD));
            g.setCornerRadius(dp(c, 10f));
            return new RippleDrawable(ColorStateList.valueOf((accent(c) & 0x00FFFFFF) | 0x33000000), g, null);
        }
        if (isM3(c)) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(attr(c, R.attr.icitySecondaryContainer, 0xFFDAE2F9));
            g.setCornerRadius(dp(c, 20f));
            return new RippleDrawable(ColorStateList.valueOf((accent(c) & 0x00FFFFFF) | 0x33000000), g, null);
        }
        Drawable base = pill(c);
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), base, null);
    }

    /** v0.49.11：跟随当前主题色的深色实心主按钮（发布），白字，全圆角胶囊。 */
    public static Drawable solidButton(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(deepAccent(c));
        g.setCornerRadius(dp(c, RADIUS_CAPSULE_DP));
        return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), g, null);
    }

    /** v0.49.11：线框按钮（添加照片）——透明或极浅底 + 浅棕细描边 + 全圆角胶囊。 */
    public static Drawable outlineButton(Context c) {
        int accent = accent(c);
        int line = mix(attr(c, R.attr.icityCardStroke, 0xFFD9C3A0), 0xFFB79A73, 0.55f);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x0FA47C4F);
        g.setCornerRadius(dp(c, RADIUS_CAPSULE_DP));
        g.setStroke(Math.max(1, dp(c, 1f)), (line & 0x00FFFFFF) | 0x99000000);
        return new RippleDrawable(ColorStateList.valueOf((accent & 0x00FFFFFF) | 0x22000000), g, null);
    }

    /** v0.49.11：主题强调色压深一档，保证白字对比度。 */
    public static int deepAccent(Context c) {
        int a = accent(c);
        int lum = (Color.red(a) * 299 + Color.green(a) * 587 + Color.blue(a) * 114) / 1000;
        return mix(a, 0xFF000000, lum > 170 ? 0.30f : (lum > 130 ? 0.20f : 0.10f));
    }

    /** v0.49.11：展开面板极克制的底部阴影色（随主题强调色微调）。 */
    public static int softShadowColor(Context c) {
        return (deepAccent(c) & 0x00FFFFFF) | 0x1F000000;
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
