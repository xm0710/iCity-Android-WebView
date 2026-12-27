package com.icity.app;

import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebResourceRequest;
import android.webkit.WebViewClient;
import android.widget.Toast;

/**
 * v0.58 个人资料二级页：直接加载站内账号设置页（与首页右上角头像菜单「设置」同址）。
 * 独立 Activity 推入，不切回首页标签，不显示底部导航栏；页面自带返回按钮，隐藏站内 icity 顶栏。
 */
public class AccountSettingsActivity extends NavActivity {

    private static final String TAG = "AccountSettingsActivity";
    private static final int REQ_FILE_CHOOSER = 2001;

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;

    /** 隐藏站内顶栏并去掉固定顶栏占位，避免顶部留白。 */
    private static final String HIDE_SITE_NAV_JS =
            "(function(){try{var id='icity-account-settings-web';var st=document.getElementById(id);"
                    + "if(!st){st=document.createElement('style');st.id=id;(document.head||document.documentElement).appendChild(st);}"
                    + "st.textContent='.navbar.navbar-major,.navbar-major{display:none !important;}"
                    + ".polyfilled-sticky .below-top-navbar,.below-top-navbar{margin-top:0 !important;padding-top:0 !important;}"
                    + "body{padding-top:0 !important;}';}catch(e){}})();";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_account_settings);
        installPopBack();

        View root = findViewById(R.id.account_settings_root);
        if (root != null) root.setBackground(Glass.page(this));
        findViewById(R.id.btn_account_settings_back)
                .setOnClickListener(v -> NavTransitions.pop(this));

        webView = findViewById(R.id.account_settings_web);
        setupWebView();
        webView.loadUrl(ActionConfig.SETTINGS_USER_URL);
    }

    private void setupWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setSupportZoom(false);
        s.setTextZoom(100);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                s.setForceDark(WebSettings.FORCE_DARK_OFF);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                s.setAlgorithmicDarkeningAllowed(false);
            }
        } catch (Throwable ignored) {
        }
        String ua = s.getUserAgentString() + " iCityApp/" + Updater.currentVersionName(this) + " (Android)";
        s.setUserAgentString(ua);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setScrollbarFadingEnabled(true);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) cm.flush();

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUrl(request.getUrl().toString());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(url);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                // 跟随 App 主题换肤，并隐藏站内顶部导航栏
                WebTheme.apply(AccountSettingsActivity.this, view);
                view.evaluateJavascript(HIDE_SITE_NAV_JS, null);
                // 保持登录态同步（修改资料后返回首页时由首页按需刷新）
                view.evaluateJavascript(LoginState.PROBE_JS,
                        value -> LoginState.onProbeResult(getApplicationContext(), value));
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = callback;
                try {
                    startActivityForResult(buildFileChooser(params), REQ_FILE_CHOOSER);
                } catch (Exception e) {
                    filePathCallback = null;
                    Toast.makeText(AccountSettingsActivity.this, "无法打开文件选择器", Toast.LENGTH_SHORT).show();
                }
                return true;
            }
        });
    }

    private boolean handleUrl(String url) {
        if (url == null) return true;
        Uri uri = Uri.parse(url);
        String scheme = uri.getScheme();
        if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) return false;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "无法打开外部链接: " + url, e);
        }
        return true;
    }

    private Intent buildFileChooser(WebChromeClient.FileChooserParams params) {
        Intent content = new Intent(Intent.ACTION_GET_CONTENT);
        content.addCategory(Intent.CATEGORY_OPENABLE);
        String[] accept = params != null ? params.getAcceptTypes() : null;
        String type = (accept != null && accept.length > 0 && accept[0] != null && !accept[0].isEmpty())
                ? accept[0] : "image/*";
        if (type.contains(",")) type = type.substring(0, type.indexOf(','));
        content.setType(type);
        return Intent.createChooser(content, "选择文件");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FILE_CHOOSER) return;
        if (filePathCallback == null) return;
        final ValueCallback<Uri[]> callback = filePathCallback;
        filePathCallback = null;
        if (resultCode != RESULT_OK || data == null) {
            callback.onReceiveValue(null);
            return;
        }
        java.util.List<Uri> picked = new java.util.ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) picked.add(clip.getItemAt(i).getUri());
        } else if (data.getData() != null) {
            picked.add(data.getData());
        }
        callback.onReceiveValue(picked.isEmpty() ? null : picked.toArray(new Uri[0]));
    }

    @Override
    protected void onDestroy() {
        if (filePathCallback != null) {
            filePathCallback.onReceiveValue(null);
            filePathCallback = null;
        }
        if (webView != null) {
            webView.setWebViewClient(null);
            webView.setWebChromeClient(null);
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
