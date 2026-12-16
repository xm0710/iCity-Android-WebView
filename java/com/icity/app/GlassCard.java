package com.icity.app;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.LinearLayout;

/** 液态玻璃卡片容器：自动套用 {@link Glass#card(Context)} 背景与柔和投影。 */
public class GlassCard extends LinearLayout {

    public GlassCard(Context context) {
        this(context, null);
    }

    public GlassCard(Context context, AttributeSet attrs) {
        super(context, attrs);
        setBackground(Glass.card(context));
        setElevation(Glass.dp(context, 6));
    }
}
