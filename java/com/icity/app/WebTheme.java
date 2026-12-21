package com.icity.app;

import android.content.Context;
import android.webkit.WebView;

/**
 * 网页内 Material 3 皮肤的 Android 注入入口（v1.14）：样式与脚本在纯 Java 的 {@link WebThemeCss}。
 *
 * 页面加载完成 / 主题切换时调用 {@link #apply(Context, WebView)}：
 * - 当前主题是 Material 3 → 注入（或刷新）<style id="icity-m3-web-skin">
 * - 其他主题 → 移除皮肤节点，网页恢复原样（保持网页原色，不强制暗化、不加滤镜）
 */
public final class WebTheme {

    private WebTheme() {
    }

    /** 页面加载完成 / 主题切换时调用：M3 → 注入或刷新皮肤；其他主题 → 移除皮肤。 */
    public static void apply(Context c, WebView webView) {
        if (webView == null) return;
        String theme = c != null ? ThemeManager.themeOf(c) : WidgetProvider.THEME_NATIVE;
        String js = WebThemeCss.shouldApply(theme) ? WebThemeCss.buildApplyScript() : WebThemeCss.buildRemoveScript();
        try {
            webView.evaluateJavascript(js, null);
        } catch (Throwable ignored) {
        }
    }
}