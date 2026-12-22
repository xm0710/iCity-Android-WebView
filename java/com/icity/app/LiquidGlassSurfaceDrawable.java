package com.icity.app;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;

/**
 * 液态玻璃导航栏材质（外观 → 导航栏 → 液态玻璃）：
 *
 * 参照开源项目 Kyant0/AndroidLiquidGlass（Apache-2.0）的液态玻璃构成，用原生 Canvas 移植：
 * 1) Backdrop：截取导航栏后方的页面内容，缩小采样后做可分离模糊（近似高斯）并提升饱和度；
 * 2) Lens：Android 13+ 使用与 AndroidLiquidGlass 相同思路的圆角矩形折射 AGSL 着色器
 *    （边缘按法线方向折射采样，形成玻璃透镜的弯折感）；
 * 3) Vibrancy / 染色：乳白薄雾、顶部面光与右下主题色焦散；
 * 4) Highlight：顶部细镜面高光 + 外圈白色→主题色渐变描边。
 *
 * 与旧版的不同：不再用整个胶囊的大面积投影（左下 / 右下会发灰发脏），只保留玻璃自身的
 * 内侧厚度阴影与镜面边；没有截到背景时回退为半透明磨砂玻璃底，不会出现空白。
 */
final class LiquidGlassSurfaceDrawable extends Drawable {

    private static final String REFRACTION_AGSL =
            "uniform shader content;\n"
            + "uniform float2 size;\n"
            + "uniform float2 offset;\n"
            + "uniform float4 cornerRadii;\n"
            + "uniform float refractionHeight;\n"
            + "uniform float refractionAmount;\n"
            + "uniform float depthEffect;\n"
            + "float radiusAt(float2 centeredCoord, float4 radii) {\n"
            + "    if (centeredCoord.x >= 0.0) {\n"
            + "        if (centeredCoord.y <= 0.0) return radii.y;\n"
            + "        else return radii.z;\n"
            + "    } else {\n"
            + "        if (centeredCoord.y <= 0.0) return radii.x;\n"
            + "        else return radii.w;\n"
            + "    }\n"
            + "}\n"
            + "float sdRoundedRect(float2 coord, float2 halfSize, float radius) {\n"
            + "    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n"
            + "    float outside = length(max(cornerCoord, 0.0)) - radius;\n"
            + "    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);\n"
            + "    return outside + inside;\n"
            + "}\n"
            + "float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {\n"
            + "    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n"
            + "    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {\n"
            + "        return sign(coord) * normalize(max(cornerCoord, 0.0));\n"
            + "    } else {\n"
            + "        float gradX = step(cornerCoord.y, cornerCoord.x);\n"
            + "        return sign(coord) * float2(gradX, 1.0 - gradX);\n"
            + "    }\n"
            + "}\n"
            + "float circleMap(float x) {\n"
            + "    return 1.0 - sqrt(1.0 - x * x);\n"
            + "}\n"
            + "half4 main(float2 coord) {\n"
            + "    float2 halfSize = size * 0.5;\n"
            + "    float2 centeredCoord = (coord + offset) - halfSize;\n"
            + "    float radius = radiusAt(centeredCoord, cornerRadii);\n"
            + "    float sd = sdRoundedRect(centeredCoord, halfSize, radius);\n"
            + "    if (-sd >= refractionHeight) {\n"
            + "        return content.eval(coord);\n"
            + "    }\n"
            + "    sd = min(sd, 0.0);\n"
            + "    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;\n"
            + "    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));\n"
            + "    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius)\n"
            + "            + depthEffect * normalize(centeredCoord));\n"
            + "    float2 refractedCoord = coord + d * grad;\n"
            + "    return content.eval(refractedCoord);\n"
            + "}\n";

    private final float density;
    private final boolean dark;
    private final int accent;
    private final float radiusDp;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG
            | Paint.FILTER_BITMAP_FLAG);
    private Bitmap backdrop;
    private int padPx;
    private int alpha = 255;

    LiquidGlassSurfaceDrawable(float density, boolean dark, int accent, float radiusDp,
                               Bitmap backdrop, int padPx) {
        this.density = density;
        this.dark = dark;
        this.accent = accent;
        this.radiusDp = radiusDp;
        this.backdrop = backdrop;
        this.padPx = padPx;
        fill.setStyle(Paint.Style.FILL);
        line.setStyle(Paint.Style.STROKE);
    }

    void setBackdrop(Bitmap bitmap, int padPx) {
        this.backdrop = bitmap;
        this.padPx = padPx;
        invalidateSelf();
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

        // 1) Backdrop + Lens：优先使用后方页面的模糊画面，经圆角折射着色器弯折后裁进胶囊
        boolean lensed = false;
        if (backdrop != null && !backdrop.isRecycled()) {
            RectF dst = new RectF(b.left - padPx, b.top - padPx, b.right + padPx, b.bottom + padPx);
            if (Build.VERSION.SDK_INT >= 33) {
                lensed = Api33.drawLens(canvas, fill, backdrop, dst, b, radius,
                        dp(13f), -dp(7f));
            }
            if (!lensed) {
                BitmapShader shader = new BitmapShader(backdrop,
                        Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                Matrix m = new Matrix();
                m.setRectToRect(new RectF(0, 0, backdrop.getWidth(), backdrop.getHeight()),
                        dst, Matrix.ScaleToFit.FILL);
                shader.setLocalMatrix(m);
                bitmapPaint.setShader(shader);
                canvas.drawRect(b, bitmapPaint);
            }
        } else {
            // 未截到背景：半透明磨砂玻璃底，仍保留折射高光与描边
            int top = dark ? 0xC71C222C : 0xD9F7F8FB;
            int bottom = dark ? 0xB3141921 : 0xC2EEF1F6;
            fill.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                    new int[]{scaleAlpha(top, alpha), scaleAlpha(bottom, alpha)},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(b, fill);
        }

        // 2) Vibrancy：白色 / 深色薄雾 + 上亮下暗，避免背景过花影响图标可读性
        if (dark) {
            fill.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                    new int[]{scaleAlpha(0x2EFFFFFF, alpha), scaleAlpha(0x0FFFFFFF, alpha),
                            scaleAlpha(0x26000000, alpha)},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        } else {
            fill.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                    new int[]{scaleAlpha(0x66FFFFFF, alpha), scaleAlpha(0x2EFFFFFF, alpha),
                            scaleAlpha(0x1FFFFFFF, alpha)},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        }
        canvas.drawRect(b, fill);

        // 3) 右下主题色焦散（极淡，只给玻璃一点色彩折射）
        float glowR = Math.max(w * 0.55f, h * 1.6f);
        fill.setShader(new RadialGradient(b.right - w * 0.04f, b.bottom + h * 0.08f, glowR,
                new int[]{withAlpha(accent, dark ? 0x52 : 0x30), withAlpha(accent, 0)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(b, fill);

        // 4) 左上柔光（面光源）
        float sheenR = Math.max(w * 0.52f, h * 1.9f);
        fill.setShader(new RadialGradient(b.left + w * 0.17f, b.top + h * 0.02f, sheenR,
                new int[]{scaleAlpha(dark ? 0x40FFFFFF : 0x5EFFFFFF, alpha),
                        scaleAlpha(0x12FFFFFF, alpha), scaleAlpha(0x00FFFFFF, alpha)},
                new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(b, fill);

        // 5) 内侧厚度阴影：只沿下缘贴边一条很淡的暗部（不是外投影，不会在左下右下发脏）
        fill.setShader(new LinearGradient(b.left, b.top + h * 0.6f, b.left, b.bottom,
                new int[]{0x00000000, scaleAlpha(dark ? 0x30000000 : 0x14000000, alpha)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(b, fill);

        // 6) 顶部细镜面高光（只落在上半边，两端淡出；下缘不点亮，避免底边像被斜着打光）
        float inset = 0.8f * density;
        line.setStrokeWidth(1.15f * density);
        line.setShader(new LinearGradient(b.left + w * 0.12f, 0, b.right - w * 0.12f, 0,
                new int[]{scaleAlpha(0x00FFFFFF, alpha),
                        scaleAlpha(dark ? 0xA6FFFFFF : 0xF0FFFFFF, alpha),
                        scaleAlpha(dark ? 0x80FFFFFF : 0xD9FFFFFF, alpha),
                        scaleAlpha(0x00FFFFFF, alpha)},
                new float[]{0f, 0.22f, 0.76f, 1f}, Shader.TileMode.CLAMP));
        canvas.save();
        canvas.clipRect(b.left, b.top, b.right, b.top + h * 0.46f);
        canvas.drawRoundRect(new RectF(b.left + inset, b.top + inset,
                b.right - inset, b.bottom - inset),
                Math.max(0, radius - inset), Math.max(0, radius - inset), line);
        canvas.restore();
        canvas.restore();

        // 7) 外圈玻璃描边：左上镜面高光 → 极淡白 → 右下主题色折射边
        line.setStrokeWidth(1.1f * density);
        line.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                new int[]{scaleAlpha(dark ? 0x80FFFFFF : 0xCCFFFFFF, alpha),
                        scaleAlpha(dark ? 0x1FFFFFFF : 0x24FFFFFF, alpha),
                        withAlpha(accent, dark ? 0x73 : 0x52)},
                new float[]{0f, 0.56f, 1f}, Shader.TileMode.CLAMP));
        float edge = 0.55f * density;
        canvas.drawRoundRect(new RectF(b.left + edge, b.top + edge,
                b.right - edge, b.bottom - edge),
                Math.max(0, radius - edge), Math.max(0, radius - edge), line);
    }

    private float dp(float v) {
        return v * density;
    }

    private int withAlpha(int color, int a) {
        return scaleAlpha((a & 0xFF) << 24 | (color & 0x00FFFFFF), alpha);
    }

    private static int scaleAlpha(int color, int alpha) {
        int a = (color >>> 24) & 0xFF;
        a = a * alpha / 255;
        return (a << 24) | (color & 0x00FFFFFF);
    }

    @Override
    public void getOutline(Outline outline) {
        Rect b = getBounds();
        if (b.width() <= 0 || b.height() <= 0) return;
        float radius = Math.min(radiusDp * density, Math.min(b.width(), b.height()) / 2f);
        outline.setRoundRect(b, radius);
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

    /** Android 13+ 折射着色器（单独成类，避免低版本校验 RuntimeShader）。 */
    private static final class Api33 {
        private static boolean logged = false;

        static boolean drawLens(Canvas canvas, Paint paint, Bitmap bitmap, RectF dst,
                                RectF bounds, float radius, float height, float amount) {
            try {
                BitmapShader content = new BitmapShader(bitmap,
                        Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                Matrix m = new Matrix();
                m.setRectToRect(new RectF(0, 0, bitmap.getWidth(), bitmap.getHeight()),
                        dst, Matrix.ScaleToFit.FILL);
                content.setLocalMatrix(m);
                android.graphics.RuntimeShader shader =
                        new android.graphics.RuntimeShader(REFRACTION_AGSL);
                shader.setInputShader("content", content);
                shader.setFloatUniform("size", bounds.width(), bounds.height());
                shader.setFloatUniform("offset", -bounds.left, -bounds.top);
                shader.setFloatUniform("cornerRadii", radius, radius, radius, radius);
                shader.setFloatUniform("refractionHeight", height);
                shader.setFloatUniform("refractionAmount", amount);
                shader.setFloatUniform("depthEffect", 0f);
                paint.setShader(shader);
                canvas.drawRect(bounds, paint);
                return true;
            } catch (Throwable t) {
                if (!logged) {
                    logged = true;
                    android.util.Log.w("iCityGlass", "lens shader fallback: " + t);
                }
                return false;
            }
        }
    }
}
