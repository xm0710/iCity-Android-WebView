package com.icity.app;

import android.app.Activity;

/**
 * 所有页面 Activity 的基类：统一接管返回。
 * - API 33+：注册系统 OnBackInvokedCallback（返回动画与手势预览由系统原生转场负责）；
 * - API 21–32：走 onBackPressed()。
 * 未安装返回处理器时保持系统默认行为。
 */
public abstract class NavActivity extends Activity {

    private NavBack navBack;

    protected final void installBack(NavBack handler) {
        navBack = handler;
        NavTransitions.installBack(this, handler);
    }

    /** 普通页面的统一返回：返回按钮 / 系统返回 / 手势都走 pop。 */
    protected final void installPopBack() {
        installBack(new NavBack() {
            @Override
            public void onBack() {
                NavTransitions.pop(NavActivity.this);
            }
        });
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (navBack != null) navBack.onBack();
        else super.onBackPressed();
    }
}
