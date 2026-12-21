package com.icity.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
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
 * 对标「灵动蓝盒」那种轻盈的毛玻璃悬浮胶囊——高白度半透明磨砂底、极细镜面高光边、几乎没有彩色脏渐变；
 * 左上细窄高光 + 右下极淡主题色折射，深色模式为清透蓝黑玻璃。
 * 椭圆模式用于独立悬浮加号玻璃球（亮黑玻璃 + 小面积高光）。
 */
final class LiquidGlassDrawable extends Drawable {

    private final float density;
    private final boolean dark;
    private final int accent;
    private final boolean orb;
    private final float radiusDp;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Bitmap backdrop; // v1.22 真实背景模糊图层（由 MainActivity 截取导航栏后方内容并高斯模糊）
    private int alpha = 255;

    LiquidGlassDrawable(float density, boolean dark, int accent, boolean orb, float radiusDp) {
        this(density, dark, accent, orb, radiusDp, null);
    }

    LiquidGlassDrawable(float density, boolean dark, int accent, boolean orb, float radiusDp, Bitmap backdrop) {
        this.density = density;
        this.dark = dark;
        this.accent = accent;
        this.orb = orb;
        this.radiusDp = radiusDp;
        this.backdrop = orb ? null : backdrop;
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

        canvas.save();
        canvas.clipPath(clip);

        // 1) 真实背景：优先绘制截取并模糊后的导航栏后方内容（AndroidLiquidGlass 的 backdrop 采样思路）；
        //    没有截图层时回退到高白度磨砂底
        if (backdrop != null && !backdrop.isRecycled()) {
            Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(dark ? 1.18f : 1.28f);
            bp.setColorFilter(new ColorMatrixColorFilter(cm));
            canvas.drawBitmap(backdrop, null, b, bp);
            // 乳白/深色玻璃薄雾：让模糊背景透出来但不过分抢眼
            fill.setShader(null);
            fill.setColor(dark ? 0x73151A21 : 0x66FFFFFF);
            canvas.drawRect(b, fill);
            fill.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                    new int[]{dark ? 0x30FFFFFF : 0x59FFFFFF, dark ? 0x08000000 : 0x0DFFFFFF, dark ? 0x26000000 : 0x14000000},
                    new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(b, fill);
        } else {
            int[] baseColors;
            if (orb) {
                baseColors = new int[]{argb(0xF2242830), argb(0xF315181D), argb(0xF2060709)};
            } else if (dark) {
                baseColors = new int[]{argb(0xD92B3038), argb(0xC71F242C), argb(0xB8151920)};
            } else {
                baseColors = new int[]{argb(0xF0FFFFFF), argb(0xDDF8F9FB), argb(0xC7EFF1F5)};
            }
            fill.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                    baseColors, new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(b, fill);
        }

        // 2) 左上柔光（面光源，不做成灰色大圆斑）
        if (orb) {
            float sx = b.left + w * 0.30f;
            float sy = b.top + h * 0.12f;
            float sr = Math.max(w * 0.42f, h * 0.72f);
            fill.setShader(new RadialGradient(sx, sy, sr,
                    new int[]{white(0x73), white(0x1F), white(0)},
                    new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(b, fill);
            // 亮黑玻璃只在下缘留一点主题色折射
            float cr = Math.max(w * 0.55f, h * 0.9f);
            fill.setShader(new RadialGradient(b.left + w * 0.78f, b.top + h * 0.98f, cr,
                    new int[]{withAlpha(accent, 0x4D), withAlpha(accent, 0x12), withAlpha(accent, 0)},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(b, fill);
        } else {
            float sx = b.left + w * 0.16f;
            float sy = b.top + h * 0.02f;
            float sr = Math.max(w * 0.60f, h * 2.2f);
            fill.setShader(new RadialGradient(sx, sy, sr,
                    new int[]{white(dark ? 0x38 : 0x52), white(0x14), white(0)},
                    new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(b, fill);
            // 右下极淡主题色焦散
            float cr = Math.max(w * 0.48f, h * 1.8f);
            fill.setShader(new RadialGradient(b.left + w * 0.94f, b.top + h * 1.0f, cr,
                    new int[]{withAlpha(accent, dark ? 0x2E : 0x1F), withAlpha(accent, 0)},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(b, fill);
        }

        // 3) 底部内阴影（很轻，只给一点厚度）
        fill.setShader(new LinearGradient(b.left, b.top + h * 0.62f, b.left, b.bottom,
                new int[]{0x00000000, dark ? 0x26000000 : 0x0D000000},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(b, fill);

        // 4) 顶部细镜面高光：只在上沿一条细线，两端淡出
        float inset = 1.0f * density;
        line.setStrokeWidth(1.05f * density);
        line.setShader(new LinearGradient(b.left + w * 0.14f, 0, b.right - w * 0.14f, 0,
                new int[]{white(0), white(dark ? 0x99 : 0xE6), white(dark ? 0x80 : 0xD9), white(0)},
                new float[]{0f, 0.24f, 0.76f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(new RectF(b.left + inset, b.top + inset,
                b.right - inset, b.bottom - inset),
                Math.max(0, radius - inset), Math.max(0, radius - inset), line);
        canvas.restore();

        // 5) 外圈玻璃描边：清透高光 → 极淡白 → 主题色折射边
        line.setStrokeWidth(1.0f * density);
        line.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                new int[]{white(dark ? 0x66 : 0xB3), white(dark ? 0x14 : 0x1F),
                        withAlpha(accent, dark ? 0x59 : 0x40)},
                new float[]{0f, 0.58f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(new RectF(b.left + 0.5f * density, b.top + 0.5f * density,
                b.right - 0.5f * density, b.bottom - 0.5f * density),
                Math.max(0, radius - 0.5f * density), Math.max(0, radius - 0.5f * density), line);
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