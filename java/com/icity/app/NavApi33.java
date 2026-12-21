package com.icity.app;

import android.app.Activity;
import android.os.Build;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

/**
 * API 33+ 的返回回调（无手势进度，v1.12 起统一用于 API 33+）：
 * 只接收「返回已触发」，不拦截手势预览，页面转场交还系统原生动画。
 * 单独成类，避免旧系统在验证期解析新 API 符号。
 */
final class NavApi33 {

    private NavApi33() {
    }

    static void registerBack(Activity activity, final NavBack handler) {
        if (Build.VERSION.SDK_INT < 33) return;
        OnBackInvokedCallback cb = new OnBackInvokedCallback() {
            @Override
            public void onBackInvoked() {
                handler.onBack();
            }
        };
        activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
    }
}
