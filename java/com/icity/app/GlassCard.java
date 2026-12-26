package com.icity.app;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.LinearLayout;

/**
 * 卡片容器：自动套用 {@link Glass#card(Context)} 背景与投影。
 * Material 3 主题下为实色 tonal 表面（surfaceContainerLow + outlineVariant 细边、16dp 圆角），
 * 投影降到 1dp，保持干净柔和；玻璃主题维持柔和投影与半透明渐变。
 */
public class GlassCard extends LinearLayout {

    public GlassCard(Context context) {
        this(context, null);
    }

    public GlassCard(Context context, AttributeSet attrs) {
        super(context, attrs);
        setBackground(Glass.card(context));
        // v0.48：投影随 UI 风格变化（杂志风纸片无投影、Bento/手账轻投影、玻璃 6dp）
        float elev;
        if (UiStyle.isEditorial(context)) elev = 0f;
        else if (UiStyle.isJournal(context)) elev = 2f;
        else if (UiStyle.isBento(context)) elev = 3f;
        else if (UiStyle.isExpressive(context)) elev = 2f;
        else if (UiStyle.isIcity(context)) elev = 1f;
        else elev = Glass.isM3(context) ? 1f : 6f;
        setElevation(Glass.dp(context, elev));
    }
}
