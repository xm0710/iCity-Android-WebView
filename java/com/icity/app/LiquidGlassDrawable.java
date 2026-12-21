package com.icity.app;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * 悬浮液态玻璃导航栏材质（v1.24 按《iCity 悬浮液态玻璃底部导航栏开发文档》方案 C 重构）：
 * - 原生导航覆盖 WebView 时，不逐帧截取 WebView 位图做模糊源（文档 §5.3 明确不建议，容易掉帧/内存增长/滚动延迟）；
 * - 使用文档 §5.2 的稳定降级半透明材质：浅色 #F7F8FA 约 88%~94%、深色 #11151C 约 88%~94%，
 *   添加 1dp 顶部渐变高光白线、1dp 白色半透明描边、大圆角与柔和阴影；
 * - 不依赖 WebView 采样，滚动全程无额外绘制开销；提供轮廓供 View elevation 投射柔和阴影。
 */
final class LiquidGlassDrawable extends Drawable {

    private final float density;
    private final boolean dark;
    private final float radiusDp;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int alpha = 255;

    LiquidGlassDrawable(float density, boolean dark, float radiusDp) {
        this.density = density;
        this.dark = dark;
        this.radiusDp = radiusDp;
        fill.setStyle(Paint.Style.FILL);
        line.setStyle(Paint.Style.STROKE);
    }

    @Override
    public void draw(Canvas canvas) {
        RectF b = new RectF(getBounds());
        if (b.width() <= 0 || b.height() <= 0) return;
        float w = b.width();
        float h = b.height();
        float radius = Math.min(radiusDp * density, Math.min(w, h) / 2f);

        Path clip = new Path();
        clip.addRoundRect(b, radius, radius, Path.Direction.CW);

        canvas.save();
        canvas.clipPath(clip);

        // 1) 稳定降级材质底：浅色 #F7F8FA / 深色 #11151C，不透明度 94% → 89%
        int topColor = dark ? 0xF011151C : 0xF0F7F8FA;
        int bottomColor = dark ? 0xE311151C : 0xE3F7F8FA;
        fill.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                new int[]{scaleAlpha(topColor, alpha), scaleAlpha(bottomColor, alpha)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(b, fill);

        // 2) 极轻的顶部面光，让半透明表面有玻璃质感但不抢内容
        fill.setShader(new LinearGradient(b.left, b.top, b.left, b.top + h * 0.46f,
                new int[]{scaleAlpha(dark ? 0x12FFFFFF : 0x1FFFFFFF, alpha),
                        scaleAlpha(0x00FFFFFF, alpha)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(b, fill);

        // 3) 顶部内高光：1dp 渐变白线，仅模拟玻璃边缘反光
        float inset = 0.75f * density;
        line.setStrokeWidth(1.1f * density);
        line.setShader(new LinearGradient(b.left + w * 0.12f, 0, b.right - w * 0.12f, 0,
                new int[]{scaleAlpha(0x00FFFFFF, alpha),
                        scaleAlpha(dark ? 0x73FFFFFF : 0xB8FFFFFF, alpha),
                        scaleAlpha(dark ? 0x59FFFFFF : 0x99FFFFFF, alpha),
                        scaleAlpha(0x00FFFFFF, alpha)},
                new float[]{0f, 0.24f, 0.74f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(new RectF(b.left + inset, b.top + inset,
                b.right - inset, b.bottom - inset),
                Math.max(0, radius - inset), Math.max(0, radius - inset), line);
        canvas.restore();

        // 4) 外圈 1dp 白色半透明描边（浅色约 26%，深色约 20%）
        line.setStrokeWidth(1.0f * density);
        line.setShader(null);
        line.setColor(scaleAlpha(dark ? 0x33FFFFFF : 0x42FFFFFF, alpha));
        float edge = 0.5f * density;
        canvas.drawRoundRect(new RectF(b.left + edge, b.top + edge,
                b.right - edge, b.bottom - edge),
                Math.max(0, radius - edge), Math.max(0, radius - edge), line);
    }

    @Override
    public void getOutline(Outline outline) {
        Rect b = getBounds();
        if (b.width() <= 0 || b.height() <= 0) return;
        float radius = Math.min(radiusDp * density, Math.min(b.width(), b.height()) / 2f);
        outline.setRoundRect(b, radius);
    }

    private static int scaleAlpha(int color, int alpha) {
        int a = ((color >>> 24) & 0xFF) * alpha / 255;
        return (a << 24) | (color & 0x00FFFFFF);
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = Math.max(0, Math.min(255, alpha));
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        fill.setColorFilter(colorFilter);
        line.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}