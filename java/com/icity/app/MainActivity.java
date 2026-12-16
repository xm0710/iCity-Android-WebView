package com.icity.app;

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    private static final String TAG = "iCityApp";
    private static final String HOME_URL = "https://icity.ly/";
    private static final int REQ_FILE_CHOOSER = 1001;

    private WebView webView;
    private FrameLayout root;       // 最外层：容纳主界面 + 全屏视频覆盖层
    private LinearLayout mainColumn; // 主界面纵向列：WebView + 底部导航栏
    private ValueCallback<Uri[]> filePathCallback;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;

    // 主题随设置页切换：保存引用以便 onResume 重新着色
    private LinearLayout bottomNav;
    private TextView pinButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);

        // 最外层容器（全屏视频时往这里加覆盖层）
        root = new FrameLayout(this);

        // 主界面：纵向 = WebView(占满剩余) + 底部导航栏
        mainColumn = new LinearLayout(this);
        mainColumn.setOrientation(LinearLayout.VERTICAL);
        root.addView(mainColumn, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        webView = new WebView(getApplicationContext());
        mainColumn.addView(webView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 底部导航栏：首页 | 设置
        bottomNav = buildBottomNav();
        mainColumn.addView(bottomNav, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 悬浮"存到小部件"按钮（悬浮在导航栏上方）
        pinButton = new TextView(this);
        pinButton.setText("◈ 存到小部件");
        pinButton.setTextSize(13);
        pinButton.setTextColor(0xFFFFFFFF);
        pinButton.setPadding(24, 18, 24, 18);
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END);
        pp.setMargins(0, 0, 28, 180);
        pinButton.setElevation(8f);
        root.addView(pinButton, pp);
        pinButton.setOnClickListener(v -> captureDiaryToWidget());

        setContentView(root);
        setupWebView();

        // 来自账号卡片「编辑个人主页」或日记详情「查看原帖」的跳转
        Intent incoming = getIntent();
        boolean openEdit = incoming != null && incoming.getBooleanExtra("open_profile_edit", false);
        String openUrl = incoming != null ? incoming.getStringExtra("open_url") : null;
        if (savedInstanceState == null) {
            if (isCityUrl(openUrl)) webView.loadUrl(openUrl);
            else webView.loadUrl(openEdit ? "https://icity.ly/users/edit" : HOME_URL);
        }

        // 来自桌面小部件的按钮动作
        if (incoming != null) {
            String action = incoming.getStringExtra(WidgetProvider.EXTRA_ACTION);
            if ("like".equals(action)) {
                Toast.makeText(this, "请在网页内点「喜欢」完成点赞", Toast.LENGTH_LONG).show();
            } else if ("save".equals(action)) {
                Toast.makeText(this, "请在网页内使用「存为图片」", Toast.LENGTH_LONG).show();
            }
        }

        // 静默检查更新（有新版才弹窗）
        Updater.autoCheck(this);
    }

    // 构建应用内底部导航栏：首页 | 日记 | 设置
    private LinearLayout buildBottomNav() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setElevation(6f);

        boolean gxt = ThemeManager.isGxt(this);
        // 推特风=深色导航条，用浅色图标；原生风=白色导航条，用深色图标
        bar.setBackgroundColor(gxt ? 0xFF15202B : 0xFFFFFFFF);
        int iconResHome = gxt ? R.drawable.ic_home : R.drawable.ic_home_light;
        int iconResDiary = gxt ? R.drawable.ic_diary : R.drawable.ic_diary_light;
        int iconResSet = gxt ? R.drawable.ic_settings : R.drawable.ic_settings_light;
        int textColor = gxt ? 0xFFB7C9D6 : 0xFF5F6368;
        int activeColor = gxt ? 0xFF1D9BF0 : 0xFF1976D2;
        int dividerColor = gxt ? 0xFF33414E : 0xFFE8E8E8;

        // 首页：回到 icity.ly 主页（当前页 → 强调色）
        LinearLayout home = navItem(iconResHome, "首页", activeColor);
        home.setOnClickListener(v -> {
            webView.loadUrl(HOME_URL);
            Toast.makeText(this, "已回到首页", Toast.LENGTH_SHORT).show();
        });

        // 日记：往期所有日记缩列记录（原生列表页，不含头像，长文淡化省略）
        LinearLayout diary = navItem(iconResDiary, "日记", textColor);
        diary.setOnClickListener(v -> startActivity(new Intent(this, DiaryActivity.class)));

        // 设置：打开 APP 设置页（主题在这里切换，小部件跟随）
        LinearLayout settings = navItem(iconResSet, "设置", textColor);
        settings.setOnClickListener(v -> {
            Intent i = new Intent(this, AppSettingsActivity.class);
            startActivity(i);
        });

        bar.addView(home, new LinearLayout.LayoutParams(0, dip(56), 1f));
        bar.addView(navDivider(dividerColor));
        bar.addView(diary, new LinearLayout.LayoutParams(0, dip(56), 1f));
        bar.addView(navDivider(dividerColor));
        bar.addView(settings, new LinearLayout.LayoutParams(0, dip(56), 1f));
        return bar;
    }

    private TextView navDivider(int color) {
        TextView divider = new TextView(this);
        divider.setLayoutParams(new LinearLayout.LayoutParams(dip(1), dip(22)));
        divider.setBackgroundColor(color);
        return divider;
    }

    // 生成一个"图标 + 文字"竖向排列的导航项
    private LinearLayout navItem(int iconRes, String label, int textColor) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setPadding(0, dip(6), 0, dip(6));
        item.setBackground(createNavBg());

        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        int size = dip(22);
        icon.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        item.addView(icon);

        TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(11);
        text.setTextColor(textColor);
        text.setGravity(Gravity.CENTER);
        item.addView(text);
        return item;
    }

    // 导航项点击背景（带 ripple 的透明Drawable）
    private android.graphics.drawable.Drawable createNavBg() {
        int[] attrs = new int[]{android.R.attr.selectableItemBackground};
        android.content.res.TypedArray ta = obtainStyledAttributes(attrs);
        android.graphics.drawable.Drawable d = ta.getDrawable(0);
        ta.recycle();
        return d;
    }

    private int dip(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density + 0.5f);
    }

    private boolean isNightMode() {
        int ui = getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return ui == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent == null) return;
        if (intent.getBooleanExtra("open_profile_edit", false)) {
            webView.loadUrl("https://icity.ly/users/edit");
            return;
        }
        String url = intent.getStringExtra("open_url");
        if (isCityUrl(url)) {
            webView.loadUrl(url);
        }
    }

    /** 只允许打开 icity.ly 站内链接（日记详情「查看原帖」）。 */
    private static boolean isCityUrl(String url) {
        return url != null
                && (url.startsWith("https://icity.ly/") || url.startsWith("http://icity.ly/"));
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyTheme();
    }

    // 让首页原生 UI 跟随设置页选择的主题
    private void applyTheme() {
        boolean gxt = ThemeManager.isGxt(this);
        // 状态栏与导航栏同色系
        getWindow().setStatusBarColor(gxt ? 0xFF15202B : 0xFF1976D2);
        if (root != null) {
            root.setBackgroundColor(gxt ? 0xFF15202B : 0xFFFFFFFF);
        }
        if (bottomNav != null) {
            // 重建导航栏以同步图标配色（推特风深色底浅色图标 / 原生风白色底深色图标）
            mainColumn.removeView(bottomNav);
            bottomNav = buildBottomNav();
            mainColumn.addView(bottomNav, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        if (pinButton != null) {
            // 圆角背景：原生风=蓝色，推特风=推特蓝
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(22f);
            g.setColor(gxt ? 0xFF1D9BF0 : 0xFF1976D2);
            pinButton.setBackground(g);
        }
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
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            s.setGeolocationEnabled(true);
        }
        String ua = s.getUserAgentString() + " iCityApp/" + Updater.currentVersionName(this) + " (Android)";
        s.setUserAgentString(ua);

        // 禁止 WebView 在深色模式下把网页「算法暗化/反转」——首页永远按网页原色显示
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                s.setForceDark(WebSettings.FORCE_DARK_OFF);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                s.setAlgorithmicDarkeningAllowed(false);
            }
        } catch (Throwable ignored) {
        }

        // 保留登录 Cookie（不要 clear / setCookie(null)）
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            cm.flush();
        }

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
                Log.d(TAG, "Loaded: " + url);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onReceivedTitle(WebView view, String title) {
                setTitle(title);
            }

            @Override
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                filePathCallback = callback;
                Intent chooser = buildFileChooser(params);
                try {
                    startActivityForResult(chooser, REQ_FILE_CHOOSER);
                } catch (Exception e) {
                    filePathCallback = null;
                    Toast.makeText(MainActivity.this, "无法打开文件选择器", Toast.LENGTH_SHORT).show();
                }
                return true;
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origin,
                                                           GeolocationPermissions.Callback callback) {
                callback.invoke(origin, true, false);
            }

            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                request.grant(request.getResources());
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback cb) {
                if (customView != null) {
                    cb.onCustomViewHidden();
                    return;
                }
                customView = view;
                customViewCallback = cb;
                root.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                webView.setVisibility(View.GONE);
            }

            @Override
            public void onHideCustomView() {
                hideCustomView();
            }

            @Override
            public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
                new android.app.AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setPositiveButton(android.R.string.ok, (d, w) -> result.confirm())
                        .setOnCancelListener(d -> result.cancel())
                        .show();
                return true;
            }

            @Override
            public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
                new android.app.AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setPositiveButton(android.R.string.ok, (d, w) -> result.confirm())
                        .setNegativeButton(android.R.string.cancel, (d, w) -> result.cancel())
                        .setOnCancelListener(d -> result.cancel())
                        .show();
                return true;
            }

            @Override
            public boolean onJsPrompt(WebView view, String url, String message, String defaultValue,
                                      JsPromptResult result) {
                result.cancel();
                return true;
            }

            @Override
            public boolean onConsoleMessage(ConsoleMessage cm) {
                Log.d(TAG, "JS: " + cm.message());
                return true;
            }
        });

        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                startActivity(i);
            } catch (Exception e) {
                Toast.makeText(MainActivity.this, "无法打开下载链接", Toast.LENGTH_SHORT).show();
            }
        });
    }

    // ===== 抓取当前日记页 -> 保存并刷新小部件 =====
    private void captureDiaryToWidget() {
        String js =
            "(function(){" +
            "try{" +
            "var body=document.body.innerText||'';" +
            "var title='';" +
            "var hs=document.querySelectorAll('h1,h2,h3,.nickname,.user-name,.name');" +
            "for(var i=0;i<hs.length;i++){var t=(hs[i].innerText||'').trim();if(t&&t.length<30){title=t;break;}}" +
            "var bestEl=null,bestLen=0;var sels=['article','.content','.diary','.digest','.post','.entry','[class*=content]','[class*=diary]'];" +
            "for(var s=0;s<sels.length;s++){var els=document.querySelectorAll(sels[s]);for(var j=0;j<els.length;j++){" +
            "var t=(els[j].innerText||'').trim();if(t.length>bestLen&&t.length<2000){bestLen=t.length;bestEl=els[j];}}}" +
            "var content='';" +
            "if(bestEl){" +
            "var clone=bestEl.cloneNode(true);" +
            "var imgs=clone.querySelectorAll('img');" +
            "for(var k=0;k<imgs.length;k++){imgs[k].parentNode.replaceChild(document.createTextNode(' \\u3010IMG\\u3011 '),imgs[k]);}" +
            "var btns=clone.querySelectorAll('button');" +
            "for(var b=0;b<btns.length;b++){if(btns[b].parentNode)btns[b].parentNode.removeChild(btns[b]);}" +
            "content=(clone.innerText||clone.textContent||'').trim();" +
            "}" +
            "if(!content)content=body;" +
            "var acc='';var m=body.match(/@[A-Za-z0-9_\\u4e00-\\u9fa5]+/);if(m)acc=m[0];" +
            "var av='';var imgs2=document.querySelectorAll('img');for(var q=0;q<imgs2.length;q++){" +
            "var src=imgs2[q].currentSrc||imgs2[q].src||'';if(src&&(imgs2[q].naturalWidth>50)){av=src;break;}}" +
            "return JSON.stringify({title:title,account:acc,content:content.slice(0,1000),avatar:av});" +
            "}catch(e){return JSON.stringify({error:String(e)});}" +
            "})();";

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            webView.evaluateJavascript(js, value -> handleCaptured(value));
        } else {
            webView.loadUrl("javascript:" + js);
        }
    }

    private void handleCaptured(String value) {
        try {
            if (value == null || value.isEmpty() || "null".equals(value)) {
                Toast.makeText(this, "抓取失败，可在桌面长按小部件手动编辑", Toast.LENGTH_SHORT).show();
                return;
            }
            // evaluateJavascript 返回的是带引号的 JSON 字符串，去掉外层引号与转义
            String json = value.trim();
            if (json.startsWith("\"")) {
                json = new JSONObject("{\"v\":" + json + "}").getString("v");
            }
            JSONObject o = new JSONObject(json);
            if (o.has("error")) {
                Toast.makeText(this, "抓取失败，可手动编辑", Toast.LENGTH_SHORT).show();
                return;
            }
            String content = o.optString("content", "").trim();
            if (content.isEmpty()) {
                Toast.makeText(this, "当前页面没有可读的日记内容", Toast.LENGTH_SHORT).show();
                return;
            }
            String title = o.optString("title", "").trim();
            String account = o.optString("account", "").trim();
            String avatar = o.optString("avatar", "").trim();

            SharedPreferences.Editor e = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE).edit();
            if (!title.isEmpty()) e.putString(WidgetProvider.KEY_NICKNAME, title);
            if (!account.isEmpty()) e.putString(WidgetProvider.KEY_ACCOUNT, account);
            e.putString(WidgetProvider.KEY_CONTENT, content);
            e.apply();

            if (!avatar.isEmpty()) {
                downloadAvatar(avatar);
            }
            refreshWidgets();
            Toast.makeText(this, "已存到桌面小部件", Toast.LENGTH_SHORT).show();
        } catch (Exception ex) {
            Log.e(TAG, "parse captured failed", ex);
            Toast.makeText(this, "抓取失败，可手动编辑", Toast.LENGTH_SHORT).show();
        }
    }

    private void downloadAvatar(String rawUrl) {
        final String urlStr = rawUrl.startsWith("//") ? "https:" + rawUrl : rawUrl;
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setDoInput(true);
                conn.connect();
                InputStream is = conn.getInputStream();
                Bitmap bm = BitmapFactory.decodeStream(is);
                is.close();
                if (bm != null) {
                    File f = new File(getFilesDir(), "widget_avatar_local.png");
                    FileOutputStream fos = new FileOutputStream(f);
                    bm.compress(Bitmap.CompressFormat.PNG, 100, fos);
                    fos.flush();
                    fos.close();
                    runOnUiThread(this::refreshWidgets);
                }
            } catch (Exception e) {
                Log.e(TAG, "download avatar failed", e);
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private void refreshWidgets() {
        Intent intent = new Intent("com.icity.app.UPDATE_WIDGET");
        intent.setComponent(new ComponentName(this, WidgetProvider.class));
        sendBroadcast(intent);
    }

    // 打开 icity.ly 个人资料编辑页（供账号卡片「编辑个人主页」按钮调用）
    public void openProfileEdit() {
        webView.loadUrl("https://icity.ly/users/edit");
        Toast.makeText(this, "已打开个人资料编辑页", Toast.LENGTH_SHORT).show();
    }

    private boolean handleUrl(String url) {
        if (url == null) return true;
        Uri uri = Uri.parse(url);
        String scheme = uri.getScheme();
        if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
            return false; // 在 WebView 内部打开
        }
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
        Intent takePicture = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        Intent content = new Intent(Intent.ACTION_GET_CONTENT);
        content.addCategory(Intent.CATEGORY_OPENABLE);
        String[] accept = params != null ? params.getAcceptTypes() : null;
        String type = (accept != null && accept.length > 0) ? accept[0] : "image/*";
        content.setType(type);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            content.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        Intent[] initial = new Intent[]{takePicture};
        Intent chooser = Intent.createChooser(content, "选择图片或文件");
        chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, initial);
        return chooser;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FILE_CHOOSER) return;
        if (filePathCallback == null) return;

        final java.util.List<Uri> picked = new java.util.ArrayList<>();
        if (resultCode == RESULT_OK && data != null) {
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++) picked.add(clip.getItemAt(i).getUri());
            } else if (data.getData() != null) {
                picked.add(data.getData());
            }
        }
        final ValueCallback<Uri[]> callback = filePathCallback;
        filePathCallback = null;
        if (picked.isEmpty()) {
            callback.onReceiveValue(null);
            return;
        }

        // 大于 5MB 的图片自动压缩（后台线程，压缩完再交还给网页）
        new Thread(() -> {
            final Uri[] results = new Uri[picked.size()];
            int compressed = 0;
            for (int i = 0; i < picked.size(); i++) {
                Uri raw = picked.get(i);
                Uri out = ImageCompressor.compressIfNeeded(getApplicationContext(), raw);
                if (out != raw) compressed++;
                results[i] = out;
            }
            final int compressedCount = compressed;
            runOnUiThread(() -> {
                if (compressedCount > 0) {
                    Toast.makeText(MainActivity.this,
                            "图片超过 5MB，已自动压缩 " + compressedCount + " 张", Toast.LENGTH_SHORT).show();
                }
                callback.onReceiveValue(results);
            });
        }).start();
    }

    private void hideCustomView() {
        if (customView == null) return;
        root.removeView(customView);
        customView = null;
        if (customViewCallback != null) {
            customViewCallback.onCustomViewHidden();
            customViewCallback = null;
        }
        webView.setVisibility(View.VISIBLE);
    }

    @Override
    public void onBackPressed() {
        if (customView != null) {
            hideCustomView();
        } else if (webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.setWebViewClient(null);
            webView.setWebChromeClient(null);
            webView.destroy();
        }
        super.onDestroy();
    }
}
