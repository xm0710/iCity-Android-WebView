package com.icity.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ArgbEvaluator;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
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
 * - 材质（外观 → 导航栏 可切换）：
 *   「液态玻璃」默认，参照 Kyant0/AndroidLiquidGlass：采样导航栏后方页面内容做模糊 + 圆角折射，
 *   配镜面高光与主题色折射边（见 {@link LiquidGlassSurfaceDrawable}）；
 *   「经典胶囊」：稳定降级半透明材质（浅色 #F7F8FA / 深色 #11151C，约 88%~94%），
 *   顶部 1dp 高光 + 1dp 白色半透明描边（见 {@link NavSurfaceDrawable}），不做背景采样；
 * - 两种材质都不使用整条胶囊的投影（避免左下 / 右下出现发灰的阴影）；
 * - 选中态：胶囊内只有一枚可滑动的指示镜片（{@link GlassLensDrawable} 液态玻璃高光镜片 /
 *   经典胶囊的品牌色胶囊），不再给每个分类铺半透明底块；选中的图标与文字用实色主色，
 *   未选中项保持清晰的未选中色（约 82%~91% 不透明度），不再像"半模糊的按钮"；
 * - 动效（系统「移除动画」时全部关闭）：
 *   选中切换时镜片弹性滑行并随位移横向拉伸、纵向微收，抵达后回弹；新选中图标弹性放大；
 *   分类按下时内容回弹缩放；加号按下回弹缩放，打开面板时旋转 45° 收成「×」；
 * - 入口：预设四分类「首页 / 日记 / 灵感 / 设置」+ 中间 52dp 纯黑圆形「+」发布入口。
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

    // 外观 → 导航栏：液态玻璃（默认，采样后方内容 + 折射）/ 经典胶囊（稳定半透明底）
    public static final String PREF_NAV_STYLE = "icity_nav_style";
    public static final String STYLE_GLASS = "liquid_glass";
    public static final String STYLE_CLASSIC = "classic";

    public static String styleOf(Context c) {
        String v = c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE)
                .getString(PREF_NAV_STYLE, STYLE_GLASS);
        return STYLE_CLASSIC.equals(v) ? STYLE_CLASSIC : STYLE_GLASS;
    }

    public static void setStyle(Context c, String style) {
        c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE).edit()
                .putString(PREF_NAV_STYLE, STYLE_CLASSIC.equals(style) ? STYLE_CLASSIC : STYLE_GLASS)
                .apply();
    }

    public static String styleLabel(Context c) {
        return STYLE_CLASSIC.equals(styleOf(c)) ? "经典胶囊" : "液态玻璃";
    }

    /** v0.48：当前 UI 风格是否使用液态玻璃底栏（1 号 Expressive / 2 号液态玻璃；3/4/5 号改用各自材质，不采样背景）。 */
    public static boolean usesBackdrop(Context c) {
        return STYLE_GLASS.equals(styleOf(c)) && (UiStyle.isGlass(c) || UiStyle.isExpressive(c));
    }

    // 文档 §2.1：左右边距 12dp、底部边距 12dp + 安全区、高度 64~72dp、圆角 28dp
    public static final int MARGIN_DP = 12;
    private static final int CAPSULE_HEIGHT_DP = 68;
    public static final int TOTAL_HEIGHT_DP = 72;
    // v0.49.9：内容流向下滑动时收为图标缩略胶囊（68→54dp / 总高 72→58dp / 加号 52→44dp，隐藏文字）
    private static final int COMPACT_CAPSULE_HEIGHT_DP = 54;
    private static final int COMPACT_TOTAL_HEIGHT_DP = 58;
    private static final int COMPACT_PLUS_SIZE_DP = 44;
    private static final int RADIUS_DP = 28;
    private static final int PLUS_SIZE_DP = 52;
    private static final int CONTENT_EXTRA_DP = 16;

    // 未选中项保持清晰（避免叠在模糊玻璃上像"半模糊"）：图标约 91%、文字约 83% 不透明度
    private static final int ICON_ALPHA_OFF = 232;
    private static final int LABEL_ALPHA_OFF = 212;

    // 液态镜片滑行：欠阻尼弹簧（约 7% 过冲回弹，约 720ms 全程、约 400ms 抵达，比 v1.27 慢约一倍更好看清液态动效）
    private static final long LENS_MOVE_MS = 720L;
    private static final long TINT_MS = 480L;

    private final Listener listener;
    private final FrameLayout capsule;
    private final LinearLayout row;
    private final View indicator;
    private final FrameLayout[] items = new FrameLayout[SLOT_COUNT];
    private final FrameLayout[] contents = new FrameLayout[SLOT_COUNT];
    private final ImageView[] icons = new ImageView[SLOT_COUNT];
    private final TextView[] labels = new TextView[SLOT_COUNT];
    public final TextView plusButton;
    private final FrameLayout plusWrap;
    private final ImageView plusIcon;

    private int selected = SLOT_HOME;
    private int lastSelected = -1;
    private boolean indicatorReady = false;
    private boolean plusOpen = false;
    private boolean compact = false;
    private float compactFrac = 0f;
    private ValueAnimator compactAnim;
    private ValueAnimator indicatorAnim;
    private ValueAnimator tintAnim;
    private Bitmap backdrop;
    private int backdropPadPx;
    private LiquidGlassSurfaceDrawable glassDrawable;

    public BottomNavBar(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setClipChildren(false);
        setClipToPadding(false);

        // 悬浮胶囊：底部对齐，顶部留 4dp 给加号轻微上浮
        capsule = new FrameLayout(context);
        capsule.setClipChildren(false);
        capsule.setClipToOutline(true);
        capsule.setPadding(dip(6), dip(4), dip(6), dip(4));
        LayoutParams capLp = new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dip(CAPSULE_HEIGHT_DP), Gravity.BOTTOM);
        addView(capsule, capLp);

        // 选中镜片：先加入胶囊（位于分类行下方），液态玻璃风格为高光玻璃泡，经典胶囊为品牌色胶囊
        // 注意：FrameLayout 布局子 View 时已经加上父容器 paddingLeft/paddingTop，
        // 所以 topMargin 必须为 0；若再设 topMargin = paddingTop 会重复叠加，镜片下沉 4dp 顶到底部被圆角裁掉。
        indicator = new View(context);
        indicator.setVisibility(View.INVISIBLE);
        FrameLayout.LayoutParams indLp = new FrameLayout.LayoutParams(
                dip(40), dip(CAPSULE_HEIGHT_DP - 8));
        indLp.topMargin = 0;
        capsule.addView(indicator, indLp);

        row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        capsule.addView(row, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        row.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> syncIndicatorBounds());

        for (int i = 0; i < SLOT_COUNT; i++) {
            if (i == SLOT_INSPIRATION) {
                // 中间留白槽：给独立悬浮的「+」按钮让位
                View gap = new View(context);
                row.addView(gap, new LinearLayout.LayoutParams(0, 1, 1.16f));
            }
            final int slot = i;
            FrameLayout item = new FrameLayout(context);
            item.setClickable(true);
            item.setFocusable(true);
            item.setContentDescription(CATEGORY_LABELS[i]);
            item.setOnClickListener(v -> {
                if (this.listener != null) this.listener.onTabClick(slot);
            });

            FrameLayout content = new FrameLayout(context);
            LinearLayout stack = new LinearLayout(context);
            stack.setOrientation(LinearLayout.VERTICAL);
            stack.setGravity(Gravity.CENTER);
            ImageView icon = new ImageView(context);
            int iconSize = dip(23); // 文档 §2.2：图标 22~24dp
            stack.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));
            TextView label = new TextView(context);
            label.setText(CATEGORY_LABELS[i]);
            label.setTextSize(11); // 文档 §2.2：文字 10~11sp
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            stack.addView(label, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            content.addView(stack, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER));
            item.addView(content, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            // 按压反馈：内容回弹缩放（不拦截点击，返回 false 交给 view 自身处理）
            item.setOnTouchListener((v, ev) -> {
                int action = ev.getActionMasked();
                if (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_UP
                        && action != MotionEvent.ACTION_CANCEL) {
                    return false;
                }
                if (NavTransitions.isReducedMotion(getContext())) return false;
                if (action == MotionEvent.ACTION_DOWN) {
                    content.animate().cancel();
                    content.animate().scaleX(0.9f).scaleY(0.9f)
                            .setDuration(90).setInterpolator(M3.emphasized()).start();
                } else {
                    content.animate().scaleX(1f).scaleY(1f)
                            .setDuration(460).setInterpolator(M3.spring()).start();
                }
                return false;
            });

            row.addView(item, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            items[i] = item;
            contents[i] = content;
            icons[i] = icon;
            labels[i] = label;
        }

        // 中间发布按钮：52dp 纯黑圆形，悬浮于胶囊之上，中心与胶囊内其他图标区对齐
        plusWrap = new FrameLayout(context);
        plusWrap.setClipChildren(false);
        plusIcon = new ImageView(context);
        plusIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        plusIcon.setClickable(false);
        plusIcon.setFocusable(false);
        plusIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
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
        plusWrap.addView(plusButton, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // v0.49.5：加号用独立 ImageView 精确居中，避免 TextView compound drawable 在空文本时靠左绘制
        plusIcon.setImageResource(R.drawable.ic_v2_plus);
        plusWrap.addView(plusIcon, new FrameLayout.LayoutParams(dip(22), dip(22), Gravity.CENTER));
        int capTop = dip(TOTAL_HEIGHT_DP - CAPSULE_HEIGHT_DP);
        int plusTop = capTop + (dip(CAPSULE_HEIGHT_DP) - dip(PLUS_SIZE_DP)) / 2 - dip(2);
        LayoutParams plusLp = new LayoutParams(
                dip(PLUS_SIZE_DP), dip(PLUS_SIZE_DP), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        plusLp.topMargin = plusTop;
        addView(plusWrap, plusLp);

        // 加号按压反馈：按下缩小，抬起弹性回弹
        plusButton.setOnTouchListener((v, ev) -> {
            int action = ev.getActionMasked();
            if (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_UP
                    && action != MotionEvent.ACTION_CANCEL) {
                return false;
            }
            if (NavTransitions.isReducedMotion(getContext())) return false;
            if (action == MotionEvent.ACTION_DOWN) {
                plusButton.animate().cancel();
                plusIcon.animate().cancel();
                plusButton.animate().scaleX(0.84f).scaleY(0.84f)
                        .setDuration(90).setInterpolator(M3.emphasized()).start();
                plusIcon.animate().scaleX(0.84f).scaleY(0.84f)
                        .setDuration(90).setInterpolator(M3.emphasized()).start();
            } else {
                plusButton.animate().scaleX(1f).scaleY(1f)
                        .setDuration(500).setInterpolator(M3.spring()).start();
                plusIcon.animate().scaleX(1f).scaleY(1f)
                        .setDuration(500).setInterpolator(M3.spring()).start();
            }
            return false;
        });

        refreshTheme();
    }

    /** 重新读取当前主题/颜色/材质风格并刷新底栏（主题、颜色或外观→导航栏切换时调用）。 */
    public void refreshTheme() {
        Context c = getContext();
        boolean dark = Glass.isGxt(c);
        boolean m3 = Glass.isM3(c);

        int active = Glass.accent(c);
        applySurface(c, dark, active, m3);
        int inactive = Glass.attr(c, R.attr.icityNavInactive,
                dark ? 0xFF8B98A5 : 0xFF5F6368);
        int[] iconRes = {
                dark ? R.drawable.ic_home : R.drawable.ic_home_light,
                dark ? R.drawable.ic_diary : R.drawable.ic_diary_light,
                dark ? R.drawable.ic_inspiration : R.drawable.ic_inspiration_light,
                dark ? R.drawable.ic_settings : R.drawable.ic_settings_light
        };
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (items[i] == null) continue;
            items[i].setBackground(null); // 点击只做回弹缩放，不要灰黑色按压阴影/水波纹
            icons[i].setImageResource(iconRes[i]);
            labels[i].setText(CATEGORY_LABELS[i]);
        }
        stylePlus(dark);

        applySelection(selected, false, active, inactive);
        applyCompactFrame(compactFrac);
    }

    /** v0.49.9：内容流滚动时平滑收缩/恢复底栏（compact=true 隐藏文字，仅保留图标与加号）。 */
    public void setCompact(boolean compact, boolean animate) {
        if (this.compact == compact) return;
        this.compact = compact;
        final float target = compact ? 1f : 0f;
        if (compactAnim != null) {
            compactAnim.cancel();
            compactAnim = null;
        }
        if (!animate || NavTransitions.isReducedMotion(getContext())) {
            applyCompactFrame(target);
            return;
        }
        ValueAnimator anim = ValueAnimator.ofFloat(compactFrac, target);
        anim.setDuration(compact ? 220L : 260L);
        anim.setInterpolator(M3.emphasized());
        anim.addUpdateListener(a -> applyCompactFrame((float) a.getAnimatedValue()));
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (compactAnim != animation) return;
                compactAnim = null;
                applyCompactFrame(target);
            }
        });
        compactAnim = anim;
        anim.start();
    }

    public boolean isCompact() {
        return compact;
    }

    /** 按 0..1 进度插值胶囊高度、加号尺寸与文字透明度；不改布局顺序和点击逻辑。 */
    private void applyCompactFrame(float f) {
        compactFrac = Math.max(0f, Math.min(1f, f));
        int capH = Math.round(dip(CAPSULE_HEIGHT_DP)
                + (dip(COMPACT_CAPSULE_HEIGHT_DP) - dip(CAPSULE_HEIGHT_DP)) * compactFrac);
        int totalH = Math.round(dip(TOTAL_HEIGHT_DP)
                + (dip(COMPACT_TOTAL_HEIGHT_DP) - dip(TOTAL_HEIGHT_DP)) * compactFrac);
        int plusSize = Math.round(dip(PLUS_SIZE_DP)
                + (dip(COMPACT_PLUS_SIZE_DP) - dip(PLUS_SIZE_DP)) * compactFrac);

        LayoutParams capLp = (LayoutParams) capsule.getLayoutParams();
        if (capLp != null && capLp.height != capH) {
            capLp.height = capH;
            capsule.setLayoutParams(capLp);
        }
        LayoutParams plusLp = (LayoutParams) plusWrap.getLayoutParams();
        if (plusLp != null) {
            int capTop = Math.max(0, totalH - capH);
            int plusTop = capTop + (capH - plusSize) / 2 - dip(2);
            if (plusLp.width != plusSize || plusLp.height != plusSize || plusLp.topMargin != plusTop) {
                plusLp.width = plusSize;
                plusLp.height = plusSize;
                plusLp.topMargin = plusTop;
                plusWrap.setLayoutParams(plusLp);
            }
        }
        ViewGroup.LayoutParams navLp = getLayoutParams();
        if (navLp != null && navLp.height != totalH) {
            navLp.height = totalH;
            setLayoutParams(navLp);
        }
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (labels[i] == null || contents[i] == null) continue;
            labels[i].setAlpha(1f - compactFrac);
            labels[i].setVisibility(compactFrac >= 0.999f ? View.INVISIBLE : View.VISIBLE);
            // 文字仍占位，图标轻移使视觉中心回到缩略胶囊中线
            contents[i].setTranslationY(dip(6) * compactFrac);
        }
        ViewGroup.LayoutParams indLp = indicator.getLayoutParams();
        if (indLp instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) indLp;
            int indH = Math.max(0, capH - capsule.getPaddingTop() - capsule.getPaddingBottom());
            if (lp.height != indH) {
                lp.height = indH;
                indicator.setLayoutParams(lp);
            }
        }
        if (indicatorAnim == null || !indicatorAnim.isRunning()) {
            snapIndicatorTo(selected);
        }
    }

    /** 按「外观 → 导航栏」+ 当前 UI 风格套用胶囊与选中镜片；所有材质都不加投影。 */
    private void applySurface(Context c, boolean dark, int active, boolean m3) {
        float density = c.getResources().getDisplayMetrics().density;
        String ui = UiStyle.current(c);
        if (STYLE_GLASS.equals(styleOf(c)) && (UiStyle.isGlass(c) || UiStyle.isExpressive(c))) {
            glassDrawable = new LiquidGlassSurfaceDrawable(
                    density, dark, active, RADIUS_DP, backdrop, backdropPadPx);
            capsule.setBackground(glassDrawable);
            indicator.setBackground(new GlassLensDrawable(density, dark, active));
        } else if (UiStyle.isIcity(c)) {
            // iCity 原版风：白色底栏 + 极细浅灰蓝描边，选中镜片为淡天蓝
            glassDrawable = null;
            capsule.setBackground(flatCapsule(c, 0xFFFFFFFF, 0xFFE4E8EF, 1f, 0f, 0f));
            indicator.setBackground(flatCapsule(c,
                    Glass.attr(c, R.attr.icityPrimaryContainer, 0xFFDDEEFD), 0, 0f, 0f, 0f));
        } else if (UiStyle.isEditorial(c)) {
            // 3 号 极简杂志：暖纸底 + 墨色细线胶囊，选中镜片为浅米色
            glassDrawable = null;
            capsule.setBackground(flatCapsule(c, 0xFFFFFDF8, 0xFF1B1A17, 1.1f, 0f, 0f));
            indicator.setBackground(flatCapsule(c, 0xFFEFE9DC, 0, 0f, 0f, 0f));
        } else if (UiStyle.isBento(c)) {
            // 4 号 Bento：纯白卡片胶囊 + 蓝灰细边，选中镜片为奶油黄便当块
            glassDrawable = null;
            capsule.setBackground(flatCapsule(c, 0xFFFFFFFF, 0xFFDCE2EE, 1f, 0f, 0f));
            indicator.setBackground(flatCapsule(c,
                    Glass.attr(c, R.attr.icitySecondaryContainer, 0xFFFFF0C7), 0, 0f, 0f, 0f));
        } else if (UiStyle.isJournal(c)) {
            // 5 号 手账：奶油底 + 暖棕虚线贴纸边，选中镜片为浅杏色
            glassDrawable = null;
            capsule.setBackground(flatCapsule(c, 0xFFFFFBF1, 0xFFD9C3A0, 1.4f, 7f, 4f));
            indicator.setBackground(flatCapsule(c, 0xFFF3E4CB, 0, 0f, 0f, 0f));
        } else {
            glassDrawable = null;
            capsule.setBackground(new NavSurfaceDrawable(density, dark, RADIUS_DP));
            int pillColor = UiStyle.isExpressive(c) || UiStyle.isBento(c) || m3
                    ? Glass.attr(c, R.attr.icityPrimaryContainer, 0xFFD6E3FF)
                    : withAlpha(active, dark ? 0x33 : 0x22);
            indicator.setBackground(pillDrawable(pillColor, dark));
        }
        capsule.setElevation(0f);
        capsule.setTranslationZ(0f);
    }

    /** 实体胶囊（可带普通边或虚线边；dashDp=0 为实线）。 */
    private Drawable flatCapsule(Context c, int fill, int stroke, float strokeDp,
                                 float dashDp, float gapDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(dip(RADIUS_DP));
        if (stroke != 0 && strokeDp > 0f) {
            if (dashDp > 0f) {
                g.setStroke(Math.max(1, dip((int) Math.ceil(strokeDp))), stroke,
                        Math.max(1, dip((int) Math.ceil(dashDp))), Math.max(1, dip((int) Math.ceil(gapDp))));
            } else {
                g.setStroke(Math.max(1, dip((int) Math.ceil(strokeDp))), stroke);
            }
        }
        return g;
    }

    /** 导航栏后方页面的模糊采样（液态玻璃用；由 MainActivity 在页面内容变化时更新）。 */
    void setBackdropBitmap(Bitmap bitmap, int padPx) {
        backdrop = bitmap;
        backdropPadPx = padPx;
        if (glassDrawable != null) glassDrawable.setBackdrop(bitmap, padPx);
    }

    /** 背景采样被释放时调用（退出页面 / 切换为经典胶囊）。 */
    void clearBackdrop() {
        backdrop = null;
        if (glassDrawable != null) glassDrawable.setBackdrop(null, 0);
    }

    View capsuleView() {
        return capsule;
    }

    /** 加号面板展开 / 收起：展开时「+」旋转成「×」，收起转回。 */
    public void setPlusOpen(boolean open) {
        if (plusOpen == open) return;
        plusOpen = open;
        float target = open ? 45f : 0f;
        if (NavTransitions.isReducedMotion(getContext())) {
            plusWrap.animate().cancel();
            plusWrap.setRotation(target);
            return;
        }
        plusWrap.animate().cancel();
        plusWrap.animate().rotation(target).setDuration(open ? 460 : 370)
                .setInterpolator(open ? M3.spring() : M3.emphasized()).start();
    }

    /** 选中某个分类入口（点击或标签切换时调用，只更新选中态与镜片位置，不改变布局）。 */
    public void setSelectedSlot(int slot, boolean animate) {
        if (slot < 0 || slot >= SLOT_COUNT) slot = SLOT_HOME;
        Context c = getContext();
        boolean dark = Glass.isGxt(c);
        int active = Glass.accent(c);
        int inactive = Glass.attr(c, R.attr.icityNavInactive,
                dark ? 0xFF8B98A5 : 0xFF5F6368);
        applySelection(slot, animate, active, inactive);
    }

    private void stylePlus(boolean dark) {
        Context c = getContext();
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(UiStyle.plusBg(c));
        // 不加按压水波纹：点按时只做缩放回弹，避免纯黑圆上蒙一层灰影
        plusButton.setBackground(circle);
        plusButton.setTextColor(UiStyle.plusFg(c));
        // v0.48：加号由文字符号换成圆角矢量图标（展开时整块旋转 45° 收成 ×）
        AppIcons.setIconOnly(plusButton, R.drawable.ic_v2_plus, UiStyle.plusFg(c), 22);
        plusButton.setCompoundDrawables(null, null, null, null);
        plusIcon.setImageResource(R.drawable.ic_v2_plus);
        plusIcon.setColorFilter(UiStyle.plusFg(c), PorterDuff.Mode.SRC_IN);
        plusButton.setElevation(0f);
        plusButton.setTranslationZ(0f);
    }

    private void applySelection(int slot, boolean animate, int active, int inactive) {
        Context c = getContext();
        boolean m3 = Glass.isM3(c);
        boolean reduce = NavTransitions.isReducedMotion(c);
        boolean changed = slot != lastSelected;
        int prev = lastSelected;
        selected = slot;

        int iconOn = active;
        int labelOn = active;
        int iconOff = withAlpha(inactive, ICON_ALPHA_OFF);
        int labelOff = withAlpha(inactive, LABEL_ALPHA_OFF);

        boolean crossfade = animate && changed && !reduce && prev >= 0 && prev < SLOT_COUNT;
        if (crossfade) cancelTint();

        for (int i = 0; i < SLOT_COUNT; i++) {
            boolean sel = i == slot;
            items[i].setSelected(sel);
            labels[i].setSelected(sel);
            labels[i].setTypeface(UiStyle.typeface(c, false, sel));
            if (crossfade && i != slot && i != prev) {
                applyItemTint(i, iconOff, labelOff);
            } else if (!crossfade) {
                applyItemTint(i, sel ? iconOn : iconOff, sel ? labelOn : labelOff);
            }
            if (sel) {
                iconPop(i, animate && changed && !reduce);
            } else {
                icons[i].animate().cancel();
                icons[i].setScaleX(1f);
                icons[i].setScaleY(1f);
                if (contents[i] != null) {
                    contents[i].animate().cancel();
                    contents[i].setScaleX(1f);
                    contents[i].setScaleY(1f);
                }
            }
        }

        lastSelected = slot;

        if (crossfade) {
            startTintCrossfade(prev, slot, iconOn, iconOff, labelOn, labelOff);
        }

        if (changed) {
            if (animate && !reduce && indicatorReady) {
                animateIndicatorTo(slot);
            } else {
                cancelIndicatorAnim();
                snapIndicatorTo(slot);
            }
        } else if (indicatorAnim == null || !indicatorAnim.isRunning()) {
            snapIndicatorTo(slot);
        }
    }

    /** 选中图标弹性放大：轻量回弹，不让文字跟着抖动；系统关闭动画时直接到终态。 */
    private void iconPop(int index, boolean animate) {
        ImageView icon = icons[index];
        icon.animate().cancel();
        if (!animate) {
            icon.setScaleX(1f);
            icon.setScaleY(1f);
            return;
        }
        icon.setScaleX(0.84f);
        icon.setScaleY(0.84f);
        icon.animate().scaleX(1f).scaleY(1f).setDuration(520)
                .setInterpolator(M3.spring()).start();
    }

    private void applyItemTint(int index, int iconColor, int labelColor) {
        icons[index].setColorFilter(iconColor, PorterDuff.Mode.SRC_IN);
        labels[index].setTextColor(labelColor);
    }

    /** 选中切换时旧项主色淡出、新项主色淡入，和镜片滑行同步。 */
    private void startTintCrossfade(int prev, int next, int iconOn, int iconOff,
                                    int labelOn, int labelOff) {
        final ArgbEvaluator ev = new ArgbEvaluator();
        final ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        tintAnim = anim;
        anim.setDuration(TINT_MS);
        anim.setInterpolator(M3.emphasized());
        anim.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            applyItemTint(prev, (Integer) ev.evaluate(f, iconOn, iconOff),
                    (Integer) ev.evaluate(f, labelOn, labelOff));
            applyItemTint(next, (Integer) ev.evaluate(f, iconOff, iconOn),
                    (Integer) ev.evaluate(f, labelOff, labelOn));
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                if (tintAnim != a) return;
                tintAnim = null;
                applyItemTint(prev, iconOff, labelOff);
                applyItemTint(next, iconOn, labelOn);
            }
        });
        anim.start();
    }

    private void cancelTint() {
        if (tintAnim != null) {
            ValueAnimator a = tintAnim;
            tintAnim = null;
            a.cancel();
        }
    }

    private void syncIndicatorBounds() {
        if (items[selected] == null) return;
        int itemW = items[selected].getWidth();
        int capH = capsule.getHeight();
        if (itemW <= 0 || capH <= 0) return;
        int inset = dip(3);
        int w = Math.max(0, itemW - inset * 2);
        int h = Math.max(0, capH - capsule.getPaddingTop() - capsule.getPaddingBottom());
        ViewGroup.LayoutParams raw = indicator.getLayoutParams();
        if (raw instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) raw;
            if (lp.width != w || lp.height != h || lp.topMargin != 0) {
                lp.width = w;
                lp.height = h;
                lp.topMargin = 0;
                indicator.setLayoutParams(lp);
            }
        }
        indicatorReady = true;
        if (indicatorAnim == null || !indicatorAnim.isRunning()) {
            snapIndicatorTo(selected);
        }
    }

    /**
     * 镜片在胶囊内的目标 X（translationX）。
     * 镜片的布局左缘已由 FrameLayout 自动加上胶囊 paddingLeft（与 row.getLeft() 相同），
     * 因此这里只补 row 与镜片布局原点的差值 + 分类项在 row 内的偏移 + 左右缩进，不能再重复加 row.getLeft()。
     */
    private float targetX(int slot) {
        if (items[slot] == null) return 0f;
        int inset = dip(3);
        return (row.getLeft() - indicator.getLeft()) + items[slot].getLeft() + inset;
    }

    private void snapIndicatorTo(int slot) {
        if (indicator == null) return;
        indicator.setVisibility(View.VISIBLE);
        indicator.setTranslationX(targetX(slot));
        indicator.setScaleX(1f);
        indicator.setScaleY(1f);
    }

    private void cancelIndicatorAnim() {
        if (indicatorAnim != null) {
            ValueAnimator a = indicatorAnim;
            indicatorAnim = null;
            a.cancel();
        }
        if (indicator != null) {
            indicator.setScaleX(1f);
            indicator.setScaleY(1f);
        }
    }

    /** 镜片弹性滑行：位移走欠阻尼弹簧，途中横向拉伸、纵向微收，抵达后回弹到原形。 */
    private void animateIndicatorTo(int slot) {
        if (!indicatorReady) {
            snapIndicatorTo(slot);
            return;
        }
        final float from = indicator.getTranslationX();
        final float to = targetX(slot);
        if (Math.abs(to - from) < 0.5f) {
            cancelIndicatorAnim();
            snapIndicatorTo(slot);
            return;
        }
        cancelIndicatorAnim();
        indicator.setVisibility(View.VISIBLE);
        final ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        indicatorAnim = anim;
        anim.setDuration(LENS_MOVE_MS);
        anim.setInterpolator(new LiquidSpring(0.64f, 15.5f));
        anim.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            float x = from + (to - from) * f;
            float u = Math.min(1f, a.getCurrentPlayTime() / (float) LENS_MOVE_MS);
            float stretch = (float) Math.sin(Math.PI * u);
            indicator.setTranslationX(x);
            indicator.setScaleX(1f + 0.10f * stretch);
            indicator.setScaleY(1f - 0.045f * stretch);
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                if (indicatorAnim != a) return;
                indicatorAnim = null;
                indicator.setTranslationX(to);
                indicator.setScaleX(1f);
                indicator.setScaleY(1f);
            }
        });
        anim.start();
    }

    private Drawable pillDrawable(int color, boolean dark) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dip(999));
        g.setColor(color);
        g.setStroke(Math.max(1, dip(1)), dark ? 0x26FFFFFF : 0x66FFFFFF);
        return g;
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

    @Override
    protected void onDetachedFromWindow() {
        if (compactAnim != null) {
            compactAnim.cancel();
            compactAnim = null;
        }
        cancelIndicatorAnim();
        cancelTint();
        super.onDetachedFromWindow();
    }

    private int dip(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /**
     * 欠阻尼弹簧插值（阶跃响应）：ζ=0.64、ω=15.5 rad/s，约 7% 过冲后 720ms 内稳定，
     * 比 OvershootInterpolator 更接近真实液态回弹。
     */
    private static final class LiquidSpring implements TimeInterpolator {
        private final float zeta;
        private final float omega;

        LiquidSpring(float zeta, float omega) {
            this.zeta = zeta;
            this.omega = omega;
        }

        @Override
        public float getInterpolation(float t) {
            if (t <= 0f) return 0f;
            if (t >= 1f) return 1f;
            double wd = omega * Math.sqrt(1.0 - zeta * zeta);
            double decay = Math.exp(-zeta * omega * t);
            double x = 1.0 - decay * (Math.cos(wd * t) + (zeta * omega / wd) * Math.sin(wd * t));
            return (float) x;
        }
    }
}
