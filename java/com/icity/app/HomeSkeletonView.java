package com.icity.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * v0.49.10：首页加载骨架屏（原生覆盖层，先于网页内容出现，数据就绪后由 MainActivity 淡出）。
 *
 * 造型跟随当前 UI 风格（重点适配 5 号手账治愈）：
 * - 页面底直接使用 {@link Glass#page(Context)}（手账奶油渐变 + 点阵纹理）；
 * - 顶部「说点什么」虚线贴纸白卡：头像圆 + 单行文字占位；
 * - 中部「日记 / 朋友 / 通知」虚线卡：首项杏色选中胶囊 + 三段短条；
 * - 内容流虚线白卡：头像 / 昵称行 + 右缩进的 3x3 圆角方图网格 + 底部互动条，第二张卡片露出顶部。
 * 占位块优先使用主题暖灰（未知风格回落 #F0F0F0），叠加 1100ms 循环的柔和流光扫过。
 */
public final class HomeSkeletonView extends View {

    private static final int COLOR_LIGHT = 0xFFF0F0F0;
    private static final int COLOR_DARK = 0xFF2C3038;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shimmerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final float d;
    private final boolean dark;
    private final boolean journal;
    private final boolean dashed;
    private final int cardFill;
    private final int cardStroke;
    private final int phFill;
    private final int phPill;
    private final int pillFill;
    private final int dotColor;
    private final float cardStrokeDp;
    private final DashPathEffect dashEffect;
    private float progress = 0f;
    private ValueAnimator shimmerAnim;

    public HomeSkeletonView(Context context) {
        super(context);
        d = context.getResources().getDisplayMetrics().density;
        dark = Glass.isGxt(context);
        journal = UiStyle.isJournal(context);
        if (dark) {
            cardFill = 0xFF1E242E;
            cardStroke = 0xFF344153;
            phFill = COLOR_DARK;
            phPill = 0xFF3A4658;
            pillFill = 0xFF33435A;
            dotColor = 0;
            cardStrokeDp = 1f;
        } else if (journal) {
            // 5 号手账治愈：对应截图里的奶油点阵纸、白卡、暖棕虚线贴纸边与杏色选中胶囊
            cardFill = 0xFFFFFDF8;
            cardStroke = 0xFFE2CFB3;
            phFill = 0xFFF0E5D3;
            phPill = 0xFFE3D1B5;
            pillFill = 0xFFF5E3C8;
            dotColor = 0xFFEBD9BD;
            cardStrokeDp = 1.5f;
        } else if (UiStyle.isEditorial(context)) {
            cardFill = 0xFFFFFDF8;
            cardStroke = 0xFFD8CFBE;
            phFill = 0xFFEDE7DC;
            phPill = 0xFFE4DAC9;
            pillFill = 0xFFEFE9DC;
            dotColor = 0;
            cardStrokeDp = 1f;
        } else if (UiStyle.isBento(context)) {
            cardFill = 0xFFFFFFFF;
            cardStroke = 0xFFDEE4F0;
            phFill = 0xFFE9EDF5;
            phPill = 0xFFDCE3F1;
            pillFill = 0xFFFFF0C7;
            dotColor = 0;
            cardStrokeDp = 1f;
        } else if (UiStyle.isExpressive(context)) {
            cardFill = 0xFFFFFFFF;
            cardStroke = 0xFFD9DDEA;
            phFill = 0xFFE7E9F4;
            phPill = 0xFFD9DDF0;
            pillFill = 0xFFE6E9F8;
            dotColor = 0;
            cardStrokeDp = 1f;
        } else if (UiStyle.isIcity(context)) {
            cardFill = 0xFFFFFFFF;
            cardStroke = 0xFFE4E8EF;
            phFill = 0xFFEDF0F5;
            phPill = 0xFFDEE5EF;
            pillFill = 0xFFEAF3FD;
            dotColor = 0;
            cardStrokeDp = 1f;
        } else {
            cardFill = 0xFFFFFFFF;
            cardStroke = 0xFFD8E4F5;
            phFill = COLOR_LIGHT;
            phPill = 0xFFE3E8F0;
            pillFill = 0xFFDCE9FB;
            dotColor = 0;
            cardStrokeDp = 1f;
        }
        dashed = journal && !dark;
        dashEffect = dashed ? new DashPathEffect(new float[]{6f * d, 4f * d}, 0f) : null;
        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        shimmerPaint.setStyle(Paint.Style.FILL);
        dotPaint.setStyle(Paint.Style.FILL);
        setBackground(Glass.page(context));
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

        if (dotColor != 0) drawPageDots(canvas, w, h);
        prepareShimmer(w);

        float margin = 12f * d;
        float top = 10f * d;
        float contentW = Math.max(0f, w - margin * 2f);

        // 1) 顶部“说点什么”卡片：虚线贴纸白卡 + 头像圆 + 单行占位条
        float composerH = 56f * d;
        drawCard(canvas, margin, top, margin + contentW, top + composerH, 20f * d, cardFill, cardStroke);
        float avatarR = 16f * d;
        drawCircle(canvas, margin + 26f * d, top + composerH / 2f, avatarR, phFill);
        float barH = 14f * d;
        float barW = Math.min(132f * d, contentW * 0.40f);
        drawBlock(canvas, margin + 52f * d, top + (composerH - barH) / 2f, barW, barH, barH / 2f, phFill);

        // 2) 中部“日记 / 朋友 / 通知”卡片：首项为选中胶囊，三段各一条短占位
        float tabsTop = top + composerH + 12f * d;
        float tabsH = 52f * d;
        drawCard(canvas, margin, tabsTop, margin + contentW, tabsTop + tabsH, 18f * d, cardFill, cardStroke);
        float inset = 4f * d;
        float slotW = Math.max(0f, (contentW - inset * 2f) / 3f);
        float pillH = tabsH - inset * 2f;
        drawCard(canvas, margin + inset, tabsTop + inset, margin + inset + slotW,
                tabsTop + inset + pillH, pillH / 2f, pillFill, cardStroke);
        float tabBarH = 12f * d;
        for (int i = 0; i < 3; i++) {
            float tabBarW = (i == 0 ? 30f : 34f) * d;
            float cx = margin + inset + slotW * (i + 0.5f);
            drawBlock(canvas, cx - tabBarW / 2f, tabsTop + (tabsH - tabBarH) / 2f,
                    tabBarW, tabBarH, tabBarH / 2f, i == 0 ? phPill : phFill);
        }

        // 3) 内容流卡片：头像/昵称 + 右缩进 3x3 正方图块 + 底部互动条；露出第二张卡片顶部
        float feedTop = tabsTop + tabsH + 12f * d;
        int cards = 0;
        while (cards < 3 && feedTop < h - 24f * d) {
            feedTop = drawFeedCard(canvas, margin, feedTop, contentW) + 12f * d;
            cards++;
        }
    }

    private void drawPageDots(Canvas canvas, int w, int h) {
        dotPaint.setColor(dotColor);
        float step = 16f * d;
        float r = 0.8f * d;
        for (float y = step / 2f; y < h; y += step) {
            for (float x = step / 2f; x < w; x += step) {
                canvas.drawCircle(x, y, r, dotPaint);
            }
        }
    }

    private void prepareShimmer(int w) {
        float band = 120f * d;
        float sweep = -band + progress * (w + band * 2f);
        int alpha = dark ? 0x26 : 0x66;
        shimmerPaint.setShader(new LinearGradient(
                sweep - band * 0.5f, 0f, sweep + band * 0.5f, 0f,
                new int[]{0x00FFFFFF, (alpha << 24) | 0x00FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
    }

    private float drawFeedCard(Canvas canvas, float left, float top, float cardW) {
        float pad = 16f * d;
        float avatarR = 16f * d;
        float headerH = 32f * d;
        float avatarCol = 42f * d;
        float gridLeft = left + pad + avatarCol;
        float gridRight = left + cardW - pad;
        float gridW = Math.max(0f, gridRight - gridLeft);
        float gap = 8f * d;
        float cell = Math.max(0f, (gridW - gap * 2f) / 3f);
        float gridH = cell * 3f + gap * 2f;
        float footerH = 18f * d;
        float cardH = pad + headerH + 12f * d + gridH + 12f * d + footerH + pad;

        drawCard(canvas, left, top, left + cardW, top + cardH, 20f * d, cardFill, cardStroke);
        drawCircle(canvas, left + pad + avatarR, top + pad + avatarR, avatarR, phFill);
        float nameW = Math.min(92f * d, gridW * 0.40f);
        drawBlock(canvas, gridLeft, top + pad + 3f * d, nameW, 13f * d, 6.5f * d, phFill);
        float handleW = Math.min(60f * d, Math.max(0f, gridW - nameW - 10f * d));
        if (handleW > 10f * d) {
            drawBlock(canvas, gridLeft + nameW + 8f * d, top + pad + 5f * d,
                    handleW, 10f * d, 5f * d, phFill);
        }

        float gridTop = top + pad + headerH + 12f * d;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                drawBlock(canvas, gridLeft + col * (cell + gap),
                        gridTop + row * (cell + gap), cell, cell, 14f * d, phFill);
            }
        }

        float footH = 12f * d;
        float footY = gridTop + gridH + 12f * d + (footerH - footH) / 2f;
        float footW = Math.min(46f * d, cell * 0.55f);
        for (int c = 0; c < 3; c++) {
            drawBlock(canvas, gridLeft + c * (cell + gap), footY, footW, footH, footH / 2f, phFill);
        }
        return top + cardH;
    }

    private void drawCard(Canvas canvas, float left, float top, float right, float bottom,
                          float radius, int fillColor, int strokeColor) {
        if (right <= left || bottom <= top) return;
        rect.set(left, top, right, bottom);
        fillPaint.setColor(fillColor);
        canvas.drawRoundRect(rect, radius, radius, fillPaint);
        strokePaint.setColor(strokeColor);
        strokePaint.setStrokeWidth(Math.max(1f, cardStrokeDp * d));
        strokePaint.setPathEffect(dashEffect);
        path.reset();
        path.addRoundRect(rect, radius, radius, Path.Direction.CW);
        canvas.drawPath(path, strokePaint);
    }

    /** 圆角占位块：主题暖灰底 + 裁切在块内、从左向右扫过的柔和流光。 */
    private void drawBlock(Canvas canvas, float left, float top, float width, float height,
                           float radius, int color) {
        if (width <= 0f || height <= 0f) return;
        rect.set(left, top, left + width, top + height);
        fillPaint.setColor(color);
        canvas.drawRoundRect(rect, radius, radius, fillPaint);
        path.reset();
        path.addRoundRect(rect, radius, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(path);
        canvas.drawRect(0f, 0f, getWidth(), getHeight(), shimmerPaint);
        canvas.restore();
    }

    private void drawCircle(Canvas canvas, float cx, float cy, float radius, int color) {
        if (radius <= 0f) return;
        fillPaint.setColor(color);
        canvas.drawCircle(cx, cy, radius, fillPaint);
        path.reset();
        path.addCircle(cx, cy, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(path);
        canvas.drawRect(0f, 0f, getWidth(), getHeight(), shimmerPaint);
        canvas.restore();
    }
}