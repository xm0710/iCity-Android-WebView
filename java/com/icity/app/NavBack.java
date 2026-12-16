package com.icity.app;

/**
 * 统一返回处理器：普通返回按钮/系统返回/预测性返回手势都走同一套逻辑。
 * 手势进度由 API 34+ 的 OnBackAnimationCallback 回传（0..1），可取消、可反向。
 */
public interface NavBack {

    /** 常规返回（返回按钮、硬件返回键、API 33 回调、或手势未驱动自定义动画时）。 */
    void onBack();

    /** 本次返回手势是否由页面自己驱动内容动画（false 时仅在手势提交时调用 onBack）。 */
    boolean canDriveGesture();

    void onGestureStart();

    void onGestureProgress(float progress);

    void onGestureCancel();

    void onGestureInvoke();
}
