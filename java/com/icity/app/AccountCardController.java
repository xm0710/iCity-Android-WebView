package com.icity.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.text.TextUtils;

import java.io.File;

/**
 * 账号信息卡片 + Container Transform（容器变换）展开/收起动画。
 * 纯原生实现（只做 bounds/clip/alpha，不做布局重排、不缩放文字）：
 * - 容器表面由 MorphView 按动画矩形 + 圆角自绘（不触发 requestLayout）；
 * - 详情内容始终按最终全屏布局排版，用 ClipFrame 的 canvas.clipRect 逐步揭示；
 * - 摘要层只淡出/淡入；详情在容器稳定（180ms）后再淡入（200–280ms）；
 * - 收起沿同一时间轴反向播放；任意时刻可打断，从当前进度继续。
 * 卡片收起态固定在设置页顶部 slot 中；展开层覆盖整个 Activity。
 */
public class AccountCardController {

    /** 未登录时点「个人信息编辑」：提示后跳回首页标签去登录；已登录则打开站内账号设置页。 */
    public interface Host {
        void openHomeTab();

        void openAccountSettings();
    }

    private final Activity activity;
    private final FrameLayout root;   // 全屏根容器：承载遮罩与展开层
    private final Host host;
    private final int DUR = (int) NavTransitions.DURATION_MS; // 280ms
    private static final float MORPH_END = 180f / 280f;   // 容器/圆角/遮罩完成
    private static final float SUMMARY_END = 70f / 280f;  // 摘要淡出完成
    private static final float DETAIL_START = 200f / 280f; // 详情淡入开始
    private final PathInterpolator ease = new PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f);

    private FrameLayout card;
    private int[] startRect = new int[4]; // 相对 root 的 left, top, width, height

    private View scrim;
    private FrameLayout overlay;      // 全屏展开层（静态布局，不做每帧 LayoutParams）
    private MorphView morphView;      // 自绘卡片表面（矩形 + 圆角）
    private ClipFrame detailClip;     // 按动画矩形裁剪详情
    private View summaryView;
    private View detailView;          // 展开层内容（ScrollView：A 个人资料头部 + C 小部件预览 + E 数字概览）
    private final RectF morphRect = new RectF();
    private ValueAnimator anim;
    private float progress = 0f;      // 0=收起，1=展开（当前呈现进度，可中断）
    private float targetProgress = 0f;
    private boolean expanded = false;

    private TextView nickView, accView, hintView;
    private ImageView avatarView;
    private int radiusCollapsed, radiusExpanded;

    public AccountCardController(Activity activity, FrameLayout root, Host host) {
        this.activity = activity;
        this.root = root;
        this.host = host;
        radiusCollapsed = dp(Glass.RADIUS_CARD_DP);
        radiusExpanded = dp(0); // 展开到全屏，圆角归零
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                activity.getResources().getDisplayMetrics());
    }

    private boolean isGxt() {
        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        return WidgetProvider.THEME_GXT.equals(
                sp.getString(WidgetProvider.KEY_THEME, WidgetProvider.THEME_NATIVE));
    }

    private boolean isM3() {
        return Glass.isM3(activity);
    }

    private SharedPreferences prefs() {
        return activity.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
    }

    /** v0.51：收起态 / 展开态共用的账号显示兜底：未登录给登录引导，已登录但资料尚未同步回来时不显示空白卡片。 */
    private String cardNickname() {
        if (!LoginState.isLoggedIn(activity)) return "未登录";
        SharedPreferences sp = prefs();
        String nick = sp.getString(WidgetProvider.KEY_NICKNAME, "").trim();
        String acc = sp.getString(WidgetProvider.KEY_ACCOUNT, "").trim();
        if (!nick.isEmpty() && !"未登录".equals(nick)) return nick;
        if (!acc.isEmpty()) return acc.startsWith("@") ? acc.substring(1) : acc;
        return "iCity 用户";
    }

    private String cardAccount() {
        if (!LoginState.isLoggedIn(activity)) return "登录 iCity 账号，同步日记与头像";
        SharedPreferences sp = prefs();
        String nick = sp.getString(WidgetProvider.KEY_NICKNAME, "").trim();
        String acc = sp.getString(WidgetProvider.KEY_ACCOUNT, "").trim();
        if (!acc.isEmpty()) return acc;
        return (nick.isEmpty() || "未登录".equals(nick)) ? "正在同步账号信息…" : "已登录 iCity 账号";
    }

    private String cardHint() {
        return LoginState.isLoggedIn(activity) ? "点击修改个人资料" : "点击查看与登录";
    }

    private GradientDrawable cardGradient() {
        GradientDrawable g;
        // v1.15：M3 / 推特风卡片渐变跟随主题颜色方案（默认海蓝 / 推特蓝与原色接近）
        int cardAccent = Glass.accent(activity);
        if (isM3()) {
            // M3：primary 系实色大圆角卡片（Expressive 色块），白色文字保持对比度
            g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{Glass.mix(cardAccent, 0xFFFFFFFF, 0.12f), Glass.mix(cardAccent, 0xFF000000, 0.10f)});
        } else if (isGxt()) {
            g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{Glass.mix(cardAccent, 0xFFFFFFFF, 0.12f), Glass.mix(cardAccent, 0xFF000000, 0.16f)});
        } else {
            g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFF455A9E, 0xFF222C5C});
        }
        g.setCornerRadius(radiusCollapsed);
        return g;
    }

    /** 创建收起态银行卡并放入设置页的 slot */
    public void attach(ViewGroup slot) {
        card = new FrameLayout(activity);
        card.setBackground(cardGradient());
        card.setElevation(10f);

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.HORIZONTAL);
        inner.setGravity(Gravity.CENTER_VERTICAL);
        inner.setPadding(dp(18), dp(14), dp(18), dp(14));
        card.addView(inner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        avatarView = new ImageView(activity);
        avatarView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        applyAvatar(avatarView);
        GradientDrawable ab = new GradientDrawable();
        ab.setShape(GradientDrawable.OVAL);
        ab.setColor(0xFFFFFFFF);
        avatarView.setBackground(ab);
        avatarView.setClipToOutline(true);
        inner.addView(avatarView, new LinearLayout.LayoutParams(dp(52), dp(52)));

        LinearLayout texts = new LinearLayout(activity);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(14), 0, 0, 0);

        nickView = new TextView(activity);
        nickView.setText(cardNickname());
        nickView.setTextSize(17);
        nickView.setTypeface(Typeface.DEFAULT_BOLD);
        nickView.setTextColor(Color.WHITE);
        nickView.setSingleLine(true);
        texts.addView(nickView);

        accView = new TextView(activity);
        accView.setText(cardAccount());
        accView.setTextSize(13);
        accView.setTextColor(0xDDFFFFFF);
        accView.setSingleLine(true);
        texts.addView(accView);

        hintView = new TextView(activity);
        hintView.setText(cardHint());
        hintView.setTextSize(11);
        hintView.setTextColor(0xAAFFFFFF);
        hintView.setPadding(0, dp(6), 0, 0);
        AppIcons.setEndIcon(hintView, R.drawable.ic_v2_chevron_right, 0xAAFFFFFF, dp(2));
        texts.addView(hintView);

        inner.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        card.setOnClickListener(v -> {
            if (LoginState.isLoggedIn(activity)) {
                // v0.58：点顶部账号卡片直接进入站内账号设置二级页（无底栏、不跳回首页）
                if (host != null) host.openAccountSettings();
            } else {
                expand();
            }
        });

        slot.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(126)));
        card.post(this::computeStartRect);
    }

    private void computeStartRect() {
        if (card == null) return;
        int[] c = new int[2], r = new int[2];
        card.getLocationOnScreen(c);
        root.getLocationOnScreen(r);
        startRect[0] = c[0] - r[0];
        startRect[1] = c[1] - r[1];
        startRect[2] = card.getWidth();
        startRect[3] = card.getHeight();
    }

    /** 数据变化时刷新卡片显示 */
    public void refresh() {
        // 从个人信息编辑返回时若卡片仍处于展开态，先无动画复位，避免详情层残留旧昵称/旧签名
        if (overlay != null) cleanupCollapsed();
        if (card == null || nickView == null) return;
        nickView.setText(cardNickname());
        accView.setText(cardAccount());
        if (hintView != null) hintView.setText(cardHint());
        // 从「个人信息编辑」换头像返回设置页时，收起态卡片同步换成新头像
        applyAvatar(avatarView);
    }

    private void applyAvatar(ImageView iv) {
        if (iv == null) return;
        Bitmap bm = loadAvatar();
        if (bm != null) iv.setImageBitmap(bm);
        else iv.setImageResource(R.mipmap.ic_launcher);
    }

    private Bitmap avatarCache;
    private long avatarStamp = -1L;

    /**
     * 头像解码带内存缓存（v1.12）：切到设置标签 / 保存资料后会频繁 refresh，
     * 每次从磁盘解码 512px PNG 会拖慢标签切换动画；文件长度或修改时间变化时才重新解码。
     */
    private Bitmap loadAvatar() {
        try {
            File f = new File(activity.getFilesDir(), "widget_avatar_local.png");
            if (!f.exists()) {
                avatarCache = null;
                avatarStamp = -1L;
                return null;
            }
            long stamp = f.length() * 31L + f.lastModified();
            if (avatarCache != null && !avatarCache.isRecycled() && stamp == avatarStamp) {
                return avatarCache;
            }
            avatarCache = BitmapFactory.decodeFile(f.getAbsolutePath());
            avatarStamp = avatarCache != null ? stamp : -1L;
            return avatarCache;
        } catch (Exception ignored) {
            return null;
        }
    }

    public boolean isExpanded() {
        return expanded || overlay != null;
    }

    // ============ 展开 ============
    private void expand() {
        if (overlay != null) return;
        computeStartRect();
        buildOverlay();
        expanded = true;
        progress = 0f;
        applyProgress(0f);
        animateTo(1f);
    }

    private void buildOverlay() {
        boolean gxt = isGxt();
        int cardBg = isM3() ? 0xFFF9F9FF : (gxt ? 0xFF15202B : 0xFFFFFFFF);

        scrim = new View(activity);
        scrim.setBackgroundColor(0xFF000000);
        scrim.setAlpha(0f);
        scrim.setOnClickListener(v -> collapse());
        root.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        overlay = new FrameLayout(activity);
        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        morphView = new MorphView(activity, cardBg);
        overlay.addView(morphView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 详情始终按最终全屏排版（不缩放、不逐帧重排文字），只按动画矩形裁剪 + 淡入
        detailView = buildDetail(gxt, isM3());
        detailView.setAlpha(0f);
        detailClip = new ClipFrame(activity);
        detailClip.addView(detailView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.addView(detailClip, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 摘要固定在原卡片位置，只负责淡出/淡入
        summaryView = buildSummary();
        summaryView.setAlpha(1f);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(startRect[2], startRect[3]);
        slp.leftMargin = startRect[0];
        slp.topMargin = startRect[1];
        overlay.addView(summaryView, slp);

        card.setVisibility(View.INVISIBLE);
    }

    private View buildSummary() {
        LinearLayout s = new LinearLayout(activity);
        s.setOrientation(LinearLayout.VERTICAL);
        s.setPadding(dp(18), dp(16), dp(18), dp(14));
        s.setBackground(cardGradient());
        TextView n = new TextView(activity);
        n.setText(cardNickname());
        n.setTextSize(17); n.setTypeface(Typeface.DEFAULT_BOLD);
        n.setTextColor(Color.WHITE); n.setSingleLine(true);
        s.addView(n);
        TextView a = new TextView(activity);
        a.setText(cardAccount());
        a.setTextSize(13); a.setTextColor(0xDDFFFFFF);
        s.addView(a);
        return s;
    }

    private View buildDetail(boolean gxt, boolean m3) {
        int primary = m3 ? 0xFF191C20 : (gxt ? 0xFFE7E9EA : 0xFF1A1A1A);
        int second = m3 ? 0xFF44474E : (gxt ? 0xFF8B98A5 : 0xFF6B7280);
        int accent = Glass.accent(activity);
        int dividerColor = m3 ? 0xFFC4C6D0 : (gxt ? 0xFF2F3B48 : 0xFFECECEC);

        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        final boolean loggedIn = LoginState.isLoggedIn(activity);
        String nick = cardNickname();
        String acc = cardAccount();
        String weather = WidgetProvider.displayWeather(activity, sp);
        String bio = loggedIn ? sp.getString(WidgetProvider.KEY_BIO, "").trim() : "";
        Bitmap avatarBm = loggedIn ? loadAvatar() : null;
        String rawNick = sp.getString(WidgetProvider.KEY_NICKNAME, "").trim();
        String rawAcc = sp.getString(WidgetProvider.KEY_ACCOUNT, "").trim();

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(20), dp(24), dp(28));

        // 顶部关闭按钮
        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView close = new TextView(activity);
        AppIcons.setIconOnly(close, R.drawable.ic_v2_close, second, 16);
        close.setContentDescription("收起账号卡片");
        close.setPadding(dp(10), dp(4), dp(10), dp(4));
        LinearLayout.LayoutParams closeLP = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLP.gravity = Gravity.END;
        close.setLayoutParams(closeLP);
        close.setOnClickListener(v -> collapse());
        top.addView(close);
        box.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ===== A：微信式个人资料头部（大头像 + 昵称/账号/签名 + 天气胶囊 + 「个人信息编辑」按钮）=====
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.TOP);

        ImageView avatar = new ImageView(activity);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (avatarBm != null) avatar.setImageBitmap(avatarBm);
        else avatar.setImageResource(R.mipmap.ic_launcher);
        GradientDrawable ab = new GradientDrawable();
        ab.setShape(GradientDrawable.OVAL);
        ab.setColor(accent);
        avatar.setBackground(ab);
        avatar.setClipToOutline(true);
        avatar.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        header.addView(avatar, new LinearLayout.LayoutParams(dp(76), dp(76)));

        LinearLayout idCol = new LinearLayout(activity);
        idCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams idLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        idLp.leftMargin = dp(16);
        header.addView(idCol, idLp);

        // 名称 + 右侧「个人信息编辑」按钮（点按钮才跳转编辑页）
        LinearLayout nameRow = new LinearLayout(activity);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView nickTv = new TextView(activity);
        nickTv.setText(nick);
        nickTv.setTextSize(22);
        nickTv.setTypeface(Typeface.DEFAULT_BOLD);
        nickTv.setTextColor(primary);
        M3.type(activity, nickTv, M3.TITLE_LARGE);
        nickTv.setSingleLine(true);
        nameRow.addView(nickTv, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView edit = new TextView(activity);
        edit.setText(loggedIn ? "个人信息编辑" : "去登录");
        edit.setTextSize(13);
        edit.setTextColor(Color.WHITE);
        edit.setGravity(Gravity.CENTER);
        edit.setSingleLine(true);
        edit.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable eb = new GradientDrawable();
        eb.setColor(accent);
        eb.setCornerRadius(dp(m3 ? 20 : 18));
        edit.setBackground(eb);
        M3.type(activity, edit, M3.LABEL_LARGE);
        edit.setOnClickListener(v -> {
            // v0.51：未登录时给出直白友好的登录引导，并回首页登录
            if (!LoginState.isLoggedIn(activity)) {
                Toast.makeText(activity, "请先在首页登录 iCity 账号",
                        Toast.LENGTH_SHORT).show();
                collapse();
                if (host != null) host.openHomeTab();
                return;
            }
            // v0.57：跳转到与右上角头像菜单「设置」相同的站内账号设置页
            collapse();
            if (host != null) host.openAccountSettings();
        });
        LinearLayout.LayoutParams editLP = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        editLP.leftMargin = dp(10);
        nameRow.addView(edit, editLP);
        idCol.addView(nameRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView accTv = new TextView(activity);
        accTv.setText(acc);
        accTv.setTextSize(14);
        accTv.setTextColor(accent);
        accTv.setSingleLine(true);
        LinearLayout.LayoutParams accLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        accLp.topMargin = dp(4);
        idCol.addView(accTv, accLp);

        TextView bioTv = new TextView(activity);
        boolean hasBio = !bio.isEmpty();
        bioTv.setText(hasBio ? bio : (loggedIn
                ? "还没有个性签名，点「个人信息编辑」写一句吧"
                : "登录 iCity 账号后，可以在这里设置头像、昵称和个性签名"));
        bioTv.setTextSize(13);
        bioTv.setTextColor(hasBio ? second : (second & 0x00FFFFFF) | 0x99000000);
        M3.type(activity, bioTv, M3.BODY_MEDIUM);
        bioTv.setMaxLines(2);
        bioTv.setEllipsize(TextUtils.TruncateAt.END);
        bioTv.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams bioLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bioLp.topMargin = dp(6);
        idCol.addView(bioTv, bioLp);

        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headerLp.topMargin = dp(12);
        box.addView(header, headerLp);

        // 微信式信息条：天气胶囊（地区选填，留空则整行不显示）
        if (!weather.isEmpty()) {
            LinearLayout pillsRow = new LinearLayout(activity);
            pillsRow.setOrientation(LinearLayout.HORIZONTAL);
            pillsRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView weatherPill = new TextView(activity);
            // v0.48：太阳符号「◉」换成圆角双色天气图标
            weatherPill.setText(weather);
            weatherPill.setTextSize(12);
            weatherPill.setTextColor(second);
            weatherPill.setGravity(Gravity.CENTER_VERTICAL);
            weatherPill.setPadding(dp(12), dp(6), dp(12), dp(6));
            AppIcons.setStartIcon(weatherPill, R.drawable.ic_v2_weather, accent, dp(5));
            weatherPill.setBackground(Glass.pill(activity));
            pillsRow.addView(weatherPill);
            LinearLayout.LayoutParams pillsLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pillsLp.topMargin = dp(14);
            box.addView(pillsRow, pillsLp);
        }

        View div = new View(activity);
        div.setBackgroundColor(dividerColor);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1);
        divLp.topMargin = dp(18);
        box.addView(div, divLp);

        // ===== C：小部件预览卡（当前主题 + 当前小部件内容）=====
        addSectionTitle(box, "桌面小部件预览", second);
        LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prevLp.topMargin = dp(10);
        box.addView(buildWidgetPreview(gxt, m3), prevLp);

        TextView prevHint = new TextView(activity);
        prevHint.setText(loggedIn
                ? "预览使用当前小部件内容（昵称 / 日记 / 天气），可在 设置 → 编辑内容 修改"
                : "登录 iCity 账号后，小部件会显示你的昵称、最新日记与天气");
        prevHint.setTextSize(11);
        prevHint.setTextColor(second);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = dp(8);
        box.addView(prevHint, hintLp);

        // ===== E：数字概览（往期日记篇数 / 资料完整度 / 当前版本）=====
        addSectionTitle(box, "数据概览", second);
        int diaryCount = DiaryStore.count(activity);
        int filled = 0;
        if (!rawNick.isEmpty() && !"未登录".equals(rawNick)) filled++;
        if (!rawAcc.isEmpty()) filled++;
        if (!bio.isEmpty()) filled++;
        if (avatarBm != null) filled++;

        LinearLayout stats = new LinearLayout(activity);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        if (loggedIn) {
            stats.addView(statTile(String.valueOf(diaryCount), "往期日记 · 篇", accent, second, gxt),
                    statLp(0, 10));
            stats.addView(statTile(filled + "/4（天气选填）", "资料完整度", accent, second, gxt),
                    statLp(0, 10));
        } else {
            stats.addView(statTile("未登录", "账号状态", accent, second, gxt), statLp(0, 10));
        }
        stats.addView(statTile("v" + Updater.currentVersionName(activity), "当前版本", accent, second, gxt),
                statLp(0, 0));
        LinearLayout.LayoutParams statsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statsLp.topMargin = dp(10);
        box.addView(stats, statsLp);

        scroll.addView(box, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private void addSectionTitle(LinearLayout box, String title, int color) {
        TextView t = new TextView(activity);
        t.setText(title);
        t.setTextSize(12);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(color);
        t.setLetterSpacing(0.04f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(20);
        box.addView(t, lp);
    }

    /** C：小部件预览卡——按当前主题与当前小部件内容渲染的迷你卡片。 */
    private View buildWidgetPreview(boolean gxt, boolean m3) {
        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        String nick = WidgetProvider.displayNickname(activity, sp);
        String acc = WidgetProvider.displayAccount(activity, sp);
        String weather = WidgetProvider.displayWeather(activity, sp);
        String content = WidgetProvider.displayContent(activity, sp);

        int wPrimary = m3 ? 0xFF191C20 : (gxt ? 0xFFE7E9EA : 0xFF1A1A1A);
        int wSecond = m3 ? 0xFF44474E : (gxt ? 0xFF8B98A5 : 0xFF6B7280);
        int wAccent = Glass.accent(activity);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(12));
        GradientDrawable bg;
        if (m3) {
            bg = new GradientDrawable();
            bg.setColor(0xFFF3F3FA);
            bg.setCornerRadius(dp(Glass.RADIUS_CARD_DP));
            bg.setStroke(Math.max(1, dp(1)), 0xFFC4C6D0);
        } else if (gxt) {
            bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFF1E2C3A, 0xFF16222E});
            bg.setCornerRadius(dp(Glass.RADIUS_CARD_DP));
            bg.setStroke(Math.max(1, dp(1)), 0xFF2F3B48);
        } else {
            bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFFFFFFFF, 0xFFF2F7FF});
            bg.setCornerRadius(dp(Glass.RADIUS_CARD_DP));
            bg.setStroke(Math.max(1, dp(1)), 0xFFE1EAF5);
        }
        card.setBackground(bg);

        // 顶行：圆形小头像 + 昵称/账号（左对齐）+ 天气（选填，留空不显示）
        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageView smallAvatar = new ImageView(activity);
        smallAvatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Bitmap bm = loadAvatar();
        if (bm != null) smallAvatar.setImageBitmap(bm);
        else smallAvatar.setImageResource(R.mipmap.ic_launcher);
        GradientDrawable sb = new GradientDrawable();
        sb.setShape(GradientDrawable.OVAL);
        sb.setColor(wAccent);
        smallAvatar.setBackground(sb);
        smallAvatar.setClipToOutline(true);
        smallAvatar.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        topRow.addView(smallAvatar, new LinearLayout.LayoutParams(dp(30), dp(30)));

        LinearLayout nameCol = new LinearLayout(activity);
        nameCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ncLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ncLp.leftMargin = dp(9);
        TextView n = new TextView(activity);
        n.setText(nick);
        n.setTextSize(14);
        n.setTypeface(Typeface.DEFAULT_BOLD);
        n.setTextColor(wPrimary);
        n.setSingleLine(true);
        nameCol.addView(n);
        TextView a = new TextView(activity);
        a.setText(acc);
        a.setTextSize(11);
        a.setTextColor(wAccent);
        a.setSingleLine(true);
        nameCol.addView(a);
        topRow.addView(nameCol, ncLp);

        if (!weather.trim().isEmpty()) {
            TextView w = new TextView(activity);
            w.setText(weather.trim());
            w.setTextSize(11);
            w.setTextColor(wSecond);
            w.setSingleLine(true);
            topRow.addView(w);
        }
        card.addView(topRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 标题行：日记（顶部不再重复显示昵称）
        TextView title = new TextView(activity);
        title.setText(WidgetProvider.WIDGET_TITLE);
        title.setTextSize(12);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(wAccent);
        title.setSingleLine(true);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(10);
        card.addView(title, tLp);

        // 正文（2 行，超长同样结尾淡化省略）
        FadeTextView body = new FadeTextView(activity);
        body.setText(content.replace("\u3010IMG\u3011", "［图片信息］").replace("\n", " "));
        body.setTextSize(13);
        body.setTextColor(m3 ? 0xFF191C20 : (gxt ? 0xFFE8EAED : 0xFF202124));
        body.setLineSpacing(dp(2), 1f);
        body.setMaxLines(2);
        body.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = dp(6);
        card.addView(body, bLp);

        // 底部操作条（仅示意，与桌面小部件一致）—— v0.48：文字符号换成圆角双色矢量图标
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        int[] actIcons = {R.drawable.ic_v2_heart, R.drawable.ic_v2_save, R.drawable.ic_v2_more};
        String[] actDescs = {"喜欢", "存为图片", "更多"};
        for (int i = 0; i < actIcons.length; i++) {
            ImageView ai = new ImageView(activity);
            AppIcons.set(ai, actIcons[i], wSecond);
            ai.setContentDescription(actDescs[i]);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(16), dp(16));
            if (i > 0) ilp.leftMargin = dp(16);
            actions.addView(ai, ilp);
        }
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aLp.topMargin = dp(10);
        card.addView(actions, aLp);
        return card;
    }

    /** E：单个数字概览格。 */
    private View statTile(String value, String label, int accent, int second, boolean gxt) {
        LinearLayout tile = new LinearLayout(activity);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(6), dp(12), dp(6), dp(12));
        boolean m3 = isM3();
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(m3 ? 12 : 14));
        g.setColor(m3 ? 0xFFEDEDF4 : (gxt ? 0xFF1C2A38 : 0xFFF0F6FE));
        g.setStroke(Math.max(1, dp(1)), m3 ? 0xFFC4C6D0 : (gxt ? 0xFF2C3B4B : 0xFFDCE9FA));
        tile.setBackground(g);

        TextView v = new TextView(activity);
        v.setText(value);
        v.setTextSize(18);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setTextColor(accent);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        tile.addView(v);

        TextView l = new TextView(activity);
        l.setText(label);
        l.setTextSize(11);
        l.setTextColor(second);
        l.setGravity(Gravity.CENTER);
        l.setSingleLine(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(3);
        tile.addView(l, lp);
        return tile;
    }

    private LinearLayout.LayoutParams statLp(int left, int right) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(left);
        lp.rightMargin = dp(right);
        return lp;
    }

    // ============ 动画（只动 bounds/clip/alpha，可从当前进度反向） ============
    private void animateTo(final float target) {
        if (anim != null) {
            anim.removeAllUpdateListeners();
            anim.removeAllListeners();
            anim.cancel();
            anim = null;
        }
        targetProgress = target;
        final float from = progress;
        if (NavTransitions.isReducedMotion(activity)) {
            // 减弱动态：直接到达终态（不位移、不形变）
            progress = target;
            applyProgress(progress);
            settle(target);
            return;
        }
        float delta = Math.abs(target - from);
        if (delta < 0.0005f) {
            settle(target);
            return;
        }
        ValueAnimator va = ValueAnimator.ofFloat(from, target);
        va.setDuration(Math.max(1L, Math.round(DUR * delta)));
        va.setInterpolator(new LinearInterpolator()); // 进度=时间位置，各阶段在 applyProgress 内 ease-out
        va.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            applyProgress(progress);
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                anim = null;
                settle(target);
            }
        });
        anim = va;
        va.start();
    }

    /** 按进度 t（0..1）应用矩形/圆角/遮罩/摘要/详情，不触发任何 requestLayout。 */
    private void applyProgress(float t) {
        if (overlay == null) return;
        float m = ease.getInterpolation(clamp(t / MORPH_END));
        float left = startRect[0] + (0f - startRect[0]) * m;
        float top = startRect[1] + (0f - startRect[1]) * m;
        float right = (startRect[0] + startRect[2]) + (root.getWidth() - (startRect[0] + startRect[2])) * m;
        float bottom = (startRect[1] + startRect[3]) + (root.getHeight() - (startRect[1] + startRect[3])) * m;
        morphRect.set(left, top, right, bottom);
        morphView.setMorph(morphRect, radiusCollapsed + (radiusExpanded - radiusCollapsed) * m);
        detailClip.setClipRect(morphRect);
        scrim.setAlpha(0.55f * m);

        float sumA = 1f - ease.getInterpolation(clamp(t / SUMMARY_END));
        if (sumA <= 0.002f) {
            if (summaryView.getVisibility() != View.INVISIBLE) summaryView.setVisibility(View.INVISIBLE);
        } else {
            if (summaryView.getVisibility() != View.VISIBLE) summaryView.setVisibility(View.VISIBLE);
            summaryView.setAlpha(sumA);
        }

        float dA = ease.getInterpolation(clamp((t - DETAIL_START) / (1f - DETAIL_START)));
        detailView.setAlpha(dA);
    }

    private void settle(float target) {
        if (target >= 1f) {
            progress = 1f;
            applyProgress(1f);
            if (summaryView != null) summaryView.setVisibility(View.INVISIBLE);
            expanded = true;
            // M3 Expressive：展开完成后详情轻微弹性放大归位（仅展开反馈，减弱动态关闭）
            if (detailView != null && isM3() && !NavTransitions.isReducedMotion(activity)) {
                detailView.setScaleX(0.965f);
                detailView.setScaleY(0.965f);
                detailView.animate().scaleX(1f).scaleY(1f).setDuration(280)
                        .setInterpolator(M3.spring()).start();
            }
        } else {
            cleanupCollapsed();
        }
    }

    private void cleanupCollapsed() {
        if (anim != null) {
            anim.removeAllUpdateListeners();
            anim.removeAllListeners();
            anim.cancel();
            anim = null;
        }
        progress = 0f;
        targetProgress = 0f;
        expanded = false;
        if (overlay != null) {
            root.removeView(scrim);
            root.removeView(overlay);
        }
        scrim = null;
        overlay = null;
        morphView = null;
        detailClip = null;
        summaryView = null;
        if (detailView != null) {
            detailView.animate().cancel();
            detailView = null;
        }
        if (card != null) card.setVisibility(View.VISIBLE);
    }

    /** 外部（返回键）调用收起：若正在展开则从当前进度反向，若正在收起则忽略重复。 */
    public boolean collapse() {
        if (overlay == null) return false;
        if (anim != null && targetProgress == 0f) return true;
        animateTo(0f);
        return true;
    }

    /** 离开设置页时无动画复位为普通收起卡片（返回时看到普通卡片，不重播收起动画）。 */
    public void resetCollapsed() {
        if (overlay != null || anim != null) cleanupCollapsed();
    }

    private static float clamp(float v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    /** 自绘动画容器表面：圆角矩形随 bounds 变化，不涉及子 View 布局。 */
    private static final class MorphView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private float radius;

        MorphView(Context context, int color) {
            super(context);
            paint.setColor(color);
        }

        void setMorph(RectF r, float rad) {
            rect.set(r);
            radius = rad;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawRoundRect(rect, radius, radius, paint);
        }
    }

    /** 全屏布局 + 画布裁剪：详情文字按最终尺寸排版，不缩放、不重排。 */
    private static final class ClipFrame extends FrameLayout {
        private final RectF clip = new RectF();

        ClipFrame(Context context) {
            super(context);
        }

        void setClipRect(RectF r) {
            clip.set(r);
            invalidate();
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            int save = canvas.save();
            canvas.clipRect(clip);
            super.dispatchDraw(canvas);
            canvas.restoreToCount(save);
        }
    }
}
