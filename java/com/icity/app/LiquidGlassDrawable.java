package com.icity.app;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * v1.20 液态玻璃导航栏材质（参考 Apache-2.0 的 Kyant0/AndroidLiquidGlass 视觉语言，纯原生 Canvas 实现）：
 * - 半透明玻璃底：顶部偏亮、底部偏冷，透出后方页面内容；
 * - 左上角高光折射（radial specular）+ 右下角主题色焦散（accent caustic）；
 * - 顶部镜面弧光 + 外圈高光/主题色渐变描边，形成"液态"折射边缘；
 * 椭圆模式用于独立悬浮加号玻璃球。
 */
final class LiquidGlassDrawable extends Drawable {

    private final float density;
    private final boolean dark;
    private final int accent;
    private final boolean orb;
    private final float radiusDp;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int alpha = 255;

    LiquidGlassDrawable(float density, boolean dark, int accent, boolean orb, float radiusDp) {
        this.density = density;
        this.dark = dark;
        this.accent = accent;
        this.orb = orb;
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
        float radius = orb ? Math.min(w, h) / 2f : Math.min(radiusDp * density, Math.min(w, h) / 2f);

        Path clip = new Path();
        clip.addRoundRect(b, radius, radius, Path.Direction.CW);

        // 1) 玻璃主体：半透明渐变底
        canvas.save();
        canvas.clipPath(clip);
        int[] baseColors = orb
                ? (dark
                    ? new int[]{argb(0xF23A4150), argb(0xF2212530), argb(0xF30B0D12)}
                    : new int[]{argb(0xF2373C46), argb(0xF21D2027), argb(0xF30B0C10)})
                : (dark
                    ? new int[]{argb(0xB8D8ECFF), argb(0x7A9FC8E8), argb(0x66101A24)}
                    : new int[]{argb(0xD9FFFFFF), argb(0xA6FFFFFF), argb(0x80EEF4FF)});
        if (dark && !orb) {
            // 深色模式：清透的蓝黑玻璃，而不是亮白
            baseColors = new int[]{argb(0xCC2C3A4A), argb(0xA61B2632), argb(0x99101922)};
        }
        float[] basePos = {0f, 0.45f, 1f};
        fill.setShader(new LinearGradient(b.left, b.top, b.left + w * 0.18f, b.bottom,
                baseColors, basePos, Shader.TileMode.CLAMP));
        canvas.drawRect(b, fill);

        // 2) 左上高光折射（specular）
        float sxc = b.left + w * 0.20f;
        float syc = b.top + h * (orb ? 0.08f : 0.02f);
        float sr = Math.max(w * 0.55f, h * 1.8f);
        fill.setShader(new RadialGradient(sxc, syc, sr,
                new int[]{white(dark ? (orb ? 0x88 : 0x5C) : (orb ? 0x99 : 0x7A)),
                        white(orb ? 0x26 : 0x1A), white(0)},
                new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(b, fill);

        // 3) 右下主题色焦散（caustic）
        float cr = Math.max(w * 0.55f, h * 1.5f);
        fill.setShader(new RadialGradient(b.left + w * 0.92f, b.top + h * 1.02f, cr,
                new int[]{withAlpha(accent, dark ? (orb ? 0x55 : 0x66) : (orb ? 0x40 : 0x4D)),
                        withAlpha(accent, 0x16), withAlpha(accent, 0)},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(b, fill);

        // 4) 底部内阴影，压出厚度
        fill.setShader(new LinearGradient(b.left, b.top + h * 0.52f, b.left, b.bottom,
                new int[]{0x00000000, dark ? 0x33000000 : 0x12000000},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(b, fill);

        // 5) 顶部镜面弧光：沿上边缘一道细亮线（两端淡出）
        float inset = 1.3f * density;
        line.setStrokeWidth(1.15f * density);
        line.setShader(new LinearGradient(b.left + w * 0.08f, 0, b.right - w * 0.08f, 0,
                new int[]{white(0), white(dark ? 0xB3 : 0xE6), white(dark ? 0x99 : 0xCC), white(0)},
                new float[]{0f, 0.22f, 0.78f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(new RectF(b.left + inset, b.top + inset,
                b.right - inset, b.bottom - inset), Math.max(0, radius - inset), Math.max(0, radius - inset), line);

        // 6) 右下边缘折射亮边（让玻璃下沿也有液面反光）
        line.setStrokeWidth(1.0f * density);
        line.setShader(new LinearGradient(b.left, b.bottom, b.right, b.top,
                new int[]{withAlpha(accent, 0), withAlpha(accent, dark ? 0x66 : 0x59),
                        white(dark ? 0x59 : 0x99)},
                new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(new RectF(b.left + inset * 1.7f, b.top + inset * 1.7f,
                b.right - inset * 1.7f, b.bottom - inset * 1.7f),
                Math.max(0, radius - inset * 1.7f), Math.max(0, radius - inset * 1.7f), line);
        canvas.restore();

        // 7) 外圈液态玻璃描边：高光 → 淡白 → 主题色折射边
        line.setStrokeWidth(1.25f * density);
        line.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                new int[]{white(dark ? 0x8C : 0xC8), white(dark ? 0x1F : 0x3D),
                        withAlpha(accent, dark ? 0x80 : 0x66)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(new RectF(b.left + 0.6f * density, b.top + 0.6f * density,
                b.right - 0.6f * density, b.bottom - 0.6f * density),
                Math.max(0, radius - 0.6f * density), Math.max(0, radius - 0.6f * density), line);
    }

    private int argb(int color) {
        return scaleAlpha(color, alpha);
    }

    private int white(int a) {
        return scaleAlpha((a & 0xFF) << 24 | 0x00FFFFFF, alpha);
    }

    private int withAlpha(int color, int a) {
        return scaleAlpha((a & 0xFF) << 24 | (color & 0x00FFFFFF), alpha);
    }

    private static int scaleAlpha(int color, int alpha) {
        int a = (color >>> 24) * alpha / 255;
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