package com.icity.app;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * v0.48 新图标体系（ic_v2_* 圆角双色矢量图标）的应用工具：
 * - 统一给 ImageView / TextView compound drawable 上色、定尺寸，替换旧版文字符号（‹ › ★ ✕ ＋ ← → ▶ 等）；
 * - 仅替换 App 自身界面图标；icity 启动图标（mipmap/ic_launcher）与 icity.ly 网页内原图标保持不动。
 */
public final class AppIcons {
    private AppIcons() {
    }

    /** ImageView 设置矢量图标并按 tint 上色，可选内边距（dp）。 */
    public static void set(ImageView iv, int resId, int tintColor, int paddingDp) {
        if (iv == null) return;
        iv.setImageResource(resId);
        iv.setColorFilter(tintColor);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (paddingDp > 0) {
            int p = Glass.dp(iv.getContext(), paddingDp);
            iv.setPadding(p, p, p, p);
        }
    }

    /** ImageView 设置矢量图标并按 tint 上色（不设内边距）。 */
    public static void set(ImageView iv, int resId, int tintColor) {
        set(iv, resId, tintColor, 0);
    }

    /** TextView 左侧带图标：图标尺寸取矢量固有 24dp，可指定颜色与间距（px）。 */
    public static void setStartIcon(TextView tv, int resId, int tintColor, int paddingPx) {
        if (tv == null) return;
        Drawable d = tv.getContext().getResources().getDrawable(resId);
        if (d != null) {
            d = d.mutate();
            d.setTint(tintColor);
            d.setBounds(0, 0, d.getIntrinsicWidth(), d.getIntrinsicHeight());
        }
        tv.setCompoundDrawables(d, null, null, null);
        tv.setCompoundDrawablePadding(paddingPx);
    }

    /**
     * 纯图标按钮（沿用原 TextView 控件，保持点击/旋转/尺寸逻辑不变）：
     * 清空文字，把矢量图标等比缩到 sizeDp 居中绘制。
     */
    public static void setIconOnly(TextView tv, int resId, int tintColor, int sizeDp) {
        if (tv == null) return;
        Context c = tv.getContext();
        Drawable d = c.getResources().getDrawable(resId);
        int px = Glass.dp(c, sizeDp);
        if (d != null) {
            d = d.mutate();
            d.setTint(tintColor);
            d.setBounds(0, 0, px, px);
        }
        tv.setText("");
        tv.setGravity(Gravity.CENTER);
        tv.setIncludeFontPadding(false);
        tv.setCompoundDrawables(d, null, null, null);
        tv.setCompoundDrawablePadding(0);
    }

    /** TextView 右侧带图标（如「更改 ›」的箭头换为圆角矢量箭头）。 */
    public static void setEndIcon(TextView tv, int resId, int tintColor, int paddingPx) {
        if (tv == null) return;
        Drawable d = tv.getContext().getResources().getDrawable(resId);
        if (d != null) {
            d = d.mutate();
            d.setTint(tintColor);
            d.setBounds(0, 0, d.getIntrinsicWidth(), d.getIntrinsicHeight());
        }
        tv.setCompoundDrawables(null, null, d, null);
        tv.setCompoundDrawablePadding(paddingPx);
    }

    /** 清掉 TextView 的 compound 图标。 */
    public static void clearIcons(TextView tv) {
        if (tv == null) return;
        tv.setCompoundDrawables(null, null, null, null);
        tv.setCompoundDrawablePadding(0);
    }

    /** 只保留文本并重新设置起始图标（颜色变化时刷新用）。 */
    public static void refreshStartIcon(TextView tv, int resId, int tintColor, int paddingPx) {
        if (tv == null) return;
        setStartIcon(tv, resId, tintColor, paddingPx);
    }
}