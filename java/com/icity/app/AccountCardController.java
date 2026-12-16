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
import android.widget.TextView;

import java.io.File;

/**
 * 账号信息卡片 + Container Transform（容器变换）展开/收起动画。
 * 纯原生实现：通过改变容器 layout bounds（文字不拉伸）+ 动态圆角 + 遮罩 + 内容错峰淡入。
 * 卡片收起态固定在设置页顶部的 slot 中；展开层覆盖整个 Activity。
 * 展开后显示个人信息名称，旁边保留「个人信息编辑」按钮，点按钮才跳转到 icity.ly 资料编辑页。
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
    private LinearLayout detailView;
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

    private LinearLayout buildDetail(boolean gxt) {
        int primary = gxt ? 0xFFE7E9EA : 0xFF1A1A1A;
        int second = gxt ? 0xFF8B98A5 : 0xFF6B7280;
        int accent = gxt ? 0xFF1D9BF0 : 0xFF1976D2;
        int dividerColor = gxt ? 0xFF2F3B48 : 0xFFECECEC;

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(28), dp(24), dp(24));

        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView close = new TextView(activity);
        close.setText("✕");
        close.setTextSize(20);
        close.setTextColor(second);
        close.setPadding(dp(10), dp(4), dp(10), dp(4));
        LinearLayout.LayoutParams closeLP = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        closeLP.gravity = Gravity.END;
        close.setLayoutParams(closeLP);
        close.setOnClickListener(v -> collapse());
        top.addView(close);
        box.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ImageView avatar = new ImageView(activity);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Bitmap bm = loadAvatar();
        if (bm != null) avatar.setImageBitmap(bm);
        else avatar.setImageResource(R.mipmap.ic_launcher);
        GradientDrawable ab = new GradientDrawable();
        ab.setShape(GradientDrawable.OVAL);
        ab.setColor(accent);
        avatar.setBackground(ab);
        avatar.setClipToOutline(true);
        box.addView(avatar, new LinearLayout.LayoutParams(dp(80), dp(80)));

        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        String nick = sp.getString(WidgetProvider.KEY_NICKNAME, WidgetProvider.DEFAULTS[0]);
        String acc = sp.getString(WidgetProvider.KEY_ACCOUNT, WidgetProvider.DEFAULTS[1]);
        String weather = sp.getString(WidgetProvider.KEY_WEATHER, WidgetProvider.DEFAULTS[3]);
        String content = sp.getString(WidgetProvider.KEY_CONTENT, WidgetProvider.DEFAULTS[2]);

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
            Intent i = new Intent(activity, MainActivity.class);
            i.putExtra("open_profile_edit", true);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            activity.startActivity(i);
        });
        LinearLayout.LayoutParams editLP = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        editLP.leftMargin = dp(10);
        nameRow.addView(edit, editLP);

        LinearLayout.LayoutParams nameRowLP = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nameRowLP.topMargin = dp(16);
        box.addView(nameRow, nameRowLP);

        TextView accTv = new TextView(activity);
        accTv.setText(acc);
        accTv.setTextSize(14); accTv.setTextColor(accent);
        accTv.setPadding(0, dp(4), 0, 0);
        box.addView(accTv);

        View div = new View(activity);
        div.setBackgroundColor(dividerColor);
        box.addView(div, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        ((LinearLayout.LayoutParams) div.getLayoutParams()).topMargin = dp(18);
        ((LinearLayout.LayoutParams) div.getLayoutParams()).bottomMargin = dp(14);

        addInfoRow(box, "账号", acc, primary, second);
        addInfoRow(box, "地点天气", weather, primary, second);
        String brief = content.replace("\u3010IMG\u3011", "［图片］").replace("\n", " ");
        if (brief.length() > 40) brief = brief.substring(0, 40) + "…";
        addInfoRow(box, "最近日记", brief, primary, second);
        addInfoRow(box, "数据来源", "icity.ly 已登录账号", primary, second);

        return box;
    }

    private void addInfoRow(LinearLayout box, String label, String value, int primary, int second) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView l = new TextView(activity);
        l.setText(label + "：");
        l.setTextSize(13); l.setTextColor(second);
        l.setMinWidth(dp(70));
        row.addView(l);
        TextView v = new TextView(activity);
        v.setText(value);
        v.setTextSize(13); v.setTextColor(primary);
        v.setSingleLine(true);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(v);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        box.addView(row, lp);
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
