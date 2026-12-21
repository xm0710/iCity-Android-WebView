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
import android.graphics.Typeface;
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

public class MainActivity extends NavActivity {
    private static final String TAG = "iCityApp";
    private static final String HOME_URL = ActionConfig.HOME_URL;
    private static final int REQ_FILE_CHOOSER = 1001;

    // 三个并列的顶层标签：首页 WebView / 日记页 / 设置页（不压返回栈）
    public static final int TAB_HOME = 0;
    public static final int TAB_DIARY = 1;
    public static final int TAB_SETTINGS = 2;

    private static final String STATE_TAB = "main_tab";
    private static final String STATE_URL = "main_url";
    private static final String STATE_DIARY_SCROLL = "main_diary_scroll";
    private static final String STATE_SETTINGS_SCROLL = "main_settings_scroll";

    private WebView webView;
    private FrameLayout root;       // 最外层：容纳主界面 + 全屏视频覆盖层 + 账号卡片展开层
    private LinearLayout mainColumn; // 主界面纵向列：页面宿主（三个标签页）+ 底部导航栏
    private FrameLayout pageHost;    // 三个并列标签页的容器
    private ValueCallback<Uri[]> filePathCallback;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;

    // 主题随设置页切换：保存引用以便 onResume / 主题切换时重新着色
    private LinearLayout bottomNav;
    private final TextView[] navLabels = new TextView[TAB_COUNT];
    private TextView pinButton;
    private String appliedTheme = "";
    private View[] navIndicators = new View[TAB_COUNT];
    private int lastNavSelected = -1;

    private static final int TAB_COUNT = TabHostController.TAB_COUNT;
    private TabHostController tabs;
    private DiaryPage diaryPage;
    private SettingsPage settingsPage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);

        // 最外层容器（全屏视频 / 账号卡片展开层往这里加覆盖层）
        root = new FrameLayout(this);

        // 主界面：纵向 = 标签页宿主（占满剩余） + 底部导航栏（常驻，不参与标签页切换滑动）
        mainColumn = new LinearLayout(this);
        mainColumn.setOrientation(LinearLayout.VERTICAL);
        root.addView(mainColumn, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        pageHost = new FrameLayout(this);
        mainColumn.addView(pageHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        webView = new WebView(getApplicationContext());
        setupWebView();

        // 标签宿主：首页(WebView) / 日记 / 设置 三个并列顶层页面，懒创建后常驻内存保留状态
        tabs = new TabHostController(this, pageHost, new TabHostController.Provider() {
            @Override
            public View createPage(int tab) {
                if (tab == TAB_HOME) return webView;
                if (tab == TAB_DIARY) {
                    diaryPage = new DiaryPage(MainActivity.this, new DiaryPage.Host() {
                        @Override
                        public void openHomeTab() {
                            tabs.selectTab(TAB_HOME, true);
                        }
                    });
                    return diaryPage.view();
                }
                settingsPage = new SettingsPage(MainActivity.this, root, new SettingsPage.Host() {
                    @Override
                    public void onThemeChanged() {
                        onSettingsThemeChanged();
                    }

                    @Override
                    public void openUpdatePage() {
                        NavTransitions.push(MainActivity.this, new Intent(MainActivity.this, UpdateActivity.class));
                    }

                    @Override
                    public void openHomeTab() {
                        if (tabs != null) tabs.selectTab(TAB_HOME, true);
                    }
                });
                return settingsPage.view();
            }
        }, new TabHostController.Listener() {
            @Override
            public void onTabSelected(int tab) {
                // 底栏只更新选中状态（不参与页面滑动）
                // 切到设置页刷新账号卡片/更新提示；离开设置页收起展开卡片（叠层不跟随标签泄漏）
                if (tab == TAB_SETTINGS && settingsPage != null) settingsPage.onShown();
                if (tab != TAB_SETTINGS && settingsPage != null) settingsPage.onHidden();
                refreshNavSelection();
                if (pinButton != null) pinButton.setVisibility(tab == TAB_HOME ? View.VISIBLE : View.GONE);
            }
        });

        // 底部导航栏：首页 | 日记 | 设置
        appliedTheme = ThemeManager.themeOf(this);
        bottomNav = buildBottomNav();
        mainColumn.addView(bottomNav, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 悬浮"存到小部件"按钮（首页显示，悬浮在页面底部）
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
        installMainBack();

        // 恢复上次选中的标签（不带动画）；只创建当前标签页，其它标签首次点击时创建
        int startTab = TAB_HOME;
        String startUrl = HOME_URL;
        int diaryScroll = -1, settingsScroll = -1;
        if (savedInstanceState != null) {
            startTab = savedInstanceState.getInt(STATE_TAB, TAB_HOME);
            String savedUrl = savedInstanceState.getString(STATE_URL);
            if (isCityUrl(savedUrl)) startUrl = savedUrl;
            diaryScroll = savedInstanceState.getInt(STATE_DIARY_SCROLL, -1);
            settingsScroll = savedInstanceState.getInt(STATE_SETTINGS_SCROLL, -1);
        }
        tabs.snapTo(startTab);
        if (startTab == TAB_DIARY && diaryPage != null && diaryScroll >= 0) diaryPage.restoreScroll(diaryScroll);
        if (startTab == TAB_SETTINGS && settingsPage != null && settingsScroll >= 0) {
            settingsPage.restoreScroll(settingsScroll);
        }

        // 外部入口（冷启动）：与 onNewIntent 共用 readIntent 一次性消费
        if (savedInstanceState == null) {
            if (!readIntent(getIntent())) webView.loadUrl(startUrl);
        } else {
            stripOneShotExtras(getIntent());
            webView.loadUrl(startUrl);
        }
        refreshNavSelection();

        // 静默检查更新（只缓存最新版本与公告，有新版不弹窗；设置→软件更新 页查看）
        Updater.autoCheck(this);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (tabs != null) outState.putInt(STATE_TAB, tabs.getCurrentTab());
        if (webView != null) {
            String u = webView.getUrl();
            if (isCityUrl(u)) outState.putString(STATE_URL, u);
        }
        if (diaryPage != null) outState.putInt(STATE_DIARY_SCROLL, diaryPage.getScrollY());
        if (settingsPage != null) outState.putInt(STATE_SETTINGS_SCROLL, settingsPage.getScrollY());
    }

    /**
     * 设置页切换主题（原地生效，不重建 Activity、不丢标签状态）：
     * 重新套用主题 → 重建底栏/状态栏配色 → 重绘已创建的日记与设置页 → 刷新选中态。
     */
    private void onSettingsThemeChanged() {
        String theme = ThemeManager.themeOf(this);
        if (theme.equals(appliedTheme)) return;
        ThemeManager.apply(this);
        appliedTheme = theme;
        applyThemeColors();
        rebuildBottomNav();
        lastNavSelected = -1;
        if (tabs != null) {
            if (tabs.getPageContent(TAB_DIARY) != null && diaryPage != null) diaryPage.rebuildForTheme();
            if (tabs.getPageContent(TAB_SETTINGS) != null && settingsPage != null) settingsPage.rebuildForTheme();
        }
        // v1.14：网页内 M3 皮肤跟随主题即时注入 / 移除（不用重载首页）
        WebTheme.apply(this, webView);
        refreshNavSelection();
    }

    /** 重建底栏（主题切换时）：保留主界面布局，只替换底栏视图。 */
    private void rebuildBottomNav() {
        if (bottomNav == null || mainColumn == null) return;
        mainColumn.removeView(bottomNav);
        bottomNav = buildBottomNav();
        mainColumn.addView(bottomNav, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    // 构建应用内底部导航栏：首页 | 日记 | 设置（常驻在标签页宿主下方，切换标签时本身不移动，只更新选中态）
    private LinearLayout buildBottomNav() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        String theme = ThemeManager.themeOf(this);
        boolean gxt = WidgetProvider.THEME_GXT.equals(theme);
        boolean m3 = WidgetProvider.THEME_M3.equals(theme);
        navIndicators = new View[TAB_COUNT];

        // M3：surfaceContainer 底、无分割线、选中图标后有 primaryContainer 指示胶囊（切换时弹性出现）
        bar.setBackgroundColor(m3 ? Glass.attr(this, R.attr.icityNavBg, 0xFFEDEDF4)
                : (gxt ? 0xFF15202B : 0xFFFFFFFF));
        bar.setElevation(m3 ? 0f : 6f);
        int iconResHome = gxt ? R.drawable.ic_home : R.drawable.ic_home_light;
        int iconResDiary = gxt ? R.drawable.ic_diary : R.drawable.ic_diary_light;
        int iconResSet = gxt ? R.drawable.ic_settings : R.drawable.ic_settings_light;
        int textColor = m3 ? Glass.attr(this, R.attr.icityNavInactive, 0xFF44474E)
                : (gxt ? 0xFFB7C9D6 : 0xFF5F6368);
        int dividerColor = gxt ? 0xFF33414E : 0xFFE8E8E8;

        int[] icons = {iconResHome, iconResDiary, iconResSet};
        String[] labels = {"首页", "日记", "设置"};
        ActionConfig.Action[] actions = {ActionConfig.HOME, ActionConfig.DIARY, ActionConfig.SETTINGS};

        for (int i = 0; i < TAB_COUNT; i++) {
            final ActionConfig.Action action = actions[i];
            LinearLayout item = navItem(icons[i], labels[i], textColor, m3);
            // 底部导航项点击统一交给 ActionExecutor 处理（稳定 URL / 网页原元素 / 原生页）
            item.setOnClickListener(v -> onNavClick(action));
            item.setContentDescription(labels[i]);
            navLabels[i] = (TextView) item.getChildAt(1);
            ViewGroup iconBox = (ViewGroup) item.getChildAt(0);
            navIndicators[i] = iconBox.getChildAt(0);
            bar.addView(item, new LinearLayout.LayoutParams(0, dip(m3 ? 62 : 56), 1f));
            if (!m3 && i < TAB_COUNT - 1) bar.addView(navDivider(dividerColor));
        }
        return bar;
    }

    private TextView navDivider(int color) {
        TextView divider = new TextView(this);
        divider.setLayoutParams(new LinearLayout.LayoutParams(dip(1), dip(22)));
        divider.setBackgroundColor(color);
        return divider;
    }

    // 生成一个"图标 + 文字"竖向排列的导航项；M3 主题下图标后带选中指示胶囊（其余主题隐藏）
    private LinearLayout navItem(int iconRes, String label, int textColor, boolean m3) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setPadding(0, dip(m3 ? 4 : 6), 0, dip(m3 ? 4 : 6));
        item.setBackground(createNavBg());

        FrameLayout iconBox = new FrameLayout(this);
        View indicator = new View(this);
        if (m3) {
            indicator.setBackground(M3.shape(this,
                    Glass.attr(this, R.attr.icityPrimaryContainer, 0xFFD6E3FF), 999f));
            indicator.setLayoutParams(new FrameLayout.LayoutParams(dip(56), dip(30)));
            indicator.setVisibility(View.INVISIBLE);
        }
        iconBox.addView(indicator);

        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        int size = dip(22);
        icon.setLayoutParams(new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
        iconBox.addView(icon);
        item.addView(iconBox, new LinearLayout.LayoutParams(dip(m3 ? 56 : 22), dip(m3 ? 30 : 22)));

        TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(11);
        text.setTextColor(textColor);
        text.setGravity(Gravity.CENTER);
        M3.type(this, text, M3.LABEL_MEDIUM);
        item.addView(text);
        return item;
    }

    /**
     * 底部导航项点击：统一交给 ActionExecutor。
     * - home：配置了稳定 URL → webView.loadUrl()，并切回首页标签；
     * - diary / settings：应用原生页 → 执行器回调打开对应标签页（不压返回栈）。
     */
    private void onNavClick(ActionConfig.Action action) {
        if (action == null) return;
        // 点击立刻高亮选中项（快速连点时不等动画排队，交互反馈不滞后）
        applyNavSelection(action.navIndex);
        boolean handled = ActionExecutor.execute(action, webView, new ActionExecutor.NativeAction() {
            @Override
            public void open(ActionConfig.Action a) {
                if ("home".equals(a.actionId)) tabs.selectTab(TAB_HOME, true);
                else if ("diary".equals(a.actionId)) tabs.selectTab(TAB_DIARY, true);
                else if ("settings".equals(a.actionId)) tabs.selectTab(TAB_SETTINGS, true);
            }
        });
        if (handled && action.mode == ActionConfig.Mode.URL) {
            // 首页：切回首页标签即可，不再弹「已回到首页」轻提示；地址已在首页时执行器不会重复加载
            tabs.selectTab(TAB_HOME, true);
        }
    }

    /** 按当前标签 + 网页内部路径刷新底栏选中态（网页内切换页面后导航状态也随之更新）。 */
    private void refreshNavSelection() {
        int selected = tabs != null ? tabs.getCurrentTab() : TAB_HOME;
        if (selected == TAB_HOME && webView != null) {
            ActionConfig.Action a = ActionConfig.actionForUrl(webView.getUrl());
            if (a != null) selected = a.navIndex;
        }
        applyNavSelection(selected);
    }

    private void applyNavSelection(int selected) {
        String theme = ThemeManager.themeOf(this);
        boolean gxt = WidgetProvider.THEME_GXT.equals(theme);
        boolean m3 = WidgetProvider.THEME_M3.equals(theme);
        int textColor = m3 ? Glass.attr(this, R.attr.icityNavInactive, 0xFF44474E)
                : (gxt ? 0xFFB7C9D6 : 0xFF5F6368);
        int activeColor = m3 ? Glass.attr(this, R.attr.icityAccent, 0xFF415F91)
                : (gxt ? 0xFF1D9BF0 : 0xFF1976D2);
        boolean changed = selected != lastNavSelected;
        boolean reduce = NavTransitions.isReducedMotion(this);
        for (int i = 0; i < navLabels.length; i++) {
            TextView label = navLabels[i];
            if (label == null) continue;
            boolean sel = i == selected;
            label.setTextColor(sel ? activeColor : textColor);
            if (m3) {
                label.setTypeface(Typeface.create(sel ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
            } else {
                label.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            }
            View ind = navIndicators != null && i < navIndicators.length ? navIndicators[i] : null;
            if (ind == null) continue;
            if (m3 && sel) {
                ind.setVisibility(View.VISIBLE);
                if (changed && !reduce) {
                    // 点击反馈：选中指示胶囊弹性展开（M3 Expressive，仅底栏点击时）
                    ind.setScaleX(0.4f);
                    ind.setScaleY(0.4f);
                    ind.animate().scaleX(1f).scaleY(1f).setDuration(320)
                            .setInterpolator(M3.spring()).start();
                } else {
                    ind.setScaleX(1f);
                    ind.setScaleY(1f);
                }
            } else {
                ind.animate().cancel();
                ind.setVisibility(View.INVISIBLE);
            }
        }
        lastNavSelected = selected;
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
        // 热启动：与冷启动同一入口，小部件动作（like/save）与 open_profile_edit/open_url 都能落页
        readIntent(intent);
    }

    /**
     * 外部入口一次性消费（onCreate 冷启动与 onNewIntent 热启动共用）：
     * - open_profile_edit：打开网页版编辑；open_url：仅站内 icity.ly 才打开；
     * - widget_action：like/save 提示到网页内操作。
     * 读取后立即清除 extra，重建或复用 Intent 时不会重复跳转/重复提示。
     * @return 是否加载了新的 URL
     */
    private boolean readIntent(Intent intent) {
        if (intent == null) return false;
        boolean openEdit = intent.getBooleanExtra("open_profile_edit", false);
        String openUrl = intent.getStringExtra("open_url");
        String action = intent.getStringExtra(WidgetProvider.EXTRA_ACTION);
        stripOneShotExtras(intent);

        boolean loaded = false;
        if (openEdit) {
            if (tabs != null) tabs.selectTab(TAB_HOME, true);
            webView.loadUrl("https://icity.ly/users/edit");
            loaded = true;
        } else if (isCityUrl(openUrl)) {
            if (tabs != null) tabs.selectTab(TAB_HOME, true);
            webView.loadUrl(openUrl);
            loaded = true;
        }
        if ("like".equals(action)) {
            Toast.makeText(this, "请在网页内点「喜欢」完成点赞", Toast.LENGTH_LONG).show();
        } else if ("save".equals(action)) {
            Toast.makeText(this, "请在网页内使用「存为图片」", Toast.LENGTH_LONG).show();
        }
        return loaded;
    }

    /** 清除入口一次性 extra，避免重建/复用 Intent 时重复消费。 */
    private static void stripOneShotExtras(Intent intent) {
        if (intent == null) return;
        intent.removeExtra("open_profile_edit");
        intent.removeExtra("open_url");
        intent.removeExtra(WidgetProvider.EXTRA_ACTION);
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
        // 个人资料已同步到 icity.ly 账号：刷新首页 WebView，让站点头像/昵称同步更新
        if (webView != null && ProfileSync.consumeAccountDirty()) {
            if (webView.getUrl() != null && isCityUrl(webView.getUrl())) {
                webView.reload();
            } else {
                webView.loadUrl(ActionConfig.HOME_URL);
            }
        }
        // 从二级页返回（如资料编辑换头像、软件更新检查）时刷新当前设置标签页
        if (tabs != null && tabs.getCurrentTab() == TAB_SETTINGS && settingsPage != null) {
            settingsPage.onShown();
        }
    }

    // 让首页原生 UI 跟随设置页选择的主题
    private void applyTheme() {
        String theme = ThemeManager.themeOf(this);
        // 只有主题真正变化才重建底栏，避免每次 onResume 重建造成返回首页时跳动
        if (!theme.equals(appliedTheme)) {
            appliedTheme = theme;
            applyThemeColors();
            rebuildBottomNav();
            lastNavSelected = -1;
            // v1.14：从别处改了主题回来时，同步网页内 M3 皮肤
            WebTheme.apply(this, webView);
            refreshNavSelection();
        } else {
            applyThemeColors();
        }
    }

    /** 状态栏、根背景、悬浮按钮按当前主题（native / gxt / m3）着色。 */
    private void applyThemeColors() {
        String theme = ThemeManager.themeOf(this);
        boolean gxt = WidgetProvider.THEME_GXT.equals(theme);
        boolean m3 = WidgetProvider.THEME_M3.equals(theme);
        // M3：浅色 surface 状态栏 + 深色图标；gxt 深色；native 蓝
        getWindow().setStatusBarColor(m3 ? 0xFFF9F9FF : (gxt ? 0xFF15202B : 0xFF1976D2));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            View decor = getWindow().getDecorView();
            int flags = decor.getSystemUiVisibility();
            if (m3) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            decor.setSystemUiVisibility(flags);
        }
        if (root != null) {
            root.setBackgroundColor(m3 ? 0xFFF9F9FF : (gxt ? 0xFF15202B : 0xFFFFFFFF));
        }
        if (pinButton != null) {
            if (m3) {
                // M3：primaryContainer 大圆角 FAB，深色图标文字
                pinButton.setBackground(M3.shape(this, 0xFFD6E3FF, 16f));
                pinButton.setTextColor(0xFF001B3E);
                pinButton.setElevation(3f);
            } else {
                // 原圆角背景：原生风=蓝色，推特风=推特蓝
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(22f);
                g.setColor(gxt ? 0xFF1D9BF0 : 0xFF1976D2);
                pinButton.setBackground(g);
                pinButton.setTextColor(0xFFFFFFFF);
                pinButton.setElevation(8f);
            }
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
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                ActionExecutor.onPageChanged();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                Log.d(TAG, "Loaded: " + url);
                ActionExecutor.onPageFinished(MainActivity.this, view, url);
                refreshNavSelection();
                // 探测 icity.ly 登录态（登录/退出后及时更新，未登录时禁止编辑个人资料）
                if (isCityUrl(url) && view != null) {
                    // v1.14：M3 主题下给网页原生 UI 注入皮肤（其余主题移除，保持网页原色）
                    WebTheme.apply(MainActivity.this, view);
                    view.evaluateJavascript(LoginState.PROBE_JS,
                            value -> LoginState.onProbeResult(getApplicationContext(), value));
                }
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                super.doUpdateVisitedHistory(view, url, isReload);
                if (tabs != null && tabs.getCurrentTab() == TAB_HOME) {
                    ActionExecutor.onHistoryChanged(MainActivity.this, view, url);
                    refreshNavSelection();
                }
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
        String js = DiaryScraper.CAPTURE_JS;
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

    /**
     * 统一返回：视频全屏 → 设置页展开卡片（先关叠层）→ 非首页标签回首页标签 →
     * 首页网页历史后退 → 已在首页且无历史再按退出应用（标签切换不产生返回栈记录）。
     */
    private void installMainBack() {
        installBack(new NavBack() {
            @Override
            public void onBack() {
                if (customView != null) {
                    hideCustomView();
                } else if (tabs != null && tabs.getCurrentTab() == TAB_SETTINGS
                        && settingsPage != null && settingsPage.isCardExpanded()) {
                    settingsPage.collapseCard();
                } else if (tabs != null && tabs.getCurrentTab() != TAB_HOME) {
                    tabs.selectTab(TAB_HOME, true);
                } else if (webView.canGoBack()) {
                    webView.goBack();
                } else {
                    NavTransitions.pop(MainActivity.this);
                }
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (diaryPage != null) {
            diaryPage.onDestroy();
            diaryPage = null;
        }
        if (webView != null) {
            webView.setWebViewClient(null);
            webView.setWebChromeClient(null);
            webView.destroy();
        }
        super.onDestroy();
    }
}
