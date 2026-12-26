package com.icity.app;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

/**
 * Material Design 3（v1.13 新主题「Material 3」的工具类）：
 * - 颜色角色走主题 attr（styles.xml 的 AppTheme.M3：primary / primaryContainer / surface 系列 / outline 等）；
 * - 字体层级用 M3 type scale（display / headline / title / body / label）；
 * - 圆角用 M3 shape scale（xs 4 / s 8 / m 12 / l 16 / xl 28 / 胶囊 full）；
 * - Expressive 动效只用于点击（tap）、展开/出现（pop）、加载完成（pop）等反馈，
 *   首页信息流、日记列表、设置页本身不做逐项动画，保持清晰稳定低干扰。
 * 所有方法只在当前主题为 Material 3 时生效，原有两个主题视觉保持不变。
 */
public final class M3 {
    private M3() {
    }

    // ===== M3 字阶 role =====
    public static final int DISPLAY_SMALL = 0;
    public static final int HEADLINE_MEDIUM = 1;
    public static final int HEADLINE_SMALL = 2;
    public static final int TITLE_LARGE = 3;
    public static final int TITLE_MEDIUM = 4;
    public static final int TITLE_SMALL = 5;
    public static final int BODY_LARGE = 6;
    public static final int BODY_MEDIUM = 7;
    public static final int BODY_SMALL = 8;
    public static final int LABEL_LARGE = 9;
    public static final int LABEL_MEDIUM = 10;
    public static final int LABEL_SMALL = 11;

    // ===== M3 形状尺度（dp）=====
    public static final float SHAPE_XS = 4f;
    public static final float SHAPE_S = 8f;
    public static final float SHAPE_M = 12f;
    public static final float SHAPE_L = 16f;
    public static final float SHAPE_XL = 28f;

    public static boolean isM3(Context c) {
        return Glass.isM3(c);
    }

    /** 套用字阶；v0.48 起 5 套 UI 风格都由同一字阶驱动，字体家族按风格切换（Expressive/Bento 粗黑、杂志衬线、手账暖衬线）。 */
    public static void type(Context c, TextView tv, int role) {
        if (c == null || tv == null) return;
        float size;
        boolean medium = false;
        float spacing = 0f;
        switch (role) {
            case DISPLAY_SMALL:
                size = 36f;
                break;
            case HEADLINE_MEDIUM:
                size = 28f;
                medium = true;
                break;
            case HEADLINE_SMALL:
                size = 24f;
                medium = true;
                break;
            case TITLE_LARGE:
                size = 22f;
                medium = true;
                break;
            case TITLE_MEDIUM:
                size = 16f;
                medium = true;
                spacing = 0.01f;
                break;
            case TITLE_SMALL:
                size = 14f;
                medium = true;
                spacing = 0.01f;
                break;
            case BODY_LARGE:
                size = 16f;
                spacing = 0.03f;
                break;
            case BODY_MEDIUM:
                size = 14f;
                spacing = 0.02f;
                break;
            case BODY_SMALL:
                size = 12f;
                spacing = 0.03f;
                break;
            case LABEL_LARGE:
                size = 14f;
                medium = true;
                spacing = 0.01f;
                break;
            case LABEL_MEDIUM:
                size = 12f;
                medium = true;
                spacing = 0.04f;
                break;
            case LABEL_SMALL:
                size = 11f;
                medium = true;
                spacing = 0.04f;
                break;
            default:
                size = 14f;
        }
        tv.setTextSize(size);
        tv.setLetterSpacing(spacing);
        boolean heading = role == DISPLAY_SMALL || role == HEADLINE_MEDIUM || role == HEADLINE_SMALL
                || role == TITLE_LARGE || role == TITLE_MEDIUM || role == TITLE_SMALL;
        tv.setTypeface(UiStyle.typeface(c, heading, medium));
    }

    /** M3 Expressive 弹性插值（结尾轻微回弹）。 */
    public static Interpolator spring() {
        return new OvershootInterpolator(1.35f);
    }

    /** M3 标准强调缓动（emphasized decelerate 近似）。 */
    public static Interpolator emphasized() {
        return new PathInterpolator(0.2f, 0.0f, 0.0f, 1.0f);
    }

    /**
     * 点击反馈（仅 M3）：按下轻缩 0.96，松手弹性回位。不拦截点击，返回 false 交给 View 自身处理。
     */
    public static void tap(final View v) {
        if (v == null || !isM3(v.getContext())) return;
        final boolean reduce = NavTransitions.isReducedMotion(v.getContext());
        if (reduce) return;
        v.setOnTouchListener((view, ev) -> {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                view.animate().cancel();
                view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90)
                        .setInterpolator(emphasized()).start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                view.animate().cancel();
                view.animate().scaleX(1f).scaleY(1f).setDuration(260)
                        .setInterpolator(spring()).start();
            }
            return false;
        });
    }

    /**
     * 展开 / 加载完成等关键状态的 Expressive 反馈（仅 M3）：从 0.9 弹性放大到 1 并淡入。
     * 减弱动态或非 M3 主题下不播放。
     */
    public static void pop(final View v) {
        if (v == null) return;
        if (!isM3(v.getContext()) || NavTransitions.isReducedMotion(v.getContext())) return;
        v.animate().cancel();
        v.setAlpha(0f);
        v.setScaleX(0.9f);
        v.setScaleY(0.9f);
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(320)
                .setInterpolator(spring()).start();
    }

    /** M3 圆角矩形填充（radiusDp >= 900 视为胶囊全圆角）。 */
    public static GradientDrawable shape(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusDp >= 900f ? Glass.dp(c, 999f) : Glass.dp(c, radiusDp));
        return g;
    }
}
