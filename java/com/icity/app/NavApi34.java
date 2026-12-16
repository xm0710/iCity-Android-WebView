package com.icity.app;

import android.app.Activity;
import android.os.Build;
import android.window.BackEvent;
import android.window.OnBackAnimationCallback;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

/**
 * API 34+ 的转场与返回手势桥接：
 * - overrideActivityTransition：统一 Activity 打开/关闭动画（与预测性返回兼容）；
 * - OnBackAnimationCallback：手势进度 0..1 交给页面驱动，可取消/可反向。
 * 单独成类，避免旧系统在验证期解析新 API 符号。
 */
final class NavApi34 {

    private NavApi34() {
    }

    static void overrideOpen(Activity activity, int enterAnim, int exitAnim) {
        if (Build.VERSION.SDK_INT < 34) return;
        activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, enterAnim, exitAnim);
    }

    static void overrideClose(Activity activity, int enterAnim, int exitAnim) {
        if (Build.VERSION.SDK_INT < 34) return;
        activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, enterAnim, exitAnim);
    }

    /** 手势已经把页面带到终点：直接结束，不再重播关闭动画。 */
    static void finishNoAnimation(Activity activity) {
        if (Build.VERSION.SDK_INT < 34) {
            activity.finish();
            activity.overridePendingTransition(0, 0);
            return;
        }
        activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0);
        activity.finish();
    }

    static void registerBack(Activity activity, final NavBack handler) {
        if (Build.VERSION.SDK_INT < 34) return;
        OnBackInvokedCallback cb = new OnBackAnimationCallback() {
            private boolean driving;

            @Override
            public void onBackStarted(BackEvent backEvent) {
                driving = handler.canDriveGesture();
                if (driving) handler.onGestureStart();
            }

            @Override
            public void onBackProgressed(BackEvent backEvent) {
                if (driving) {
                    float p = backEvent.getProgress();
                    handler.onGestureProgress(p < 0f ? 0f : (p > 1f ? 1f : p));
                }
            }

            @Override
            public void onBackCancelled() {
                if (driving) handler.onGestureCancel();
                driving = false;
            }

            @Override
            public void onBackInvoked() {
                boolean d = driving;
                driving = false;
                if (d) handler.onGestureInvoke();
                else handler.onBack();
            }
        };
        activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
    }
}
