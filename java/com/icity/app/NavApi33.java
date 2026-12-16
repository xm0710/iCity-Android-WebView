package com.icity.app;

import android.app.Activity;
import android.os.Build;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

/** API 33 的返回回调（无手势进度）。单独成类，避免旧系统加载到新 API 符号。 */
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
