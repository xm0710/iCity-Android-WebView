package com.icity.app;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * 日记标签页（v1.9 由原 DiaryActivity 改为并列顶层标签页控制器，由 MainActivity 的 TabHost 承载）：
 * 把账号往期发过的日记全部缩列记录在这里——不记头像，只记账号名称、正文、
 * 以及「图片」/「视频」媒体标签。正文超过 3 行时结尾淡化并用「…」省略，点条目直接进入
 * 原帖 WebView（v0.41 起弃用原生 DiaryDetailActivity）。
 *
 * 页面视图在标签切换时一直保留（不销毁、不重建），列表数据、滚动位置与同步进度都不丢；
 * 数据来源：隐藏的 1px WebView 带着 WebView 登录 Cookie 打开 https://icity.ly/u/<账号>/posts，
 * 页面渲染完后注入 DiaryScraper.SCRAPE_ALL_JS 逐页取回全部往期日记，写入本地缓存（DiaryStore）。
 */
final class DiaryPage {

    interface Host {
        void openHomeTab();
        void openPost(String url);
    }

    private static final String TAG = "iCityDiary";
    private static final long RENDER_WAIT_MS = 900L;      // 等站点脚本渲染完
    private static final long POLL_MS = 350L;            // 轮询页面内抓取结果
    private static final long SYNC_TIMEOUT_MS = 180000L; // 全量同步最长 3 分钟

    private final Activity activity;
    private final Host host;
    private final FrameLayout pageRoot;
    private View content;
    private ScrollView scroll;
    private LinearLayout listBox;
    private TextView statusView;
    private TextView syncButton;
    private int bottomInset = 0;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<Diary> all = new ArrayList<Diary>();

    private WebView fetchWeb;
    private boolean syncing = false;
    private boolean pageHandled = false;   // onPageFinished 只处理一次（防重定向重复触发）
    private boolean destroyed = false;
    private long syncStartedAt = 0L;
    private String baseUrl = "";
    private String emptyMsg = "正在同步往期日记…";
    private String statusMsg = "正在同步往期日记…";
    private boolean emptyNeedLogin = false;

    DiaryPage(Activity activity, Host host) {
        this.activity = activity;
        this.host = host;
        this.pageRoot = new FrameLayout(activity);
        setupFetchWeb();
        inflateContent();

        // 先展示本地缓存（离线也能翻看往期记录）
        all.clear();
        all.addAll(DiaryStore.load(activity));
        Diary.sortNewestFirst(all);
        if (!all.isEmpty()) {
            statusMsg = "已记录 " + all.size() + " 篇，正在同步最新往期日记…";
            statusView.setText(statusMsg);
        }
        renderList();
        startSync(true);
    }

    /** 交给 MainActivity 挂到标签宿主中的稳定根视图。 */
    View view() {
        return pageRoot;
    }

    int getScrollY() {
        return scroll == null ? 0 : scroll.getScrollY();
    }

    void restoreScroll(int y) {
        if (scroll != null) scroll.post(() -> scroll.scrollTo(0, y));
    }

    /** 主题切换后重新套用颜色（保留滚动位置与已加载的抓取 WebView）。 */
    void rebuildForTheme() {
        if (destroyed) return;
        int y = getScrollY();
        inflateContent();
        statusView.setText(statusMsg);
        syncButton.setEnabled(!syncing);
        syncButton.setAlpha(syncing ? 0.5f : 1f);
        renderList();
        restoreScroll(y);
    }

    private void inflateContent() {
        View old = content;
        content = LayoutInflater.from(activity).inflate(R.layout.activity_diary, pageRoot, false);
        if (old == null) {
            pageRoot.addView(content, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            int idx = pageRoot.indexOfChild(old);
            pageRoot.removeView(old);
            pageRoot.addView(content, idx, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        pageRoot.setBackground(Glass.page(activity));
        Glass.tintAccentTree(activity, content);
        scroll = content.findViewById(R.id.diary_scroll);
        listBox = content.findViewById(R.id.diary_list);
        statusView = content.findViewById(R.id.diary_status);
        syncButton = content.findViewById(R.id.btn_sync);
        syncButton.setBackground(Glass.ghostButton(activity));
        // v0.48：同步按钮左侧文字符号「⟳」换成圆角双色刷新图标
        AppIcons.setStartIcon(syncButton, R.drawable.ic_v2_refresh, syncButton.getCurrentTextColor(),
                Math.round(6 * activity.getResources().getDisplayMetrics().density));
        syncButton.setOnClickListener(v -> startSync(false));
        M3.tap(syncButton);
        applyBottomInset();
    }

    /** 悬浮底栏内容避让：底部留白 = 导航高度 + 边距 + 安全区 + 16dp（由 MainActivity 计算）。 */
    void setBottomInset(int px) {
        bottomInset = Math.max(0, px);
        applyBottomInset();
    }

    private void applyBottomInset() {
        if (scroll == null) return;
        scroll.setClipToPadding(false);
        scroll.setPadding(scroll.getPaddingLeft(), scroll.getPaddingTop(),
                scroll.getPaddingRight(), Math.max(Glass.dp(activity, 32), bottomInset));
    }

    // ===== 隐藏 WebView：带登录 Cookie 打开时间线，再在页面内全量翻页抓取 =====

    private void setupFetchWeb() {
        fetchWeb = new WebView(activity.getApplicationContext());
        fetchWeb.setAlpha(0f);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(1, 1, Gravity.TOP | Gravity.START);
        pageRoot.addView(fetchWeb, lp);

        WebSettings s = fetchWeb.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }
        s.setUserAgentString(s.getUserAgentString() + " iCityApp/" + Updater.currentVersionName(activity) + " (Android)");

        fetchWeb.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                if (destroyed || !syncing || pageHandled) return;
                if (url == null || !url.contains("icity.ly")) return;
                pageHandled = true;
                // 等站点脚本渲染完再注入全量抓取脚本
                ui.postDelayed(DiaryPage.this::startScrape, RENDER_WAIT_MS);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && request != null && request.isForMainFrame()) {
                    onFetchError();
                }
            }

            @Override
            @SuppressWarnings("deprecation")
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) onFetchError();
            }
        });
    }

    private void onFetchError() {
        ui.post(() -> {
            if (destroyed || !syncing) return;
            finishSync(all.isEmpty() ? "网络不可用，暂时读不到往期日记" : "网络不可用，显示上次记录");
            Toast.makeText(activity, "同步失败，请检查网络后重试", Toast.LENGTH_SHORT).show();
        });
    }

    /** v0.49.13：首页账号探测成功后，如果日记页此前停在「未登录」，自动恢复同步。 */
    void onAccountAvailable() {
        if (destroyed || syncing) return;
        if (!emptyNeedLogin) return;
        onAccountChanged();
    }

    /** v0.49.11：网页登录账号变化 / 清缓存后，清空当前账号列表并重新同步（绝不再回退到写死的账号）。 */
    void onAccountChanged() {
        if (destroyed) return;
        ui.removeCallbacksAndMessages(null);
        syncing = false;
        pageHandled = false;
        if (fetchWeb != null) fetchWeb.stopLoading();
        all.clear();
        emptyNeedLogin = false;
        if (!LoginState.isLoggedIn(activity)) {
            finishNeedLogin();
            return;
        }
        emptyMsg = "正在同步往期日记…";
        statusMsg = "正在同步往期日记…";
        if (statusView != null) statusView.setText(statusMsg);
        if (syncButton != null) {
            syncButton.setEnabled(true);
            syncButton.setAlpha(1f);
        }
        renderList();
        startSync(true);
    }

    private void startSync(boolean silent) {
        if (destroyed || syncing) return;
        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Activity.MODE_PRIVATE);
        String account = sp.getString(WidgetProvider.KEY_ACCOUNT, "").trim();
        String user = account.startsWith("@") ? account.substring(1) : account;
        if (user.isEmpty() || !LoginState.isLoggedIn(activity)) {
            all.clear();
            finishNeedLogin();
            return;
        }

        // 个人日记时间线：/u/<账号>/posts（第 1 页，之后的翻页由页面内抓取脚本按站点游标完成）
        baseUrl = "https://icity.ly/u/" + Uri.encode(user) + "/posts";
        pageHandled = false;
        syncing = true;
        syncStartedAt = SystemClock.uptimeMillis();
        syncButton.setEnabled(false);
        syncButton.setAlpha(0.5f);
        emptyNeedLogin = false;
        emptyMsg = "正在同步往期日记…";
        statusMsg = "正在同步 @" + user + " 的往期日记…";
        statusView.setText(statusMsg);
        if (all.isEmpty()) renderList();
        fetchWeb.loadUrl(baseUrl);
    }

    /** 注入全量抓取脚本（异步执行：逐页 fetch，进度/结果写到 window 变量，由 pollSync 轮询读取）。 */
    private void startScrape() {
        if (destroyed || !syncing || fetchWeb == null) return;
        fetchWeb.evaluateJavascript(DiaryScraper.SCRAPE_ALL_JS, value -> {
            // 脚本立即返回 undefined；真实结果通过 window.__icityDiaryResult 轮询读取
        });
        ui.postDelayed(this::pollSync, POLL_MS);
    }

    private void pollSync() {
        if (destroyed || !syncing || fetchWeb == null) return;
        if (SystemClock.uptimeMillis() - syncStartedAt > SYNC_TIMEOUT_MS) {
            finishSync(all.isEmpty() ? "同步超时，请检查网络后点「同步」重试" : "同步超时，显示上次记录");
            return;
        }
        fetchWeb.evaluateJavascript("(window.__icityDiaryResult||'')", value -> {
            if (destroyed || !syncing) return;
            String json = DiaryScraper.unquote(value);
            if (json != null && !json.isEmpty()) {
                handleScrapeResult(json);
                return;
            }
            fetchWeb.evaluateJavascript("(window.__icityDiaryStatus||'')", sv -> {
                if (destroyed || !syncing) return;
                String st = DiaryScraper.unquote(sv);
                if (st != null && !st.isEmpty()) {
                    statusMsg = st;
                    statusView.setText(st);
                }
                ui.postDelayed(DiaryPage.this::pollSync, POLL_MS);
            });
        });
    }

    private void handleScrapeResult(String rawJson) {
        if (destroyed || !syncing) return;
        DiaryScraper.Result r = DiaryScraper.parse(rawJson);
        if (r.error != null && !r.error.isEmpty()) {
            Log.w(TAG, "scrape failed: " + r.error);
            finishSync(all.isEmpty() ? "读取日记失败，请稍后点「同步」重试" : "同步失败，显示上次记录");
            return;
        }
        if (r.needLogin) {
            finishNeedLogin();
            return;
        }
        if (r.items.isEmpty()) {
            boolean complete = r.warning == null || r.warning.isEmpty();
            if (!complete) {
                finishSync(all.isEmpty()
                        ? "还没有读到往期日记，请稍后点「同步」重试"
                        : "同步中断，显示上次记录");
                return;
            }
            if (!all.isEmpty()) {
                all.clear();
                DiaryStore.save(activity, all);
                renderList();
            }
            finishSync("该账号目前没有往期日记");
            return;
        }
        boolean complete = r.warning == null || r.warning.isEmpty();
        // 完整同步以站点为准（已删除的日记同步移除）；中途失败则保留旧缓存，避免误删
        List<Diary> merged = complete ? Diary.reconcile(r.items, all) : Diary.merge(all, r.items);
        Diary.sortNewestFirst(merged);
        all.clear();
        all.addAll(merged);
        DiaryStore.save(activity, all);
        renderList();
        finishSync("共记录 " + all.size() + " 篇往期日记");
    }

    private void finishSync(String msg) {
        if (destroyed) return;
        syncing = false;
        pageHandled = false;
        ui.removeCallbacksAndMessages(null);
        if (fetchWeb != null) fetchWeb.stopLoading();
        syncButton.setEnabled(true);
        syncButton.setAlpha(1f);
        if (all.isEmpty()) {
            emptyMsg = emptyNeedLogin ? "登录 iCity 账号后，往期日记会自动同步到这里" : msg;
        }
        statusMsg = msg;
        statusView.setText(msg);
        if (!all.isEmpty()) DiaryStore.save(activity, all);
        renderList();
        // M3 Expressive：同步/加载完成时状态文案弹性出现（仅状态反馈，不动列表）
        M3.pop(statusView);
    }

    /** v0.51：未登录 / 登录失效统一使用朋友也能看懂的说明，不再出现站点域名和「点同步」这类操作提示。 */
    private void finishNeedLogin() {
        emptyNeedLogin = true;
        finishSync(all.isEmpty() ? "未登录 iCity 账号" : "登录状态已失效，当前显示上次记录");
    }

    // ===== 列表渲染 =====

    private void renderList() {
        if (listBox == null) return;
        listBox.removeAllViews();
        if (all.isEmpty()) {
            listBox.addView(buildEmptyState());
            return;
        }
        for (Diary d : all) {
            listBox.addView(buildItem(d));
        }
    }

    private View buildEmptyState() {
        GlassCard card = new GlassCard(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = Glass.dp(activity, 20);
        card.setPadding(pad, pad, pad, pad);

        TextView msg = new TextView(activity);
        msg.setText(emptyMsg);
        msg.setTextSize(14);
        msg.setTextColor(Glass.textSecondary(activity));
        msg.setLineSpacing(Glass.dp(activity, 2), 1f);
        M3.type(activity, msg, M3.BODY_MEDIUM);
        card.addView(msg, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView btn = new TextView(activity);
        btn.setText(emptyNeedLogin ? "去首页登录" : "重新同步");
        btn.setTextSize(14);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(0xFFFFFFFF);
        btn.setGravity(Gravity.CENTER);
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setBackground(Glass.button(activity));
        btn.setPadding(0, Glass.dp(activity, 11), 0, Glass.dp(activity, 11));
        M3.type(activity, btn, M3.LABEL_LARGE);
        M3.tap(btn);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Glass.dp(activity, 16);
        card.addView(btn, blp);
        if (emptyNeedLogin) {
            btn.setOnClickListener(v -> {
                if (host != null) host.openHomeTab();
            });
        } else {
            btn.setOnClickListener(v -> startSync(false));
        }
        return card;
    }

    /** 单条日记卡片：账号名称 + 正文（3 行截断，结尾淡化 + …）+「图片」/「视频」标签；不显示头像。 */
    private View buildItem(final Diary d) {
        final GlassCard card = new GlassCard(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        int hPad = Glass.dp(activity, 16);
        int vPad = Glass.dp(activity, 14);
        card.setPadding(hPad, vPad, hPad, vPad);
        // 玻璃底 + 点击涟漪
        card.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), Glass.card(activity), null));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = Glass.dp(activity, 12);
        card.setLayoutParams(clp);
        card.setClickable(true);

        int primary = Glass.textPrimary(activity);
        int hint = Glass.textHint(activity);
        int accent = Glass.accent(activity);

        // 头部：账号名称（左，剩余宽度）+ @标识 + 时间（右侧固定，不再被挤掉或横向裁切）
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Activity.MODE_PRIVATE);
        String account = (d.account != null && !d.account.isEmpty()) ? d.account
                : (LoginState.isLoggedIn(activity) ? sp.getString(WidgetProvider.KEY_NICKNAME, "") : "");
        account = account == null ? "" : account.replace("\n", " ").trim();
        if (account.isEmpty() || "未登录".equals(account)) account = "我";

        TextView name = new TextView(activity);
        name.setText(account);
        // v0.49.12：账号名英文改常规字重，颜色改为不透明但更柔和的浅色，避免粗黑压住正文
        name.setTextSize(15);
        // v0.49.13：只把日记名字加重为中等字重，@账号与其它英文保持轻量
        name.setTypeface(UiStyle.typeface(activity, false, true));
        int softName = Glass.mix(primary, 0xFFFFFFFF, 0.42f);
        name.setTextColor((softName & 0x00FFFFFF) | 0xFF000000);
        name.setLetterSpacing(0.01f);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(name, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (d.handle != null && !d.handle.isEmpty() && !d.handle.equalsIgnoreCase("@" + account)) {
            TextView handle = new TextView(activity);
            handle.setText(d.handle);
            handle.setTextSize(12);
            handle.setTextColor(accent);
            handle.setSingleLine(true);
            handle.setEllipsize(TextUtils.TruncateAt.END);
            handle.setMaxWidth(Glass.dp(activity, 90));
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hlp.leftMargin = Glass.dp(activity, 6);
            header.addView(handle, hlp);
        }
        // 时间列：第一行时间，下面附带年、月、日（新的在前由 Diary.sortNewestFirst 保证）
        String timeLabel = d.timeLabel();
        String dateLabel = d.dateLabel();
        if (!timeLabel.isEmpty() || !dateLabel.isEmpty()) {
            LinearLayout timeCol = new LinearLayout(activity);
            timeCol.setOrientation(LinearLayout.VERTICAL);
            timeCol.setGravity(Gravity.END);
            if (!timeLabel.isEmpty()) {
                TextView time = new TextView(activity);
                time.setText(timeLabel);
                time.setTextSize(11);
                time.setTextColor(hint);
                M3.type(activity, time, M3.LABEL_SMALL);
                time.setGravity(Gravity.END);
                time.setSingleLine(true);
                time.setEllipsize(TextUtils.TruncateAt.END);
                time.setMaxWidth(Glass.dp(activity, 104));
                timeCol.addView(time);
            }
            if (!dateLabel.isEmpty()) {
                TextView date = new TextView(activity);
                date.setText(dateLabel);
                date.setTextSize(10);
                date.setTextColor(hint);
                M3.type(activity, date, M3.LABEL_SMALL);
                date.setGravity(Gravity.END);
                date.setSingleLine(true);
                date.setMaxWidth(Glass.dp(activity, 104));
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (!timeLabel.isEmpty()) dlp.topMargin = Glass.dp(activity, 2);
                timeCol.addView(date, dlp);
            }
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.leftMargin = Glass.dp(activity, 8);
            header.addView(timeCol, tlp);
        }
        card.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 正文：超出显示范围时结尾淡化并省略（FadeTextView），点击进次级页看全文
        String bodyText = d.displayContent();
        if (!bodyText.isEmpty()) {
            FadeTextView body = new FadeTextView(activity);
            body.setText(bodyText);
            body.setTextSize(15);
            body.setTextColor(primary);
            M3.type(activity, body, M3.BODY_MEDIUM);
            body.setLineSpacing(Glass.dp(activity, 3), 1f);
            body.setMaxLines(3);
            body.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = Glass.dp(activity, 8);
            card.addView(body, blp);
        }

        // 底部：媒体标签直接显示「图片」或「视频」 + 查看全文提示
        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        String mediaSummary = d.mediaSummary();
        if (!mediaSummary.isEmpty()) {
            TextView chip = new TextView(activity);
            chip.setText(mediaSummary);
            chip.setTextSize(11);
            chip.setTypeface(UiStyle.typeface(activity, false, false));
            int chipText = Glass.mix(accent, 0xFFFFFFFF, 0.34f);
            chip.setTextColor((chipText & 0x00FFFFFF) | 0xFF000000);
            chip.setPadding(Glass.dp(activity, 10), Glass.dp(activity, 3),
                    Glass.dp(activity, 10), Glass.dp(activity, 3));
            GradientDrawable cg = new GradientDrawable();
            cg.setCornerRadius(Glass.dp(activity, Glass.isM3(activity) ? 8 : 11));
            int chipBg = Glass.mix(accent, 0xFFFFFFFF, 0.88f);
            cg.setColor((chipBg & 0x00FFFFFF) | 0xFF000000);
            chip.setBackground(cg);
            footer.addView(chip);
        }
        TextView more = new TextView(activity);
        more.setText("查看原帖 ›");
        more.setTextSize(12);
        more.setTextColor(hint);
        M3.type(activity, more, M3.LABEL_MEDIUM);
        more.setGravity(Gravity.END);
        footer.addView(more, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = Glass.dp(activity, 10);
        card.addView(footer, flp);

        card.setOnClickListener(v -> {
            // v0.41：弃用原生详情页，点日记直接进原帖 WebView（防闪首页在 MainActivity.openPost 内处理）
            if (host != null) host.openPost(d.url);
        });
        return card;
    }

    /** MainActivity 销毁时释放隐藏的抓取 WebView 与回调。 */
    void onDestroy() {
        destroyed = true;
        syncing = false;
        ui.removeCallbacksAndMessages(null);
        if (fetchWeb != null) {
            fetchWeb.setWebViewClient(null);
            fetchWeb.stopLoading();
            fetchWeb.destroy();
            fetchWeb = null;
        }
    }
}
