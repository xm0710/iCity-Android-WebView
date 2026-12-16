package com.icity.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.text.Layout;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.widget.TextView;

/**
 * 结尾淡化省略的 TextView：
 * 文字超出 maxLines 时末尾以「…」省略，并在右侧用线性渐变着色器把末尾文字逐渐淡出
 * （用透明渐变而不是盖一层底色，所以在液态玻璃卡片上也能自然融合）。
 */
public class FadeTextView extends TextView {

    private int fadeWidthPx;
    private int cachedWidth = -1;
    private int cachedColor = Integer.MIN_VALUE;
    private boolean cachedTruncated = false;
    private boolean cached = false;

    public FadeTextView(Context context) {
        super(context);
        init(context);
    }

    public FadeTextView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public FadeTextView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context c) {
        fadeWidthPx = (int) (56 * c.getResources().getDisplayMetrics().density + 0.5f);
        setEllipsize(TextUtils.TruncateAt.END);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        cached = false;
    }

    @Override
    public void setTextColor(int color) {
        super.setTextColor(color);
        cached = false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        applyFade();
        super.onDraw(canvas);
    }

    /** 根据是否发生省略，决定是否给画笔套上「右端淡出」的渐变着色器。 */
    private void applyFade() {
        Layout l = getLayout();
        int w = getWidth();
        if (l == null || w <= 0) {
            if (getPaint().getShader() != null) getPaint().setShader(null);
            return;
        }
        int lines = l.getLineCount();
        boolean truncated = lines > 0 && l.getEllipsisCount(lines - 1) > 0;
        int color = getCurrentTextColor();
        if (cached && cachedWidth == w && cachedColor == color && cachedTruncated == truncated) {
            return;
        }
        cached = true;
        cachedWidth = w;
        cachedColor = color;
        cachedTruncated = truncated;
        if (!truncated) {
            getPaint().setShader(null);
            return;
        }
        float fw = Math.min(fadeWidthPx, w * 0.5f);
        int alpha = Color.alpha(color);
        // 末尾「…」保留约 22% 的可见度：能看出省略，又能读出淡出效果
        int faint = (color & 0x00FFFFFF) | (Math.max(1, (int) (alpha * 0.22f)) << 24);
        LinearGradient g = new LinearGradient(w - fw, 0, w, 0,
                new int[]{color, color, faint}, new float[]{0f, 0.3f, 1f}, Shader.TileMode.CLAMP);
        getPaint().setShader(g);
    }
}
