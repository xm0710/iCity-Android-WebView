package com.icity.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * v1.19 独立底部导航栏组件：不占页面布局高度，作为悬浮叠层盖在内容上方。
 * - 浅色/深色半透明大圆角 surface 胶囊 + 柔和阴影（内容从背后透出，形成毛玻璃感）；
 * - 四个入口：首页 / 日记 / 灵感 / 设置；中间「+」是完全独立的悬浮圆形按钮，略高于胶囊顶边；
 * - 只暴露回调与 setSelected，切换页面时自身不滚动，只做选中胶囊/图标微动效。
 */
public final class BottomNavBar extends FrameLayout {

    public interface Listener {
        void onTabClick(int slot);
    }

    public static final int SLOT_HOME = 0;
    public static final int SLOT_DIARY = 1;
    public static final int SLOT_INSPIRATION = 2;
    public static final int SLOT_SETTINGS = 3;
    private static final int SLOT_COUNT = 4;

    private final Listener listener;
    private final LinearLayout capsule;
    private final FrameLayout[] items = new FrameLayout[SLOT_COUNT];
    private final View[] indicators = new View[SLOT_COUNT];
    private final ImageView[] icons = new ImageView[SLOT_COUNT];
    private final TextView[] labels = new TextView[SLOT_COUNT];
    public final TextView plusButton;

    private int selected = SLOT_HOME;
    private int lastSelected = -1;
    private final int dp;
    private final int capsuleHeight;
    private final int totalHeight;

    public BottomNavBar(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        this.dp = (int) (context.getResources().getDisplayMetrics().density + 0.5f);
        this.capsuleHeight = dip(62);
        this.totalHeight = dip(84); // 上方留 22dp 给独立悬浮加号探出胶囊
        setClipChildren(false);
        setClipToPadding(false);
        setWillNotDraw(false);

        capsule = new LinearLayout(context);
        capsule.setOrientation(LinearLayout.HORIZONTAL);
        capsule.setGravity(Gravity.CENTER_VERTICAL);
        capsule.setPadding(dip(8), dip(5), dip(8), dip(5));
        capsule.setClipChildren(false);
        capsule.setClipToOutline(false);
        LayoutParams capLp = new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, capsuleHeight, Gravity.BOTTOM);
        addView(capsule, capLp);

        // 独立悬浮加号：水平居中，位于胶囊顶边之上（一半探出）
        plusButton = new TextView(context);
        plusButton.setText("+");
        plusButton.setTextSize(30);
        plusButton.setGravity(Gravity.CENTER);
        plusButton.setIncludeFontPadding(false);
        plusButton.setPadding(0, 0, 0, dip(2));
        plusButton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        plusButton.setContentDescription("发布或保存灵感");
        plusButton.setClickable(true);
        plusButton.setFocusable(true);
        int plusSize = dip(58);
        LayoutParams plusLp = new LayoutParams(plusSize, plusSize, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        addView(plusButton, plusLp);
        style(); // 默认主题
    }

    /** 重新读取当前主题/颜色（主题切换时由 MainActivity 调用）。 */
    public void refreshTheme() {
        style();
        applySelection(selected, false, false);
    }

    private void style() {
        Context c = getContext();
        String theme = ThemeManager.themeOf(c);
        boolean gxt = WidgetProvider.THEME_GXT.equals(theme);
        boolean m3 = WidgetProvider.THEME_M3.equals(theme);

        // 半透明表面（带透明度 surface）+ 大圆角 + 柔和阴影
        int capFill = gxt ? 0xD91C2732 : 0xD9FFFFFF;
        int capStroke = gxt ? 0x33FFFFFF : 0x40FFFFFF;
        GradientDrawable cap = new GradientDrawable();
        cap.setShape(GradientDrawable.RECTANGLE);
        cap.setCornerRadius(dip(32));
        cap.setColor(capFill);
        cap.setStroke(Math.max(1, dip(1)), capStroke);
        capsule.setBackground(cap);
        capsule.setElevation(dip(10));
        capsule.setTranslationZ(0);

        plusButton.setTextColor(0xFFFFFFFF);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0xFF141414);
        circle.setStroke(Math.max(1, dip(2)), gxt ? 0x66FFFFFF : 0xE6FFFFFF);
        plusButton.setBackground(circle);
        plusButton.setElevation(dip(16));
        plusButton.setTranslationZ(dip(14)); // 必须高于胶囊 Z，独立悬浮按钮才不会被半透明胶囊盖住

        int textColor = m3 ? Glass.attr(c, R.attr.icityNavInactive, 0xFF44474E)
                : (gxt ? 0xFFB7C9D6 : 0xFF5F6368);
        int pillColor = Glass.attr(c, R.attr.icityPrimaryContainer,
                m3 ? 0xFFD6E3FF : (gxt ? 0xFF1C3B55 : 0xFFD3E3FD));
        if (gxt) pillColor = (pillColor & 0x00FFFFFF) | 0xB3000000;

        int[] iconRes = {
                gxt ? R.drawable.ic_home : R.drawable.ic_home_light,
                gxt ? R.drawable.ic_diary : R.drawable.ic_diary_light,
                gxt ? R.drawable.ic_inspiration : R.drawable.ic_inspiration_light,
                gxt ? R.drawable.ic_settings : R.drawable.ic_settings_light
        };
        String[] text = {"首页", "日记", "灵感", "设置"};
        if (capsule.getChildCount() == 0) {
            for (int i = 0; i < SLOT_COUNT; i++) {
                if (i == 2) {
                    // 中央留白槽：避开独立悬浮加号
                    View gap = new View(c);
                    capsule.addView(gap, new LinearLayout.LayoutParams(0, 1, 0.72f));
                }
                final int slot = i;
                FrameLayout item = buildItem(c, iconRes[i], text[i], textColor, pillColor);
                item.setOnClickListener(v -> {
                    if (listener != null) listener.onTabClick(slot);
                });
                items[i] = item;
                ViewGroup content = (ViewGroup) item.getChildAt(1);
                icons[i] = (ImageView) content.getChildAt(0);
                labels[i] = (TextView) content.getChildAt(1);
                indicators[i] = item.getChildAt(0);
                capsule.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            }
        } else {
            for (int i = 0; i < SLOT_COUNT; i++) {
                if (icons[i] != null) icons[i].setImageResource(iconRes[i]);
                if (labels[i] != null) {
                    labels[i].setText(text[i]);
                    labels[i].setTextColor(textColor);
                }
                if (items[i] != null) items[i].setBackground(createNavBg(c));
                if (indicators[i] != null) {
                    indicators[i].setBackground(M3.shape(c, pillColor, 999f));
                }
            }
        }
    }

    private FrameLayout buildItem(Context c, int iconRes, String label, int textColor, int pillColor) {
        FrameLayout item = new FrameLayout(c);
        item.setClickable(true);
        item.setFocusable(true);
        item.setContentDescription(label);
        item.setBackground(createNavBg(c));
        item.setClipChildren(false);

        View indicator = new View(c);
        indicator.setBackground(M3.shape(c, pillColor, 999f));
        indicator.setVisibility(View.INVISIBLE);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER);
        ilp.setMargins(dip(4), dip(3), dip(4), dip(3));
        item.addView(indicator, ilp);

        LinearLayout content = new LinearLayout(c);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        ImageView icon = new ImageView(c);
        icon.setImageResource(iconRes);
        int size = dip(22);
        content.addView(icon, new LinearLayout.LayoutParams(size, size));
        TextView text = new TextView(c);
        text.setText(label);
        text.setTextSize(11);
        text.setTextColor(textColor);
        text.setGravity(Gravity.CENTER);
        M3.type(c, text, M3.LABEL_MEDIUM);
        text.setSingleLine(true);
        text.setMinWidth(dip(40));
        content.addView(text, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        item.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        return item;
    }

    private android.graphics.drawable.Drawable createNavBg(Context c) {
        boolean gxt = WidgetProvider.THEME_GXT.equals(ThemeManager.themeOf(c));
        int ripple = (Glass.accent(c) & 0x00FFFFFF) | (gxt ? 0x2E000000 : 0x24000000);
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setCornerRadius(dip(999));
        mask.setColor(0xFFFFFFFF);
        return new RippleDrawable(ColorStateList.valueOf(ripple), null, mask);
    }

    /** 选中某个入口（切换页面时只更新选中态与轻微图标动效，不改变布局高度）。 */
    public void setSelectedSlot(int slot, boolean animate) {
        if (slot < 0 || slot >= SLOT_COUNT) slot = SLOT_HOME;
        applySelection(slot, animate, true);
    }

    private void applySelection(int slot, boolean animate, boolean fromUser) {
        selected = slot;
        Context c = getContext();
        String theme = ThemeManager.themeOf(c);
        boolean gxt = WidgetProvider.THEME_GXT.equals(theme);
        boolean m3 = WidgetProvider.THEME_M3.equals(theme);
        int textColor = m3 ? Glass.attr(c, R.attr.icityNavInactive, 0xFF44474E)
                : (gxt ? 0xFFB7C9D6 : 0xFF5F6368);
        int activeColor = Glass.accent(c);
        boolean changed = slot != lastSelected;
        boolean reduce = NavTransitions.isReducedMotion(c);
        for (int i = 0; i < SLOT_COUNT; i++) {
            TextView label = labels[i];
            ImageView icon = icons[i];
            View ind = indicators[i];
            if (label == null || ind == null) continue;
            boolean sel = i == slot;
            label.setTextColor(sel ? activeColor : textColor);
            label.setTypeface(m3 ? Typeface.create(sel ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL)
                    : (sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT));
            if (sel) {
                ind.setVisibility(View.VISIBLE);
                if (changed && !reduce) {
                    ind.setScaleX(0.5f);
                    ind.setScaleY(0.5f);
                    ind.animate().scaleX(1f).scaleY(1f).setDuration(280)
                            .setInterpolator(M3.spring()).start();
                    if (icon != null) {
                        icon.setScaleX(0.86f);
                        icon.setScaleY(0.86f);
                        icon.animate().scaleX(1f).scaleY(1f).setDuration(260)
                                .setInterpolator(M3.spring()).start();
                    }
                } else {
                    ind.animate().cancel();
                    ind.setScaleX(1f);
                    ind.setScaleY(1f);
                    if (icon != null) icon.setScaleX(1f);
                    if (icon != null) icon.setScaleY(1f);
                }
            } else {
                ind.animate().cancel();
                ind.setVisibility(View.INVISIBLE);
                if (icon != null) {
                    icon.animate().cancel();
                    icon.setScaleX(1f);
                    icon.setScaleY(1f);
                }
            }
        }
        lastSelected = slot;
    }

    public int getSelectedSlot() {
        return selected;
    }

    private int dip(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    public int preferredHeight() {
        return totalHeight;
    }

    /** 面板打开时让加号旋转成关闭态。 */
    public void setPlusOpen(boolean open) {
        plusButton.animate().cancel();
        plusButton.animate().rotation(open ? 45f : 0f).setDuration(open ? 220 : 180).start();
    }
}