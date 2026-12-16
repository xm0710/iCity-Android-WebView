package com.icity.app;

import android.app.Activity;

/**
 * 所有页面 Activity 的基类：统一接管返回。
 * - API 34+：注册带进度的 OnBackAnimationCallback（可中断手势返回）；
 * - API 33：注册 OnBackInvokedCallback；
 * - API 21–32：走 onBackPressed()。
 * 未安装返回处理器时保持系统默认行为。
 */
public abstract class NavActivity extends Activity {

    private NavBack navBack;

    protected final void installBack(NavBack handler) {
        navBack = handler;
        NavTransitions.installBack(this, handler);
    }

    /** 普通页面的统一返回：返回按钮/系统返回/手势都走 pop（反向 280ms，可中断）。 */
    protected final void installPopBack() {
        final PageBack pageBack = new PageBack(this);
        installBack(new NavBack() {
            @Override
            public void onBack() {
                NavTransitions.pop(NavActivity.this);
            }

            @Override
            public boolean canDriveGesture() {
                return true;
            }

            @Override
            public void onGestureStart() {
                pageBack.onGestureStart();
            }

            @Override
            public void onGestureProgress(float progress) {
                pageBack.onGestureProgress(progress);
            }

            @Override
            public void onGestureCancel() {
                pageBack.onGestureCancel();
            }

            @Override
            public void onGestureInvoke() {
                pageBack.onGestureInvoke();
            }
        });
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (navBack != null) navBack.onBack();
        else super.onBackPressed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        NavTransitions.onActivityResumed(this);
    }

    @Override
    protected void onPause() {
        // 正在关闭的页面立即出栈，避免上一页 onResume 后关闭页短暂仍被当成「上一页」
        if (isFinishing()) NavTransitions.onActivityDestroyed(this);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        NavTransitions.onActivityDestroyed(this);
        super.onDestroy();
    }
}
