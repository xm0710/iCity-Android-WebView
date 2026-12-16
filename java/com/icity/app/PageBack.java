package com.icity.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.view.View;
import android.view.animation.PathInterpolator;

/**
 * 页面级返回手势驱动：把系统返回手势进度 1:1 映射为 pop 退出（+24dp / alpha→0）。
 * 取消时从当前位置回到 0（不重播），提交时从当前位置补完剩余距离再无动画关闭。
 */
final class PageBack implements NavBack {

    private final Activity activity;
    private final View decor;
    private final int distancePx;
    private float progress;
    private ValueAnimator anim;

    PageBack(Activity activity) {
        this.activity = activity;
        this.decor = activity.getWindow().getDecorView();
        this.distancePx = Math.round(24f * activity.getResources().getDisplayMetrics().density);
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

    private void apply(float p) {
        decor.setTranslationX(distancePx * p);
        decor.setAlpha(1f - p);
    }

    private void animateTo(final float target, final boolean finishAfter) {
        cancelAnim();
        final float from = progress;
        float delta = Math.abs(target - from);
        if (delta < 0.001f) {
            if (finishAfter) {
                NavTransitions.finishWithoutTransition(activity);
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
                    NavTransitions.finishWithoutTransition(activity);
                } else {
                    reset();
                }
            }
        });
        anim = va;
        va.start();
    }

    private void reset() {
        decor.setTranslationX(0f);
        decor.setAlpha(1f);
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
