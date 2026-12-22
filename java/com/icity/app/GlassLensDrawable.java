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
 * 液态玻璃「选中镜片」：叠在导航胶囊内部、分类图标下方的一枚可滑动玻璃泡。
 *
 * 液态玻璃风格下不再用半透明色块做选中底（旧版看起来像半模糊的按钮），而是用一枚
 * 通透的玻璃镜片：高光比底栏更亮、顶边有镜面高光、底边带主题色折射边，选中项像被
 * 一枚真实的玻璃泡托住；配合 BottomNavBar 的弹性滑行与拉伸回弹形成液态动效。
 */
final class GlassLensDrawable extends Drawable {

    private final float density;
    private final boolean dark;
    private final int accent;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);

    GlassLensDrawable(float density, boolean dark, int accent) {
        this.density = density;
        this.dark = dark;
        this.accent = accent;
        fill.setStyle(Paint.Style.FILL);
        line.setStyle(Paint.Style.STROKE);
    }

    @Override
    public void draw(Canvas canvas) {
        RectF b = new RectF(getBounds());
        if (b.width() <= 0 || b.height() <= 0) return;
        float w = b.width();
        float h = b.height();
        float r = h / 2f;

        Path clip = new Path();
        clip.addRoundRect(b, r, r, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);

        // 1) 镜片玻璃本体：比底栏更通透，上亮下透的乳白渐变（垂直渐变、左右对称）
        if (dark) {
            fill.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                    new int[]{0x3DFFFFFF, 0x1CFFFFFF, 0x12FFFFFF},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        } else {
            fill.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                    new int[]{0x70FFFFFF, 0x3DFFFFFF, 0x26FFFFFF},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        }
        canvas.drawRect(b, fill);

        // 2) 顶部居中柔光（面光源落在玻璃泡上，左右对称，不偏向一侧）
        float sheenR = Math.max(w * 0.56f, h * 1.4f);
        fill.setShader(new RadialGradient(b.centerX(), b.top + h * 0.06f, sheenR,
                new int[]{dark ? 0x4CFFFFFF : 0x78FFFFFF, 0x14FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(b, fill);

        // 3) 底缘居中主题色折射：底缘居中向上淡出，左右对称
        float accentR = Math.max(w * 0.46f, h * 1.1f);
        fill.setShader(new RadialGradient(b.centerX(), b.bottom + h * 0.1f, accentR,
                new int[]{withAlpha(accent, dark ? 0x4A : 0x38), withAlpha(accent, 0)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(b, fill);

        // 4) 下缘内侧厚度暗部（只在镜片内部一点，左右对称，不是外投影）
        fill.setShader(new LinearGradient(b.left, b.top + h * 0.64f, b.left, b.bottom,
                new int[]{0x00000000, dark ? 0x2E000000 : 0x12000000},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(b, fill);
        canvas.restore();

        // 5) 镜片描边：顶部亮白 → 两侧淡 → 底缘主题色折射边（上下渐变，左右对称）
        float edge = 0.6f * density;
        line.setStrokeWidth(Math.max(1f, 1.1f * density));
        line.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                new int[]{scaleAlpha(dark ? 0xB8FFFFFF : 0xF2FFFFFF, 0xFF),
                        scaleAlpha(dark ? 0x3AFFFFFF : 0x5CFFFFFF, 0xFF),
                        withAlpha(accent, dark ? 0x70 : 0x4E)},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(new RectF(b.left + edge, b.top + edge,
                b.right - edge, b.bottom - edge), r - edge, r - edge, line);

        // 6) 顶边镜面高光（两端对称淡出的一细条白线，只落上半边）
        float topInset = 1.15f * density;
        line.setStrokeWidth(1.2f * density);
        line.setShader(new LinearGradient(b.left + w * 0.14f, 0, b.right - w * 0.14f, 0,
                new int[]{0x00FFFFFF, dark ? 0xC8FFFFFF : 0xFFFFFFFF,
                        dark ? 0xC8FFFFFF : 0xFFFFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.28f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        Path topArc = new Path();
        topArc.addRoundRect(new RectF(b.left + topInset, b.top + topInset,
                        b.right - topInset, b.bottom - topInset),
                Math.max(0, r - topInset), Math.max(0, r - topInset), Path.Direction.CW);
        canvas.save();
        canvas.clipRect(b.left, b.top, b.right, b.top + h * 0.46f);
        canvas.drawPath(topArc, line);
        canvas.restore();
    }

    private static int withAlpha(int color, int alpha) {
        return ((alpha & 0xFF) << 24) | (color & 0x00FFFFFF);
    }

    private static int scaleAlpha(int color, int alpha) {
        int a = ((color >>> 24) & 0xFF) * alpha / 255;
        return (a << 24) | (color & 0x00FFFFFF);
    }

    @Override
    public void setAlpha(int alpha) {
        fill.setAlpha(alpha);
        line.setAlpha(alpha);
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
