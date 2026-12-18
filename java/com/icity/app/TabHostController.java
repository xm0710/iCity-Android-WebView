package com.icity.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

/**
 * 底部标签宿主（v1.9）：把「首页 / 日记 / 设置」当作三个并列的顶层页面，而不是压栈页面。
 *
 * - 三个页面由 {@link Provider} 首次选中时懒创建，之后一直保留在内存（不销毁、不重建），
 *   滚动位置、WebView 状态、日记同步进度、账号卡片等临时状态在标签间来回切换时都不丢；
 * - 选中状态只在宿主内切换，不写返回栈、不启动新 Activity；
 * - 切换动画（{@link #DURATION_MS} 260ms，标准缓动 PathInterpolator(0.4, 0, 0.2, 1)）：
 *   目标标签索引更大（向右切）：新页从右侧轻微滑入（+28dp → 0），旧页向左小幅视差移动
 *   （0 → -12dp）并叠加黑色遮罩轻微变暗（0 → 0.18）；
 *   目标标签索引更小（向左切）：完全镜像（新页从左侧滑入，旧页向右小幅移动并变暗）；
 *   两页动画期间同时可见；旧页只做小幅移动与变暗，不整页滑走；新页不做缩放/淡入。
 * - 底栏由外部监听 {@link Listener#onTabSelected(int)} 只更新选中态，不参与页面滑动；
 * - 连续快速点击：先让上一次动画立即收敛到终点，再从当前选中标签开始新动画，
 *   不会出现动画错乱或页面状态丢失。
 */
public final class TabHostController {

    public static final int TAB_COUNT = 3;
    public static final long DURATION_MS = 260L;
    public static final float SLIDE_DP = 28f;     // 新页进入位移（轻微）
    public static final float PARALLAX_DP = 12f;  // 旧页视差位移
    public static final float DIM_ALPHA = 0.18f;  // 旧页轻微变暗（黑色遮罩）

    public interface Provider {
        View createPage(int tab);
    }

    public interface Listener {
        void onTabSelected(int tab);
    }

    private static final class Page {
        final FrameLayout wrap;
        final View content;
        final View dim;

        Page(FrameLayout wrap, View content, View dim) {
            this.wrap = wrap;
            this.content = content;
            this.dim = dim;
        }
    }

    private final Activity activity;
    private final FrameLayout host;
    private final Provider provider;
    private final Listener listener;
    private final Page[] pages = new Page[TAB_COUNT];

    private int currentTab = 0;
    private ValueAnimator anim;
    private Page animOld;
    private Page animNew;

    public TabHostController(Activity activity, FrameLayout host, Provider provider, Listener listener) {
        this.activity = activity;
        this.host = host;
        this.provider = provider;
        this.listener = listener;
    }

    public int getCurrentTab() {
        return currentTab;
    }

    /** 返回某个标签已创建的内容视图（未创建返回 null）。 */
    public View getPageContent(int tab) {
        return pages[tab] == null ? null : pages[tab].content;
    }

    /** 不带动画直接选中（首次进入 / 外部入口落页 / ProcessDeath 恢复）。 */
    public void snapTo(int tab) {
        if (tab < 0 || tab >= TAB_COUNT) return;
        completeAnim();
        Page target = ensure(tab);
        currentTab = tab;
        for (int i = 0; i < TAB_COUNT; i++) {
            Page p = pages[i];
            if (p == null) continue;
            resetTransform(p);
            p.wrap.setVisibility(i == tab ? View.VISIBLE : View.GONE);
        }
        if (target != null) target.wrap.bringToFront();
        if (listener != null) listener.onTabSelected(tab);
    }

    /**
     * 切换标签。@param animate true = 播放方向化切换动画（方向由当前索引与目标索引比较决定）。
     */
    public void selectTab(int tab, boolean animate) {
        if (tab < 0 || tab >= TAB_COUNT) return;
        if (tab == currentTab && anim == null) {
            if (listener != null) listener.onTabSelected(tab);
            return;
        }
        if (anim != null) completeAnim(); // 动画中再次点击：先收敛到上一目标
        if (tab == currentTab) {
            if (listener != null) listener.onTabSelected(tab);
            return;
        }
        Page oldP = pages[currentTab];
        Page newP = ensure(tab);
        final int oldIndex = currentTab;
        currentTab = tab;
        // 底栏只更新选中状态，不参与页面滑动
        if (listener != null) listener.onTabSelected(tab);
        if (!animate || oldP == null || newP == null || oldP == newP
                || NavTransitions.isReducedMotion(activity)) {
            hideAllExcept(tab);
            return;
        }
        animateSwitch(oldP, newP, tab > oldIndex);
    }

    private void animateSwitch(final Page oldP, final Page newP, boolean forward) {
        oldP.wrap.setVisibility(View.VISIBLE);
        newP.wrap.setVisibility(View.VISIBLE);
        resetTransform(oldP);
        resetTransform(newP);
        newP.wrap.bringToFront();

        final float slide = dp(SLIDE_DP);
        final float parallax = dp(PARALLAX_DP);
        final float dir = forward ? 1f : -1f;
        // 目标索引更大：新页从右侧滑入、旧页向左视差；更小：完全镜像
        newP.wrap.setTranslationX(dir * slide);
        oldP.dim.setAlpha(0f);

        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(DURATION_MS);
        va.setInterpolator(new PathInterpolator(0.4f, 0f, 0.2f, 1f)); // 标准缓动（无弹跳）
        va.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            newP.wrap.setTranslationX(dir * slide * (1f - t));
            oldP.wrap.setTranslationX(-dir * parallax * t);
            oldP.dim.setAlpha(DIM_ALPHA * t);
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                if (anim != a) return;
                anim = null;
                animOld = null;
                animNew = null;
                resetTransform(oldP);
                oldP.wrap.setVisibility(View.GONE);
                resetTransform(newP);
                newP.wrap.setVisibility(View.VISIBLE);
            }
        });
        animOld = oldP;
        animNew = newP;
        anim = va;
        va.start();
    }

    /** 立即收敛正在运行的切换动画（供连续快速点击 / snapTo 使用）。 */
    private void completeAnim() {
        if (anim != null) {
            ValueAnimator a = anim;
            anim = null;
            a.removeAllUpdateListeners();
            a.removeAllListeners();
            a.cancel();
        }
        if (animOld != null) {
            resetTransform(animOld);
            animOld.wrap.setVisibility(View.GONE);
            animOld = null;
        }
        if (animNew != null) {
            resetTransform(animNew);
            animNew.wrap.setVisibility(View.VISIBLE);
            animNew = null;
        }
    }

    private void hideAllExcept(int tab) {
        for (int i = 0; i < TAB_COUNT; i++) {
            Page p = pages[i];
            if (p == null) continue;
            resetTransform(p);
            p.wrap.setVisibility(i == tab ? View.VISIBLE : View.GONE);
        }
        Page target = pages[tab];
        if (target != null) target.wrap.bringToFront();
    }

    private void resetTransform(Page p) {
        p.wrap.setTranslationX(0f);
        p.wrap.setAlpha(1f);
        p.dim.setAlpha(0f);
    }

    private Page ensure(int tab) {
        if (pages[tab] != null) return pages[tab];
        View content = provider.createPage(tab);
        if (content == null) return null;
        FrameLayout wrap = new FrameLayout(activity);
        wrap.setVisibility(View.GONE);
        wrap.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        View dim = new View(activity);
        dim.setBackgroundColor(0xFF000000);
        dim.setAlpha(0f);
        dim.setClickable(false);
        dim.setFocusable(false);
        dim.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        wrap.addView(dim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        host.addView(wrap, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Page p = new Page(wrap, content, dim);
        pages[tab] = p;
        return p;
    }

    private float dp(float v) {
        return v * activity.getResources().getDisplayMetrics().density;
    }
}
