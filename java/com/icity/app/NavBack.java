package com.icity.app;

/**
 * 统一返回处理器：返回按钮 / 硬件返回键 / 系统返回手势都走同一套逻辑。
 * v1.12 起不再自绘返回手势进度，返回动画与手势预览交给系统原生转场。
 */
public interface NavBack {

    /** 执行返回（返回按钮、硬件返回键、系统返回手势回调）。 */
    void onBack();
}
