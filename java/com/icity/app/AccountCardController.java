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
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.text.TextUtils;

import java.io.File;

/**
 * 账号信息卡片 + Container Transform（容器变换）展开/收起动画。
 * 纯原生实现：通过改变容器 layout bounds（文字不拉伸）+ 动态圆角 + 遮罩 + 内容错峰淡入。
 * 卡片收起态固定在设置页顶部的 slot 中；展开层覆盖整个 Activity。
 * 展开后显示个人信息名称，旁边保留「个人信息编辑」按钮，点按钮进入原生 ProfileEditActivity。
 */
public class AccountCardController {

    private final Activity activity;
    private final FrameLayout root;   // 全屏根容器：承载遮罩与展开层
    private final int DUR = 300;      // ms

    private FrameLayout card;
    private int[] startRect = new int[4]; // 相对 root 的 left, top, width, height

    private View scrim;
    private FrameLayout expandCard;
    private GradientDrawable expandBg;
    private View summaryView;
    private View detailView;   // 展开层内容（ScrollView：A 个人资料头部 + C 小部件预览 + E 数字概览）
    private boolean expanded = false;
    private boolean animating = false;

    private TextView nickView, accView;
    private int radiusCollapsed, radiusExpanded;

    public AccountCardController(Activity activity, FrameLayout root) {
        this.activity = activity;
        this.root = root;
        radiusCollapsed = dp(18);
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

    private GradientDrawable cardGradient() {
        GradientDrawable g = isGxt()
                ? new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                        new int[]{0xFF1D9BF0, 0xFF0F6FAE})
                : new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                        new int[]{0xFF455A9E, 0xFF222C5C});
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

        ImageView avatar = new ImageView(activity);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Bitmap bm = loadAvatar();
        if (bm != null) avatar.setImageBitmap(bm);
        else avatar.setImageResource(R.mipmap.ic_launcher);
        GradientDrawable ab = new GradientDrawable();
        ab.setShape(GradientDrawable.OVAL);
        ab.setColor(0xFFFFFFFF);
        avatar.setBackground(ab);
        avatar.setClipToOutline(true);
        inner.addView(avatar, new LinearLayout.LayoutParams(dp(52), dp(52)));

        LinearLayout texts = new LinearLayout(activity);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(14), 0, 0, 0);

        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        String nick = sp.getString(WidgetProvider.KEY_NICKNAME, WidgetProvider.DEFAULTS[0]);
        String acc = sp.getString(WidgetProvider.KEY_ACCOUNT, WidgetProvider.DEFAULTS[1]);

        nickView = new TextView(activity);
        nickView.setText(nick);
        nickView.setTextSize(17);
        nickView.setTypeface(Typeface.DEFAULT_BOLD);
        nickView.setTextColor(Color.WHITE);
        nickView.setSingleLine(true);
        texts.addView(nickView);

        accView = new TextView(activity);
        accView.setText(acc);
        accView.setTextSize(13);
        accView.setTextColor(0xDDFFFFFF);
        accView.setSingleLine(true);
        texts.addView(accView);

        TextView hint = new TextView(activity);
        hint.setText("点击查看个人信息 ›");
        hint.setTextSize(11);
        hint.setTextColor(0xAAFFFFFF);
        hint.setPadding(0, dp(6), 0, 0);
        texts.addView(hint);

        inner.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        card.setOnClickListener(v -> expand());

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
        if (card == null || nickView == null) return;
        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        nickView.setText(sp.getString(WidgetProvider.KEY_NICKNAME, WidgetProvider.DEFAULTS[0]));
        accView.setText(sp.getString(WidgetProvider.KEY_ACCOUNT, WidgetProvider.DEFAULTS[1]));
    }

    private Bitmap loadAvatar() {
        try {
            File f = new File(activity.getFilesDir(), "widget_avatar_local.png");
            if (f.exists()) return BitmapFactory.decodeFile(f.getAbsolutePath());
        } catch (Exception ignored) {
        }
        return null;
    }

    public boolean isExpanded() {
        return expanded;
    }

    // ============ 展开 ============
    private void expand() {
        if (animating || expanded) return;
        computeStartRect();
        buildExpandLayer();
        animate(true);
    }

    private void buildExpandLayer() {
        boolean gxt = isGxt();
        int cardBg = gxt ? 0xFF15202B : 0xFFFFFFFF;

        scrim = new View(activity);
        scrim.setBackgroundColor(0xFF000000);
        scrim.setAlpha(0f);
        root.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        expandCard = new FrameLayout(activity);
        expandBg = new GradientDrawable();
        expandBg.setColor(cardBg);
        expandBg.setCornerRadius(radiusCollapsed);
        expandCard.setBackground(expandBg);
        expandCard.setElevation(20f);
        root.addView(expandCard, new FrameLayout.LayoutParams(
                startRect[2], startRect[3], Gravity.TOP | Gravity.LEFT) {{
            leftMargin = startRect[0];
            topMargin = startRect[1];
        }});

        summaryView = buildSummary();
        expandCard.addView(summaryView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP));

        detailView = buildDetail(gxt);
        detailView.setAlpha(0f);
        expandCard.addView(detailView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        scrim.setOnClickListener(v -> collapse());
    }

    private View buildSummary() {
        LinearLayout s = new LinearLayout(activity);
        s.setOrientation(LinearLayout.VERTICAL);
        s.setPadding(dp(18), dp(16), dp(18), dp(14));
        s.setBackground(cardGradient());
        TextView n = new TextView(activity);
        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        n.setText(sp.getString(WidgetProvider.KEY_NICKNAME, WidgetProvider.DEFAULTS[0]));
        n.setTextSize(17); n.setTypeface(Typeface.DEFAULT_BOLD);
        n.setTextColor(Color.WHITE); n.setSingleLine(true);
        s.addView(n);
        TextView a = new TextView(activity);
        a.setText(sp.getString(WidgetProvider.KEY_ACCOUNT, WidgetProvider.DEFAULTS[1]));
        a.setTextSize(13); a.setTextColor(0xDDFFFFFF);
        s.addView(a);
        return s;
    }

    private View buildDetail(boolean gxt) {
        int primary = gxt ? 0xFFE7E9EA : 0xFF1A1A1A;
        int second = gxt ? 0xFF8B98A5 : 0xFF6B7280;
        int accent = gxt ? 0xFF1D9BF0 : 0xFF1976D2;
        int dividerColor = gxt ? 0xFF2F3B48 : 0xFFECECEC;

        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        String nick = sp.getString(WidgetProvider.KEY_NICKNAME, WidgetProvider.DEFAULTS[0]);
        String acc = sp.getString(WidgetProvider.KEY_ACCOUNT, WidgetProvider.DEFAULTS[1]);
        String weather = sp.getString(WidgetProvider.KEY_WEATHER, WidgetProvider.DEFAULTS[3]);
        String bio = sp.getString(WidgetProvider.KEY_BIO, "").trim();
        Bitmap avatarBm = loadAvatar();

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
        close.setText("✕");
        close.setTextSize(20);
        close.setTextColor(second);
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
        nickTv.setSingleLine(true);
        nameRow.addView(nickTv, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView edit = new TextView(activity);
        edit.setText("个人信息编辑");
        edit.setTextSize(13);
        edit.setTextColor(Color.WHITE);
        edit.setGravity(Gravity.CENTER);
        edit.setSingleLine(true);
        edit.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable eb = new GradientDrawable();
        eb.setColor(accent);
        eb.setCornerRadius(dp(18));
        edit.setBackground(eb);
        edit.setOnClickListener(v -> {
            collapse();
            // 进入原生「个人信息编辑」页（中文界面、可换头像）；网页版入口留在该页底部
            activity.startActivity(new Intent(activity, ProfileEditActivity.class));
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
        bioTv.setText(hasBio ? bio : "还没有个性签名，点「个人信息编辑」写一句吧");
        bioTv.setTextSize(13);
        bioTv.setTextColor(hasBio ? second : (second & 0x00FFFFFF) | 0x99000000);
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
            weatherPill.setText("◉ " + weather);
            weatherPill.setTextSize(12);
            weatherPill.setTextColor(second);
            weatherPill.setPadding(dp(12), dp(6), dp(12), dp(6));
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
        box.addView(buildWidgetPreview(gxt), prevLp);

        TextView prevHint = new TextView(activity);
        prevHint.setText("预览使用当前小部件内容（昵称 / 日记 / 天气），可在 设置 → 编辑内容 修改");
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
        if (!nick.trim().isEmpty()) filled++;
        if (!acc.trim().isEmpty()) filled++;
        if (!bio.isEmpty()) filled++;
        if (avatarBm != null) filled++;

        LinearLayout stats = new LinearLayout(activity);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.addView(statTile(String.valueOf(diaryCount), "往期日记 · 篇", accent, second, gxt),
                statLp(0, 10));
        stats.addView(statTile(filled + "/4（天气选填）", "资料完整度", accent, second, gxt),
                statLp(0, 10));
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
    private View buildWidgetPreview(boolean gxt) {
        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        String nick = sp.getString(WidgetProvider.KEY_NICKNAME, WidgetProvider.DEFAULTS[0]);
        String acc = sp.getString(WidgetProvider.KEY_ACCOUNT, WidgetProvider.DEFAULTS[1]);
        String weather = sp.getString(WidgetProvider.KEY_WEATHER, WidgetProvider.DEFAULTS[3]);
        String content = sp.getString(WidgetProvider.KEY_CONTENT, WidgetProvider.DEFAULTS[2]);

        int wPrimary = gxt ? 0xFFE7E9EA : 0xFF1A1A1A;
        int wSecond = gxt ? 0xFF8B98A5 : 0xFF6B7280;
        int wAccent = gxt ? 0xFF1D9BF0 : 0xFF1976D2;

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(12));
        GradientDrawable bg = gxt
                ? new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF1E2C3A, 0xFF16222E})
                : new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFFFFFFF, 0xFFF2F7FF});
        bg.setCornerRadius(dp(16));
        bg.setStroke(Math.max(1, dp(1)), gxt ? 0xFF2F3B48 : 0xFFE1EAF5);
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

        // 标题行：昵称 · 日记
        TextView title = new TextView(activity);
        title.setText(nick + " · 日记");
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
        body.setTextColor(gxt ? 0xFFE8EAED : 0xFF202124);
        body.setLineSpacing(dp(2), 1f);
        body.setMaxLines(2);
        body.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = dp(6);
        card.addView(body, bLp);

        // 底部操作条（仅示意，与桌面小部件一致）
        TextView actions = new TextView(activity);
        actions.setText("♡ 喜欢      ▣ 存为图片      ···");
        actions.setTextSize(11);
        actions.setTextColor(wSecond);
        actions.setSingleLine(true);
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
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(14));
        g.setColor(gxt ? 0xFF1C2A38 : 0xFFF0F6FE);
        g.setStroke(Math.max(1, dp(1)), gxt ? 0xFF2C3B4B : 0xFFDCE9FA);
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

    // ============ 动画 ============
    private void animate(final boolean expanding) {
        animating = true;
        final int rootW = root.getWidth();
        final int rootH = root.getHeight();
        final int[] end = new int[]{0, 0, rootW, rootH};
        final int[] from = expanding ? startRect : end;
        final int[] to = expanding ? end : startRect;

        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(DUR);
        va.setInterpolator(new DecelerateInterpolator()); // ease-out
        va.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            int l = lerp(from[0], to[0], t);
            int tp = lerp(from[1], to[1], t);
            int w = lerp(from[2], to[2], t);
            int h = lerp(from[3], to[3], t);
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) expandCard.getLayoutParams();
            lp.leftMargin = l; lp.topMargin = tp; lp.width = w; lp.height = h;
            expandCard.setLayoutParams(lp);
            float radius = lerp(radiusCollapsed, radiusExpanded, expanding ? t : 1f - t);
            expandBg.setCornerRadius(radius);
            scrim.setAlpha((expanding ? t : 1f - t) * 0.55f);

            float sumA = expanding ? 1f - clamp(t / 0.4f) : clamp((t - 0.6f) / 0.4f);
            summaryView.setAlpha(sumA);

            float dA = expanding ? clamp((t - 0.5f) / 0.5f) : 1f - clamp(t / 0.4f);
            detailView.setAlpha(dA);
            detailView.setTranslationY((1f - dA) * dp(18));
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                animating = false;
                if (expanding) {
                    expanded = true;
                    summaryView.setVisibility(View.GONE);
                } else {
                    expanded = false;
                    root.removeView(scrim);
                    root.removeView(expandCard);
                    scrim = null;
                    expandCard = null;
                    summaryView = null;
                    detailView = null;
                    card.setVisibility(View.VISIBLE);
                }
            }
        });
        if (expanding) card.setVisibility(View.INVISIBLE);
        va.start();
    }

    /** 外部（返回键）调用收起 */
    public boolean collapse() {
        if (!expanded || animating) return expanded;
        animate(false);
        return true;
    }

    private static int lerp(int a, int b, float t) {
        return (int) (a + (b - a) * t);
    }

    private static float clamp(float v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }
}
