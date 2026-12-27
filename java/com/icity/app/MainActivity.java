package com.icity.app;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.MimeTypeMap;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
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
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends NavActivity {
    private static final String TAG = "iCityApp";
    private static final String HOME_URL = ActionConfig.HOME_URL;
    private static final int REQ_FILE_CHOOSER = 1001;
    private static final int REQ_PICK_MEDIA = 1002;

    // 四个并列的顶层标签：首页 WebView / 日记页 / 灵感页 / 设置页（不压返回栈）
    public static final int TAB_HOME = 0;
    public static final int TAB_DIARY = 1;
    public static final int TAB_INSPIRATION = 2;
    public static final int TAB_SETTINGS = 3;

    private static final String STATE_TAB = "main_tab";
    private static final String STATE_URL = "main_url";
    private static final String STATE_DIARY_SCROLL = "main_diary_scroll";
    private static final String STATE_SETTINGS_SCROLL = "main_settings_scroll";

    private WebView webView;
    private FrameLayout root;       // 最外层：容纳页面宿主 + 全屏视频覆盖层 + 账号卡片展开层 + 悬浮底栏
    private FrameLayout pageHost;    // 四个并列标签页的容器（占满全屏，内容可延伸到底栏后方）
    private ValueCallback<Uri[]> filePathCallback;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;

    // v1.24 按开发文档重做：悬浮液态玻璃（稳定半透明材质）底部导航栏（仅预设四分类 + 中间加号入口）
    private BottomNavBar navBar;
    private static final int NAV_HOME = BottomNavBar.SLOT_HOME;
    private static final int NAV_DIARY = BottomNavBar.SLOT_DIARY;
    private static final int NAV_INSPIRATION = BottomNavBar.SLOT_INSPIRATION;
    private static final int NAV_SETTINGS = BottomNavBar.SLOT_SETTINGS;
    private int navBottomInsetPx = 0;
    private int navSideInsetPx = 0;
    // 液态玻璃导航栏：后方页面内容的模糊采样（见 BottomNavBar / LiquidGlassSurfaceDrawable）
    private Bitmap navBackdropBitmap;
    private boolean navBackdropScheduled = false;
    private long lastNavBackdropAt = 0L;
    // v0.34：首页 WebView 滚动期间暂停后方模糊采样，滚动停下后再补一帧，避免滑动卡顿
    private long lastWebScrollAt = 0L;
    private final Runnable navBackdropTask = new Runnable() {
        @Override
        public void run() {
            navBackdropScheduled = false;
            captureNavBackdrop();
        }
    };
    private FrameLayout composerLayer;
    private LinearLayout modePanel;
    private LinearLayout composerPanel;
    private ElasticComposerScroll composerScroll;
    private TextView composerTitle;
    private TextView composerSubmit;
    private TextView attachButton;
    private LinearLayout privacyRow;
    private TextView privacyLabel;
    private ImageView privacyChevron;
    private LinearLayout privacyOptions;
    private final java.util.List<TextView> privacyOptionViews = new java.util.ArrayList<>();
    private boolean privacyOptionsOpen = false;
    private float composerPullPx = 0f;
    private LinearLayout mediaRow;
    private HorizontalScrollView mediaScroll;
    private EditText composerInput;
    // v0.46：标题输入框（可选，与站点发布框一致）与图片展示顺序调整
    private EditText composerTitleInput;
    private LinearLayout orderRow;
    private TextView orderLabel;
    private TextView reorderLeft;
    private TextView reorderRight;
    private int selectedMediaIndex = -1;
    // v0.49.9：可见范围（1 公开 / 2 仅好友 / 3 私密）与键盘避让、骨架屏状态
    private int privacyLevel = 1;
    private int pendingDirectPrivacy = 1;
    private boolean imeVisible = false;
    private int imeBottomPx = 0;
    private HomeSkeletonView homeSkeleton;
    private boolean homeSkeletonShowing = false;
    private boolean homeSkeletonPending = false;
    private boolean firstHomeLoadDone = false;
    private long homeSkeletonShownAt = 0L;
    private int homeSkeletonEpoch = 0;
    private boolean pullArmed = false;
    private float pullDownX = 0f, pullDownY = 0f;
    // v0.49.11：太阳下拉刷新 + 极克制阴影 + 输入面板收起/键盘检测
    private SunRefreshView sunRefresh;
    private boolean pullTracking = false;
    private boolean pullActive = false;
    private boolean pullRefreshing = false;
    private float pullDistancePx = 0f;
    private int pullThresholdPx = 300, pullMaxPx = 480, pullRefreshOffsetPx = 168;
    private long pullRefreshStartedAt = 0L;
    private ValueAnimator pullAnim;
    private ValueAnimator sunSpinAnim;
    private ValueAnimator composerCloseAnim;
    private boolean inlineClosing = false;
    private int maxRootHeightPx = 0;
    private int lastHomeScrollY = 0;
    private boolean bottomNavCompact = false;
    private boolean topTabsCompact = false;
    private View composerScrim;
    private boolean composerOpen = false;
    private int composerMode = 0; // 0 未选；1 直接发日记；2 保存灵感
    private String editingInspirationId = "";
    private final List<MediaItem> composerMedia = new ArrayList<>();
    private final List<String> editingOldFiles = new ArrayList<>();
    private boolean pendingDirectPost = false;
    private String pendingDirectTitle = "";
    private String pendingDirectText = "";
    private List<String> pendingDirectImages = new ArrayList<>();
    // v0.49：首页发布框由原生内联面板接管（不是弹窗），位置跟随网页里的原发布框占位
    private boolean inlineComposer = false;
    private int inlineLeftPx = 0, inlineTopPx = 0, inlineWidthPx = 0;
    private int inlineScrollAtSync = 0;
    private int inlineLastContentH = 0;
    private int inlineHostStartPx = 0;
    private boolean inlineRectReady = false;
    private boolean inlineAnimating = false;
    private ValueAnimator inlineExpandAnim;
    private View composerHeaderRow;
    // v0.56：原站登录页账号/密码原生输入面板（WebView 网页输入框易发虚）
    private FrameLayout loginLayer;
    private LinearLayout loginPanel;
    private EditText loginUserInput;
    private EditText loginPassInput;
    private TextView loginError;
    private boolean loginPanelOpen = false;
    // v0.49：提交时暂存给网页原发布框读取的图片路径（JS 桥按索引读取 Base64）
    private volatile List<String> webStagePhotos = java.util.Collections.emptyList();
    // 非空表示本次发布来自「灵感 → 发送至日记」，成功后移除该灵感，失败则原样保留
    private String pendingInspirationId = "";
    // 二级页（日记详情/原帖）浮层返回按钮：进入详情页时隐藏底栏并显示左上角返回
    private TextView webBackButton;
    // 二级页浮层状态缓存：仅在进入/离开详情页时触发一次淡入淡出，避免每次历史变化都重播动画
    private boolean chromeDetailState = false;
    private String appliedTheme = "";
    // v0.48：本 Activity 构建时使用的 UI 风格（换风格时整页重建，保证发布面板等动态控件同步换肤）
    private String builtUiStyle = "";
    // v0.41：从日记列表直进原帖，加载期隐藏 WebView 避免闪出首页 feed
    private String pendingOpenUrl = "";
    // 当前首页正在查看「从日记列表打开的原帖」：返回时回到日记列表而非首页 feed
    private boolean postFromDiary = false;
    private static final class MediaItem {
        String path;
        boolean video;
        MediaItem(String path, boolean video) { this.path = path; this.video = video; }
    }

    private static final int TAB_COUNT = TabHostController.TAB_COUNT;
    private TabHostController tabs;
    private DiaryPage diaryPage;
    private InspirationPage inspirationPage;
    private SettingsPage settingsPage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        builtUiStyle = UiStyle.current(this);

        // 最外层容器（全屏视频 / 账号卡片展开层 / 悬浮底栏 / 发布面板都叠在这里）
        root = new FrameLayout(this);

        // v1.24 按开发文档（方案 C）：页面宿主占满全屏，内容延伸到底部悬浮导航栏后方
        pageHost = new FrameLayout(this);
        pageHost.setClipChildren(false);
        root.addView(pageHost, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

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

                        @Override
                        public void openPost(String url) {
                            MainActivity.this.openPost(url);
                        }
                    });
                    diaryPage.setBottomInset(navContentBottomInset());
                    return diaryPage.view();
                }
                if (tab == TAB_INSPIRATION) {
                    inspirationPage = new InspirationPage(MainActivity.this, new InspirationPage.Host() {
                        @Override
                        public void edit(Inspiration item) {
                            openInspirationComposer(item);
                        }

                        @Override
                        public void sendToDiary(Inspiration item) {
                            sendInspirationToDiary(item);
                        }
                    });
                    inspirationPage.setBottomInset(navContentBottomInset());
                    return inspirationPage.view();
                }
                settingsPage = new SettingsPage(MainActivity.this, root, new SettingsPage.Host() {
                    @Override
                    public void onThemeChanged() {
                        onSettingsThemeChanged();
                    }

                    @Override
                    public void onNavStyleChanged() {
                        onSettingsNavStyleChanged();
                    }

                    @Override
                    public void openUpdatePage() {
                        NavTransitions.push(MainActivity.this, new Intent(MainActivity.this, UpdateActivity.class));
                    }

                    @Override
                    public void openHomeTab() {
                        if (tabs != null) tabs.selectTab(TAB_HOME, true);
                    }

                    @Override
                    public void openAccountSettings() {
                        // v0.58：作为二级页推入，不切回首页标签、不显示底部导航栏
                        NavTransitions.push(MainActivity.this,
                                new Intent(MainActivity.this, AccountSettingsActivity.class));
                    }

                    @Override
                    public void onAccountCleared() {
                        clearAccountScopedData(true);
                    }
                });
                settingsPage.setBottomInset(navContentBottomInset());
                return settingsPage.view();
            }
        }, new TabHostController.Listener() {
            @Override
            public void onTabSelected(int tab) {
                // v0.49：离开首页时收起原生内联发布框并恢复网页原发布框（不弹窗）
                if (tab != TAB_HOME) {
                    if (loginPanelOpen) closeNativeLogin();
                    if (inlineComposer) closeComposer();
                    cancelHomePullRefresh(false);
                    dismissHomeSkeletonImmediate();
                    setBottomNavCompact(false, false);
                    clearTopTabsState(false);
                } else if (webView != null) {
                    lastHomeScrollY = 0;
                }
                // 独立底栏只更新选中状态（不随页面切换滑动）
                if (tab == TAB_SETTINGS && settingsPage != null) {
                    settingsPage.onShown();
                    // 登录后若账号信息尚未写入缓存，切到设置时主动补一次探测，避免顶部卡片长时间空白
                    if (LoginState.isLoggedIn(MainActivity.this)) syncWebAccount(webView);
                }
                if (tab != TAB_SETTINGS && settingsPage != null) settingsPage.onHidden();
                if (tab == TAB_INSPIRATION && inspirationPage != null) inspirationPage.refresh();
                refreshNavSelection();
                // 切换标签时先快速采样一次（玻璃立刻透出新页面），切换动画结束后再采样收敛
                scheduleNavBackdrop(50);
                if (root != null) {
                    root.postDelayed(() -> scheduleNavBackdrop(40), TabHostController.DURATION_MS + 100);
                }
            }
        });

        // v0.49.9：首页骨架屏覆盖层（位于 WebView 之上、悬浮底栏之下；首次进入/下拉刷新时显示，数据就绪后淡出）
        homeSkeleton = new HomeSkeletonView(this);
        homeSkeleton.setVisibility(View.GONE);
        homeSkeleton.setAlpha(1f);
        root.addView(homeSkeleton, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // v0.49.11：下拉刷新太阳指示器（位于骨架屏之上、悬浮底栏之下）
        pullThresholdPx = dip(100);
        pullMaxPx = dip(160);
        pullRefreshOffsetPx = dip(56);
        sunRefresh = new SunRefreshView(this);
        sunRefresh.setVisibility(View.GONE);
        root.addView(sunRefresh, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // v1.24 按开发文档 §2.1：悬浮底栏叠在页面宿主之上（左右 12dp、底部 12dp + 系统安全区）
        appliedTheme = ThemeManager.signatureOf(this);
        navBar = new BottomNavBar(this, this::onNavBarSlot);
        navBar.plusButton.setOnClickListener(v -> onClickPlus());
        FrameLayout.LayoutParams navLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, navBar.preferredHeight(),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        navLp.setMargins(dip(BottomNavBar.MARGIN_DP), 0, dip(BottomNavBar.MARGIN_DP),
                dip(BottomNavBar.MARGIN_DP));
        root.addView(navBar, navLp);

        // 二级页（原帖/日记详情）左上角返回按钮：隐藏式半透明小圆键，进入详情页时淡入，点击返回上一级
        webBackButton = new TextView(this);
        webBackButton.setContentDescription("返回");
        AppIcons.setIconOnly(webBackButton, R.drawable.ic_v2_back, Glass.textPrimary(this), 18);
        webBackButton.setTextColor(Glass.textPrimary(this));
        webBackButton.setAlpha(0.82f);
        boolean gxtBack = Glass.isGxt(this);
        GradientDrawable backBg = new GradientDrawable();
        backBg.setShape(GradientDrawable.OVAL);
        backBg.setColor(gxtBack ? 0x88222E38 : 0x88FFFFFF);
        webBackButton.setBackground(backBg);
        webBackButton.setElevation(3f);
        FrameLayout.LayoutParams bbp = new FrameLayout.LayoutParams(
                dip(32), dip(32), Gravity.TOP | Gravity.START);
        bbp.setMargins(dip(8), dip(8), 0, 0);
        root.addView(webBackButton, bbp);
        webBackButton.setVisibility(View.GONE);
        webBackButton.setOnClickListener(v -> {
            if (postFromDiary && tabs != null) {
                postFromDiary = false;
                tabs.selectTab(TAB_DIARY, true);
            } else if (webView != null && webView.canGoBack()) {
                webView.goBack();
            } else if (webView != null) {
                webView.loadUrl(ActionConfig.HOME_URL);
            }
        });

        // 系统导航栏/手势条安全区：更新悬浮底栏边距、小部件按钮与各页 / 网页底部留白
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int left, right, bottom;
            boolean ime = false;
            int imeBottom = 0;
            int rh0 = root.getHeight();
            if (!imeVisible && rh0 > maxRootHeightPx) maxRootHeightPx = rh0;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.graphics.Insets sb = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                left = sb.left;
                right = sb.right;
                bottom = sb.bottom;
                ime = insets.isVisible(WindowInsets.Type.ime());
                // adjustResize 下部分 ROM 不派发 ime() 可见性：用根容器高度收缩兜底判断
                boolean shrunk = rh0 > 0 && maxRootHeightPx > 0 && rh0 < maxRootHeightPx - dip(120);
                ime = ime || shrunk;
                if (ime) imeBottom = Math.max(insets.getInsets(WindowInsets.Type.ime()).bottom,
                        shrunk ? Math.max(0, maxRootHeightPx - rh0) : 0);
            } else {
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
                // 系统栏稳定高度不随键盘变化；普通底部 inset 在 adjustResize 下会被键盘顶高
                bottom = insets.getStableInsetBottom();
                int sysBottom = insets.getSystemWindowInsetBottom();
                ime = sysBottom > bottom + dip(40);
                if (ime) imeBottom = sysBottom - bottom;
            }
            navBottomInsetPx = bottom;
            navSideInsetPx = Math.max(left, right);
            applyNavInsets();
            onImeInsetsChanged(ime, imeBottom);
            return insets;
        });

        // v1.19：加号叠层——第一阶段选择「直接发日记 / 保存灵感」，第二阶段是带照片/视频附件的发布面板
        composerLayer = new FrameLayout(this);
        composerScrim = new View(this);
        composerScrim.setBackgroundColor(0x14FFFFFF);
        composerScrim.setOnClickListener(v -> requestCancelComposer(null));
        composerLayer.addView(composerScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        modePanel = buildModePanel();
        FrameLayout.LayoutParams modeLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        modeLp.setMargins(dip(14), 0, dip(14), dip(94));
        composerLayer.addView(modePanel, modeLp);
        composerPanel = buildComposerPanel();
        // v0.46：新增标题行后用小屏 + 软键盘可能顶出屏幕，外层套 ScrollView 可上下滚动
        composerScroll = new ElasticComposerScroll(this);
        composerScroll.setFillViewport(false);
        composerScroll.setVerticalScrollBarEnabled(false);
        composerScroll.setPullListener(new ElasticComposerScroll.PullListener() {
            @Override public void onPullDown(float pullPx) { onComposerPullDown(pullPx); }
            @Override public void onPullRelease(float pullPx) { onComposerPullRelease(pullPx); }
            @Override public void onPullCancel() { onComposerPullCancel(); }
        });
        composerScroll.addView(composerPanel, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        panelLp.setMargins(dip(14), 0, dip(14), dip(94));
        composerLayer.addView(composerScroll, panelLp);
        modePanel.setVisibility(View.GONE);
        composerPanel.setVisibility(View.GONE);
        composerScroll.setVisibility(View.GONE);
        composerLayer.setVisibility(View.GONE);
        root.addView(composerLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // v0.56：原站登录页的原生输入面板（叠在网页与发布面板之上）
        loginLayer = new FrameLayout(this);
        View loginScrim = new View(this);
        loginScrim.setBackgroundColor(0x66000000);
        loginScrim.setOnClickListener(v -> closeNativeLogin());
        loginLayer.addView(loginScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        loginPanel = buildLoginPanel();
        FrameLayout.LayoutParams loginLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        loginLp.setMargins(dip(14), 0, dip(14), dip(24));
        loginLayer.addView(loginPanel, loginLp);
        loginLayer.setVisibility(View.GONE);
        root.addView(loginLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
        // v0.49.11：部分 ROM 在 adjustResize 下只缩窗口不发 ime() insets，补一层全局布局兜底检测键盘
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (root == null) return;
            int h = root.getHeight();
            if (h <= 0) return;
            if (!imeVisible && h > maxRootHeightPx) maxRootHeightPx = h;
            boolean shrunk = maxRootHeightPx > 0 && h < maxRootHeightPx - dip(120);
            if (shrunk && !imeVisible) {
                onImeInsetsChanged(true, Math.max(0, maxRootHeightPx - h));
            } else if (!shrunk && imeVisible) {
                onImeInsetsChanged(false, 0);
            }
        });
        installMainBack();
        // v0.49：升级后立刻刷新已添加的小部件（否则桌面仍显示旧布局/旧日期），并跟随键盘/布局变化重排内联发布框
        refreshWidgets();
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> updateInlineComposerPosition());

        // 液态玻璃：页面每次重绘（滚动、切换、网页更新）时节流重新采样后方内容
        pageHost.getViewTreeObserver().addOnPreDrawListener(() -> {
            if (navBar != null && navGlassActive()) {
                long now = SystemClock.uptimeMillis();
                if (now - lastNavBackdropAt >= 90L) scheduleNavBackdrop(16);
            }
            return true;
        });
        scheduleNavBackdrop(220);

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
        // v0.49.9：首次进入首页先展示与真实信息流同构的骨架屏，避免启动白屏等待
        if (startTab == TAB_HOME && isHomeUrl(startUrl)) {
            homeSkeletonPending = true;
            showHomeSkeletonImmediate();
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
        // v0.48：换 UI 风格时整套界面（含发布面板、二级页、底栏）都要换肤，直接重建当前 Activity
        String uiNow = UiStyle.current(this);
        if (!builtUiStyle.isEmpty() && !builtUiStyle.equals(uiNow)) {
            recreate();
            return;
        }
        // v1.15：主题与颜色任一变化都要重绘（签名 "风格:主题:颜色"，如 expressive:m3:green）
        String theme = ThemeManager.signatureOf(this);
        if (theme.equals(appliedTheme)) return;
        ThemeManager.apply(this);
        appliedTheme = theme;
        applyThemeColors();
        rebuildBottomNav();
        if (tabs != null) {
            if (tabs.getPageContent(TAB_DIARY) != null && diaryPage != null) diaryPage.rebuildForTheme();
            if (tabs.getPageContent(TAB_INSPIRATION) != null && inspirationPage != null) inspirationPage.rebuildForTheme();
            if (tabs.getPageContent(TAB_SETTINGS) != null && settingsPage != null) settingsPage.rebuildForTheme();
        }
        // v1.15：网页皮肤同时跟随主题颜色重注入
        // v1.14：网页内 M3 皮肤跟随主题即时注入 / 移除（不用重载首页）
        WebTheme.apply(this, webView);
        applyWebBottomSpacer(webView);
        refreshNavSelection();
    }

    /** 主题/颜色切换时只刷新悬浮底栏的材质与选中态（不改变页面布局）。 */
    private void rebuildBottomNav() {
        if (navBar != null) {
            navBar.refreshTheme();
            refreshNavSelection();
            scheduleNavBackdrop(60);
        }
    }

    /** 外观 → 导航栏 风格切换：立即换材质；切到液态玻璃时重新采样，切回经典胶囊时释放采样图。 */
    private void onSettingsNavStyleChanged() {
        if (navBar == null) return;
        boolean glass = navGlassActive();
        if (!glass) {
            navBar.clearBackdrop();
            recycleNavBackdrop();
        }
        navBar.refreshTheme();
        refreshNavSelection();
        if (glass) scheduleNavBackdrop(40);
    }

    // ===== 液态玻璃导航栏背景采样（参照 Kyant0/AndroidLiquidGlass 的 LayerBackdrop + Blur） =====

    /** v0.48：当前是否启用液态玻璃底栏采样（1 号 Expressive / 2 号液态玻璃；3/4/5 号底栏不采样）。 */
    private boolean navGlassActive() {
        return BottomNavBar.STYLE_GLASS.equals(BottomNavBar.styleOf(this)) && BottomNavBar.usesBackdrop(this);
    }

    private void scheduleNavBackdrop(long delayMs) {
        if (root == null || navBar == null || pageHost == null) return;
        if (!navGlassActive()) return;
        if (composerOpen) return;
        if (navBackdropScheduled) return;
        navBackdropScheduled = true;
        root.postDelayed(navBackdropTask, Math.max(16L, delayMs));
    }

    private void recycleNavBackdrop() {
        if (navBackdropBitmap != null && !navBackdropBitmap.isRecycled()) {
            navBackdropBitmap.recycle();
        }
        navBackdropBitmap = null;
    }

    /**
     * 截取胶囊后方的页面内容：缩小采样 -> 三次盒式模糊（近似高斯）-> 提升饱和度，
     * 交给 BottomNavBar 的液态玻璃材质做圆角折射与高光绘制。
     */
    private void captureNavBackdrop() {
        if (navBar == null || pageHost == null || root == null) return;
        if (!navGlassActive()) return;
        if (composerOpen) return;
        // v0.34：WebView 正在滚动时不做整页快照（draw WebView + 模糊会阻塞主线程），
        // 等手指/惯性滚动停下 180ms 后再采样一帧，保证首页滑动跟手。
        if (tabs != null && tabs.getCurrentTab() == TAB_HOME && webView != null) {
            long now = SystemClock.uptimeMillis();
            if (now - lastWebScrollAt < 180L) {
                scheduleNavBackdrop(200);
                return;
            }
        }
        View capsule = navBar.capsuleView();
        int cw = capsule.getWidth();
        int ch = capsule.getHeight();
        if (cw <= 0 || ch <= 0 || pageHost.getWidth() <= 0 || pageHost.getHeight() <= 0) return;
        int[] capLoc = new int[2];
        int[] hostLoc = new int[2];
        capsule.getLocationInWindow(capLoc);
        pageHost.getLocationInWindow(hostLoc);
        int left = capLoc[0] - hostLoc[0];
        int top = capLoc[1] - hostLoc[1];

        // 四周多采 14dp，折射着色器在边缘取样时能拿到胶囊外的内容
        int pad = dip(14);
        int fullW = cw + pad * 2;
        int fullH = ch + pad * 2;
        float factor = Math.max(2.6f, fullW / 380f);
        int bw = Math.max(1, Math.round(fullW / factor));
        int bh = Math.max(1, Math.round(fullH / factor));
        Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        boolean dark = WidgetProvider.THEME_GXT.equals(ThemeManager.themeOf(this));
        canvas.drawColor(dark ? 0xFF15202B : 0xFFF9F9FF);
        canvas.save();
        canvas.scale(bw / (float) fullW, bh / (float) fullH);
        canvas.translate(-(left - pad), -(top - pad));
        try {
            pageHost.draw(canvas);
        } catch (Throwable t) {
            Log.w(TAG, "nav backdrop capture failed", t);
        }
        canvas.restore();
        // 纯色空白页（如灵感空列表 / M3 纯色页面底）的采样结果本身就是均匀色块，是有效背景，
        // 不能当失败丢掉，否则底栏会一直残留上一页的模糊贴图，看上去像贴图错位 / 歪了。
        // 只有真的截到画面（非均匀）时才需要模糊与饱和度提升。
        if (!isBitmapUniform(bmp)) {
            blurBitmap(bmp, Math.max(4, Math.round(bh / 7f)));
            boostSaturation(bmp, 1.28f);
        }
        Bitmap old = navBackdropBitmap;
        navBackdropBitmap = bmp;
        navBar.setBackdropBitmap(bmp, pad);
        lastNavBackdropAt = SystemClock.uptimeMillis();
        if (old != null && old != bmp && !old.isRecycled()) old.recycle();
        Log.d(TAG, "nav backdrop updated " + bw + "x" + bh);
    }

    private static boolean isBitmapUniform(Bitmap bmp) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int[] row = new int[w];
        int yStep = Math.max(1, h / 6);
        for (int y = 0; y < h; y += yStep) {
            bmp.getPixels(row, 0, w, 0, y, w, 1);
            int first = row[0];
            int xStep = Math.max(1, w / 12);
            for (int x = 0; x < w; x += xStep) {
                if (row[x] != first) return false;
            }
        }
        return true;
    }

    /** 小图三次可分离盒式模糊，近似高斯（下采样后仅几 KB，开销极低）。 */
    private static void blurBitmap(Bitmap bmp, int radius) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        if (w < 2 || h < 2 || radius <= 0) return;
        radius = Math.min(radius, Math.max(1, Math.min(w, h) / 2));
        int[] pix = new int[w * h];
        int[] tmp = new int[w * h];
        bmp.getPixels(pix, 0, w, 0, 0, w, h);
        int count = radius * 2 + 1;
        for (int pass = 0; pass < 3; pass++) {
            for (int y = 0; y < h; y++) {
                int row = y * w;
                int r = 0, g = 0, b = 0, a = 0;
                for (int i = -radius; i <= radius; i++) {
                    int c = pix[row + clampInt(i, 0, w - 1)];
                    a += (c >>> 24) & 0xFF; r += (c >> 16) & 0xFF;
                    g += (c >> 8) & 0xFF; b += c & 0xFF;
                }
                for (int x = 0; x < w; x++) {
                    tmp[row + x] = ((a / count) << 24) | ((r / count) << 16) | ((g / count) << 8) | (b / count);
                    int out = pix[row + clampInt(x - radius, 0, w - 1)];
                    int in = pix[row + clampInt(x + radius + 1, 0, w - 1)];
                    a += ((in >>> 24) & 0xFF) - ((out >>> 24) & 0xFF);
                    r += ((in >> 16) & 0xFF) - ((out >> 16) & 0xFF);
                    g += ((in >> 8) & 0xFF) - ((out >> 8) & 0xFF);
                    b += (in & 0xFF) - (out & 0xFF);
                }
            }
            for (int x = 0; x < w; x++) {
                int r = 0, g = 0, b = 0, a = 0;
                for (int i = -radius; i <= radius; i++) {
                    int c = tmp[clampInt(i, 0, h - 1) * w + x];
                    a += (c >>> 24) & 0xFF; r += (c >> 16) & 0xFF;
                    g += (c >> 8) & 0xFF; b += c & 0xFF;
                }
                for (int y = 0; y < h; y++) {
                    pix[y * w + x] = ((a / count) << 24) | ((r / count) << 16) | ((g / count) << 8) | (b / count);
                    int out = tmp[clampInt(y - radius, 0, h - 1) * w + x];
                    int in = tmp[clampInt(y + radius + 1, 0, h - 1) * w + x];
                    a += ((in >>> 24) & 0xFF) - ((out >>> 24) & 0xFF);
                    r += ((in >> 16) & 0xFF) - ((out >> 16) & 0xFF);
                    g += ((in >> 8) & 0xFF) - ((out >> 8) & 0xFF);
                    b += (in & 0xFF) - (out & 0xFF);
                }
            }
        }
        bmp.setPixels(pix, 0, w, 0, 0, w, h);
    }

    private static int clampInt(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    /** 提升模糊采样图的饱和度，让玻璃后方的色彩更「活」（AndroidLiquidGlass 的 vibrancy 效果）。 */
    private static void boostSaturation(Bitmap bmp, float sat) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int[] pix = new int[w * h];
        bmp.getPixels(pix, 0, w, 0, 0, w, h);
        for (int i = 0; i < pix.length; i++) {
            int c = pix[i];
            int a = (c >>> 24) & 0xFF;
            int r = (c >> 16) & 0xFF;
            int g = (c >> 8) & 0xFF;
            int b = c & 0xFF;
            float l = 0.299f * r + 0.587f * g + 0.114f * b;
            r = clampInt(Math.round(l + (r - l) * sat), 0, 255);
            g = clampInt(Math.round(l + (g - l) * sat), 0, 255);
            b = clampInt(Math.round(l + (b - l) * sat), 0, 255);
            pix[i] = (a << 24) | (r << 16) | (g << 8) | b;
        }
        bmp.setPixels(pix, 0, w, 0, 0, w, h);
    }

    /** 系统安全区适配：给悬浮底栏留安全边距，并同步小部件按钮、发布面板与各页 / 网页底部留白。 */
    private void applyNavInsets() {
        if (navBar != null) {
            ViewGroup.LayoutParams raw = navBar.getLayoutParams();
            if (raw instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) raw;
                lp.leftMargin = dip(BottomNavBar.MARGIN_DP) + navSideInsetPx;
                lp.rightMargin = dip(BottomNavBar.MARGIN_DP) + navSideInsetPx;
                lp.bottomMargin = dip(BottomNavBar.MARGIN_DP) + navBottomInsetPx;
                navBar.setLayoutParams(lp);
            }
        }
        int panelBottom = dip(94) + navBottomInsetPx;
        if (modePanel != null && !imeVisible) {
            ViewGroup.LayoutParams raw = modePanel.getLayoutParams();
            if (raw instanceof FrameLayout.LayoutParams) {
                ((FrameLayout.LayoutParams) raw).bottomMargin = panelBottom;
                modePanel.setLayoutParams(raw);
            }
        }
        if (composerScroll != null && !inlineComposer && !imeVisible) {
            ViewGroup.LayoutParams raw = composerScroll.getLayoutParams();
            if (raw instanceof FrameLayout.LayoutParams) {
                ((FrameLayout.LayoutParams) raw).bottomMargin = panelBottom;
                composerScroll.setLayoutParams(raw);
            }
        }
        int inset = navContentBottomInset();
        if (diaryPage != null) diaryPage.setBottomInset(inset);
        if (inspirationPage != null) inspirationPage.setBottomInset(inset);
        if (settingsPage != null) settingsPage.setBottomInset(inset);
        if (webView != null) applyWebBottomSpacer(webView);
    }

    /** 页面内容底部留白 = 导航高度 + 底部边距 + 额外 16dp + 系统底部安全区（开发文档 §2.3）。 */
    private int navContentBottomInset() {
        int base = navBar != null ? navBar.contentBottomInset()
                : dip(BottomNavBar.TOTAL_HEIGHT_DP + BottomNavBar.MARGIN_DP + 16);
        return base + navBottomInsetPx;
    }

    /**
     * 首页 WebView 底部留白（开发文档 §6）：
     * 「隐藏网页底部入口」开启时注入自有 style 节点补足留白；关闭时移除该节点，避免双倍空白。
     */
    private void applyWebBottomSpacer(WebView view) {
        if (view == null) return;
        if (!ActionExecutor.isHideWebNavEnabled(this)) {
            view.evaluateJavascript("(function(){var s=document.getElementById('icity-nav-bottom-space');"
                    + "if(s&&s.parentNode)s.parentNode.removeChild(s);})();", null);
            return;
        }
        int cssPadDp = BottomNavBar.TOTAL_HEIGHT_DP + BottomNavBar.MARGIN_DP + 16;
        String js = "(function(){var s=document.getElementById('icity-nav-bottom-space');"
                + "if(!s){s=document.createElement('style');s.id='icity-nav-bottom-space';"
                + "(document.head||document.documentElement).appendChild(s);}"
                + "s.textContent='body{padding-bottom:calc(" + cssPadDp
                + "px + env(safe-area-inset-bottom,0px)) !important;}';})();";
        view.evaluateJavascript(js, null);
    }

    private void onNavBarSlot(int slot) {
        if (composerOpen) {
            requestCancelComposer(() -> openNavSlot(slot));
            return;
        }
        openNavSlot(slot);
    }

    private void openNavSlot(int slot) {
        if (slot == NAV_DIARY) {
            onNavClick(ActionConfig.DIARY);
        } else if (slot == NAV_SETTINGS) {
            onNavClick(ActionConfig.SETTINGS);
        } else if (slot == NAV_INSPIRATION) {
            if (navBar != null) navBar.setSelectedSlot(NAV_INSPIRATION, true);
            if (inspirationPage != null) inspirationPage.refresh();
            if (tabs != null) tabs.selectTab(TAB_INSPIRATION, true);
        } else {
            onNavClick(ActionConfig.HOME);
        }
    }

    /**
     * 底部导航项点击：统一交给 ActionExecutor。
     * - home：配置了稳定 URL → webView.loadUrl()，并切回首页标签；
     * - diary / settings：应用原生页 → 执行器回调打开对应标签页（不压返回栈）。
     */
    private void onNavClick(ActionConfig.Action action) {
        if (action == null) return;
        if (navBar != null) navBar.setSelectedSlot(navSlotOf(action), true);
        boolean handled = ActionExecutor.execute(action, webView, new ActionExecutor.NativeAction() {
            @Override
            public void open(ActionConfig.Action a) {
                if ("home".equals(a.actionId)) tabs.selectTab(TAB_HOME, true);
                else if ("diary".equals(a.actionId)) tabs.selectTab(TAB_DIARY, true);
                else if ("settings".equals(a.actionId)) tabs.selectTab(TAB_SETTINGS, true);
            }
        });
        if (handled && action.mode == ActionConfig.Mode.URL) {
            tabs.selectTab(TAB_HOME, true);
        }
    }

    /** ActionConfig 三动作 → 四入口底栏下标（首页 0 / 日记 1 / 灵感 2 / 设置 3）。 */
    private int navSlotOf(ActionConfig.Action action) {
        if (action == ActionConfig.DIARY) return NAV_DIARY;
        if (action == ActionConfig.SETTINGS) return NAV_SETTINGS;
        return NAV_HOME;
    }

    /** 当前应高亮的下标：日记 / 灵感 / 设置按标签页，其余归首页。 */
    private int currentNavSlot() {
        if (tabs == null) return NAV_HOME;
        int tab = tabs.getCurrentTab();
        if (tab == TAB_DIARY) return NAV_DIARY;
        if (tab == TAB_INSPIRATION) return NAV_INSPIRATION;
        if (tab == TAB_SETTINGS) return NAV_SETTINGS;
        return NAV_HOME;
    }

    /** 刷新独立底栏选中态（不触发页面重排，也不随网页内容滚动），并同步二级页的底栏/返回按钮显隐。 */
    private void refreshNavSelection() {
        if (navBar != null) navBar.setSelectedSlot(currentNavSlot(), true);
        updateDetailChrome();
    }

    /** 首页 WebView 处于日记详情（原帖 /a/xxx）时，隐藏底栏，改显左上角返回按钮。 */
    private void updateDetailChrome() {
        boolean detail = tabs != null && tabs.getCurrentTab() == TAB_HOME
                && isPostDetailUrl(webView != null ? webView.getUrl() : null);
        if (detail == chromeDetailState) return; // 状态未变，不重复动画
        chromeDetailState = detail;
        boolean homeTab = tabs != null && tabs.getCurrentTab() == TAB_HOME;
        fadeTo(navBar, detail ? View.GONE : View.VISIBLE, 180);
        fadeTo(webBackButton, detail ? View.VISIBLE : View.GONE, 180);
    }

    /** 淡入/淡出切换控件显隐，结束后恢复透明度，避免叠加动画与状态残留。 */
    private void fadeTo(View v, int visibility, int durationMs) {
        if (v == null) return;
        if (visibility == View.VISIBLE) {
            if (v.getVisibility() == View.VISIBLE && v.getAlpha() >= 1f) return;
            v.animate().cancel();
            v.setAlpha(0f);
            v.setVisibility(View.VISIBLE);
            v.animate().alpha(1f).setDuration(durationMs).setListener(null).start();
        } else {
            if (v.getVisibility() != View.VISIBLE) return;
            v.animate().cancel();
            v.animate().alpha(0f).setDuration(durationMs).setListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator animation) {
                    v.setVisibility(View.GONE);
                    v.setAlpha(1f);
                }
            }).start();
        }
    }

    /** 是否 icity.ly 日记详情（原帖）链接：/a/<id>。 */
    private static boolean isPostDetailUrl(String url) {
        if (!isCityUrl(url)) return false;
        String path = ActionConfig.pathOf(url);
        return path != null && path.startsWith("/a/");
    }

    // ===== v1.19 加号流程：先选「直接发日记 / 保存灵感」，再进入带照片/视频附件的发布面板 =====

    private LinearLayout panelSurface() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dip(18), dip(16), dip(18), dip(16));
        // v0.48：面板表面跟随 UI 风格（Expressive 白瓷大圆角 / 杂志墨线纸片 / 手账虚线奶油 / Bento 白卡 / 玻璃半透明）
        panel.setBackground(Glass.sheet(this));
        // v0.49.11：非常克制的轻微浮起（2dp 底部阴影，随主题圆角面板轮廓收敛，不扩散到两侧）
        panel.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dip((int) Glass.RADIUS_SHEET_DP));
                outline.setAlpha(0.55f);
            }
        });
        panel.setElevation(dip(2));
        return panel;
    }

    private TextView panelTitle(String text) {
        TextView title = new TextView(this);
        title.setText(text);
        title.setTextSize(17);
        title.setTextColor(Glass.textPrimary(this));
        title.setTypeface(UiStyle.typeface(this, true, true));
        return title;
    }

    private TextView panelClose() {
        TextView close = new TextView(this);
        AppIcons.setIconOnly(close, R.drawable.ic_v2_close, Glass.textSecondary(this), 18);
        close.setContentDescription("收起面板");
        close.setOnClickListener(v -> requestCancelComposer(null));
        return close;
    }

    /** 第一阶段：选择直接发日记还是保存灵感。 */
    private LinearLayout buildModePanel() {
        LinearLayout panel = panelSurface();
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(panelTitle("想做什么？"), new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        int closeSize = dip(32);
        titleRow.addView(panelClose(), new LinearLayout.LayoutParams(closeSize, closeSize));
        panel.addView(titleRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView sub = new TextView(this);
        sub.setText("「直接发日记」会发布到 iCity 日记；「保存灵感」只留在本机，随时可改可删。");
        sub.setTextSize(12);
        sub.setTextColor(Glass.textSecondary(this));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dip(4);
        panel.addView(sub, slp);

        panel.addView(modeOption("直接发日记", "填写文字和照片，发布到 iCity 日记", true,
                v -> beginComposer(1)), modeOptionLp(dip(14)));
        panel.addView(modeOption("保存灵感", "还没打算发出去？先记在本机，样式与日记一致", false,
                v -> beginComposer(2)), modeOptionLp(dip(10)));
        return panel;
    }

    private LinearLayout.LayoutParams modeOptionLp(int topMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topMargin;
        return lp;
    }

    private LinearLayout modeOption(String title, String desc, boolean primary, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dip(14), dip(12), dip(14), dip(12));
        row.setClickable(true);
        row.setFocusable(true);
        int bgColor, titleColor, descColor, arrowColor, strokeColor = 0;
        float radius = 18f, dashDp = 0f;
        if (UiStyle.isEditorial(this)) {
            bgColor = primary ? 0xFF1B1A17 : 0xFFFFFDF8;
            strokeColor = 0xFF1B1A17;
            titleColor = primary ? 0xFFFFFFFF : 0xFF1B1A17;
            descColor = primary ? 0xFFD9D4C8 : 0xFF56524A;
            arrowColor = titleColor;
            radius = 5f;
        } else if (UiStyle.isJournal(this)) {
            bgColor = primary ? 0xFFF6E3C8 : 0xFFFFFBF1;
            strokeColor = 0xFFD9C3A0;
            dashDp = 5f;
            titleColor = 0xFF33261A;
            descColor = 0xFF6B5B49;
            arrowColor = 0xFF9A5B34;
            radius = 18f;
        } else if (UiStyle.isBento(this)) {
            bgColor = primary ? 0xFFDCE4FF : 0xFFFFF0C7;
            titleColor = primary ? 0xFF0B1B54 : 0xFF3B2B00;
            descColor = primary ? 0xFF3C4C8A : 0xFF6B5518;
            arrowColor = titleColor;
            radius = 20f;
        } else if (UiStyle.isExpressive(this)) {
            bgColor = primary ? 0xFFDCE1FF : 0xFFF1F2FA;
            titleColor = primary ? 0xFF0B1A56 : 0xFF171A26;
            descColor = 0xFF464B5E;
            arrowColor = primary ? 0xFF4C5FBF : 0xFF565C70;
            radius = 22f;
        } else if (UiStyle.isIcity(this)) {
            // iCity 原版：白卡片 + 细灰蓝边，主选项淡天蓝底
            bgColor = primary ? 0xFFEAF3FD : 0xFFFFFFFF;
            strokeColor = 0xFFE4E8EF;
            titleColor = 0xFF1F2329;
            descColor = 0xFF646A73;
            arrowColor = 0xFF3C8DDE;
            radius = 12f;
        } else {
            bgColor = primary ? 0xFF141414 : 0x99F2F2F7;
            titleColor = primary ? 0xFFFFFFFF : 0xFF191C20;
            descColor = primary ? 0xFFC7C7CC : 0xFF74777F;
            arrowColor = primary ? 0xFFFFFFFF : 0xFF44474E;
        }
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dip((int) radius));
        bg.setColor(bgColor);
        if (strokeColor != 0) {
            if (dashDp > 0f) bg.setStroke(Math.max(1, dip(1)), strokeColor, dip((int) dashDp), dip(4));
            else bg.setStroke(Math.max(1, dip(1)), strokeColor);
        }
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), bg, null));
        row.setOnClickListener(click);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(15);
        t.setTypeface(UiStyle.typeface(this, true, true));
        t.setTextColor(titleColor);
        texts.addView(t);
        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(12);
        d.setTextColor(descColor);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dip(2);
        texts.addView(d, dlp);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView arrow = new ImageView(this);
        AppIcons.set(arrow, R.drawable.ic_v2_chevron_right, arrowColor);
        row.addView(arrow, new LinearLayout.LayoutParams(dip(22), dip(22)));
        return row;
    }

    private LinearLayout buildComposerPanel() {
        LinearLayout panel = panelSurface();

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        composerHeaderRow = titleRow;
        composerTitle = panelTitle("发布日记");
        titleRow.addView(composerTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        int closeSize = dip(32);
        titleRow.addView(panelClose(), new LinearLayout.LayoutParams(closeSize, closeSize));
        panel.addView(titleRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // v0.46：标题（可选），与 icity.ly 网页发布框的「标题 (可选)」一致
        composerTitleInput = new EditText(this);
        composerTitleInput.setHint("标题 (可选)");
        composerTitleInput.setHintTextColor(Glass.textHint(this));
        composerTitleInput.setTextColor(Glass.textPrimary(this));
        composerTitleInput.setTextSize(16);
        composerTitleInput.setTypeface(UiStyle.typeface(this, false, true));
        composerTitleInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        composerTitleInput.setSingleLine(true);
        composerTitleInput.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        composerTitleInput.setPadding(dip(14), dip(12), dip(14), dip(12));
        composerTitleInput.setBackground(Glass.field(this));
        LinearLayout.LayoutParams tlpi = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlpi.topMargin = dip(10);
        panel.addView(composerTitleInput, tlpi);

        composerInput = new EditText(this);
        composerInput.setHint("分享此刻的想法…");
        composerInput.setHintTextColor(Glass.textHint(this));
        composerInput.setTextColor(Glass.textPrimary(this));
        composerInput.setTextSize(16);
        composerInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        composerInput.setGravity(Gravity.TOP | Gravity.START);
        composerInput.setMinLines(3);
        composerInput.setMaxLines(6);
        composerInput.setPadding(dip(14), dip(12), dip(14), dip(12));
        composerInput.setBackground(Glass.field(this));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = dip(8);
        panel.addView(composerInput, ilp);

        // v0.49.10：可见范围（公开 / 仅好友 / 私密）——紧贴正文输入框下方的小号灰体半透明文字格，点开再选
        privacyRow = new LinearLayout(this);
        privacyRow.setOrientation(LinearLayout.HORIZONTAL);
        privacyRow.setGravity(Gravity.CENTER_VERTICAL);
        privacyRow.setPadding(dip(6), 0, dip(8), 0);
        privacyRow.setClickable(true);
        privacyRow.setFocusable(true);
        privacyRow.setBackground(new RippleDrawable(ColorStateList.valueOf(0x1A000000), null, null));
        int privacyColor = (Glass.textSecondary(this) & 0x00FFFFFF) | 0x99000000;
        int privacyIconColor = (Glass.textSecondary(this) & 0x00FFFFFF) | 0x80000000;
        ImageView privacyIcon = new ImageView(this);
        AppIcons.set(privacyIcon, R.drawable.ic_v2_globe, privacyIconColor);
        privacyRow.addView(privacyIcon, new LinearLayout.LayoutParams(dip(13), dip(13)));
        privacyLabel = new TextView(this);
        privacyLabel.setText("公开");
        privacyLabel.setTextSize(12);
        privacyLabel.setTextColor(privacyColor);
        privacyLabel.setTypeface(UiStyle.typeface(this, false, false));
        privacyLabel.setSingleLine(true);
        privacyLabel.setIncludeFontPadding(false);
        LinearLayout.LayoutParams plLabelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plLabelLp.leftMargin = dip(4);
        privacyRow.addView(privacyLabel, plLabelLp);
        privacyChevron = new ImageView(this);
        AppIcons.set(privacyChevron, R.drawable.ic_v2_chevron_right, privacyIconColor);
        LinearLayout.LayoutParams plChevLp = new LinearLayout.LayoutParams(dip(12), dip(12));
        plChevLp.leftMargin = dip(1);
        privacyRow.addView(privacyChevron, plChevLp);
        privacyRow.setContentDescription("可见范围：公开");
        // v0.49.12：可见范围改为面板内联展开的三段胶囊，不再弹系统单选对话框
        privacyRow.setOnClickListener(v -> setPrivacyOptionsOpen(!privacyOptionsOpen));
        LinearLayout.LayoutParams prlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dip(28));
        prlp.topMargin = dip(4);
        prlp.gravity = Gravity.START;
        panel.addView(privacyRow, prlp);

        privacyOptions = new LinearLayout(this);
        privacyOptions.setOrientation(LinearLayout.HORIZONTAL);
        privacyOptions.setGravity(Gravity.CENTER_VERTICAL);
        privacyOptions.setPadding(0, dip(6), 0, 0);
        privacyOptions.setPivotY(0f);
        privacyOptions.setVisibility(View.GONE);
        String[] rangeLabels = {"公开", "仅好友", "私密"};
        privacyOptionViews.clear();
        for (int i = 0; i < rangeLabels.length; i++) {
            final int level = i + 1;
            TextView chip = new TextView(this);
            chip.setText(rangeLabels[i]);
            chip.setTextSize(12);
            chip.setGravity(Gravity.CENTER);
            chip.setIncludeFontPadding(false);
            chip.setSingleLine(true);
            chip.setClickable(true);
            chip.setFocusable(true);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dip(34), 1f);
            clp.setMargins(dip(4), 0, dip(4), 0);
            chip.setOnClickListener(v -> {
                setPrivacyLevel(level);
                setPrivacyOptionsOpen(false);
            });
            privacyOptionViews.add(chip);
            privacyOptions.addView(chip, clp);
        }
        panel.addView(privacyOptions, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        updatePrivacyChips();

        // v0.49.11：添加照片 : 间距 : 发布 = 3 : 1 : 2（按内容区宽度比例分配，不写死 dp）
        // 添加照片改浅棕细描边线框按钮；发布为跟随当前主题色的深色实心胶囊
        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.CENTER_VERTICAL);
        actionRow.setWeightSum(6f);
        attachButton = new TextView(this);
        attachButton.setText("添加照片 / 视频");
        attachButton.setTextSize(14);
        attachButton.setTextColor(Glass.deepAccent(this));
        attachButton.setTypeface(UiStyle.typeface(this, false, true));
        attachButton.setGravity(Gravity.CENTER);
        attachButton.setIncludeFontPadding(false);
        attachButton.setMinHeight(0);
        attachButton.setMinimumHeight(0);
        attachButton.setPadding(dip(8), 0, dip(8), 0);
        attachButton.setClickable(true);
        attachButton.setFocusable(true);
        AppIcons.setStartIcon(attachButton, R.drawable.ic_v2_photo_add, Glass.deepAccent(this), dip(6));
        attachButton.setBackground(Glass.outlineButton(this));
        attachButton.setOnClickListener(v -> openMediaPicker());
        LinearLayout.LayoutParams attLp = new LinearLayout.LayoutParams(0, dip(46), 3f);
        actionRow.addView(attachButton, attLp);

        View actionGap = new View(this);
        actionRow.addView(actionGap, new LinearLayout.LayoutParams(0, 1, 1f));

        composerSubmit = new TextView(this);
        composerSubmit.setText("发布");
        composerSubmit.setTextSize(14);
        composerSubmit.setTextColor(0xFFFFFFFF);
        composerSubmit.setTypeface(UiStyle.typeface(this, false, true));
        composerSubmit.setGravity(Gravity.CENTER);
        composerSubmit.setIncludeFontPadding(false);
        composerSubmit.setMinHeight(0);
        composerSubmit.setMinimumHeight(0);
        composerSubmit.setPadding(dip(8), 0, dip(8), 0);
        composerSubmit.setBackground(Glass.solidButton(this));
        composerSubmit.setContentDescription("发布或保存");
        composerSubmit.setOnClickListener(v -> submitComposer());
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(0, dip(46), 2f);
        actionRow.addView(composerSubmit, subLp);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dip(10);
        panel.addView(actionRow, alp);

        // 预览条：已选照片/视频缩略图（左上角序号 = 发布后的展示顺序）+ 单个删除
        mediaScroll = new HorizontalScrollView(this);
        mediaScroll.setHorizontalScrollBarEnabled(false);
        mediaRow = new LinearLayout(this);
        mediaRow.setOrientation(LinearLayout.HORIZONTAL);
        mediaRow.setPadding(0, dip(8), 0, 0);
        mediaScroll.addView(mediaRow);
        mediaScroll.setVisibility(View.GONE);
        panel.addView(mediaScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 图片顺序调整行（2 张及以上图片才显示，避免挤占等宽按钮）
        orderRow = new LinearLayout(this);
        orderRow.setOrientation(LinearLayout.HORIZONTAL);
        orderRow.setGravity(Gravity.CENTER_VERTICAL);
        orderLabel = new TextView(this);
        orderLabel.setText("图片顺序");
        orderLabel.setTextSize(12);
        orderLabel.setTextColor(Glass.textHint(this));
        LinearLayout.LayoutParams ollp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ollp.leftMargin = dip(4);
        orderRow.addView(orderLabel, ollp);
        reorderLeft = buildOrderButton(R.drawable.ic_v2_arrow_left, "前移选中图片");
        reorderLeft.setOnClickListener(v -> moveSelectedMedia(-1));
        orderRow.addView(reorderLeft, new LinearLayout.LayoutParams(dip(36), dip(36)));
        reorderRight = buildOrderButton(R.drawable.ic_v2_arrow_right, "后移选中图片");
        reorderRight.setOnClickListener(v -> moveSelectedMedia(1));
        LinearLayout.LayoutParams rrlp = new LinearLayout.LayoutParams(dip(36), dip(36));
        rrlp.leftMargin = dip(6);
        orderRow.addView(reorderRight, rrlp);
        orderLabel.setVisibility(View.GONE);
        reorderLeft.setVisibility(View.GONE);
        reorderRight.setVisibility(View.GONE);
        orderRow.setVisibility(View.GONE);
        LinearLayout.LayoutParams orlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        orlp.topMargin = dip(8);
        panel.addView(orderRow, orlp);
        panel.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (inlineComposer && (b - t) != (ob - ot)) syncInlineComposerHeight();
        });
        return panel;
    }

    /** v0.49.9：切换「公开 / 仅好友 / 私密」，发布时由 WebComposerInjector 写回网页 user_privacy。 */
    private void showPrivacyDialog() {
        final String[] labels = {"公开", "仅好友", "私密"};
        int checked = Math.max(0, Math.min(2, privacyLevel - 1));
        new android.app.AlertDialog.Builder(this)
                .setTitle("可见范围")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    setPrivacyLevel(which + 1);
                    d.dismiss();
                })
                .show();
    }

    private void setPrivacyLevel(int level) {
        privacyLevel = Math.max(1, Math.min(3, level));
        String label = privacyLevel == 1 ? "公开" : (privacyLevel == 2 ? "仅好友" : "私密");
        if (privacyLabel != null) privacyLabel.setText(label);
        if (privacyRow != null) privacyRow.setContentDescription("可见范围：" + label);
        updatePrivacyChips();
    }

    /** v0.49.12：内联可见范围胶囊的选中态（选中实心主题色，未选中浅色描边，透明度 100%）。 */
    private void updatePrivacyChips() {
        if (privacyOptionViews == null) return;
        for (int i = 0; i < privacyOptionViews.size(); i++) {
            TextView chip = privacyOptionViews.get(i);
            boolean on = (i + 1) == privacyLevel;
            chip.setBackground(on ? Glass.solidButton(this) : Glass.outlineButton(this));
            chip.setTextColor(on ? 0xFFFFFFFF : Glass.textSecondary(this));
            chip.setTypeface(UiStyle.typeface(this, false, on));
            chip.setAlpha(1f);
        }
    }

    /** v0.49.12：可见范围在面板内弹性展开/收拢，箭头轻转，全程不弹对话框。 */
    private void setPrivacyOptionsOpen(boolean open) {
        if (privacyOptions == null) return;
        if (privacyOptionsOpen == open && privacyOptions.getVisibility() == (open ? View.VISIBLE : View.GONE)) return;
        privacyOptionsOpen = open;
        privacyOptions.animate().cancel();
        if (open) {
            privacyOptions.setVisibility(View.VISIBLE);
            privacyOptions.setAlpha(0f);
            privacyOptions.setTranslationY(-dip(6));
            privacyOptions.setScaleY(0.78f);
            privacyOptions.animate().alpha(1f).translationY(0f).scaleY(1f)
                    .setDuration(280L).setInterpolator(M3.spring()).start();
        } else {
            privacyOptions.animate().alpha(0f).translationY(-dip(4)).scaleY(0.86f)
                    .setDuration(150L).setInterpolator(M3.emphasized())
                    .withEndAction(() -> {
                        if (privacyOptions != null && !privacyOptionsOpen) {
                            privacyOptions.setVisibility(View.GONE);
                            privacyOptions.setAlpha(1f);
                            privacyOptions.setTranslationY(0f);
                            privacyOptions.setScaleY(1f);
                        }
                    }).start();
        }
        if (privacyChevron != null) {
            privacyChevron.animate().rotation(open ? 90f : 0f)
                    .setDuration(280L).setInterpolator(M3.spring()).start();
        }
    }

    private boolean isComposerDraftEmpty() {
        boolean noText = composerInput == null || composerInput.getText().toString().trim().isEmpty();
        boolean noTitle = composerTitleInput == null || composerTitleInput.getText().toString().trim().isEmpty();
        boolean noMedia = composerMedia == null || composerMedia.isEmpty();
        return noText && noTitle && noMedia;
    }

    /** v0.49.12：展开编辑面板向下拖拽跟手（空内容更快直接收起，有内容拉到顶再继续下滑收起）。 */
    private void onComposerPullDown(float pullPx) {
        if (!composerOpen || !inlineComposer || inlineClosing || composerScroll == null) return;
        if (composerScroll.getVisibility() != View.VISIBLE) return;
        composerPullPx = pullPx;
        if (isComposerDraftEmpty()) {
            if (pullPx > dip(18)) {
                composerPullPx = 0f;
                closeComposer();
            } else {
                composerScroll.setTranslationY(pullPx * 0.35f);
                composerScroll.setScaleX(1f);
                composerScroll.setScaleY(1f);
            }
            return;
        }
        float damp = (float) (dip(108) * (1d - Math.exp(-pullPx / (dip(108) * 3.0d))));
        composerScroll.setTranslationY(damp);
        float scale = Math.min(0.024f, pullPx / dip(160) * 0.024f);
        composerScroll.setScaleX(1f - scale);
        composerScroll.setScaleY(1f - scale);
    }

    private void onComposerPullRelease(float pullPx) {
        if (!composerOpen || !inlineComposer || inlineClosing || composerScroll == null) return;
        if (!isComposerDraftEmpty() && (composerPullPx > dip(64) || composerScroll.getTranslationY() > dip(42))) {
            composerPullPx = 0f;
            closeComposer();
            return;
        }
        composerPullPx = 0f;
        composerScroll.animate().cancel();
        composerScroll.animate().translationY(0f).scaleX(1f).scaleY(1f)
                .setDuration(320L).setInterpolator(M3.spring()).start();
    }

    private void onComposerPullCancel() {
        composerPullPx = 0f;
        if (composerScroll == null || inlineClosing) return;
        composerScroll.animate().cancel();
        composerScroll.animate().translationY(0f).scaleX(1f).scaleY(1f)
                .setDuration(280L).setInterpolator(M3.spring()).start();
    }

    /** 直接发日记才显示权限按钮；保存灵感始终本机，不需要公开范围。 */
    private void applyComposerModeChrome() {
        if (attachButton != null) {
            attachButton.setText(composerMode == 1 ? "添加照片" : "添加照片 / 视频");
        }
        if (privacyRow != null) {
            privacyRow.setVisibility(composerMode == 1 ? View.VISIBLE : View.GONE);
        }
    }

    // ===== v0.49.9：软键盘避让（隐藏底栏 + 正文输入区自适应占满可见区域） =====

    private int visibleRootHeight() {
        if (root == null) return dip(500);
        int rh = root.getHeight();
        Rect r = new Rect();
        try {
            root.getWindowVisibleDisplayFrame(r);
        } catch (Exception ignored) {
        }
        int fh = r.height();
        if (rh <= 0) return fh > 0 ? fh : dip(500);
        if (fh <= 0) return rh;
        return Math.min(rh, fh);
    }

    private void onImeInsetsChanged(boolean visible, int imeBottom) {
        if (imeVisible == visible) {
            if (visible && Math.abs(imeBottomPx - imeBottom) > dip(8)) {
                imeBottomPx = imeBottom;
                if (composerOpen) applyComposerKeyboardMode(true);
            }
            return;
        }
        imeVisible = visible;
        imeBottomPx = imeBottom;
        // 键盘弹起时隐藏全局悬浮底栏（首页 / 日记 / 加号 / 灵感 / 设置），键盘收起后平滑恢复
        setNavBarImeHidden(visible);
        if (visible) {
            setBottomNavCompact(false, false);
            clearTopTabsState(false);
            if (composerOpen) applyComposerKeyboardMode(true);
        } else if (composerOpen) {
            applyComposerKeyboardMode(false);
        }
    }

    private void setNavBarImeHidden(boolean hidden) {
        if (navBar == null) return;
        navBar.animate().cancel();
        boolean reduce = NavTransitions.isReducedMotion(this);
        if (hidden) {
            float h = navBar.getHeight() > 0 ? navBar.getHeight() : dip(BottomNavBar.TOTAL_HEIGHT_DP);
            if (reduce) {
                navBar.setAlpha(0f);
                navBar.setTranslationY(h);
                navBar.setVisibility(View.GONE);
            } else {
                navBar.animate().alpha(0f).translationY(h).setDuration(140)
                        .setInterpolator(M3.emphasized())
                        .withEndAction(() -> {
                            if (imeVisible && navBar != null) navBar.setVisibility(View.GONE);
                        }).start();
            }
        } else {
            navBar.setVisibility(View.VISIBLE);
            navBar.setAlpha(reduce ? 1f : 0f);
            navBar.setTranslationY(reduce ? 0f : dip(16));
            if (!reduce) {
                navBar.animate().alpha(1f).translationY(0f).setDuration(180)
                        .setInterpolator(M3.emphasized()).start();
            }
        }
    }

    private void applyInputFill(boolean fill) {
        if (composerInput == null) return;
        ViewGroup.LayoutParams raw = composerInput.getLayoutParams();
        if (!(raw instanceof LinearLayout.LayoutParams)) return;
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) raw;
        lp.topMargin = dip(8);
        if (fill) {
            lp.height = 0;
            lp.weight = 1f;
            composerInput.setMinLines(1);
            composerInput.setMaxLines(Integer.MAX_VALUE);
            composerInput.setMinHeight(dip(72));
            composerInput.setVerticalScrollBarEnabled(true);
        } else {
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.weight = 0f;
            composerInput.setMinLines(3);
            composerInput.setMaxLines(6);
            composerInput.setMinHeight(dip(96));
            composerInput.setVerticalScrollBarEnabled(false);
        }
        composerInput.setLayoutParams(lp);
    }

    /** 恢复发布面板未弹键盘时的自然高度布局（打开新面板/关闭面板时调用）。 */
    private void resetComposerFillLayout() {
        applyInputFill(false);
        if (composerPanel != null) {
            ViewGroup.LayoutParams raw = composerPanel.getLayoutParams();
            if (raw instanceof ScrollView.LayoutParams) {
                raw.width = ViewGroup.LayoutParams.MATCH_PARENT;
                raw.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                composerPanel.setLayoutParams(raw);
            }
        }
        if (composerScroll != null) {
            composerScroll.setFillViewport(false);
            ViewGroup.LayoutParams sr = composerScroll.getLayoutParams();
            if (sr instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) sr;
                lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                lp.leftMargin = dip(14);
                lp.rightMargin = dip(14);
                lp.topMargin = 0;
                lp.bottomMargin = dip(94) + navBottomInsetPx;
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                composerScroll.setLayoutParams(lp);
            }
            composerScroll.scrollTo(0, 0);
        }
    }

    /** 键盘弹起：底栏隐藏，正文输入框权重占满剩余高度（内联面板贴住网页原位底部留 12dp）；收起：恢复 3~6 行。 */
    private void applyComposerKeyboardMode(boolean ime) {
        if (composerScroll == null || composerPanel == null || composerInput == null) return;
        if (ime) {
            if (inlineExpandAnim != null) {
                inlineExpandAnim.cancel();
                inlineExpandAnim = null;
            }
            inlineAnimating = false;
            composerScroll.animate().cancel();
            composerScroll.setAlpha(1f);
            composerScroll.setTranslationY(0f);
            composerScroll.setScaleX(1f);
            composerScroll.setScaleY(1f);
            applyInputFill(true);
            ViewGroup.LayoutParams pRaw = composerPanel.getLayoutParams();
            if (pRaw instanceof ScrollView.LayoutParams) {
                pRaw.width = ViewGroup.LayoutParams.MATCH_PARENT;
                pRaw.height = ViewGroup.LayoutParams.MATCH_PARENT;
                composerPanel.setLayoutParams(pRaw);
            }
            composerScroll.setFillViewport(true);
            ViewGroup.LayoutParams sRaw = composerScroll.getLayoutParams();
            if (sRaw instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) sRaw;
                int visibleH = visibleRootHeight();
                if (inlineComposer && inlineRectReady) {
                    int top = Math.max(0, inlineTopPx);
                    int avail = Math.max(dip(220), visibleH - top - dip(12));
                    lp.gravity = Gravity.TOP | Gravity.START;
                    lp.leftMargin = inlineLeftPx;
                    lp.rightMargin = 0;
                    lp.topMargin = top;
                    lp.bottomMargin = 0;
                    lp.width = inlineWidthPx > 0 ? inlineWidthPx : ViewGroup.LayoutParams.MATCH_PARENT;
                    lp.height = avail;
                    composerScroll.setLayoutParams(lp);
                    inlineLastContentH = avail;
                    composerScroll.scrollTo(0, 0);
                    syncInlineComposerHeight();
                } else {
                    int avail = Math.max(dip(260), visibleH - dip(16));
                    lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                    lp.leftMargin = dip(14);
                    lp.rightMargin = dip(14);
                    lp.topMargin = 0;
                    lp.bottomMargin = dip(8);
                    lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                    lp.height = avail;
                    composerScroll.setLayoutParams(lp);
                }
            }
            composerPanel.requestLayout();
        } else {
            applyInputFill(false);
            composerScroll.setFillViewport(false);
            ViewGroup.LayoutParams pRaw = composerPanel.getLayoutParams();
            if (pRaw instanceof ScrollView.LayoutParams) {
                pRaw.width = ViewGroup.LayoutParams.MATCH_PARENT;
                pRaw.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                composerPanel.setLayoutParams(pRaw);
            }
            if (inlineComposer && inlineRectReady) {
                inlineLastContentH = 0;
                updateInlineComposerPosition();
            } else if (composerScroll.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) composerScroll.getLayoutParams();
                lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                lp.leftMargin = dip(14);
                lp.rightMargin = dip(14);
                lp.topMargin = 0;
                lp.bottomMargin = dip(94) + navBottomInsetPx;
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                composerScroll.setLayoutParams(lp);
            }
            composerPanel.requestLayout();
        }
    }

    private void setBottomNavCompact(boolean compact, boolean animate) {
        if (navBar == null) return;
        if (bottomNavCompact == compact) return;
        bottomNavCompact = compact;
        navBar.setCompact(compact, animate);
    }

    /** v0.49.10：网页顶部「日记 / 朋友 / 通知」缩略为居中图标胶囊（v0.55 起滚动时始终可见，不再隐去）。 */
    private void setTopTabsCompact(boolean compact, boolean instant) {
        if (topTabsCompact == compact) return;
        topTabsCompact = compact;
        if (webView != null) {
            webView.evaluateJavascript("window.__icityTopTabs&&window.__icityTopTabs.setCompact("
                    + (compact ? "true" : "false") + "," + (instant ? "true" : "false") + ")", null);
        }
    }

    private void clearTopTabsState(boolean instant) {
        topTabsCompact = false;
        if (webView != null) {
            webView.evaluateJavascript(
                    "window.__icityTopTabs&&window.__icityTopTabs.refresh(false)", null);
        }
    }

    /** 新页面/切回首页时同步清掉顶部标签缩略态（不等下一次滚动）。 */
    private void resetTopTabsOnPage() {
        clearTopTabsState(false);
    }

    /**
     * v0.49.9 / v0.49.10 / v0.55 内容流滚动方向：
     * - 向下浏览（scrollY 增大）：底栏缩成图标，顶部「日记 / 朋友 / 通知」缩成图标胶囊但保持可见；
     * - 向上回滑（scrollY 减小）：底栏恢复完整，顶部图标胶囊保持可见；
     * - 回到顶部：顶部与底栏都恢复完整文字。
     */
    private void handleWebFeedScroll(int y) {
        if (tabs == null || tabs.getCurrentTab() != TAB_HOME || composerOpen || imeVisible || homeSkeletonShowing) {
            lastHomeScrollY = y;
            return;
        }
        int dy = y - lastHomeScrollY;
        lastHomeScrollY = y;
        if (y <= dip(6)) {
            setBottomNavCompact(false, true);
            setTopTabsCompact(false, true);
        } else if (dy >= dip(4)) {
            setTopTabsCompact(true, true);
            setBottomNavCompact(true, true);
        } else if (dy <= -dip(4)) {
            setBottomNavCompact(false, true);
            setTopTabsCompact(true, true);
        }
    }

    /** v0.49：网页发布框 JS 桥——内联编辑器开关、图片字节读取与提交结果回传（仅 icity.ly 页面调用）。 */
    private final class WebComposerBridge {
        @JavascriptInterface
        public void openComposer() {
            runOnUiThread(() -> {
                if (webView == null) return;
                if (!isCityUrl(webView.getUrl())) return;
                openInlineComposer();
            });
        }

        /** v0.56：原站登录页输入框被点击时，唤起原生登录面板。 */
        @JavascriptInterface
        public void openLogin() {
            runOnUiThread(() -> {
                if (webView == null) return;
                if (!isCityUrl(webView.getUrl())) return;
                showNativeLogin();
            });
        }

        @JavascriptInterface
        public void closeInlineComposer() {
            runOnUiThread(() -> {
                if (inlineComposer) closeComposer();
            });
        }

        @JavascriptInterface
        public int photoCount() {
            return webStagePhotos.size();
        }

        @JavascriptInterface
        public String photoName(int index) {
            List<String> list = webStagePhotos;
            if (index < 0 || index >= list.size()) return "";
            return new File(list.get(index)).getName();
        }

        @JavascriptInterface
        public String photoBase64(int index) {
            List<String> list = webStagePhotos;
            if (index < 0 || index >= list.size()) return "";
            try {
                byte[] bytes = java.nio.file.Files.readAllBytes(new File(list.get(index)).toPath());
                return android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP);
            } catch (Throwable t) {
                return "";
            }
        }

        @JavascriptInterface
        public void composerResult(final int ok, final String msg) {
            runOnUiThread(() -> handleWebComposerResult(ok == 1, msg));
        }

        @JavascriptInterface
        public void saveToWidget() {
            runOnUiThread(() -> {
                if (webView == null) return;
                if (!isCityUrl(webView.getUrl())) return;
                captureDiaryToWidget();
            });
        }

        /** v0.49.9：网页内容流滚动时回传 scrollY，用于底部导航向下缩略/向上恢复。 */
        @JavascriptInterface
        public void onWebScroll(final int y) {
            runOnUiThread(() -> handleWebFeedScroll(y));
        }
    }

    /** v0.56：原站 icity.ly 登录页的原生输入面板，提交时把账号密码回填原表单并点击原登录按钮。 */
    private LinearLayout buildLoginPanel() {
        LinearLayout panel = panelSurface();
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(panelTitle("登录 iCity"), new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = new TextView(this);
        AppIcons.setIconOnly(close, R.drawable.ic_v2_close, Glass.textSecondary(this), 18);
        close.setContentDescription("关闭登录面板");
        close.setOnClickListener(v -> closeNativeLogin());
        titleRow.addView(close, new LinearLayout.LayoutParams(dip(32), dip(32)));
        panel.addView(titleRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView sub = new TextView(this);
        sub.setText("账号和密码由原生输入框填写，避免网页输入发虚；点击登录会提交到 icity.ly 原登录页。");
        sub.setTextSize(12);
        sub.setTextColor(Glass.textSecondary(this));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dip(6);
        panel.addView(sub, slp);

        loginUserInput = new EditText(this);
        loginUserInput.setHint("用户名或邮箱");
        loginUserInput.setHintTextColor(Glass.textHint(this));
        loginUserInput.setTextColor(Glass.textPrimary(this));
        loginUserInput.setTextSize(16);
        loginUserInput.setTypeface(UiStyle.typeface(this, false, true));
        loginUserInput.setInputType(InputType.TYPE_CLASS_TEXT);
        loginUserInput.setSingleLine(true);
        loginUserInput.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        loginUserInput.setPadding(dip(14), dip(12), dip(14), dip(12));
        loginUserInput.setBackground(Glass.field(this));
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ulp.topMargin = dip(14);
        panel.addView(loginUserInput, ulp);

        loginPassInput = new EditText(this);
        loginPassInput.setHint("密码");
        loginPassInput.setHintTextColor(Glass.textHint(this));
        loginPassInput.setTextColor(Glass.textPrimary(this));
        loginPassInput.setTextSize(16);
        loginPassInput.setTypeface(UiStyle.typeface(this, false, true));
        loginPassInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        loginPassInput.setSingleLine(true);
        loginPassInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        loginPassInput.setPadding(dip(14), dip(12), dip(14), dip(12));
        loginPassInput.setBackground(Glass.field(this));
        loginPassInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitNativeLogin();
                return true;
            }
            return false;
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dip(10);
        panel.addView(loginPassInput, plp);

        loginError = new TextView(this);
        loginError.setTextSize(12);
        loginError.setTextColor(0xFFB3261E);
        loginError.setVisibility(View.GONE);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = dip(8);
        panel.addView(loginError, elp);

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.CENTER_VERTICAL);
        actionRow.setWeightSum(3f);
        TextView loginCancel = new TextView(this);
        loginCancel.setText("取消");
        loginCancel.setTextSize(14);
        loginCancel.setTextColor(Glass.deepAccent(this));
        loginCancel.setTypeface(UiStyle.typeface(this, false, true));
        loginCancel.setGravity(Gravity.CENTER);
        loginCancel.setIncludeFontPadding(false);
        loginCancel.setClickable(true);
        loginCancel.setFocusable(true);
        loginCancel.setBackground(Glass.outlineButton(this));
        loginCancel.setOnClickListener(v -> closeNativeLogin());
        actionRow.addView(loginCancel, new LinearLayout.LayoutParams(0, dip(46), 1f));

        View gap = new View(this);
        actionRow.addView(gap, new LinearLayout.LayoutParams(0, 1, 0.001f));

        TextView submit = new TextView(this);
        submit.setText("登录");
        submit.setTextSize(14);
        submit.setTextColor(0xFFFFFFFF);
        submit.setTypeface(UiStyle.typeface(this, false, true));
        submit.setGravity(Gravity.CENTER);
        submit.setIncludeFontPadding(false);
        submit.setClickable(true);
        submit.setFocusable(true);
        submit.setBackground(Glass.solidButton(this));
        submit.setOnClickListener(v -> submitNativeLogin());
        actionRow.addView(submit, new LinearLayout.LayoutParams(0, dip(46), 2f));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dip(14);
        panel.addView(actionRow, alp);
        return panel;
    }

    private void showNativeLogin() {
        if (loginLayer == null || loginPanelOpen) return;
        if (composerOpen) closeComposer();
        loginPanelOpen = true;
        if (loginUserInput != null) {
            loginUserInput.setText("");
            loginPassInput.setText("");
        }
        if (loginError != null) loginError.setVisibility(View.GONE);
        loginLayer.setVisibility(View.VISIBLE);
        loginLayer.setAlpha(0f);
        loginLayer.animate().alpha(1f).setDuration(180).start();
        if (loginPanel != null) {
            loginPanel.setTranslationY(dip(18));
            loginPanel.animate().translationY(0f).setDuration(220)
                    .setInterpolator(M3.emphasized()).start();
        }
        if (loginUserInput != null) {
            loginUserInput.requestFocus();
            loginUserInput.postDelayed(() -> {
                if (!loginPanelOpen) return;
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(loginUserInput, InputMethodManager.SHOW_IMPLICIT);
            }, 180);
        }
    }

    private void closeNativeLogin() {
        loginPanelOpen = false;
        if (loginLayer != null) loginLayer.setVisibility(View.GONE);
        if (loginUserInput != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(loginUserInput.getWindowToken(), 0);
            loginUserInput.clearFocus();
        }
        if (loginPassInput != null) loginPassInput.clearFocus();
    }

    private void submitNativeLogin() {
        if (webView == null || !loginPanelOpen) return;
        String user = loginUserInput == null ? "" : loginUserInput.getText().toString().trim();
        String pass = loginPassInput == null ? "" : loginPassInput.getText().toString();
        if (user.isEmpty()) {
            showLoginError("请输入用户名或邮箱");
            if (loginUserInput != null) loginUserInput.requestFocus();
            return;
        }
        if (pass.isEmpty()) {
            showLoginError("请输入密码");
            if (loginPassInput != null) loginPassInput.requestFocus();
            return;
        }
        if (loginError != null) loginError.setVisibility(View.GONE);
        String js = "(function(){try{return !!(window.__icityLogin&&window.__icityLogin.fill("
                + JSONObject.quote(user) + "," + JSONObject.quote(pass) + "));}catch(e){return false;}})()";
        webView.evaluateJavascript(js, value -> {
            if (!loginPanelOpen) return;
            if ("true".equals(value)) {
                closeNativeLogin();
            } else {
                showLoginError("登录表单还没准备好，请稍后再试");
            }
        });
    }

    private void showLoginError(String msg) {
        if (loginError == null) return;
        loginError.setText(msg);
        loginError.setVisibility(View.VISIBLE);
    }

    /**
     * v0.49：点首页网页发布框 → 在网页原发布框的位置原位开出原生编辑器（不弹弹窗、不加遮罩）。
     * 网页原框被宿主占位隐藏，页面在占位处留出与原生面板等高的空间；取消时恢复网页原框。
     */
    private void openInlineComposer() {
        if (composerOpen || inlineClosing) return;
        if (composerLayer == null) return;
        cancelHomePullRefresh(false);
        if (tabs != null && tabs.getCurrentTab() != TAB_HOME) tabs.selectTab(TAB_HOME, true);
        if (customView != null) hideCustomView();
        if (tabs != null && tabs.getCurrentTab() == TAB_SETTINGS && settingsPage != null
                && settingsPage.isCardExpanded()) {
            settingsPage.collapseCard();
        }
        if (webView != null) webView.clearFocus();
        setBottomNavCompact(false, false);
        clearTopTabsState(false);
        composerOpen = true;
        inlineComposer = true;
        composerMode = 1;
        editingInspirationId = "";
        editingOldFiles.clear();
        composerMedia.clear();
        selectedMediaIndex = -1;
        savedComposer = false;
        if (composerScrim != null) composerScrim.setVisibility(View.GONE);
        applyBackdropBlur(false);
        composerLayer.setVisibility(View.VISIBLE);
        modePanel.setVisibility(View.GONE);
        if (composerHeaderRow != null) composerHeaderRow.setVisibility(View.GONE);
        if (composerPanel != null) {
            composerPanel.setVisibility(View.VISIBLE);
            composerPanel.setAlpha(1f);
            composerPanel.setTranslationY(0f);
            composerPanel.setScaleX(1f);
            composerPanel.setScaleY(1f);
        }
        if (composerScroll != null) {
            composerScroll.animate().cancel();
            composerScroll.setVisibility(View.INVISIBLE);
            composerScroll.setAlpha(0f);
            composerScroll.setTranslationY(0f);
            composerScroll.setScaleX(1f);
            composerScroll.setScaleY(1f);
        }
        composerTitle.setText("发布日记");
        composerSubmit.setText("发布");
        setPrivacyLevel(1);
        applyComposerModeChrome();
        resetComposerFillLayout();
        composerInput.setHint("写下这一刻，发布到 iCity…");
        if (composerTitleInput != null) composerTitleInput.setText("");
        if (composerInput != null) composerInput.setText("");
        inlineLastContentH = 0;
        inlineHostStartPx = 0;
        inlineRectReady = false;
        inlineAnimating = false;
        if (inlineExpandAnim != null) {
            inlineExpandAnim.cancel();
            inlineExpandAnim = null;
        }
        rebuildMediaPreview();
        // 先激活网页宿主（沿用网页原高度），拿到原发布框位置；就绪后在原位从原框高度展开
        if (webView != null) {
            webView.evaluateJavascript("window.__icityInlineHost&&window.__icityInlineHost.setActive(true,0)",
                    value -> {
                        if (!inlineComposer) return;
                        applyInlineRect(value);
                        startInlineExpand();
                    });
        }
        composerInput.requestFocus();
        composerInput.postDelayed(() -> {
            if (!composerOpen) return;
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(composerInput, InputMethodManager.SHOW_IMPLICIT);
        }, 180);
    }

    /** 解析网页宿主 setActive/setHeight 返回的矩形，换算成原生面板相对 root 的位置。 */
    private void applyInlineRect(String value) {
        if (!inlineComposer || webView == null || root == null) return;
        String json = DiaryScraper.unquote(value);
        if (json == null || json.isEmpty()) return;
        try {
            JSONObject o = new JSONObject(json);
            if (!o.optBoolean("ok", false)) return;
            float density = getResources().getDisplayMetrics().density;
            inlineLeftPx = Math.round((float) o.optDouble("left", 0) * density);
            inlineWidthPx = Math.round((float) o.optDouble("width", 0) * density);
            if (!inlineRectReady) {
                inlineHostStartPx = Math.round((float) o.optDouble("height", 0) * density);
            }
            int topInWeb = Math.round((float) o.optDouble("top", 0) * density);
            int[] wl = new int[2], rl = new int[2];
            webView.getLocationInWindow(wl);
            root.getLocationInWindow(rl);
            inlineTopPx = (wl[1] - rl[1]) + topInWeb;
            inlineScrollAtSync = webView.getScrollY();
            updateInlineComposerPosition();
        } catch (Exception ignored) {
        }
    }

    /** 从网页原发布框的尺寸原位展开到原生编辑器完整高度，避免先闪在底部再跳位的位移感。 */
    private void startInlineExpand() {
        if (!inlineComposer || composerScroll == null || composerPanel == null || root == null) return;
        if (inlineExpandAnim != null) {
            inlineExpandAnim.cancel();
            inlineExpandAnim = null;
        }
        composerPanel.setVisibility(View.VISIBLE);
        int width = inlineWidthPx > 0 ? inlineWidthPx : Math.max(0, root.getWidth() - dip(28));
        if (width <= 0) width = Math.max(dip(240), root.getWidth());
        composerPanel.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int targetH = composerPanel.getMeasuredHeight();
        if (targetH <= 0) targetH = dip(250);
        if (root.getHeight() > 0) {
            int maxH = Math.max(dip(160), root.getHeight() - Math.max(0, inlineTopPx) - dip(12));
            targetH = Math.min(targetH, maxH);
        }
        int startH = inlineHostStartPx > 0 ? inlineHostStartPx : dip(50);
        startH = Math.max(dip(44), Math.min(startH, targetH));
        inlineRectReady = true;
        inlineAnimating = true;
        inlineLastContentH = 0;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(width, startH, Gravity.TOP | Gravity.START);
        lp.leftMargin = inlineLeftPx;
        lp.topMargin = inlineTopPx;
        composerScroll.setLayoutParams(lp);
        composerScroll.setVisibility(View.VISIBLE);
        composerScroll.setAlpha(0f);
        composerScroll.animate().cancel();
        composerScroll.animate().alpha(1f).setDuration(160).start();
        // v0.49.12：展开带一点弹性过冲，落位时有轻微 Q 弹感
        composerScroll.setScaleX(0.985f);
        composerScroll.setScaleY(0.985f);
        composerScroll.animate().scaleX(1f).scaleY(1f).setDuration(320L)
                .setInterpolator(M3.spring()).start();
        // 网页占位高度同步过渡（CSS transition），页面内容随面板一起平滑让位
        syncInlineComposerHeight();
        ValueAnimator anim = ValueAnimator.ofFloat(startH, targetH);
        anim.setDuration(310);
        anim.setInterpolator(new android.view.animation.OvershootInterpolator(0.62f));
        anim.addUpdateListener(a -> {
            if (!inlineComposer || composerScroll == null) return;
            ViewGroup.LayoutParams raw = composerScroll.getLayoutParams();
            if (!(raw instanceof FrameLayout.LayoutParams)) return;
            FrameLayout.LayoutParams cur = (FrameLayout.LayoutParams) raw;
            cur.height = ((Number) a.getAnimatedValue()).intValue();
            composerScroll.setLayoutParams(cur);
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (inlineExpandAnim != animation) return;
                inlineExpandAnim = null;
                inlineAnimating = false;
                if (inlineComposer) updateInlineComposerPosition();
            }

            @Override
            public void onAnimationCancel(android.animation.Animator animation) {
                if (inlineExpandAnim == animation) inlineExpandAnim = null;
            }
        });
        inlineExpandAnim = anim;
        anim.start();
        // 若键盘已经先一步弹起（或展开动画期间弹起），直接切到占满可见高度的输入态
        if (imeVisible) applyComposerKeyboardMode(true);
    }

    /** 按原生面板实际高度同步网页占位高度，并立刻重排原生面板位置。 */
    private void syncInlineComposerHeight() {
        if (!inlineComposer || !inlineRectReady || composerPanel == null || webView == null) return;
        int h = composerPanel.getHeight();
        if (inlineAnimating && composerPanel.getMeasuredHeight() > 0) h = composerPanel.getMeasuredHeight();
        if (h <= 0) h = composerPanel.getMeasuredHeight();
        if (h <= 0 || h == inlineLastContentH) return;
        inlineLastContentH = h;
        float density = getResources().getDisplayMetrics().density;
        float hCss = h / density;
        webView.evaluateJavascript("window.__icityInlineHost&&window.__icityInlineHost.setHeight(" + hCss + ")",
                value -> {
                    if (inlineComposer) applyInlineRect(value);
                });
    }

    /** 让原生内联面板贴着网页原发布框的位置走（随 WebView 滚动、键盘弹出与内容增高实时重排）。 */
    private void updateInlineComposerPosition() {
        if (!inlineComposer || !inlineRectReady || composerScroll == null || webView == null || root == null) return;
        int scrollDelta = webView.getScrollY() - inlineScrollAtSync;
        int top = inlineTopPx - scrollDelta;
        int baseH = imeVisible ? visibleRootHeight() : root.getHeight();
        int maxH = Math.max(dip(200), baseH - Math.max(0, top) - dip(12));
        int desiredH;
        if (imeVisible && !inlineAnimating) {
            desiredH = maxH;
            inlineLastContentH = desiredH;
        } else {
            desiredH = inlineLastContentH > 0 ? Math.min(inlineLastContentH, maxH) : ViewGroup.LayoutParams.WRAP_CONTENT;
        }
        int vis = top >= -dip(24) ? View.VISIBLE : View.INVISIBLE;
        if (composerScroll.getVisibility() != vis) composerScroll.setVisibility(vis);
        ViewGroup.LayoutParams raw = composerScroll.getLayoutParams();
        if (!(raw instanceof FrameLayout.LayoutParams)) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) raw;
        // 展开动画进行中保持当前帧高度，不因同步回调或键盘布局变化提前跳满
        if (inlineAnimating) desiredH = lp.height;
        int wantGravity = Gravity.TOP | Gravity.START;
        if (lp.gravity != wantGravity || lp.leftMargin != inlineLeftPx || lp.topMargin != top
                || lp.rightMargin != 0 || lp.bottomMargin != 0 || lp.width != inlineWidthPx
                || lp.height != desiredH) {
            lp.gravity = wantGravity;
            lp.leftMargin = inlineLeftPx;
            lp.topMargin = top;
            lp.rightMargin = 0;
            lp.bottomMargin = 0;
            lp.width = inlineWidthPx > 0 ? inlineWidthPx : ViewGroup.LayoutParams.MATCH_PARENT;
            lp.height = desiredH;
            composerScroll.setLayoutParams(lp);
        }
    }

    /** v0.49：网页原发布框提交结果回调（成功清草稿/刷新；失败提示并恢复网页原框可重试）。 */
    private void handleWebComposerResult(boolean ok, String msg) {
        pendingDirectPost = false;
        String inspId = pendingInspirationId == null ? "" : pendingInspirationId;
        List<String> imgs = new ArrayList<>(pendingDirectImages);
        pendingInspirationId = "";
        pendingDirectTitle = "";
        pendingDirectText = "";
        pendingDirectPrivacy = 1;
        pendingDirectImages = new ArrayList<>();
        webStagePhotos = java.util.Collections.emptyList();
        if (ok) {
            if (!inspId.isEmpty()) {
                InspirationStore.delete(this, inspId);
                if (inspirationPage != null) inspirationPage.refresh();
            } else {
                for (String p : imgs) InspirationStore.deleteQuietly(p);
            }
            Toast.makeText(this, "已发布", Toast.LENGTH_SHORT).show();
            if (tabs != null) tabs.selectTab(TAB_HOME, true);
            if (webView != null) {
                webView.postDelayed(() -> {
                    if (webView != null && isCityUrl(webView.getUrl())) webView.loadUrl(HOME_URL);
                }, 1200);
            }
        } else {
            if (inspId.isEmpty()) {
                for (String p : imgs) InspirationStore.deleteQuietly(p);
            }
            Toast.makeText(this, msg == null || msg.trim().isEmpty() ? "发布失败，请稍后重试" : msg, Toast.LENGTH_LONG).show();
            if (webView != null) {
                webView.postDelayed(() -> {
                    if (webView != null && isCityUrl(webView.getUrl())) webView.loadUrl(HOME_URL);
                }, 500);
            }
        }
    }

    /** 加号点击：已打开则收起，否则弹出第一阶段选择面板。 */
    private void onClickPlus() {
        if (composerOpen) {
            requestCancelComposer(null);
            return;
        }
        if (composerLayer == null) return;
        if (customView != null) hideCustomView();
        if (tabs != null && tabs.getCurrentTab() == TAB_SETTINGS && settingsPage != null
                && settingsPage.isCardExpanded()) {
            settingsPage.collapseCard();
        }
        composerOpen = true;
        if (navBar != null) navBar.setPlusOpen(true);
        composerMode = 0;
        editingInspirationId = "";
        editingOldFiles.clear();
        composerMedia.clear();
        selectedMediaIndex = -1;
        savedComposer = false;
        applyBackdropBlur(true);
        composerLayer.setVisibility(View.VISIBLE);
        composerPanel.setVisibility(View.GONE);
        if (composerScroll != null) composerScroll.setVisibility(View.GONE);
        modePanel.setVisibility(View.VISIBLE);
        animatePanelIn(modePanel);
    }

    private void animatePanelIn(View panel) {
        panel.animate().cancel();
        panel.setAlpha(0f);
        panel.setTranslationY(dip(28));
        panel.setScaleX(0.96f);
        panel.setScaleY(0.96f);
        panel.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setDuration(240).setInterpolator(M3.emphasized()).start();
    }

    /** 第二阶段：打开填写面板（mode 1=直接发日记，2=保存灵感）。 */
    private void beginComposer(int mode) {
        if (!composerOpen) return;
        // v0.51：未登录时不再让朋友写完才被拦下，先在入口友好引导登录或改存灵感
        if (mode == 1 && !LoginState.isLoggedIn(this)) {
            new android.app.AlertDialog.Builder(this)
                    .setTitle("登录后才能发布日记")
                    .setMessage("发布日记需要登录 iCity 账号。\n也可以先保存到「灵感」，登录后再发送。")
                    .setPositiveButton("去登录", (d, w) -> {
                        closeComposer();
                        if (tabs != null) tabs.selectTab(TAB_HOME, true);
                        Toast.makeText(this, "在首页登录 iCity 账号后，就可以发布日记了", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("保存到灵感", (d, w) -> beginComposer(2))
                    .setNeutralButton("取消", null)
                    .show();
            return;
        }
        composerMode = mode;
        modePanel.setVisibility(View.GONE);
        composerPanel.setVisibility(View.VISIBLE);
        if (composerScroll != null) {
            composerScroll.setVisibility(View.VISIBLE);
            composerScroll.scrollTo(0, 0);
        }
        composerTitle.setText(mode == 1 ? "直接发日记" : (editingInspirationId.isEmpty() ? "保存灵感" : "编辑灵感"));
        composerSubmit.setText(mode == 1 ? "发布" : "保存");
        if (mode == 1) setPrivacyLevel(1);
        applyComposerModeChrome();
        resetComposerFillLayout();
        composerInput.setHint(mode == 1 ? "写下这一刻，发布到 iCity…" : "记下此刻的灵感，只保存在本机…");
        if (composerTitleInput != null) composerTitleInput.setText("");
        selectedMediaIndex = composerMedia.isEmpty() ? -1 : 0;
        rebuildMediaPreview();
        animatePanelIn(composerScroll != null ? composerScroll : composerPanel);
        composerInput.requestFocus();
        composerInput.postDelayed(() -> {
            if (!composerOpen) return;
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(composerInput, InputMethodManager.SHOW_IMPLICIT);
        }, 180);
    }

    /** 从灵感卡片点「编辑」：直接进入第二阶段并回填文字与附件。 */
    private void openInspirationComposer(Inspiration item) {
        if (item == null) return;
        if (composerOpen) closeComposer();
        if (composerLayer == null) return;
        if (customView != null) hideCustomView();
        composerOpen = true;
        if (navBar != null) navBar.setPlusOpen(true);
        composerMode = 2;
        editingInspirationId = item.id == null ? "" : item.id;
        editingOldFiles.clear();
        composerMedia.clear();
        if (item.isVideo()) {
            editingOldFiles.add(item.videoPath);
            composerMedia.add(new MediaItem(item.videoPath, true));
        } else {
            for (String p : item.images) {
                editingOldFiles.add(p);
                composerMedia.add(new MediaItem(p, false));
            }
        }
        savedComposer = false;
        applyBackdropBlur(true);
        composerLayer.setVisibility(View.VISIBLE);
        modePanel.setVisibility(View.GONE);
        composerPanel.setVisibility(View.VISIBLE);
        if (composerScroll != null) {
            composerScroll.setVisibility(View.VISIBLE);
            composerScroll.scrollTo(0, 0);
        }
        composerInput.setText(item.content == null ? "" : item.content);
        composerInput.setSelection(composerInput.getText().length());
        if (composerTitleInput != null) {
            composerTitleInput.setText(item.title == null ? "" : item.title);
            composerTitleInput.setSelection(composerTitleInput.getText().length());
        }
        selectedMediaIndex = composerMedia.isEmpty() ? -1 : 0;
        composerTitle.setText("编辑灵感");
        composerSubmit.setText("保存");
        applyComposerModeChrome();
        resetComposerFillLayout();
        composerInput.setHint("记下此刻的灵感，只保存在本机…");
        rebuildMediaPreview();
        animatePanelIn(composerScroll != null ? composerScroll : composerPanel);
        composerInput.requestFocus();
        composerInput.postDelayed(() -> {
            if (!composerOpen) return;
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(composerInput, InputMethodManager.SHOW_IMPLICIT);
        }, 180);
    }

    private boolean savedComposer = false;

    /** 发日记对话框里是否已有未发布内容（文字或图片/视频）。 */
    private boolean composerHasDirectDraft() {
        if (!composerOpen || composerMode != 1) return false;
        if (composerPanel == null || composerPanel.getVisibility() != View.VISIBLE) return false;
        String text = composerInput == null ? "" : composerInput.getText().toString().trim();
        String title = composerTitleInput == null ? "" : composerTitleInput.getText().toString().trim();
        return !title.isEmpty() || !text.isEmpty() || !composerMedia.isEmpty();
    }

    /**
     * 取消编辑统一入口：直接发日记里已有内容时先弹窗询问——放弃编辑 / 保存编辑到灵感 / 继续编辑。
     * afterDiscard 仅在选择「放弃编辑」关闭面板后执行（例如随后切到用户点击的底部标签）。
     */
    private void requestCancelComposer(Runnable afterDiscard) {
        if (!composerOpen) {
            if (afterDiscard != null) afterDiscard.run();
            return;
        }
        // v0.49：内联发布框收起时直接恢复网页原框，不再弹「放弃编辑」对话框
        if (inlineComposer) {
            closeComposer();
            if (afterDiscard != null) afterDiscard.run();
            return;
        }
        if (!composerHasDirectDraft()) {
            closeComposer();
            if (afterDiscard != null) afterDiscard.run();
            return;
        }
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
                .setTitle("放弃编辑？")
                .setMessage("这条日记还没发布。要放弃编辑，还是先保存到灵感？")
                .setPositiveButton("保存到灵感", (d, w) -> {
                    String t = composerInput == null ? "" : composerInput.getText().toString().trim();
                    String tt = composerTitleInput == null ? "" : composerTitleInput.getText().toString().trim();
                    saveInspiration(tt, t);
                })
                .setNegativeButton("放弃编辑", (d, w) -> {
                    closeComposer();
                    if (afterDiscard != null) afterDiscard.run();
                })
                .setNeutralButton("继续编辑", null)
                .create();
        dialog.setOnShowListener(d -> styleDiscardDialog(dialog));
        dialog.show();
    }

    /** 美化「放弃编辑」弹窗：大圆角白底 + M3 胶囊按钮（主操作实心 / 次操作浅底 / 危险操作浅红）。 */
    private void styleDiscardDialog(android.app.AlertDialog dialog) {
        if (dialog == null) return;
        if (dialog.getWindow() != null) {
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFFFFFFFF);
            bg.setCornerRadius(dip(28));
            dialog.getWindow().setBackgroundDrawable(bg);
            dialog.getWindow().setDimAmount(0.32f);
            int width = getResources().getDisplayMetrics().widthPixels - dip(44);
            dialog.getWindow().setLayout(Math.max(dip(260), width), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        int titleId = getResources().getIdentifier("alertTitle", "id", "android");
        TextView title = titleId != 0 ? dialog.findViewById(titleId) : null;
        if (title != null) {
            title.setTextColor(0xFF191C20);
            title.setTextSize(20);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        }
        TextView msg = dialog.findViewById(android.R.id.message);
        if (msg != null) {
            msg.setTextColor(0xFF44474E);
            msg.setTextSize(14);
            msg.setLineSpacing(dip(3), 1f);
        }
        styleDialogButton(dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE),
                0xFF415F91, 0xFFFFFFFF, false);
        styleDialogButton(dialog.getButton(android.content.DialogInterface.BUTTON_NEUTRAL),
                0xFFDAE2F9, 0xFF001B3E, false);
        styleDialogButton(dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE),
                0xFFFFDAD6, 0xFF410002, false);
    }

    private void styleDialogButton(android.widget.Button button, int bgColor, int textColor, boolean outline) {
        if (button == null) return;
        button.setAllCaps(false);
        button.setTextSize(13.5f);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        button.setTextColor(textColor);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dip(20));
        if (outline) bg.setStroke(Math.max(1, dip(1)), 0xFFC4C6D0);
        button.setBackground(bg);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(dip(38));
        button.setMinimumHeight(dip(38));
        button.setPadding(dip(6), 0, dip(6), 0);
        ViewGroup.LayoutParams raw = button.getLayoutParams();
        if (raw instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) raw;
            lp.leftMargin = dip(3);
            lp.rightMargin = dip(3);
            lp.width = 0;
            lp.weight = 1f;
            button.setLayoutParams(lp);
        }
    }

    private void closeComposer() {
        if (!composerOpen || composerLayer == null) return;
        boolean wasInline = inlineComposer;
        inlineComposer = false;
        composerOpen = false;
        if (navBar != null) navBar.setPlusOpen(false);
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && composerInput != null) imm.hideSoftInputFromWindow(composerInput.getWindowToken(), 0);
        if (composerInput != null) composerInput.clearFocus();
        if (composerTitleInput != null) composerTitleInput.clearFocus();
        applyBackdropBlur(false);
        if (wasInline) {
            // v0.49.11：内联发布面板收起动画（内容先淡出 ~110ms，高度 220ms 平滑收拢到折叠态高度，网页占位同步回落）
            boolean canAnimate = composerScroll != null && composerScroll.getVisibility() == View.VISIBLE
                    && composerScroll.getHeight() > dip(48) && !NavTransitions.isReducedMotion(this);
            if (canAnimate) {
                inlineClosing = true;
                final int startH = composerScroll.getHeight();
                int tail = inlineHostStartPx > 0 ? inlineHostStartPx : dip(54);
                final int endH = Math.max(dip(46), Math.min(tail, startH));
                if (webView != null && isCityUrl(webView.getUrl())) {
                    float hCss = endH / getResources().getDisplayMetrics().density;
                    webView.evaluateJavascript("window.__icityInlineHost&&window.__icityInlineHost.setHeight(" + hCss + ")", null);
                }
                if (inlineExpandAnim != null) {
                    inlineExpandAnim.cancel();
                    inlineExpandAnim = null;
                }
                if (composerCloseAnim != null) {
                    composerCloseAnim.cancel();
                    composerCloseAnim = null;
                }
                composerScroll.animate().cancel();
                composerScroll.animate().alpha(0f).translationY(0f).scaleX(1f).scaleY(1f)
                        .setDuration(150L).setInterpolator(M3.emphasized()).start();
                ValueAnimator anim = ValueAnimator.ofFloat(startH, endH);
                anim.setDuration(270L);
                anim.setInterpolator(new android.view.animation.OvershootInterpolator(0.45f));
                anim.addUpdateListener(a -> {
                    if (composerScroll == null || composerLayer == null) return;
                    ViewGroup.LayoutParams raw = composerScroll.getLayoutParams();
                    if (raw instanceof FrameLayout.LayoutParams) {
                        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) raw;
                        lp.height = ((Number) a.getAnimatedValue()).intValue();
                        composerScroll.setLayoutParams(lp);
                    }
                });
                final ValueAnimator thisAnim = anim;
                anim.addListener(new android.animation.AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(android.animation.Animator animation) {
                        if (composerCloseAnim != thisAnim) return;
                        composerCloseAnim = null;
                        finishInlineComposerClose();
                    }
                });
                composerCloseAnim = anim;
                anim.start();
                cleanupComposerDraftState();
                return;
            }
            finishInlineComposerClose();
        } else {
            View hiding = modePanel != null && modePanel.getVisibility() == View.VISIBLE ? modePanel
                    : (composerScroll != null ? composerScroll : composerPanel);
            if (hiding != null) {
                hiding.animate().cancel();
                hiding.animate().alpha(0f).translationY(dip(28)).setDuration(180).start();
            }
            cleanupComposerDraftState();
            if (modePanel != null) modePanel.setVisibility(View.GONE);
            if (composerPanel != null) composerPanel.setVisibility(View.GONE);
            if (composerScroll != null) composerScroll.setVisibility(View.GONE);
            composerLayer.postDelayed(() -> {
                if (!composerOpen && composerLayer != null && !inlineClosing) composerLayer.setVisibility(View.GONE);
            }, 190);
            finishComposerCommonReset();
        }
    }

    /** v0.49.11：清理本次未保存草稿与编辑状态（动画开始即可执行，不影响面板视觉）。 */
    private void cleanupComposerDraftState() {
        if (!savedComposer) {
            for (MediaItem m : composerMedia) {
                if (!editingOldFiles.contains(m.path)) InspirationStore.deleteQuietly(m.path);
            }
        }
        composerMedia.clear();
        editingOldFiles.clear();
        editingInspirationId = "";
        composerMode = 0;
        selectedMediaIndex = -1;
        if (composerInput != null) composerInput.setText("");
        if (composerTitleInput != null) composerTitleInput.setText("");
        privacyOptionsOpen = false;
        composerPullPx = 0f;
        if (privacyOptions != null) {
            privacyOptions.animate().cancel();
            privacyOptions.setVisibility(View.GONE);
            privacyOptions.setAlpha(1f);
            privacyOptions.setTranslationY(0f);
            privacyOptions.setScaleY(1f);
        }
        if (privacyChevron != null) {
            privacyChevron.animate().cancel();
            privacyChevron.setRotation(0f);
        }
    }

    /** 内联面板收起动画结束：恢复网页原发布框、隐藏宿主层并复位布局。 */
    private void finishInlineComposerClose() {
        inlineClosing = false;
        inlineComposer = false;
        resetComposerFillLayout();
        if (webView != null) {
            webView.evaluateJavascript("window.__icityInlineHost&&window.__icityInlineHost.setActive(false,0)", null);
        }
        if (composerScrim != null) composerScrim.setVisibility(View.VISIBLE);
        if (composerHeaderRow != null) composerHeaderRow.setVisibility(View.VISIBLE);
        if (composerScroll != null) {
            composerScroll.animate().cancel();
            composerScroll.setAlpha(1f);
            composerScroll.setTranslationY(0f);
            composerScroll.setScaleX(1f);
            composerScroll.setScaleY(1f);
            if (composerScroll.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) composerScroll.getLayoutParams();
                lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                lp.setMargins(dip(14), 0, dip(14), dip(94) + navBottomInsetPx);
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            }
            composerScroll.setVisibility(View.GONE);
        }
        if (modePanel != null) modePanel.setVisibility(View.GONE);
        if (composerPanel != null) composerPanel.setVisibility(View.GONE);
        if (composerLayer != null) composerLayer.setVisibility(View.GONE);
        finishComposerCommonReset();
    }

    private void finishComposerCommonReset() {
        inlineLastContentH = 0;
        inlineHostStartPx = 0;
        inlineRectReady = false;
        inlineAnimating = false;
        if (inlineExpandAnim != null) {
            inlineExpandAnim.cancel();
            inlineExpandAnim = null;
        }
        setBottomNavCompact(false, false);
        clearTopTabsState(false);
        if (!imeVisible && navBar != null && navBar.getVisibility() != View.VISIBLE) {
            setNavBarImeHidden(false);
        }
    }

    // ===== 附件选择（照片 / 视频，本地复制到 filesDir/inspiration_media） =====

    private void openMediaPicker() {
        Intent content = new Intent(Intent.ACTION_GET_CONTENT);
        content.addCategory(Intent.CATEGORY_OPENABLE);
        content.setType("*/*");
        content.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
        content.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(Intent.createChooser(content, "选择照片或视频"), REQ_PICK_MEDIA);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开文件选择器", Toast.LENGTH_SHORT).show();
        }
    }

    private void onMediaPicked(Intent data) {
        if (data == null) return;
        final List<Uri> uris = new ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) uris.add(clip.getItemAt(i).getUri());
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) return;
        new Thread(() -> {
            final List<MediaItem> added = new ArrayList<>();
            long ts = System.currentTimeMillis();
            for (int i = 0; i < uris.size() && i < 12; i++) {
                Uri uri = uris.get(i);
                try {
                    String mime = getContentResolver().getType(uri);
                    boolean video = mime != null && mime.startsWith("video/");
                    String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime == null ? "" : mime);
                    if (ext == null || ext.isEmpty()) ext = video ? "mp4" : "jpg";
                    File dir = InspirationStore.mediaDir(getApplicationContext());
                    File out = new File(dir, "draft_" + ts + "_" + i + "." + ext);
                    InputStream in = getContentResolver().openInputStream(uri);
                    if (in == null) continue;
                    FileOutputStream fos = new FileOutputStream(out);
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
                    fos.flush();
                    fos.close();
                    in.close();
                    if (!video && out.length() > ImageCompressor.MAX_UPLOAD_BYTES) {
                        File compressed = ImageCompressor.compressFileIfNeeded(out);
                        if (compressed != null && compressed != out && compressed.isFile()
                                && compressed.length() <= ImageCompressor.MAX_UPLOAD_BYTES) {
                            InspirationStore.deleteQuietly(out.getAbsolutePath());
                            out = compressed;
                        }
                    }
                    added.add(new MediaItem(out.getAbsolutePath(), video));
                } catch (Exception ignored) {
                }
            }
            runOnUiThread(() -> {
                if (!composerOpen || added.isEmpty()) return;
                // 视频只保留一段；图片最多 9 张（视频与图片不混存）
                MediaItem video = null;
                for (MediaItem m : added) if (m.video) { video = m; break; }
                if (video != null) {
                    for (MediaItem m : composerMedia) if (!editingOldFiles.contains(m.path)) InspirationStore.deleteQuietly(m.path);
                    for (MediaItem m : added) if (m != video) InspirationStore.deleteQuietly(m.path);
                    composerMedia.clear();
                    composerMedia.add(video);
                    Toast.makeText(MainActivity.this, "已选择视频（1 段）", Toast.LENGTH_SHORT).show();
                } else {
                    boolean hasVideo = false;
                    for (MediaItem m : composerMedia) if (m.video) hasVideo = true;
                    if (hasVideo) {
                        Toast.makeText(MainActivity.this, "已保留视频；如需添加图片请先移除视频", Toast.LENGTH_SHORT).show();
                        for (MediaItem m : added) InspirationStore.deleteQuietly(m.path);
                    } else {
                        int room = Inspiration.MAX_IMAGES - composerMedia.size();
                        for (MediaItem m : added) {
                            if (room > 0) {
                                composerMedia.add(m);
                                room--;
                            } else {
                                InspirationStore.deleteQuietly(m.path);
                            }
                        }
                        if (added.size() > Inspiration.MAX_IMAGES) {
                            Toast.makeText(MainActivity.this, "最多添加 9 张图片", Toast.LENGTH_SHORT).show();
                        }
                    }
                }
                rebuildMediaPreview();
            });
        }).start();
    }

    /** v0.46：图片顺序调整按钮；v0.48 改为圆角矢量左右箭头。 */
    private TextView buildOrderButton(int iconRes, String desc) {
        TextView b = new TextView(this);
        AppIcons.setIconOnly(b, iconRes, Glass.textPrimary(this), 18);
        b.setClickable(true);
        b.setFocusable(true);
        b.setContentDescription(desc);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Glass.attr(this, R.attr.icitySurfaceContainerHighest,
                UiStyle.isEditorial(this) ? 0xFFEFE9DC : 0xFFF0F1F5));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), bg, null));
        return b;
    }

    /** v0.46：把当前选中的图片前移（dir=-1）或后移（dir=1）一位；发布/保存按列表顺序展示。 */
    private void moveSelectedMedia(int dir) {
        int from = selectedMediaIndex;
        int to = from + dir;
        if (from < 0 || from >= composerMedia.size() || to < 0 || to >= composerMedia.size()) return;
        MediaItem moved = composerMedia.remove(from);
        composerMedia.add(to, moved);
        selectedMediaIndex = to;
        rebuildMediaPreview();
    }

    /** v0.46：2 张及以上图片才显示「图片顺序」；选中图片用序号高亮，到两端时对应箭头变淡。 */
    private void updateOrderControls() {
        int imageCount = 0;
        for (MediaItem m : composerMedia) if (!m.video) imageCount++;
        boolean show = imageCount >= 2;
        if (orderRow != null) orderRow.setVisibility(show ? View.VISIBLE : View.GONE);
        if (orderLabel != null) orderLabel.setVisibility(show ? View.VISIBLE : View.GONE);
        if (reorderLeft != null) {
            reorderLeft.setVisibility(show ? View.VISIBLE : View.GONE);
            reorderLeft.setAlpha(selectedMediaIndex > 0 ? 1f : 0.3f);
        }
        if (reorderRight != null) {
            reorderRight.setVisibility(show ? View.VISIBLE : View.GONE);
            reorderRight.setAlpha(selectedMediaIndex >= 0 && selectedMediaIndex < composerMedia.size() - 1 ? 1f : 0.3f);
        }
    }

    private void rebuildMediaPreview() {
        if (mediaRow == null) return;
        mediaRow.removeAllViews();
        if (composerMedia.isEmpty()) {
            selectedMediaIndex = -1;
            if (mediaScroll != null) mediaScroll.setVisibility(View.GONE);
            updateOrderControls();
            return;
        }
        if (selectedMediaIndex < 0 || selectedMediaIndex >= composerMedia.size()) selectedMediaIndex = 0;
        if (mediaScroll != null) mediaScroll.setVisibility(View.VISIBLE);
        int size = dip(64);
        boolean multi = composerMedia.size() >= 2;
        for (int i = 0; i < composerMedia.size(); i++) {
            final int pos = i;
            final MediaItem m = composerMedia.get(i);
            final boolean selected = multi && i == selectedMediaIndex;
            FrameLayout box = new FrameLayout(this);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dip(UiStyle.isEditorial(this) ? 6 : 12));
            bg.setColor(Glass.attr(this, R.attr.icitySurfaceContainerHighest, 0xFFE7E8EE));
            bg.setStroke(selected ? Math.max(2, dip(2)) : Math.max(1, dip(1)),
                    selected ? Glass.accent(this) : 0x00FFFFFF);
            box.setBackground(bg);
            box.setClipToOutline(true);
            if (multi && !m.video) {
                box.setClickable(true);
                box.setContentDescription("第 " + (i + 1) + " 张图片，点按选中后可调整顺序");
                box.setOnClickListener(v -> {
                    if (selectedMediaIndex == pos) return;
                    selectedMediaIndex = pos;
                    rebuildMediaPreview();
                });
            }
            if (m.video) {
                TextView play = new TextView(this);
                play.setGravity(Gravity.CENTER);
                GradientDrawable vbg = new GradientDrawable();
                vbg.setColor(0xFF2A2A2E);
                play.setBackground(vbg);
                AppIcons.setIconOnly(play, R.drawable.ic_v2_play, 0xFFFFFFFF, 18);
                box.addView(play, new FrameLayout.LayoutParams(size, size));
            } else {
                ImageView iv = new ImageView(this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                box.addView(iv, new FrameLayout.LayoutParams(size, size));
                ImageLoader.load(this, iv, m.path, size, size, null);
            }
            // 左上角序号 = 发布后的展示顺序（选中时反色高亮）
            if (!m.video) {
                TextView num = new TextView(this);
                num.setText(String.valueOf(i + 1));
                num.setTextSize(10);
                num.setTypeface(Typeface.DEFAULT_BOLD);
                num.setGravity(Gravity.CENTER);
                num.setTextColor(selected ? 0xFF141414 : 0xFFFFFFFF);
                GradientDrawable nbg = new GradientDrawable();
                nbg.setShape(GradientDrawable.OVAL);
                nbg.setColor(selected ? 0xFFFFFFFF : 0xB3000000);
                num.setBackground(nbg);
                FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(dip(18), dip(18),
                        Gravity.TOP | Gravity.START);
                nlp.leftMargin = dip(4);
                nlp.topMargin = dip(4);
                box.addView(num, nlp);
            }
            TextView remove = new TextView(this);
            remove.setGravity(Gravity.CENTER);
            AppIcons.setIconOnly(remove, R.drawable.ic_v2_close, 0xFFFFFFFF, 11);
            GradientDrawable rbg = new GradientDrawable();
            rbg.setShape(GradientDrawable.OVAL);
            rbg.setColor(0xB3000000);
            remove.setBackground(rbg);
            FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(dip(20), dip(20), Gravity.TOP | Gravity.END);
            box.addView(remove, rlp);
            remove.setOnClickListener(v -> {
                if (pos < composerMedia.size()) composerMedia.remove(pos);
                if (!editingOldFiles.contains(m.path)) InspirationStore.deleteQuietly(m.path);
                if (selectedMediaIndex >= composerMedia.size()) selectedMediaIndex = composerMedia.size() - 1;
                rebuildMediaPreview();
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(size, size);
            if (i > 0) blp.leftMargin = dip(8);
            mediaRow.addView(box, blp);
        }
        updateOrderControls();
    }

    /** 背景模糊 26px（Android 12+ RenderEffect；旧系统用柔和白色蒙层兜底）。 */
    private void applyBackdropBlur(boolean on) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Api31Blur.apply(pageHost, on);
        } else if (composerScrim != null) {
            composerScrim.setBackgroundColor(on ? 0x55FFFFFF : 0x14FFFFFF);
        }
    }

    private static final class Api31Blur {
        static void apply(View v, boolean on) {
            if (v == null) return;
            v.setRenderEffect(on ? RenderEffect.createBlurEffect(26f, 26f, Shader.TileMode.CLAMP) : null);
        }
    }

    /** 第二阶段提交：直接发往 icity.ly 或保存成本机灵感。 */
    private void submitComposer() {
        String title = composerTitleInput == null ? "" : composerTitleInput.getText().toString().trim();
        String text = composerInput == null ? "" : composerInput.getText().toString().trim();
        if (text.isEmpty() && composerMedia.isEmpty()) {
            Toast.makeText(this, composerMode == 1 ? "写点什么或添加照片再发布吧" : "写点什么或添加照片/视频再保存吧", Toast.LENGTH_SHORT).show();
            return;
        }
        if (composerMode == 1) submitDirectDiary(title, text);
        else saveInspiration(title, text);
    }

    private void saveInspiration(String title, String text) {
        List<String> images = new ArrayList<>();
        String videoPath = "";
        for (MediaItem m : composerMedia) {
            if (m.video) videoPath = m.path;
            else images.add(m.path);
        }
        Inspiration item = new Inspiration();
        item.id = editingInspirationId;
        item.title = title == null ? "" : title;
        item.content = text;
        if (!videoPath.isEmpty()) {
            item.media = "video";
            item.videoPath = videoPath;
        } else {
            item.media = images.isEmpty() ? "" : "image";
            item.images.addAll(images);
        }
        Inspiration existing = editingInspirationId.isEmpty() ? null : InspirationStore.find(this, editingInspirationId);
        item.stamp(existing != null && existing.timeMs > 0L ? existing.timeMs : System.currentTimeMillis());
        // 清理编辑时被移除的旧附件
        if (!editingOldFiles.isEmpty()) {
            List<String> kept = new ArrayList<>();
            kept.addAll(images);
            if (!videoPath.isEmpty()) kept.add(videoPath);
            for (String old : editingOldFiles) {
                if (!kept.contains(old)) InspirationStore.deleteQuietly(old);
            }
        }
        InspirationStore.upsert(this, item);
        savedComposer = true;
        closeComposer();
        if (inspirationPage != null) inspirationPage.refresh();
        if (tabs != null) tabs.selectTab(TAB_INSPIRATION, true);
        Toast.makeText(this, "已保存到灵感", Toast.LENGTH_SHORT).show();
    }

    private void submitDirectDiary(String title, String text) {
        List<String> images = new ArrayList<>();
        for (MediaItem m : composerMedia) {
            if (m.video) {
                Toast.makeText(this, "发日记暂只支持图片，视频可以先保存到「灵感」", Toast.LENGTH_LONG).show();
                return;
            }
            images.add(m.path);
        }
        if (text.isEmpty() && images.isEmpty()) {
            Toast.makeText(this, "写点什么再发布吧", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!LoginState.isLoggedIn(this)) {
            Toast.makeText(this, "请先在首页登录 iCity 账号，再发布日记", Toast.LENGTH_LONG).show();
            return;
        }
        pendingInspirationId = "";
        pendingDirectTitle = title == null ? "" : title;
        pendingDirectText = text;
        pendingDirectPrivacy = privacyLevel;
        pendingDirectImages = images;
        pendingDirectPost = true;
        savedComposer = true; // 附件暂不删除，等上传完成后再清理
        closeComposer();
        dispatchPendingDirectPost();
    }

    /** 灵感 → 发送至日记：灵感就是预编辑好的日记，直接复用站点发布流程把文字与图片发到 icity.ly。 */
    private void sendInspirationToDiary(Inspiration item) {
        if (item == null) return;
        if (pendingDirectPost) {
            Toast.makeText(this, "还有一条日记正在发布，请稍候", Toast.LENGTH_SHORT).show();
            return;
        }
        if (item.isVideo()) {
            Toast.makeText(this, "发日记暂只支持图片，这条灵感里含有视频，请先编辑移除视频", Toast.LENGTH_LONG).show();
            return;
        }
        List<String> images = new ArrayList<>();
        if (item.images != null) {
            for (String p : item.images) {
                if (p != null && !p.trim().isEmpty()) images.add(p);
            }
        }
        String text = item.content == null ? "" : item.content.trim();
        if (text.isEmpty() && images.isEmpty()) {
            Toast.makeText(this, "这条灵感没有可发送的内容", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!LoginState.isLoggedIn(this)) {
            Toast.makeText(this, "请先在首页登录 iCity 账号，再发布日记", Toast.LENGTH_LONG).show();
            return;
        }
        pendingInspirationId = item.id == null ? "" : item.id;
        pendingDirectTitle = item.displayTitle();
        pendingDirectText = text;
        pendingDirectPrivacy = 1;
        pendingDirectImages = images;
        pendingDirectPost = true;
        if (composerOpen) closeComposer();
        dispatchPendingDirectPost();
        Toast.makeText(this, "正在发送到日记…", Toast.LENGTH_SHORT).show();
    }

    private void dispatchPendingDirectPost() {
        if (tabs != null) tabs.selectTab(TAB_HOME, true);
        if (webView == null) return;
        String url = webView.getUrl();
        if (isCityUrl(url) && ActionConfig.actionForUrl(url) == ActionConfig.HOME) {
            performDirectPost();
        } else {
            webView.loadUrl(HOME_URL);
        }
    }

    /**
     * v0.49：不再另走私有接口，而是生成脚本把标题/正文/图片回填进网页原本的发布框（title/content/photo-file），
     * 再触发网页自己的「发布」按钮；结果由 JS 桥 composerResult 回调。
     */
    private void performDirectPost() {
        if (!pendingDirectPost || webView == null) return;
        String url = webView.getUrl();
        if (!(isCityUrl(url) && ActionConfig.actionForUrl(url) == ActionConfig.HOME)) return;
        final String title = pendingDirectTitle == null ? "" : pendingDirectTitle;
        final String text = pendingDirectText == null ? "" : pendingDirectText;
        final int privacy = Math.max(1, Math.min(3, pendingDirectPrivacy));
        final List<String> imgs = new ArrayList<>(pendingDirectImages);
        webStagePhotos = java.util.Collections.unmodifiableList(new ArrayList<>(imgs));
        pendingDirectPost = false;
        if (inlineComposer) closeComposer();
        webView.evaluateJavascript("window.__icityInlineHost&&window.__icityInlineHost.setActive(false,0)", null);
        String js = WebComposerInjector.buildScript(title, text, privacy);
        Toast.makeText(this, "正在发布日记…", Toast.LENGTH_SHORT).show();
        webView.evaluateJavascript(js, value -> Log.d(TAG, "web composer fill: " + value));
    }

    private void failPendingDirect(String msg) {
        pendingDirectPost = false;
        boolean fromInspiration = pendingInspirationId != null && !pendingInspirationId.isEmpty();
        pendingInspirationId = "";
        // 灵感发日记失败时保留本机灵感与附件，方便重试或继续编辑；只有发日记的临时附件才清理
        if (!fromInspiration) {
            for (String p : pendingDirectImages) InspirationStore.deleteQuietly(p);
        }
        pendingDirectImages = new ArrayList<>();
        pendingDirectTitle = "";
        pendingDirectText = "";
        pendingDirectPrivacy = 1;
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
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
        String sendId = intent.getStringExtra("send_inspiration_id");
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
        } else if (sendId != null && !sendId.isEmpty()) {
            Inspiration toSend = InspirationStore.find(this, sendId);
            if (toSend != null) {
                if (tabs != null) tabs.selectTab(TAB_HOME, true);
                sendInspirationToDiary(toSend);
                loaded = true;
            }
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
        intent.removeExtra("send_inspiration_id");
        intent.removeExtra(WidgetProvider.EXTRA_ACTION);
    }

    /** v0.41：日记列表点条目直接进原帖 WebView，加载期隐藏 WebView 避免闪出首页 feed。 */
    private void openPost(String url) {
        if (url == null || url.trim().isEmpty() || !isCityUrl(url)) return;
        pendingOpenUrl = url;
        postFromDiary = true;
        if (webView != null) {
            webView.setVisibility(View.INVISIBLE);
            webView.loadUrl(url);
            // 兜底：网络异常/加载过慢时 2.5s 后强制恢复显示，避免一直空白
            webView.postDelayed(() -> {
                if (!pendingOpenUrl.isEmpty()) {
                    pendingOpenUrl = "";
                    if (webView != null) webView.setVisibility(View.VISIBLE);
                }
            }, 2500);
        }
        if (tabs != null) tabs.selectTab(TAB_HOME, true);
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
        scheduleNavBackdrop(160);
        // 「隐藏网页底部入口」开关可能刚在设置页切换：同步网页隐藏状态与底部留白
        if (webView != null && isCityUrl(webView.getUrl())) {
            ActionExecutor.onPageFinished(this, webView, webView.getUrl());
            applyWebBottomSpacer(webView);
        }
    }

    // 让首页原生 UI 跟随设置页选择的主题
    private void applyTheme() {
        String theme = ThemeManager.signatureOf(this);
        // 只有主题/颜色真正变化才重建底栏，避免每次 onResume 重建造成返回首页时跳动
        if (!theme.equals(appliedTheme)) {
            appliedTheme = theme;
            applyThemeColors();
            rebuildBottomNav();
            // v1.15：主题颜色变化时同样重注入网页皮肤
            // v1.14：从别处改了主题回来时，同步网页内 M3 皮肤
            WebTheme.apply(this, webView);
            applyWebBottomSpacer(webView);
            refreshNavSelection();
        } else {
            applyThemeColors();
        }
    }

    /** 状态栏、根背景、悬浮按钮按当前 UI 风格（1~5 号）与主题颜色方案着色。 */
    private void applyThemeColors() {
        boolean dark = Glass.isGxt(this);
        int pageBg = UiStyle.pageColor(this);
        // 浅色风格（1/3/4/5 与浅色玻璃）：页面色状态栏 + 深色状态栏图标；深色推特玻璃：深底浅图标
        getWindow().setStatusBarColor(dark ? 0xFF15202B : pageBg);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            View decor = getWindow().getDecorView();
            int flags = decor.getSystemUiVisibility();
            if (!dark) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            decor.setSystemUiVisibility(flags);
        }
        if (root != null) root.setBackground(Glass.page(this));
    }

    // ===== v0.49.9：首页骨架屏（首次进入 / 下拉刷新）与下拉刷新手势 =====

    private boolean isHomeUrl(String url) {
        return isCityUrl(url) && ActionConfig.actionForUrl(url) == ActionConfig.HOME;
    }

    private void showHomeSkeletonImmediate() {
        if (homeSkeleton == null) return;
        int epoch = ++homeSkeletonEpoch;
        if (homeSkeleton.animate() != null) homeSkeleton.animate().cancel();
        if (webView != null) webView.animate().cancel();
        homeSkeletonShowing = true;
        homeSkeletonShownAt = SystemClock.uptimeMillis();
        lastHomeScrollY = 0;
        setBottomNavCompact(false, false);
        clearTopTabsState(false);
        homeSkeleton.setVisibility(View.VISIBLE);
        homeSkeleton.setAlpha(1f);
        if (webView != null) webView.setAlpha(0f);
        // 网络异常/页面一直不回调时的兜底：最多 6.8s 后淡出骨架屏，避免卡死在占位图
        if (root != null) {
            root.postDelayed(() -> {
                if (epoch == homeSkeletonEpoch && homeSkeletonShowing
                        && SystemClock.uptimeMillis() - homeSkeletonShownAt >= 6600L) {
                    fadeOutHomeSkeleton();
                }
            }, 6800L);
        }
    }

    private void dismissHomeSkeletonImmediate() {
        homeSkeletonEpoch++;
        homeSkeletonShowing = false;
        homeSkeletonPending = false;
        firstHomeLoadDone = true;
        if (homeSkeleton != null) {
            homeSkeleton.animate().cancel();
            homeSkeleton.setVisibility(View.GONE);
            homeSkeleton.setAlpha(1f);
        }
        if (webView != null) {
            webView.animate().cancel();
            webView.setAlpha(1f);
        }
    }

    /** 数据就绪：骨架屏 220ms 淡出，真实 WebView 260ms 淡入，避免页面突然跳变。 */
    private void fadeOutHomeSkeleton() {
        if (!homeSkeletonShowing || homeSkeleton == null) return;
        homeSkeletonShowing = false;
        homeSkeletonPending = false;
        firstHomeLoadDone = true;
        homeSkeletonEpoch++;
        homeSkeleton.animate().cancel();
        homeSkeleton.animate().alpha(0f).setDuration(220L).setInterpolator(M3.emphasized())
                .withEndAction(() -> {
                    if (homeSkeleton != null && !homeSkeletonShowing) homeSkeleton.setVisibility(View.GONE);
                }).start();
        if (webView != null) {
            webView.animate().cancel();
            webView.animate().alpha(1f).setDuration(260L).setInterpolator(M3.emphasized()).start();
        }
    }

    private void onHomePageLoadFinished(final WebView view, String url) {
        if (!homeSkeletonShowing) return;
        if (!isHomeUrl(url)) {
            fadeOutHomeSkeleton();
            return;
        }
        final int epoch = ++homeSkeletonEpoch;
        final long started = SystemClock.uptimeMillis();
        long minRemain = Math.max(0L, 300L - (started - homeSkeletonShownAt));
        if (root != null) {
            root.postDelayed(() -> checkHomeSkeletonReady(view, epoch, started), minRemain);
        } else {
            checkHomeSkeletonReady(view, epoch, started);
        }
    }

    /** 等网页发布框与第一条动态都进入 DOM 再揭开真实内容；最多轮询 2.6s。 */
    private void checkHomeSkeletonReady(final WebView view, final int epoch, final long started) {
        if (epoch != homeSkeletonEpoch || !homeSkeletonShowing || view == null) return;
        String probe = "(function(){try{var b=document.querySelector('.post-composer.dropdown:not(.reply)');"
                + "var p=document.querySelector('ul.posts-list li');return (b&&p)?'1':'0';}catch(e){return '0';}})()";
        view.evaluateJavascript(probe, value -> {
            if (epoch != homeSkeletonEpoch || !homeSkeletonShowing) return;
            boolean ready = value != null && value.contains("1");
            long elapsed = SystemClock.uptimeMillis() - started;
            if (ready || elapsed >= 2600L) {
                fadeOutHomeSkeleton();
            } else if (root != null) {
                root.postDelayed(() -> checkHomeSkeletonReady(view, epoch, started), 140L);
            }
        });
    }

    /** v0.49.11：下拉刷新不再叠加骨架屏（首次进入仍保留骨架屏），改为原地太阳动效 + reload。 */
    private void refreshHomeWithSkeleton() {
        if (webView == null) return;
        if (tabs != null && tabs.getCurrentTab() != TAB_HOME) return;
        homeSkeletonPending = false;
        if (isHomeUrl(webView.getUrl())) webView.reload();
        else webView.loadUrl(HOME_URL);
    }

    private void applyPullDistance(float d) {
        pullDistancePx = d;
        float p = Math.min(1f, d / Math.max(1f, pullThresholdPx));
        boolean ready = d >= pullThresholdPx;
        if (webView != null) webView.setTranslationY(d);
        if (sunRefresh != null) {
            sunRefresh.setVisibility(View.VISIBLE);
            float centerY = d * 0.42f + dip(14);
            float scale = 0.52f + 0.48f * Math.min(1f, d / pullThresholdPx);
            float pulse = ready ? 0.5f + 0.5f * (float) Math.sin(SystemClock.uptimeMillis() / 90.0) : 0f;
            sunRefresh.update(centerY, scale, 0f, Math.min(1f, d / dip(36)), pulse, false);
        }
    }

    private void startHomePullRefresh() {
        if (pullRefreshing || webView == null) return;
        pullRefreshing = true;
        pullActive = false;
        pullArmed = false;
        pullRefreshStartedAt = SystemClock.uptimeMillis();
        pullDistancePx = pullRefreshOffsetPx;
        if (pullAnim != null) pullAnim.cancel();
        // 松手后内容平滑停在 56dp 刷新区域、太阳固定在顶部并开始旋转/呼吸
        ValueAnimator settle = ValueAnimator.ofFloat(webView.getTranslationY(), pullRefreshOffsetPx);
        settle.setDuration(180L);
        settle.setInterpolator(M3.emphasized());
        settle.addUpdateListener(a -> {
            if (webView == null) return;
            float y = (Float) a.getAnimatedValue();
            webView.setTranslationY(y);
            float pulse = 0.5f + 0.5f * (float) Math.sin(SystemClock.uptimeMillis() / 140.0);
            if (sunRefresh != null) {
                sunRefresh.setVisibility(View.VISIBLE);
                sunRefresh.update(pullRefreshOffsetPx * 0.50f, 1.0f + pulse * 0.05f, 0f, 1f, 0f, true);
            }
        });
        pullAnim = settle;
        settle.start();
        startSunSpin();
        if (isHomeUrl(webView.getUrl())) webView.reload();
        else webView.loadUrl(HOME_URL);
        // 兜底：极端情况下页面不回调 onPageFinished，6.5s 后自动结束刷新
        if (root != null) root.postDelayed(() -> {
            if (pullRefreshing && SystemClock.uptimeMillis() - pullRefreshStartedAt >= 6200L) finishHomePullRefresh();
        }, 6500L);
    }

    private void startSunSpin() {
        if (sunRefresh == null) return;
        if (sunSpinAnim != null) sunSpinAnim.cancel();
        final long startAt = SystemClock.uptimeMillis();
        ValueAnimator spin = ValueAnimator.ofFloat(0f, 1f);
        spin.setDuration(900L);
        spin.setRepeatCount(ValueAnimator.INFINITE);
        spin.setInterpolator(new android.view.animation.LinearInterpolator());
        spin.addUpdateListener(a -> {
            if (!pullRefreshing || sunRefresh == null || webView == null) return;
            float t = (Float) a.getAnimatedValue(); // 0..1 循环
            long now = SystemClock.uptimeMillis();
            float breathe = 0.5f + 0.5f * (float) Math.sin((now - startAt) / 180.0 * Math.PI);
            float rotation = t * 360f;
            float y = webView.getTranslationY();
            sunRefresh.setVisibility(View.VISIBLE);
            sunRefresh.update(Math.max(dip(22), y * 0.50f), 0.94f + breathe * 0.08f, rotation, 1f, 0f, true);
        });
        sunSpinAnim = spin;
        spin.start();
    }

    /** 页面加载完成（首页）时结束下拉刷新：太阳落入淡出，刷新区向上收起，内容复位。 */
    private void onHomePullRefreshPageFinished() {
        if (!pullRefreshing) return;
        if (root != null) root.postDelayed(this::finishHomePullRefresh, 140L);
    }

    private void finishHomePullRefresh() {
        if (!pullRefreshing) return;
        pullRefreshing = false;
        if (sunSpinAnim != null) {
            sunSpinAnim.cancel();
            sunSpinAnim = null;
        }
        if (webView == null) {
            if (sunRefresh != null) sunRefresh.setVisibility(View.GONE);
            return;
        }
        float fromY = webView.getTranslationY();
        final float startRot = 0f;
        ValueAnimator out = ValueAnimator.ofFloat(0f, 1f);
        out.setDuration(300L);
        out.setInterpolator(M3.emphasized());
        out.addUpdateListener(a -> {
            float f = (Float) a.getAnimatedValue();
            if (webView != null) webView.setTranslationY(fromY * (1f - f));
            if (sunRefresh != null && webView != null) {
                float y = Math.max(dip(10), webView.getTranslationY() * 0.5f);
                // 前 45% 轻落，后 55% 淡出
                float drop = f < 0.45f ? (f / 0.45f) : 1f;
                float alpha = f < 0.45f ? 1f : Math.max(0f, 1f - (f - 0.45f) / 0.55f);
                sunRefresh.update(y + drop * dip(12), 0.92f - drop * 0.22f,
                        startRot + f * 90f, alpha, 0f, false);
            }
        });
        out.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (webView != null) webView.setTranslationY(0f);
                if (sunRefresh != null) {
                    sunRefresh.update(-dip(40), 0.5f, 0f, 0f, 0f, false);
                    sunRefresh.setVisibility(View.GONE);
                }
                pullDistancePx = 0f;
                pullActive = false;
                pullArmed = false;
            }
        });
        if (pullAnim != null) pullAnim.cancel();
        pullAnim = out;
        out.start();
    }

    /** 取消未达阈值的下拉/中途切换页：带阻尼平滑回弹，太阳回落淡出。 */
    private void cancelHomePullRefresh(boolean animate) {
        if (sunSpinAnim != null && !pullRefreshing) {
            sunSpinAnim.cancel();
            sunSpinAnim = null;
        }
        if (!animate) {
            pullActive = false;
            pullArmed = false;
            pullTracking = false;
            pullDistancePx = 0f;
            if (webView != null) webView.setTranslationY(0f);
            if (sunRefresh != null) {
                sunRefresh.update(-dip(40), 0.5f, 0f, 0f, 0f, false);
                sunRefresh.setVisibility(View.GONE);
            }
            return;
        }
        if (webView == null || webView.getTranslationY() <= 1f) {
            cancelHomePullRefresh(false);
            return;
        }
        pullActive = false;
        pullArmed = false;
        if (pullAnim != null) pullAnim.cancel();
        final float from = webView.getTranslationY();
        ValueAnimator back = ValueAnimator.ofFloat(from, 0f);
        back.setDuration(280L);
        back.setInterpolator(new android.view.animation.PathInterpolator(0.18f, 0.86f, 0.22f, 1f));
        back.addUpdateListener(a -> {
            if (webView == null) return;
            float y = (Float) a.getAnimatedValue();
            webView.setTranslationY(y);
            if (sunRefresh != null) {
                float f = from > 0 ? Math.max(0f, y / from) : 0f;
                sunRefresh.update(Math.max(-dip(30), y * 0.42f + dip(14) * f), 0.52f + 0.32f * f, 0f, f, 0f, false);
            }
        });
        back.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (webView != null) webView.setTranslationY(0f);
                if (sunRefresh != null) {
                    sunRefresh.update(-dip(40), 0.5f, 0f, 0f, 0f, false);
                    sunRefresh.setVisibility(View.GONE);
                }
                pullDistancePx = 0f;
            }
        });
        pullAnim = back;
        back.start();
    }

    /** v0.49.11：首页顶部下拉刷新（100 CSS px 阈值、阻尼跟随、达阈值弹跳提示、刷新中太阳旋转+内容下移 56dp）。 */
    private void setupHomePullRefresh() {
        if (webView == null) return;
        webView.setOnTouchListener((v, ev) -> {
            if (tabs == null || tabs.getCurrentTab() != TAB_HOME || composerOpen || inlineClosing
                    || imeVisible || homeSkeletonShowing || pullRefreshing) {
                pullTracking = false;
                pullActive = false;
                pullArmed = false;
                return false;
            }
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                pullActive = false;
                pullArmed = false;
                pullTracking = false;
                pullDownX = ev.getX();
                pullDownY = ev.getY();
                pullDistancePx = 0f;
            } else if (action == MotionEvent.ACTION_MOVE) {
                float dx = ev.getX() - pullDownX;
                float dy = ev.getY() - pullDownY;
                if (!pullActive) {
                    boolean atTop = !webView.canScrollVertically(-1) && webView.getScrollY() <= dip(2);
                    if (dy > dip(10) && Math.abs(dy) > Math.abs(dx) * 1.35f && atTop && webView.getTranslationY() <= 1f) {
                        pullActive = true;
                        pullTracking = true;
                        pullArmed = false;
                        if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
                    }
                }
                if (pullActive) {
                    if (webView.canScrollVertically(-1) && dy <= pullDistancePx) {
                        cancelHomePullRefresh(true);
                        return true;
                    }
                    float raw = Math.max(0f, dy * 0.62f);
                    float damped;
                    if (raw <= pullThresholdPx) damped = raw;
                    else {
                        float extra = raw - pullThresholdPx;
                        float room = Math.max(1f, pullMaxPx - pullThresholdPx);
                        damped = pullThresholdPx + room * (1f - (float) Math.exp(-extra / room));
                    }
                    damped = Math.min(damped, pullMaxPx);
                    boolean wasArmed = pullArmed;
                    pullArmed = damped >= pullThresholdPx;
                    if (pullArmed && !wasArmed) {
                        // 达到阈值：轻微弹跳/闪烁提示可松手
                        if (sunRefresh != null) {
                            if (sunRefresh.animate() != null) sunRefresh.animate().cancel();
                            sunRefresh.setScaleX(1.08f);
                            sunRefresh.setScaleY(1.08f);
                            sunRefresh.animate().scaleX(1f).scaleY(1f).setDuration(160L)
                                    .setInterpolator(M3.emphasized()).start();
                        }
                    }
                    applyPullDistance(damped);
                    return true;
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (pullActive) {
                    boolean fire = pullArmed && action == MotionEvent.ACTION_UP && pullDistancePx >= pullThresholdPx;
                    pullActive = false;
                    pullTracking = false;
                    if (fire) {
                        startHomePullRefresh();
                    } else {
                        cancelHomePullRefresh(true);
                    }
                    return true;
                }
                pullActive = false;
                pullArmed = false;
                pullTracking = false;
            }
            return false;
        });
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
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setNestedScrollingEnabled(false);
        webView.setScrollbarFadingEnabled(true);
        webView.getViewTreeObserver().addOnScrollChangedListener(() -> {
            lastWebScrollAt = SystemClock.uptimeMillis();
            if (inlineComposer) updateInlineComposerPosition();
            // v0.49.10：滚动方向统一只由注入脚本的 window.scrollY（CSS 像素）驱动，避免与 WebView 原生像素滚动值两套刻度互相打架
        });
        setupHomePullRefresh();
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

        // v0.47：网页发布框不再聚焦网页输入框，改为唤起本地发布面板（原生输入不发虚）
        webView.addJavascriptInterface(new WebComposerBridge(), "iCityNative");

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
                if (loginPanelOpen) closeNativeLogin();
                lastHomeScrollY = 0;
                setBottomNavCompact(false, false);
                topTabsCompact = false;
                if (homeSkeletonPending && isHomeUrl(url)) showHomeSkeletonImmediate();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                Log.d(TAG, "Loaded: " + url);
                ActionExecutor.onPageFinished(MainActivity.this, view, url);
                refreshNavSelection();
                scheduleNavBackdrop(220);
                // 探测 icity.ly 登录态（登录/退出后及时更新，未登录时禁止编辑个人资料）
                if (isCityUrl(url) && view != null) {
                    // v1.14：M3 主题下给网页原生 UI 注入皮肤（其余主题移除，保持网页原色）
                    WebTheme.apply(MainActivity.this, view);
                    applyWebBottomSpacer(view);
                    // v0.49：首页标记原生内联发布框宿主（隐藏网页原框内容由点击后的 setActive 控制）
                    if (ActionConfig.actionForUrl(url) == ActionConfig.HOME) {
                        view.evaluateJavascript("window.__icityInlineHost&&window.__icityInlineHost.ensure()", null);
                        resetTopTabsOnPage();
                    } else if (inlineComposer) {
                        closeComposer();
                    }
                    view.evaluateJavascript(LoginState.PROBE_JS,
                            value -> LoginState.onProbeResult(getApplicationContext(), value));
                    // v0.49.11：以当前网页真实登录账号为准同步昵称/账号/头像，登录态变化时清理旧账号的本地日记缓存
                    if (ActionConfig.actionForUrl(url) == ActionConfig.HOME) syncWebAccount(view);
                    // v1.19：若刚从其它标签页来发日记，首页加载完成后自动提交
                    if (pendingDirectPost && ActionConfig.actionForUrl(url) == ActionConfig.HOME) {
                        view.postDelayed(() -> performDirectPost(), 350);
                    }
                    // v0.41：从日记列表直进原帖，原帖加载完成后恢复显示（避免闪出首页 feed）
                    if (!pendingOpenUrl.isEmpty() && ActionConfig.actionForUrl(url) != ActionConfig.HOME) {
                        pendingOpenUrl = "";
                        if (webView != null) webView.setVisibility(View.VISIBLE);
                    }
                }
                if (homeSkeletonShowing) onHomePageLoadFinished(view, url);
                if (pullRefreshing && isHomeUrl(url)) onHomePullRefreshPageFinished();
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                super.doUpdateVisitedHistory(view, url, isReload);
                if (tabs != null && tabs.getCurrentTab() == TAB_HOME) {
                    ActionExecutor.onHistoryChanged(MainActivity.this, view, url);
                    refreshNavSelection();
                    // 离开「从日记打开的原帖」后（返回 feed 或点进其它页），不再拦截返回
                    if (postFromDiary && !isPostDetailUrl(url)) {
                        postFromDiary = false;
                    }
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
            webView.evaluateJavascript(js, value -> {
                handleCaptured(value);
                if (webView != null) webView.evaluateJavascript("window.__icityPinPost=null", null);
            });
        } else {
            webView.loadUrl("javascript:" + js);
            if (webView != null) webView.loadUrl("javascript:window.__icityPinPost=null");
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
            String diaryDate = o.optString("date", "").trim();

            SharedPreferences.Editor e = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE).edit();
            if (!title.isEmpty()) e.putString(WidgetProvider.KEY_NICKNAME, title);
            if (!account.isEmpty()) e.putString(WidgetProvider.KEY_ACCOUNT, account);
            if (!diaryDate.isEmpty()) e.putString(WidgetProvider.KEY_DIARY_DATE, diaryDate);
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
        if (requestCode == REQ_PICK_MEDIA) {
            if (resultCode == RESULT_OK) onMediaPicked(data);
            return;
        }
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
                if (loginPanelOpen) {
                    closeNativeLogin();
                } else if (composerOpen) {
                    requestCancelComposer(null);
                } else if (customView != null) {
                    hideCustomView();
                } else if (tabs != null && tabs.getCurrentTab() == TAB_SETTINGS
                        && settingsPage != null && settingsPage.isCardExpanded()) {
                    settingsPage.collapseCard();
                } else if (tabs != null && tabs.getCurrentTab() != TAB_HOME) {
                    tabs.selectTab(TAB_HOME, true);
                } else if (postFromDiary && tabs != null && tabs.getCurrentTab() == TAB_HOME
                        && isPostDetailUrl(webView != null ? webView.getUrl() : null)) {
                    // v0.41：从日记列表打开的原帖，返回回到日记列表而非首页 feed
                    postFromDiary = false;
                    tabs.selectTab(TAB_DIARY, true);
                } else if (webView.canGoBack()) {
                    webView.goBack();
                } else if (tabs != null && tabs.getCurrentTab() == TAB_HOME
                        && isPostDetailUrl(webView != null ? webView.getUrl() : null)) {
                    // 二级页无历史（如从原生详情「查看原帖」直达）：返回首页
                    webView.loadUrl(ActionConfig.HOME_URL);
                } else {
                    NavTransitions.pop(MainActivity.this);
                }
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (root != null) root.removeCallbacks(navBackdropTask);
        recycleNavBackdrop();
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


    // ===== v0.49.11：网页真实登录账号同步 & 账号隔离清理 =====

    private void syncWebAccount(final WebView view) {
        if (view == null) return;
        view.evaluateJavascript(LoginState.PROFILE_PROBE_JS, value -> applyWebAccountProbe(value));
    }

    private void applyWebAccountProbe(String value) {
        String json = DiaryScraper.unquote(value);
        if (json == null || json.isEmpty()) return;
        try {
            JSONObject o = new JSONObject(json);
            String state = o.optString("state", "unknown");
            boolean loggedIn = o.optBoolean("loggedIn", false);
            String handle = o.optString("handle", "").trim();
            String avatar = o.optString("avatar", "").trim();
            SharedPreferences sp = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE);
            String oldAcc = sp.getString(WidgetProvider.KEY_ACCOUNT, "");
            String oldNick = sp.getString(WidgetProvider.KEY_NICKNAME, "");
            // v0.49.13：页面未加载完/结构暂缺时返回 unknown，绝不清空已缓存账号，避免组件和日记闪「未登录」
            if (!"in".equals(state) && !"out".equals(state)) return;
            if ("out".equals(state) || !loggedIn || handle.isEmpty()) {
                if ("out".equals(state) && (!oldAcc.isEmpty() || LoginState.isLoggedIn(this))) {
                    clearAccountScopedData(false);
                }
                return;
            }
            LoginState.setLoggedIn(this, true);
            String acc = "@" + handle;
            boolean changed = !acc.equalsIgnoreCase(oldAcc);
            SharedPreferences.Editor e = sp.edit();
            e.putString(WidgetProvider.KEY_ACCOUNT, acc);
            if (changed) {
                // 账号变了：不沿用上一个账号的昵称、签名、头像与往期日记
                e.remove(WidgetProvider.KEY_BIO);
                e.remove(WidgetProvider.KEY_DIARY_DATE);
                e.putString(WidgetProvider.KEY_NICKNAME, handle);
                DiaryStore.clear(this);
                deleteAvatarLocal();
            } else if (oldNick == null || oldNick.isEmpty()) {
                e.putString(WidgetProvider.KEY_NICKNAME, handle);
            }
            e.apply();
            if (changed || oldNick == null || oldNick.isEmpty()) refreshWidgets();
            if (changed && avatar != null && !avatar.isEmpty()) downloadAccountAvatar(avatar, acc);
            refreshAccountCardOnly();
            // v0.49.13：即使账号没变，也通知日记页在「未登录」态自动恢复同步（不再需要手动点同步）
            if (diaryPage != null) diaryPage.onAccountAvailable();
        } catch (Exception ignored) {
        }
    }

    private void deleteAvatarLocal() {
        try {
            File f = new File(getFilesDir(), "widget_avatar_local.png");
            if (f.exists()) f.delete();
        } catch (Throwable ignored) {
        }
    }

    private void downloadAccountAvatar(final String url, final String acc) {
        new Thread(() -> {
            InputStream in = null;
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 iCityApp");
                in = conn.getInputStream();
                final Bitmap bm = BitmapFactory.decodeStream(in);
                if (bm == null) return;
                runOnUiThread(() -> {
                    String cur = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE)
                            .getString(WidgetProvider.KEY_ACCOUNT, "");
                    if (!acc.equalsIgnoreCase(cur)) return;
                    try (FileOutputStream out = new FileOutputStream(new File(getFilesDir(), "widget_avatar_local.png"))) {
                        bm.compress(Bitmap.CompressFormat.PNG, 100, out);
                    } catch (Throwable ignored) {
                    }
                    refreshAccountCardOnly();
                });
            } catch (Throwable ignored) {
            } finally {
                try { if (in != null) in.close(); } catch (Throwable ignored) {}
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    /** 清除账号态：登录 Cookie/网页存储（可选）、账号偏好、头像、签名与往期日记缓存。 */
    private void clearAccountScopedData(boolean clearWebLogin) {
        if (clearWebLogin) {
            try {
                CookieManager cm = CookieManager.getInstance();
                cm.removeAllCookies(null);
                cm.flush();
                android.webkit.WebStorage.getInstance().deleteAllData();
                clearCacheDir(getCacheDir());
            } catch (Throwable ignored) {
            }
        }
        LoginState.setLoggedIn(this, false);
        SharedPreferences sp = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE);
        sp.edit().remove(WidgetProvider.KEY_ACCOUNT).remove(WidgetProvider.KEY_NICKNAME)
                .remove(WidgetProvider.KEY_BIO).remove(WidgetProvider.KEY_DIARY_DATE).apply();
        deleteAvatarLocal();
        DiaryStore.clear(this);
        if (diaryPage != null) diaryPage.onAccountChanged();
        refreshAccountCardOnly();
        refreshWidgets();
        if (clearWebLogin && webView != null) {
            webView.loadUrl(HOME_URL);
        }
    }

    private void clearCacheDir(File dir) {
        if (dir == null || !dir.exists()) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) clearCacheDir(child);
            else child.delete();
        }
    }

    private void refreshAccountCardOnly() {
        if (settingsPage != null) settingsPage.refreshAccountCard();
    }
}
