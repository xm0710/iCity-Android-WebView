package com.icity.app;

import android.Manifest;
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
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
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
    private FrameLayout bottomNavSlot; // 底栏留白槽：透明底 + 四角留白，里面悬浮浅色圆角胶囊
    private LinearLayout bottomNav;   // 悬浮胶囊导航栏本体（五个位置：首页/日记/加号/通知/设置）
    private static final int NAV_SLOT_COUNT = 5;
    private static final int NAV_HOME = 0;
    private static final int NAV_DIARY = 1;
    private static final int NAV_PLUS = 2;
    private static final int NAV_NOTIFY = 3;
    private static final int NAV_SETTINGS = 4;
    private static final String NOTIFICATIONS_URL = "https://icity.ly/notifications";
    private final TextView[] navLabels = new TextView[NAV_SLOT_COUNT];
    private TextView plusButton;
    private FrameLayout composerLayer;
    private LinearLayout composerPanel;
    private EditText composerInput;
    private View composerScrim;
    private boolean composerOpen = false;
    private TextView pinButton;
    private String appliedTheme = "";
    private View[] navIndicators = new View[NAV_SLOT_COUNT];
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

        // 底部导航栏（v1.15）：悬浮胶囊 —— 透明留白槽里放圆角胶囊，四角露出页面底色
        appliedTheme = ThemeManager.signatureOf(this);
        bottomNavSlot = new FrameLayout(this);
        bottomNavSlot.setClipChildren(false);
        bottomNavSlot.setClipToPadding(false);
        bottomNavSlot.setPadding(dip(18), dip(6), dip(18), dip(12));
        bottomNav = buildBottomNav();
        bottomNavSlot.addView(bottomNav, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dip(64)));
        mainColumn.addView(bottomNavSlot, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 悬浮"存到小部件"按钮（首页显示，悬浮在页面上、避开底部悬浮胶囊）
        pinButton = new TextView(this);
        pinButton.setText("◈ 存到小部件");
        pinButton.setTextSize(13);
        pinButton.setTextColor(0xFFFFFFFF);
        pinButton.setPadding(24, 18, 24, 18);
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END);
        pp.setMargins(0, 0, dip(16), dip(100));
        pinButton.setElevation(8f);
        root.addView(pinButton, pp);
        pinButton.setOnClickListener(v -> captureDiaryToWidget());

        // v1.18：加号发布面板叠层（白色半透明毛玻璃 + 页面 26px 实时模糊 + 空发布文字回显）
        composerLayer = new FrameLayout(this);
        composerScrim = new View(this);
        composerScrim.setBackgroundColor(0x14FFFFFF);
        composerScrim.setOnClickListener(v -> closeComposer());
        composerLayer.addView(composerScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        composerPanel = buildComposerPanel();
        FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        panelLp.setMargins(dip(14), 0, dip(14), dip(98));
        composerLayer.addView(composerPanel, panelLp);
        composerLayer.setVisibility(View.GONE);
        root.addView(composerLayer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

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
        // v1.15：主题与颜色任一变化都要重绘（签名 "主题:颜色"，如 m3:green）
        String theme = ThemeManager.signatureOf(this);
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
        // v1.15：网页皮肤同时跟随主题颜色重注入
        // v1.14：网页内 M3 皮肤跟随主题即时注入 / 移除（不用重载首页）
        WebTheme.apply(this, webView);
        if (webView != null && ActionConfig.actionForUrl(webView.getUrl()) == ActionConfig.HOME) {
            injectLocalPosts(webView);
        }
        refreshNavSelection();
    }

    /** 重建底栏（主题/颜色切换时）：保留主界面布局，只替换悬浮胶囊里的底栏视图。 */
    private void rebuildBottomNav() {
        if (bottomNav == null || bottomNavSlot == null) return;
        bottomNavSlot.removeView(bottomNav);
        bottomNav = buildBottomNav();
        bottomNavSlot.addView(bottomNav, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dip(64)));
    }

    // 构建应用内底部导航栏（v1.18 悬浮胶囊）：浅色圆角胶囊分为五个位置
    // 首页 | 日记 | 放大的黑色圆形加号 | 通知 | 设置，中间加号略大并突出悬浮感
    private LinearLayout buildBottomNav() {
        String theme = ThemeManager.themeOf(this);
        boolean gxt = WidgetProvider.THEME_GXT.equals(theme);
        boolean m3 = WidgetProvider.THEME_M3.equals(theme);
        navIndicators = new View[NAV_SLOT_COUNT];

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dip(6), dip(5), dip(6), dip(5));
        bar.setClipChildren(false);
        bar.setClipToOutline(false);

        // v1.18：浅色圆角胶囊底板（深色推特风沿用深色胶囊保证图标可读）
        int capFill = gxt ? 0xF21E2A36 : 0xFFF6F6FA;
        int capStroke = gxt ? 0x33FFFFFF : 0x18000000;
        GradientDrawable cap = new GradientDrawable();
        cap.setShape(GradientDrawable.RECTANGLE);
        cap.setCornerRadius(dip(999));
        cap.setColor(capFill);
        cap.setStroke(Math.max(1, dip(1)), capStroke);
        bar.setBackground(cap);
        bar.setElevation(dip(6));

        int iconResHome = gxt ? R.drawable.ic_home : R.drawable.ic_home_light;
        int iconResDiary = gxt ? R.drawable.ic_diary : R.drawable.ic_diary_light;
        int iconResBell = gxt ? R.drawable.ic_bell : R.drawable.ic_bell_light;
        int iconResSet = gxt ? R.drawable.ic_settings : R.drawable.ic_settings_light;
        int textColor = m3 ? Glass.attr(this, R.attr.icityNavInactive, 0xFF44474E)
                : (gxt ? 0xFFB7C9D6 : 0xFF5F6368);
        int pillColor = Glass.attr(this, R.attr.icityPrimaryContainer,
                m3 ? 0xFFD6E3FF : (gxt ? 0xFF1C3B55 : 0xFFD3E3FD));

        int[] icons = {iconResHome, iconResDiary, 0, iconResBell, iconResSet};
        String[] labels = {"首页", "日记", "", "通知", "设置"};
        ActionConfig.Action[] actions = {ActionConfig.HOME, ActionConfig.DIARY, null, null, ActionConfig.SETTINGS};

        for (int i = 0; i < NAV_SLOT_COUNT; i++) {
            if (i == NAV_PLUS) {
                FrameLayout plusItem = buildPlusItem();
                bar.addView(plusItem, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.08f));
                continue;
            }
            final ActionConfig.Action action = actions[i];
            FrameLayout item = navItem(icons[i], labels[i], textColor, pillColor);
            if (i == NAV_NOTIFY) {
                item.setOnClickListener(v -> openNotifications());
            } else {
                item.setOnClickListener(v -> onNavClick(action));
            }
            item.setContentDescription(labels[i]);
            ViewGroup content = (ViewGroup) item.getChildAt(1);
            navLabels[i] = (TextView) content.getChildAt(1);
            navIndicators[i] = item.getChildAt(0);
            bar.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }
        return bar;
    }

    /** v1.18：中间放大的黑色圆形加号按钮（白色加号，带轻微悬浮投影）。 */
    private FrameLayout buildPlusItem() {
        FrameLayout item = new FrameLayout(this);
        item.setClickable(true);
        item.setFocusable(true);
        item.setContentDescription("发布");
        item.setBackground(createNavBg());

        plusButton = new TextView(this);
        plusButton.setText("+");
        plusButton.setTextSize(30);
        plusButton.setTextColor(0xFFFFFFFF);
        plusButton.setGravity(Gravity.CENTER);
        plusButton.setIncludeFontPadding(false);
        plusButton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        plusButton.setPadding(0, 0, 0, dip(2));
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0xFF141414);
        plusButton.setBackground(circle);
        plusButton.setElevation(dip(4));
        int size = dip(58);
        item.addView(plusButton, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
        item.setOnClickListener(v -> toggleComposer());
        return item;
    }

    // 生成一个"图标 + 文字"竖向排列的导航项；选中底色（胶囊）作为整项底板垫在内容后面（所有主题共用）
    private FrameLayout navItem(int iconRes, String label, int textColor, int pillColor) {
        FrameLayout item = new FrameLayout(this);
        item.setClickable(true);
        item.setFocusable(true);
        item.setBackground(createNavBg());

        View indicator = new View(this);
        indicator.setBackground(M3.shape(this, pillColor, 999f));
        indicator.setVisibility(View.INVISIBLE);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER);
        ilp.setMargins(dip(4), dip(3), dip(4), dip(3));
        item.addView(indicator, ilp);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);

        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        int size = dip(22);
        content.addView(icon, new LinearLayout.LayoutParams(size, size));

        TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(11);
        text.setTextColor(textColor);
        text.setGravity(Gravity.CENTER);
        M3.type(this, text, M3.LABEL_MEDIUM);
        // 嵌套在 FrameLayout + LinearLayout 里时给标签留足宽度，避免「首页」被压成一个字
        text.setSingleLine(true);
        text.setMinWidth(dip(40));
        content.addView(text, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        item.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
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
        applyNavSelection(navSlotOf(action));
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

    /** v1.18：打开 icity.ly 通知页（首页 WebView 内），并高亮「通知」槽位。 */
    private void openNotifications() {
        if (composerOpen) closeComposer();
        applyNavSelection(NAV_NOTIFY);
        if (tabs != null) tabs.selectTab(TAB_HOME, true);
        if (webView != null && !NOTIFICATIONS_URL.equals(webView.getUrl())) {
            webView.loadUrl(NOTIFICATIONS_URL);
        }
    }

    /** ActionConfig 三动作 → v1.18 五槽位底栏下标（首页 0 / 日记 1 / 加号 2 / 通知 3 / 设置 4）。 */
    private int navSlotOf(ActionConfig.Action action) {
        if (action == ActionConfig.DIARY) return NAV_DIARY;
        if (action == ActionConfig.SETTINGS) return NAV_SETTINGS;
        return NAV_HOME;
    }

    /** 当前应高亮的底栏槽位：设置/日记按标签，首页标签下按网页路径区分首页与通知。 */
    private int currentNavSlot() {
        if (tabs == null) return NAV_HOME;
        int tab = tabs.getCurrentTab();
        if (tab == TAB_DIARY) return NAV_DIARY;
        if (tab == TAB_SETTINGS) return NAV_SETTINGS;
        if (webView != null) {
            String url = webView.getUrl();
            if (isCityUrl(url)) {
                String path = ActionConfig.pathOf(url);
                if (path != null && (path.equals("/notifications") || path.startsWith("/notifications/"))) {
                    return NAV_NOTIFY;
                }
            }
        }
        return NAV_HOME;
    }

    /** 按当前标签 + 网页内部路径刷新底栏选中态（网页内切换页面后导航状态也随之更新）。 */
    private void refreshNavSelection() {
        applyNavSelection(currentNavSlot());
    }

    private void applyNavSelection(int selected) {
        String theme = ThemeManager.themeOf(this);
        boolean gxt = WidgetProvider.THEME_GXT.equals(theme);
        boolean m3 = WidgetProvider.THEME_M3.equals(theme);
        int textColor = m3 ? Glass.attr(this, R.attr.icityNavInactive, 0xFF44474E)
                : (gxt ? 0xFFB7C9D6 : 0xFF5F6368);
        // 选中色跟随主题颜色方案（icityAccent：M3 默认 #415F91，原生 #1976D2，推特 #1D9BF0，换色后取方案主色）
        int activeColor = Glass.accent(this);
        boolean changed = selected != lastNavSelected;
        boolean reduce = NavTransitions.isReducedMotion(this);
        for (int i = 0; i < NAV_SLOT_COUNT; i++) {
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
            if (sel) {
                ind.setVisibility(View.VISIBLE);
                if (m3 && changed && !reduce) {
                    // 选中指示胶囊弹性展开（M3 Expressive，仅底栏点击时）
                    ind.setScaleX(0.4f);
                    ind.setScaleY(0.4f);
                    ind.animate().scaleX(1f).scaleY(1f).setDuration(320)
                            .setInterpolator(M3.spring()).start();
                } else {
                    ind.animate().cancel();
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

    // 导航项点击背景（v1.15）：圆角胶囊形 ripple，只在胶囊内泛一圈浅色强调色波纹，
    // 不再用矩形 selectableItemBackground（点击时整块变深像黑框）
    private android.graphics.drawable.Drawable createNavBg() {
        boolean gxt = WidgetProvider.THEME_GXT.equals(ThemeManager.themeOf(this));
        int ripple = (Glass.accent(this) & 0x00FFFFFF) | (gxt ? 0x2E000000 : 0x24000000);
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setCornerRadius(dip(999));
        mask.setColor(0xFFFFFFFF);
        return new RippleDrawable(ColorStateList.valueOf(ripple), null, mask);
    }

    // ===== v1.18 加号发布面板：白色半透明毛玻璃 + 26px 背景模糊 =====

    private LinearLayout buildComposerPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dip(18), dip(16), dip(18), dip(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dip(28));
        bg.setColor(0xE6FFFFFF); // 白色半透明毛玻璃
        bg.setStroke(Math.max(1, dip(1)), 0x99FFFFFF);
        panel.setBackground(bg);
        panel.setElevation(dip(14));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("发布新动态");
        title.setTextSize(16);
        title.setTextColor(0xFF191C20);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        titleRow.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = new TextView(this);
        close.setText("×");
        close.setTextSize(22);
        close.setTextColor(0xFF44474E);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("收起发布面板");
        int closeSize = dip(32);
        close.setOnClickListener(v -> closeComposer());
        titleRow.addView(close, new LinearLayout.LayoutParams(closeSize, closeSize));
        panel.addView(titleRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        composerInput = new EditText(this);
        composerInput.setHint("分享此刻的想法…");
        composerInput.setHintTextColor(0xFF9AA0A6);
        composerInput.setTextColor(0xFF191C20);
        composerInput.setTextSize(16);
        composerInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        composerInput.setGravity(Gravity.TOP | Gravity.START);
        composerInput.setMinLines(4);
        composerInput.setMaxLines(6);
        composerInput.setPadding(dip(14), dip(12), dip(14), dip(12));
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setShape(GradientDrawable.RECTANGLE);
        inputBg.setCornerRadius(dip(16));
        inputBg.setColor(0x66F2F2F7);
        composerInput.setBackground(inputBg);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = dip(10);
        panel.addView(composerInput, ilp);

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        TextView publish = new TextView(this);
        publish.setText("发布");
        publish.setTextSize(14);
        publish.setTextColor(0xFFFFFFFF);
        publish.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        publish.setGravity(Gravity.CENTER);
        publish.setPadding(dip(26), dip(11), dip(26), dip(11));
        GradientDrawable pubBg = new GradientDrawable();
        pubBg.setShape(GradientDrawable.RECTANGLE);
        pubBg.setCornerRadius(dip(999));
        pubBg.setColor(0xFF141414);
        publish.setBackground(pubBg);
        publish.setContentDescription("发布");
        publish.setOnClickListener(v -> publishComposerPost());
        actionRow.addView(publish, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dip(12);
        panel.addView(actionRow, alp);
        return panel;
    }

    private void toggleComposer() {
        if (composerOpen) closeComposer();
        else showComposer();
    }

    private void showComposer() {
        if (composerOpen || composerLayer == null) return;
        if (customView != null) hideCustomView();
        if (tabs != null && tabs.getCurrentTab() == TAB_SETTINGS && settingsPage != null
                && settingsPage.isCardExpanded()) {
            settingsPage.collapseCard();
        }
        composerOpen = true;
        if (pinButton != null) pinButton.setVisibility(View.GONE);
        applyBackdropBlur(true);
        composerLayer.setVisibility(View.VISIBLE);
        composerPanel.animate().cancel();
        composerPanel.setAlpha(0f);
        composerPanel.setTranslationY(dip(28));
        composerPanel.setScaleX(0.96f);
        composerPanel.setScaleY(0.96f);
        composerPanel.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setDuration(240).setInterpolator(M3.emphasized()).start();
        if (plusButton != null) plusButton.animate().rotation(45f).setDuration(220).start();
        composerInput.requestFocus();
        composerInput.postDelayed(() -> {
            if (!composerOpen) return;
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(composerInput, InputMethodManager.SHOW_IMPLICIT);
        }, 180);
    }

    private void closeComposer() {
        if (!composerOpen || composerLayer == null) return;
        composerOpen = false;
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(composerInput.getWindowToken(), 0);
        composerInput.clearFocus();
        applyBackdropBlur(false);
        if (plusButton != null) plusButton.animate().rotation(0f).setDuration(180).start();
        composerPanel.animate().cancel();
        composerPanel.animate().alpha(0f).translationY(dip(28)).scaleX(0.96f).scaleY(0.96f)
                .setDuration(180).withEndAction(() -> {
                    if (!composerOpen && composerLayer != null) composerLayer.setVisibility(View.GONE);
                }).start();
        composerInput.setText("");
        if (pinButton != null && tabs != null) {
            pinButton.setVisibility(tabs.getCurrentTab() == TAB_HOME ? View.VISIBLE : View.GONE);
        }
    }

    /** 背景模糊 26px（Android 12+ RenderEffect；旧系统用柔和白色蒙层兜底）。 */
    private void applyBackdropBlur(boolean on) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Api31Blur.apply(pageHost, on);
            Api31Blur.apply(pinButton, on);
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

    private void publishComposerPost() {
        String text = composerInput == null ? "" : composerInput.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, "写点什么再发布吧", Toast.LENGTH_SHORT).show();
            return;
        }
        List<String> posts = LocalEcho.add(loadLocalPosts(), text);
        JSONArray arr = new JSONArray();
        for (String s : posts) arr.put(s);
        getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE).edit()
                .putString(LocalEcho.PREF_KEY, arr.toString()).apply();

        closeComposer();
        if (tabs != null) tabs.selectTab(TAB_HOME, true);
        if (webView != null) {
            String url = webView.getUrl();
            if (isCityUrl(url) && ActionConfig.actionForUrl(url) == ActionConfig.HOME) {
                injectLocalPosts(webView);
            } else {
                webView.loadUrl(HOME_URL);
            }
        }
        Toast.makeText(this, "已发布", Toast.LENGTH_SHORT).show();
    }

    private List<String> loadLocalPosts() {
        List<String> out = new ArrayList<>();
        try {
            String raw = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE)
                    .getString(LocalEcho.PREF_KEY, "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) out.add(arr.optString(i, ""));
        } catch (Exception ignored) {
        }
        return LocalEcho.normalize(out);
    }

    private void injectLocalPosts(WebView view) {
        if (view == null) return;
        boolean dark = WidgetProvider.THEME_GXT.equals(ThemeManager.themeOf(this));
        view.evaluateJavascript(LocalEcho.buildInjectScript(loadLocalPosts(), dark), null);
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
        String theme = ThemeManager.signatureOf(this);
        // 只有主题/颜色真正变化才重建底栏，避免每次 onResume 重建造成返回首页时跳动
        if (!theme.equals(appliedTheme)) {
            appliedTheme = theme;
            applyThemeColors();
            rebuildBottomNav();
            lastNavSelected = -1;
            // v1.15：主题颜色变化时同样重注入网页皮肤
            // v1.14：从别处改了主题回来时，同步网页内 M3 皮肤
            WebTheme.apply(this, webView);
            refreshNavSelection();
        } else {
            applyThemeColors();
        }
    }

    /** 状态栏、根背景、悬浮按钮按当前主题（native / gxt / m3）与主题颜色方案着色。 */
    private void applyThemeColors() {
        String theme = ThemeManager.themeOf(this);
        boolean gxt = WidgetProvider.THEME_GXT.equals(theme);
        boolean m3 = WidgetProvider.THEME_M3.equals(theme);
        // M3：浅色 surface 状态栏 + 深色图标；gxt 深色；native 跟随强调色（默认 #1976D2）
        getWindow().setStatusBarColor(m3 ? 0xFFF9F9FF : (gxt ? 0xFF15202B : Glass.accent(this)));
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
                // M3：primaryContainer 大圆角 FAB，onPrimaryContainer 图标文字（跟随主题颜色方案）
                pinButton.setBackground(M3.shape(this,
                        Glass.attr(this, R.attr.icityPrimaryContainer, 0xFFD6E3FF), 16f));
                pinButton.setTextColor(Glass.attr(this, R.attr.icityOnPrimaryContainer, 0xFF001B3E));
                pinButton.setElevation(3f);
            } else {
                // 玻璃态圆角背景：跟随强调色（原生风默认 #1976D2，推特风默认 #1D9BF0）
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(22f);
                g.setColor(Glass.accent(this));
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
                    // v1.18：本地发布的文字回显到首页信息流最上方（只在首页信息流注入，不改其余网页 DOM）
                    if (ActionConfig.actionForUrl(url) == ActionConfig.HOME) {
                        injectLocalPosts(view);
                    }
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
                if (composerOpen) {
                    closeComposer();
                } else if (customView != null) {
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
