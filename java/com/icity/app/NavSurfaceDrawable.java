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
 * 悬浮底部导航栏表面材质（按《iCity 悬浮液态玻璃底部导航栏开发文档》§5.2 / §7 实现）：
 *
 * - 本应用属于文档 §1 的方案 C：原生底栏覆盖 WebView / 原生页面，无法稳定实时采样 WebView 做背景模糊，
 *   因此不引入截屏模糊（文档 §5.3 明确不建议），采用文档 §5.2 的高可读性半透明降级材质；
 * - 浅色表面 #F7F8FA 约 88%~94% 不透明度，深色表面 #11151C 约 88%~94%；
 * - 顶部 1dp 渐变高光白线模拟玻璃边缘反光，外圈 1dp 白色半透明描边，大圆角 + 柔和阴影（Outline）；
 * - 不随网页滚动重绘，无额外采样开销，低端机同样稳定。
 */
final class NavSurfaceDrawable extends Drawable {

    private final float density;
    private final boolean dark;
    private final float radiusDp;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int alpha = 255;

    NavSurfaceDrawable(float density, boolean dark, float radiusDp) {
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

        // 1) 稳定半透明材质底：浅色 #F7F8FA / 深色 #11151C，不透明度约 94% -> 89%
        int topColor = dark ? 0xF011151C : 0xF0F7F8FA;
        int bottomColor = dark ? 0xE311151C : 0xE3F7F8FA;
        fill.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                new int[]{scaleAlpha(topColor, alpha), scaleAlpha(bottomColor, alpha)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(b, fill);

        // 2) 顶部极轻面光：玻璃表面的柔和反光，不抢内容可读性
        fill.setShader(new LinearGradient(b.left, b.top, b.left, b.top + h * 0.46f,
                new int[]{scaleAlpha(dark ? 0x14FFFFFF : 0x24FFFFFF, alpha),
                        scaleAlpha(0x00FFFFFF, alpha)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(b, fill);

        // 3) 顶部内高光：1dp 渐变白线（中间亮、两端淡出）
        float inset = 0.75f * density;
        line.setStrokeWidth(1.1f * density);
        line.setShader(new LinearGradient(b.left + w * 0.14f, 0, b.right - w * 0.14f, 0,
                new int[]{scaleAlpha(0x00FFFFFF, alpha),
                        scaleAlpha(dark ? 0x66FFFFFF : 0xB8FFFFFF, alpha),
                        scaleAlpha(dark ? 0x4DFFFFFF : 0x99FFFFFF, alpha),
                        scaleAlpha(0x00FFFFFF, alpha)},
                new float[]{0f, 0.24f, 0.76f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(new RectF(b.left + inset, b.top + inset,
                b.right - inset, b.bottom - inset),
                Math.max(0, radius - inset), Math.max(0, radius - inset), line);
        canvas.restore();

        // 4) 外圈 1dp 白色半透明描边：浅色约 26%，深色约 20%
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
