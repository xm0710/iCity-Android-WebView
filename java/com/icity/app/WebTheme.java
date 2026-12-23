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
        String js;
        if (WebThemeCss.shouldApply(theme)) {
            // v1.15：网页皮肤跟随主题颜色方案（默认海蓝与 v1.14 完全一致）
            String color = c != null ? ThemeManager.colorOf(c) : ThemeColors.DEFAULT;
            String css = WebThemeCss.buildCss(
                    ThemeColors.hexPrimary(color), ThemeColors.hexPrimaryContainer(color),
                    ThemeColors.hexOnPrimaryContainer(color), ThemeColors.hexPrimaryDark(color),
                    ThemeColors.hexPrimaryDarker(color));
            js = WebThemeCss.buildApplyScript(css);
        } else {
            js = WebThemeCss.buildRemoveScript();
        }
        try {
            webView.evaluateJavascript(js, null);
        } catch (Throwable ignored) {
        }
        // v0.33：所有主题都注入基础修补（禁回弹 + 回复框伸缩），M3 样式单独套用
        try {
            webView.evaluateJavascript(buildComposerEnhanceScript(), null);
        } catch (Throwable ignored) {
        }
    }

    /** v0.33：网页通用修补——禁止回弹/过滚，回复框随输入自动伸缩且避免抖动与发虚。
     *  v0.35：日记详情正文在上、多图在下方 2 列并排（5 张起 3 列）。
     *  v0.36：只作用于不含用户名的详情页 .line，避免首页信息流头像/昵称/正文被强制竖排。 */
    public static String buildComposerEnhanceScript() {
        String fixCss = "html,body{overscroll-behavior-y:none !important;}"
                + "ul.posts-list>li>.line:not(:has(>a.user)),ul.activities-list>li>.line:not(:has(>a.user)){display:flex !important;flex-direction:column !important;align-items:stretch !important;width:100% !important;}"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.comment,ul.activities-list>li>.line:not(:has(>a.user))>.comment{order:1 !important;width:100% !important;box-sizing:border-box !important;}"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos,ul.activities-list>li>.line:not(:has(>a.user))>.photos{order:2 !important;width:100% !important;box-sizing:border-box !important;display:grid !important;grid-template-columns:repeat(2,minmax(0,1fr)) !important;gap:8px !important;align-items:start !important;padding:8px 0 4px 0 !important;}"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos.oo,ul.activities-list>li>.line:not(:has(>a.user))>.photos.oo,"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos.ov,ul.activities-list>li>.line:not(:has(>a.user))>.photos.ov,"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos:has(.photo-one:only-child),ul.activities-list>li>.line:not(:has(>a.user))>.photos:has(.photo-one:only-child){grid-template-columns:1fr !important;}"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos:has(.photo-one:nth-child(5)),ul.activities-list>li>.line:not(:has(>a.user))>.photos:has(.photo-one:nth-child(5)){grid-template-columns:repeat(3,minmax(0,1fr)) !important;}";
        return "(function(){try{"
                + "var id='icity-app-web-fix';"
                + "var st=document.getElementById(id);"
                + "if(!st){st=document.createElement('style');st.id=id;(document.head||document.documentElement).appendChild(st);}"
                + "st.textContent='" + fixCss + "';"
                + "if(window.jQuery){try{window.jQuery(document).off('keyup.ic.post-composer-reply','.post-composer.reply .content');}catch(e0){}}"
                + "if(window.__icityReplyGrow){return 'ok';}window.__icityReplyGrow=true;"
                + "function grow(el){"
                + "if(!el||el.tagName!=='TEXTAREA'||!el.closest||!el.closest('.post-composer.reply'))return;"
                + "var maxH=160;el.style.height='auto';var h=el.scrollHeight;if(h<40)h=40;"
                + "el.style.height=(h>maxH?maxH:h)+'px';"
                + "el.style.overflowY=h>maxH?'auto':'hidden';"
                + "}"
                + "function onEv(e){var t=e.target;if(t&&t.tagName==='TEXTAREA')grow(t);}"
                + "document.addEventListener('input',onEv,true);"
                + "document.addEventListener('focusin',onEv,true);"
                + "document.addEventListener('keyup',onEv,true);"
                + "function init(){var a=document.querySelectorAll('.post-composer.reply textarea.content');for(var i=0;i<a.length;i++)grow(a[i]);}"
                + "document.addEventListener('turbolinks:load',function(){setTimeout(init,60);},true);"
                + "setTimeout(init,60);return 'ok';"
                + "}catch(e){return 'error:'+e;}})()";
    }
}