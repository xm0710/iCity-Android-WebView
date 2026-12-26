package com.icity.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

/**
 * v0.49.11：首页下拉刷新的极简太阳指示器。
 * 仅负责绘制（升起的太阳、达阈值轻微放大、刷新中旋转、完成落入淡出），
 * 手势阻尼、内容位移和动画时序由 MainActivity 驱动。
 */
final class SunRefreshView extends View {

    private final Paint rayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint corePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float centerOffsetY = 0f; // 相对顶部的中心位置（px）
    private float scale = 1f;
    private float rotation = 0f;
    private float alpha = 1f;
    private float readyPulse = 0f; // 达到阈值时的弹跳/闪烁 0..1
    private boolean refreshing = false;

    SunRefreshView(Context context) {
        super(context);
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        int accent = Glass.accent(context);
        int warm = Glass.mix(accent, 0xFFF1B64A, 0.68f);
        rayPaint.setColor(warm);
        rayPaint.setStyle(Paint.Style.STROKE);
        rayPaint.setStrokeCap(Paint.Cap.ROUND);
        corePaint.setColor(warm);
        corePaint.setStyle(Paint.Style.FILL);
        glowPaint.setColor((warm & 0x00FFFFFF) | 0x2E000000);
        glowPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(0xFFFFF7E8);
        dotPaint.setStyle(Paint.Style.FILL);
    }

    void update(float centerY, float scale, float rotation, float alpha, float readyPulse, boolean refreshing) {
        this.centerOffsetY = centerY;
        this.scale = scale;
        this.rotation = rotation;
        this.alpha = Math.max(0f, Math.min(1f, alpha));
        this.readyPulse = readyPulse;
        this.refreshing = refreshing;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (alpha <= 0.01f || scale <= 0.01f) return;
        float density = getResources().getDisplayMetrics().density;
        float cx = getWidth() * 0.5f;
        float r = 9f * density * scale * (1f + readyPulse * 0.12f);
        float cy = centerOffsetY;

        int save = canvas.save();
        canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), Math.round(255 * alpha));

        // 柔和光晕（与页面背景融合，不画实底圆）
        float glow = r * (2.05f + readyPulse * 0.35f);
        canvas.drawCircle(cx, cy, glow, glowPaint);

        // 8 道短光芒，随 rotation 旋转
        int rays = 8;
        float rayStart = r * 1.55f;
        float rayLen = r * (refreshing ? 0.62f : 0.52f);
        rayPaint.setStrokeWidth(Math.max(1.5f * density, r * 0.19f));
        rayPaint.setAlpha(255);
        for (int i = 0; i < rays; i++) {
            double a = Math.toRadians(rotation + i * (360.0 / rays));
            float cos = (float) Math.cos(a);
            float sin = (float) Math.sin(a);
            float len = rayLen * ((i % 2 == 0) ? 1f : 0.78f);
            canvas.drawLine(cx + cos * rayStart, cy + sin * rayStart,
                    cx + cos * (rayStart + len), cy + sin * (rayStart + len), rayPaint);
        }

        // 太阳本体：暖色圆心 + 一点内高光，克制极简
        canvas.drawCircle(cx, cy, r, corePaint);
        canvas.drawCircle(cx - r * 0.24f, cy - r * 0.24f, r * 0.30f, dotPaint);

        canvas.restoreToCount(save);
    }
}