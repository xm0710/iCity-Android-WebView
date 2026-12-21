package com.icity.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.webkit.WebView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 底部导航动作执行器：统一处理 {@link ActionConfig} 配置的三个动作。
 *
 * - 配置了稳定 URL（mode=URL）：直接 webView.loadUrl()；
 * - 需要操作网页原元素（mode=JS_CLICK）：页面加载完成后 evaluateJavascript 用稳定选择器
 *   查找并执行原元素 click()；找不到时低频重试（最多 maxRetries 次），仍找不到按配置回退，
 *   并记录 actionId / 当前 URL / 失败原因；
 * - 应用原生页（mode=NATIVE）：交给 NativeAction 打开原生页面（日记、设置等）。
 *
 * 隐藏网页原有底部入口：只把元素设为 visibility:hidden 并打标记，不删除元素、不动其事件；
 * 由单独开关控制（默认关闭），每个 URL 只注入一次，找不到时不反复高频注入。
 *
 * 本类不含任何地址/选择器的硬编码，全部来自 {@link ActionConfig}；换 UI 或动作只改配置。
 */
public final class ActionExecutor {

    private static final String TAG = "iCityAction";
    private static final String PREFS = WidgetProvider.PREFS;
    private static final String KEY_HIDE_WEB_NAV = "hide_web_nav";
    private static final long RETRY_DELAY_MS = 320L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** 每个动作在当前页面的已尝试次数（页面变化/成功后清零）。 */
    private static final Map<String, Integer> ATTEMPTS = new HashMap<>();
    /** 最近一次注入的状态 + URL（同一 URL 同一状态不重复注入）。 */
    private static String lastHideUrl = "";

    public interface NativeAction {
        void open(ActionConfig.Action action);
    }

    private ActionExecutor() {
    }

    // ---------- 隐藏网页原底部入口（可单独开关） ----------

    public static boolean isHideWebNavEnabled(Context c) {
        if (c == null) return false;
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return sp.getBoolean(KEY_HIDE_WEB_NAV, false);
    }

    public static void setHideWebNavEnabled(Context c, boolean enabled) {
        if (c == null) return;
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_HIDE_WEB_NAV, enabled).apply();
        // 切换后清掉去重记录，下次页面加载立即按新开关生效
        lastHideUrl = "";
    }

    // ---------- 点击底部导航项：统一入口 ----------

    /**
     * 执行一个动作。
     * @return true = 已处理（URL 已加载 / 原生页已打开 / JS 已发起点击）
     */
    public static boolean execute(final ActionConfig.Action action, final WebView webView,
                                  final NativeAction nativeAction) {
        if (action == null) return false;
        if (action.mode == ActionConfig.Mode.NATIVE) {
            if (nativeAction != null) {
                // 记录点击原入口前后的 URL 与 history 变化（诊断用，不改变页面行为）
                String beforeUrl = webView != null ? webView.getUrl() : "";
                int beforeHistory = historySize(webView);
                nativeAction.open(action);
                Log.i(TAG, "action=" + action.actionId + " mode=native urlBefore=" + beforeUrl
                        + " urlAfter=" + (webView != null ? webView.getUrl() : "")
                        + " historyBefore=" + beforeHistory + " historyAfter=" + historySize(webView));
                return true;
            }
            fail(action, webView, "no_native_handler");
            return false;
        }
        if (action.mode == ActionConfig.Mode.URL) {
            if (webView == null) return false;
            String url = action.targetUrl.isEmpty() ? action.fallbackUrl : action.targetUrl;
            if (url.isEmpty()) {
                fail(action, webView, "empty_url");
                return false;
            }
            // 已在该地址时不再重复 loadUrl：避免连点「首页」反复刷新导致页面闪跳、切换动画掉帧
            if (url.equals(webView.getUrl())) return true;
            webView.loadUrl(url);
            return true;
        }

        // Mode.JS_CLICK：页面加载后点击原元素
        if (webView == null) return false;
        final String pageUrl = webView.getUrl();
        int tries = ATTEMPTS.containsKey(action.actionId) ? ATTEMPTS.get(action.actionId) : 0;
        if (tries >= action.maxRetries) {
            return applyFallback(action, webView, nativeAction, "retry_exhausted");
        }
        ATTEMPTS.put(action.actionId, tries + 1);
        webView.evaluateJavascript(buildClickScript(action), value -> {
            if (value != null && value.contains("clicked")) {
                ATTEMPTS.remove(action.actionId);
                Log.i(TAG, "action=" + action.actionId + " clicked=" + value
                        + " url=" + pageUrl + " history=" + historySize(webView));
            } else {
                Log.w(TAG, "action=" + action.actionId + " not_found url=" + pageUrl
                        + " try=" + (tries + 1) + "/" + action.maxRetries);
                if (tries + 1 < action.maxRetries) {
                    MAIN.postDelayed(() -> execute(action, webView, nativeAction), RETRY_DELAY_MS);
                } else {
                    applyFallback(action, webView, nativeAction, "selector_not_found");
                }
            }
        });
        return true;
    }

    /** 失败回退：KEEP_PAGE 保留当前页 / LOAD_URL 打开回退地址 / NATIVE 打开原生页。 */
    private static boolean applyFallback(ActionConfig.Action action, WebView webView,
                                         NativeAction nativeAction, String reason) {
        ATTEMPTS.remove(action.actionId);
        fail(action, webView, reason);
        if (action.fallback == ActionConfig.Fallback.NATIVE && nativeAction != null) {
            nativeAction.open(action);
            return true;
        }
        if (action.fallback == ActionConfig.Fallback.LOAD_URL && webView != null
                && !action.fallbackUrl.isEmpty()) {
            webView.loadUrl(action.fallbackUrl);
            return true;
        }
        return false; // KEEP_PAGE：保留当前页面
    }

    private static void fail(ActionConfig.Action action, WebView webView, String reason) {
        String url = webView != null ? webView.getUrl() : "";
        Log.w(TAG, "action=" + action.actionId + " url=" + url + " reason=" + reason);
    }

    private static int historySize(WebView webView) {
        try {
            return webView.copyBackForwardList().getSize();
        } catch (Throwable t) {
            return -1;
        }
    }

    // ---------- 页面变化 / 历史变化回调 ----------

    /** 页面开始/历史变化：清空本页重试计数。 */
    public static void onPageChanged() {
        ATTEMPTS.clear();
        MAIN.removeCallbacksAndMessages(null);
    }

    /**
     * 页面加载完成：清空重试计数；按「隐藏网页底部入口」开关注入隐藏脚本或恢复脚本，
     * 同一 URL 的同一状态只注入一次（开发文档 §6：关闭开关时恢复网页底部入口）。
     */
    public static void onPageFinished(Context c, WebView webView, String url) {
        ATTEMPTS.clear();
        if (c == null || webView == null || url == null || url.isEmpty()) return;
        boolean hide = isHideWebNavEnabled(c);
        String key = (hide ? "hide|" : "show|") + url;
        if (key.equals(lastHideUrl)) return;
        lastHideUrl = key;
        if (hide) {
            webView.evaluateJavascript(buildHideScript(ActionConfig.ALL), value ->
                    Log.d(TAG, "hideOriginal url=" + url + " hidden=" + value));
        } else {
            webView.evaluateJavascript(buildUnhideScript(), value ->
                    Log.d(TAG, "restoreOriginal url=" + url + " restored=" + value));
        }
    }

    /** 历史记录变化（网页内跳转 / 前进后退）：重新评估隐藏入口（同 URL 有去重）。 */
    public static void onHistoryChanged(Context c, WebView webView, String url) {
        ATTEMPTS.clear();
        onPageFinished(c, webView, url);
    }

    // ---------- JS 生成（只用稳定选择器，不用坐标/哈希 class） ----------

    /** 生成查找并点击原元素的脚本：按配置顺序尝试选择器，命中即 click() 并返回 clicked:选择器。 */
    static String buildClickScript(ActionConfig.Action action) {
        StringBuilder sb = new StringBuilder();
        sb.append("(function(){var s=").append(jsArray(action.selectors)).append(";");
        sb.append("for(var i=0;i<s.length;i++){var el=null;try{el=document.querySelector(s[i]);}catch(e){}");
        sb.append("if(el){try{el.click();}catch(e){}return 'clicked:'+s[i];}}");
        sb.append("return 'not_found';})()");
        return sb.toString();
    }

    /** 生成隐藏网页原底部入口的脚本：visibility:hidden + 标记属性，不删除元素与事件。 */
    static String buildHideScript(ActionConfig.Action[] actions) {
        List<String> sels = new ArrayList<>();
        if (actions != null) {
            for (ActionConfig.Action a : actions) {
                if (a == null || !a.allowHideOriginal) continue;
                for (String s : a.hideSelectors) if (s != null && !s.isEmpty()) sels.add(s);
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("(function(){var s=").append(jsArray(sels.toArray(new String[0]))).append(";var n=0;");
        sb.append("for(var i=0;i<s.length;i++){var els=[];try{els=document.querySelectorAll(s[i]);}catch(e){}");
        sb.append("for(var j=0;j<els.length;j++){var el=els[j];");
        sb.append("if(el&&!el.getAttribute('data-icity-hidden')){");
        sb.append("el.setAttribute('data-icity-hidden','1');el.style.visibility='hidden';el.style.pointerEvents='none';n++;}}}");
        sb.append("return n;})()");
        return sb.toString();
    }

    /** 恢复被隐藏的网页底部入口：只还原打过标记的元素，不动网页其它 DOM。 */
    static String buildUnhideScript() {
        return "(function(){var els=document.querySelectorAll('[data-icity-hidden]');var n=0;"
                + "for(var i=0;i<els.length;i++){var el=els[i];el.style.visibility='';"
                + "el.style.pointerEvents='';el.removeAttribute('data-icity-hidden');n++;}return n;})()";
    }

    private static String jsArray(String[] values) {
        StringBuilder sb = new StringBuilder("[");
        if (values != null) {
            for (int i = 0; i < values.length; i++) {
                if (i > 0) sb.append(',');
                sb.append('\'').append(escapeJs(values[i])).append('\'');
            }
        }
        return sb.append(']').toString();
    }

    private static String escapeJs(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ");
    }
}
