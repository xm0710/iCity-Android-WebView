package com.icity.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.view.View;
import android.view.animation.PathInterpolator;

/**
 * 页面级返回手势驱动（整页并排滑动，v1.6）：
 * - 当前页从 0 跟手向右移出整页宽度；上一页同步从 -整页宽度 回到 0，两页始终横向并排；
 * - 透明度保持 1，不淡入淡出、不缩放、不叠加遮罩；
 * - 取消时从当前位置回到 0；提交时从当前位置补完剩余宽度再无动画关闭（不重播）。
 */
final class PageBack implements NavBack {

    private final Activity activity;
    private final View decor;
    private int widthPx;
    private View prevDecor;
    private float progress;
    private ValueAnimator anim;

    PageBack(Activity activity) {
        this.activity = activity;
        this.decor = activity.getWindow().getDecorView();
    }

    @Override
    public void onBack() {
        NavTransitions.pop(activity);
    }

    @Override
    public boolean canDriveGesture() {
        return true;
    }

    @Override
    public void onGestureStart() {
        cancelAnim();
        progress = 0f;
        widthPx = decor.getWidth() > 0 ? decor.getWidth()
                : activity.getResources().getDisplayMetrics().widthPixels;
        Activity prev = NavTransitions.previousOf(activity);
        prevDecor = prev != null && prev.getWindow() != null
                ? prev.getWindow().getDecorView() : null;
        apply(0f);
    }

    @Override
    public void onGestureProgress(float p) {
        cancelAnim();
        progress = clamp(p);
        apply(progress);
    }

    @Override
    public void onGestureCancel() {
        animateTo(0f, false);
    }

    @Override
    public void onGestureInvoke() {
        animateTo(1f, true);
    }

    /** 两页横向并排：当前页向右移出 width*p，上一页同步从 -width 滑到 -width*(1-p)。 */
    private void apply(float p) {
        decor.setTranslationX(widthPx * p);
        if (prevDecor != null) {
            prevDecor.setTranslationX(-widthPx * (1f - p));
        }
    }

    private void animateTo(final float target, final boolean finishAfter) {
        cancelAnim();
        final float from = progress;
        float delta = Math.abs(target - from);
        if (delta < 0.001f) {
            if (finishAfter) {
                finishAtEnd();
            } else {
                reset();
            }
            return;
        }
        ValueAnimator va = ValueAnimator.ofFloat(from, target);
        va.setDuration(Math.max(1L, Math.round(NavTransitions.DURATION_MS * delta)));
        va.setInterpolator(new PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f));
        va.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            apply(progress);
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                anim = null;
                if (finishAfter) {
                    finishAtEnd();
                } else {
                    reset();
                }
            }
        });
        anim = va;
        va.start();
    }

    private void finishAtEnd() {
        // 上一页已经回到 0；当前页保持移出屏幕，交给无动画关闭，避免回跳一帧
        if (prevDecor != null) {
            prevDecor.setTranslationX(0f);
            prevDecor = null;
        }
        progress = 1f;
        NavTransitions.finishWithoutTransition(activity);
    }

    private void reset() {
        decor.setTranslationX(0f);
        if (prevDecor != null) {
            prevDecor.setTranslationX(0f);
            prevDecor = null;
        }
        progress = 0f;
    }

    private void cancelAnim() {
        if (anim != null) {
            anim.removeAllUpdateListeners();
            anim.removeAllListeners();
            anim.cancel();
            anim = null;
        }
    }

    private static float clamp(float v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }
}
