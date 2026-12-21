package com.icity.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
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
 * 悬浮液态玻璃底部导航栏（按《iCity 悬浮液态玻璃底部导航栏开发文档》P1~P3 实现）。
 *
 * - 独立组件，叠在页面宿主之上，不占页面布局高度；路由/点击仍由 MainActivity 的
 *   ActionConfig / ActionExecutor 与 TabHostController 处理，本类不重写导航逻辑；
 * - 容器：左右 12dp、底部 12dp + 系统导航栏安全区（由 MainActivity 设置边距），
 *   胶囊高度 68dp（文档 64~72dp）、圆角 28dp；
 * - 材质：方案 C 稳定降级半透明材质（浅色 #F7F8FA / 深色 #11151C，约 88%~94%），
 *   顶部 1dp 高光 + 1dp 白色半透明描边 + 柔和阴影（见 {@link NavSurfaceDrawable}），
 *   不截取 WebView 做模糊源；
 * - 入口：预设四分类「首页 / 日记 / 灵感 / 设置」+ 中间 52dp 纯黑圆形「+」发布入口；
 * - 选中的分类项使用品牌色胶囊背景 + 主色图标文字；未选中项约 68% 不透明度；
 * - 选中切换带轻量弹性反馈，系统「移除动画」时自动关闭。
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
    private static final String[] CATEGORY_LABELS = {"首页", "日记", "灵感", "设置"};

    // 文档 §2.1：左右边距 12dp、底部边距 12dp + 安全区、高度 64~72dp、圆角 28dp
    public static final int MARGIN_DP = 12;
    private static final int CAPSULE_HEIGHT_DP = 68;
    public static final int TOTAL_HEIGHT_DP = 72;
    private static final int RADIUS_DP = 28;
    private static final int PLUS_SIZE_DP = 52;
    private static final int CONTENT_EXTRA_DP = 16;

    private final Listener listener;
    private final LinearLayout capsule;
    private final FrameLayout[] items = new FrameLayout[SLOT_COUNT];
    private final View[] pillViews = new View[SLOT_COUNT];
    private final ImageView[] icons = new ImageView[SLOT_COUNT];
    private final TextView[] labels = new TextView[SLOT_COUNT];
    public final TextView plusButton;

    private int selected = SLOT_HOME;
    private int lastSelected = -1;

    public BottomNavBar(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setClipChildren(false);
        setClipToPadding(false);

        // 悬浮胶囊：底部对齐，顶部留 4dp 给加号轻微上浮与阴影
        capsule = new LinearLayout(context);
        capsule.setOrientation(LinearLayout.HORIZONTAL);
        capsule.setGravity(Gravity.CENTER_VERTICAL);
        capsule.setPadding(dip(6), dip(4), dip(6), dip(4));
        capsule.setClipToOutline(true);
        LayoutParams capLp = new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dip(CAPSULE_HEIGHT_DP), Gravity.BOTTOM);
        addView(capsule, capLp);

        for (int i = 0; i < SLOT_COUNT; i++) {
            if (i == SLOT_INSPIRATION) {
                // 中间留白槽：给独立悬浮的「+」按钮让位
                View gap = new View(context);
                capsule.addView(gap, new LinearLayout.LayoutParams(0, 1, 1.16f));
            }
            final int slot = i;
            FrameLayout item = new FrameLayout(context);
            item.setClickable(true);
            item.setFocusable(true);
            item.setContentDescription(CATEGORY_LABELS[i]);
            item.setOnClickListener(v -> {
                if (this.listener != null) this.listener.onTabClick(slot);
            });

            View pill = new View(context);
            pill.setVisibility(View.INVISIBLE);
            FrameLayout.LayoutParams pillLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            pillLp.setMargins(dip(3), dip(4), dip(3), dip(4));
            item.addView(pill, pillLp);

            LinearLayout content = new LinearLayout(context);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setGravity(Gravity.CENTER);
            ImageView icon = new ImageView(context);
            int iconSize = dip(23); // 文档 §2.2：图标 22~24dp
            content.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));
            TextView label = new TextView(context);
            label.setText(CATEGORY_LABELS[i]);
            label.setTextSize(11); // 文档 §2.2：文字 10~11sp
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            content.addView(label, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            item.addView(content, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER));

            capsule.addView(item, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            items[i] = item;
            pillViews[i] = pill;
            icons[i] = icon;
            labels[i] = label;
        }

        // 中间发布按钮：52dp 纯黑圆形，悬浮于胶囊之上，中心与胶囊内其他图标区对齐
        plusButton = new TextView(context);
        plusButton.setText("+");
        plusButton.setTextSize(28);
        plusButton.setGravity(Gravity.CENTER);
        plusButton.setIncludeFontPadding(false);
        plusButton.setPadding(0, 0, 0, dip(2));
        plusButton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        plusButton.setTextColor(0xFFFFFFFF);
        plusButton.setContentDescription("发布或保存灵感");
        plusButton.setClickable(true);
        plusButton.setFocusable(true);
        int capTop = dip(TOTAL_HEIGHT_DP - CAPSULE_HEIGHT_DP);
        int plusTop = capTop + (dip(CAPSULE_HEIGHT_DP) - dip(PLUS_SIZE_DP)) / 2 - dip(2);
        LayoutParams plusLp = new LayoutParams(
                dip(PLUS_SIZE_DP), dip(PLUS_SIZE_DP), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        plusLp.topMargin = plusTop;
        addView(plusButton, plusLp);

        refreshTheme();
    }

    /** 重新读取当前主题/颜色并刷新材质与选中态（主题或颜色变化时由 MainActivity 调用）。 */
    public void refreshTheme() {
        Context c = getContext();
        boolean dark = Glass.isGxt(c);
        boolean m3 = Glass.isM3(c);

        Drawable surface = new NavSurfaceDrawable(
                c.getResources().getDisplayMetrics().density, dark, RADIUS_DP);
        capsule.setBackground(surface);
        capsule.setElevation(dip(10));

        int active = Glass.accent(c);
        int inactive = Glass.attr(c, R.attr.icityNavInactive,
                dark ? 0xFF8B98A5 : 0xFF5F6368);
        int pillColor = m3 ? Glass.attr(c, R.attr.icityPrimaryContainer, 0xFFD6E3FF)
                : withAlpha(active, dark ? 0x33 : 0x22);
        int[] iconRes = {
                dark ? R.drawable.ic_home : R.drawable.ic_home_light,
                dark ? R.drawable.ic_diary : R.drawable.ic_diary_light,
                dark ? R.drawable.ic_inspiration : R.drawable.ic_inspiration_light,
                dark ? R.drawable.ic_settings : R.drawable.ic_settings_light
        };
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (items[i] == null) continue;
            items[i].setBackground(itemRipple(dark, active));
            pillViews[i].setBackground(pillDrawable(pillColor, dark));
            icons[i].setImageResource(iconRes[i]);
            labels[i].setText(CATEGORY_LABELS[i]);
        }
        stylePlus(dark);

        int[] colors = {active, inactive, pillColor};
        applySelection(selected, false, false, colors);
    }

    /** 选中某个分类入口（点击或标签切换时调用，只更新选中态，不改变布局）。 */
    public void setSelectedSlot(int slot, boolean animate) {
        if (slot < 0 || slot >= SLOT_COUNT) slot = SLOT_HOME;
        Context c = getContext();
        boolean dark = Glass.isGxt(c);
        boolean m3 = Glass.isM3(c);
        int active = Glass.accent(c);
        int inactive = Glass.attr(c, R.attr.icityNavInactive,
                dark ? 0xFF8B98A5 : 0xFF5F6368);
        int pillColor = m3 ? Glass.attr(c, R.attr.icityPrimaryContainer, 0xFFD6E3FF)
                : withAlpha(active, dark ? 0x33 : 0x22);
        applySelection(slot, animate, true, new int[]{active, inactive, pillColor});
    }

    private void stylePlus(boolean dark) {
        int ripple = dark ? 0x40FFFFFF : 0x38FFFFFF;
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0xFF000000);
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(0xFFFFFFFF);
        RippleDrawable bg = new RippleDrawable(ColorStateList.valueOf(ripple), circle, mask);
        plusButton.setBackground(bg);
        plusButton.setTextColor(0xFFFFFFFF);
        plusButton.setElevation(dip(12));
    }

    private void applySelection(int slot, boolean animate, boolean fromUser, int[] colors) {
        int active = colors[0];
        int inactive = colors[1];
        Context c = getContext();
        boolean m3 = Glass.isM3(c);
        boolean changed = slot != lastSelected;
        boolean reduce = NavTransitions.isReducedMotion(c);
        selected = slot;
        for (int i = 0; i < SLOT_COUNT; i++) {
            boolean sel = i == slot;
            if (labels[i] == null) continue;
            labels[i].setTextColor(sel ? active : withAlpha(inactive, 176));
            labels[i].setTypeface(m3
                    ? Typeface.create(sel ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL)
                    : (sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT));
            icons[i].setImageAlpha(sel ? 255 : 174);
            View pill = pillViews[i];
            ImageView icon = icons[i];
            pill.setVisibility(sel ? View.VISIBLE : View.INVISIBLE);
            if (sel && animate && changed && !reduce) {
                pill.setAlpha(0f);
                pill.setScaleX(0.86f);
                pill.setScaleY(0.86f);
                pill.animate().alpha(1f).scaleX(1f).scaleY(1f)
                        .setDuration(220).setInterpolator(M3.spring()).start();
                icon.setScaleX(0.88f);
                icon.setScaleY(0.88f);
                icon.animate().scaleX(1f).scaleY(1f)
                        .setDuration(220).setInterpolator(M3.spring()).start();
            } else {
                pill.animate().cancel();
                icon.animate().cancel();
                pill.setAlpha(1f);
                pill.setScaleX(1f);
                pill.setScaleY(1f);
                icon.setScaleX(1f);
                icon.setScaleY(1f);
            }
        }
        lastSelected = slot;
    }

    private Drawable pillDrawable(int color, boolean dark) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dip(999));
        g.setColor(color);
        g.setStroke(Math.max(1, dip(1)), dark ? 0x26FFFFFF : 0x66FFFFFF);
        return g;
    }

    private Drawable itemRipple(boolean dark, int active) {
        int ripple = withAlpha(active, dark ? 0x33 : 0x24);
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setCornerRadius(dip(999));
        mask.setColor(0xFFFFFFFF);
        return new RippleDrawable(ColorStateList.valueOf(ripple), null, mask);
    }

    private static int withAlpha(int color, int alpha) {
        return ((alpha & 0xFF) << 24) | (color & 0x00FFFFFF);
    }

    /** 整个悬浮导航组件的高度（含加号上浮占位，不含底部边距与安全区）。 */
    public int preferredHeight() {
        return dip(TOTAL_HEIGHT_DP);
    }

    /** 页面内容底部留白 = 导航高度 + 底部边距 + 额外 16dp（文档 §2.3；安全区由调用方另加）。 */
    public int contentBottomInset() {
        return dip(TOTAL_HEIGHT_DP + MARGIN_DP + CONTENT_EXTRA_DP);
    }

    int getSelectedSlot() {
        return selected;
    }

    private int dip(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
