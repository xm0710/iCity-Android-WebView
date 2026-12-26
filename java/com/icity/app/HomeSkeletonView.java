package com.icity.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * v0.49.9：首页加载骨架屏（原生覆盖层，先于网页内容出现，数据就绪后由 MainActivity 淡出）。
 *
 * 结构按 400dp 宽首页数值同构：
 * - 顶部「说点什么」输入框占位：左右 10dp，高 52dp，圆角 16dp；
 * - 中部「日记 / 朋友 / 通知」三段标签占位：高 42dp，三段等宽；
 * - 核心 3x3 图片流占位：正方格，格间距 6dp（约 122.7dp 边长）。
 * 占位颜色 #F0F0F0（深色主题自适应），叠加 1100ms 循环的柔和流光扫过。
 */
public final class HomeSkeletonView extends View {

    private static final int COLOR_LIGHT = 0xFFF0F0F0;
    private static final int COLOR_DARK = 0xFF2C3038;

    private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shimmerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final RectF rect = new RectF();
    private final float d;
    private final boolean dark;
    private float progress = 0f;
    private ValueAnimator shimmerAnim;

    public HomeSkeletonView(Context context) {
        super(context);
        d = context.getResources().getDisplayMetrics().density;
        dark = Glass.isGxt(context);
        basePaint.setStyle(Paint.Style.FILL);
        basePaint.setColor(dark ? COLOR_DARK : COLOR_LIGHT);
        shimmerPaint.setStyle(Paint.Style.FILL);
        setBackgroundColor(UiStyle.pageColor(context));
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        setClickable(false);
        setFocusable(false);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateShimmer();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (shimmerAnim != null) {
            shimmerAnim.cancel();
            shimmerAnim = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) updateShimmer();
        else if (shimmerAnim != null) {
            shimmerAnim.cancel();
            shimmerAnim = null;
        }
    }

    private void updateShimmer() {
        boolean shouldRun = isAttachedToWindow() && getVisibility() == VISIBLE
                && !NavTransitions.isReducedMotion(getContext());
        if (!shouldRun) {
            if (shimmerAnim != null) {
                shimmerAnim.cancel();
                shimmerAnim = null;
            }
            progress = 0.42f;
            invalidate();
            return;
        }
        if (shimmerAnim != null && shimmerAnim.isRunning()) return;
        shimmerAnim = ValueAnimator.ofFloat(0f, 1f);
        shimmerAnim.setDuration(1100L);
        shimmerAnim.setRepeatCount(ValueAnimator.INFINITE);
        shimmerAnim.setRepeatMode(ValueAnimator.RESTART);
        shimmerAnim.setInterpolator(new LinearInterpolator());
        shimmerAnim.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        shimmerAnim.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float margin = 10f * d;
        float top = 12f * d;
        float contentW = Math.max(0f, w - margin * 2f);
        float gap = 8f * d;

        // 1) 顶部“说点什么”输入框：380dp x 52dp @ 400dp 宽屏
        float composerH = 52f * d;
        drawBlock(canvas, margin, top, contentW, composerH, 16f * d);

        // 2) 中部“日记 / 朋友 / 通知”三段标签：380dp x 42dp，三等分，间隔 8dp
        float tabsTop = top + composerH + 12f * d;
        float tabsH = 42f * d;
        float tabW = Math.max(0f, (contentW - gap * 2f) / 3f);
        for (int i = 0; i < 3; i++) {
            drawBlock(canvas, margin + i * (tabW + gap), tabsTop, tabW, tabsH, 12f * d);
        }

        // 3) 核心图片流：3x3 正方格，间距 6dp，对应网页三列方图布局
        float gridTop = tabsTop + tabsH + 14f * d;
        float gridGap = 6f * d;
        float cell = Math.max(0f, (contentW - gridGap * 2f) / 3f);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                drawBlock(canvas, margin + col * (cell + gridGap),
                        gridTop + row * (cell + gridGap), cell, cell, 14f * d);
            }
        }
    }

    /** 先用 #F0F0F0 画占位块，再裁切到圆角块内叠加一条从左向右扫过的柔和高光。 */
    private void drawBlock(Canvas canvas, float left, float top, float width, float height, float radius) {
        if (width <= 0f || height <= 0f) return;
        rect.set(left, top, left + width, top + height);
        canvas.drawRoundRect(rect, radius, radius, basePaint);

        int w = getWidth();
        float band = 132f * d;
        float sweep = -band + progress * (w + band * 2f);
        int alpha = dark ? 0x2E : 0x70;
        shimmerPaint.setShader(new LinearGradient(
                sweep - band * 0.5f, 0f, sweep + band * 0.5f, 0f,
                new int[]{0x00FFFFFF, (alpha << 24) | 0x00FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        clipPath.reset();
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clipPath);
        canvas.drawRect(rect, shimmerPaint);
        canvas.restore();
    }
}