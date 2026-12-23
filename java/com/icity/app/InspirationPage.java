package com.icity.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * 灵感标签页（v1.19）：本机保存的未发布日记草稿，展示样式与「日记」页一致，本质是预编辑的日记；
 * 每张卡片右侧提供快捷「编辑 / 发送 / 删除」图标按钮，点卡片进入详情页。
 */
final class InspirationPage {

    interface Host {
        void edit(Inspiration item);

        /** 把灵感当作预编辑好的日记直接发送到 icity.ly 日记。 */
        void sendToDiary(Inspiration item);
    }

    private final Activity activity;
    private final Host host;
    private final android.widget.FrameLayout pageRoot;
    private View content;
    private ScrollView scroll;
    private LinearLayout listBox;
    private TextView statusView;
    private int bottomInset = 0;
    private final List<Inspiration> all = new ArrayList<Inspiration>();

    InspirationPage(Activity activity, Host host) {
        this.activity = activity;
        this.host = host;
        this.pageRoot = new android.widget.FrameLayout(activity);
        inflateContent();
        refresh();
    }

    View view() {
        return pageRoot;
    }

    private void inflateContent() {
        View old = content;
        content = LayoutInflater.from(activity).inflate(R.layout.activity_inspiration, pageRoot, false);
        if (old == null) {
            pageRoot.addView(content, new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            int idx = pageRoot.indexOfChild(old);
            pageRoot.removeView(old);
            pageRoot.addView(content, idx, new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        pageRoot.setBackground(Glass.page(activity));
        Glass.tintAccentTree(activity, content);
        scroll = content.findViewById(R.id.inspiration_scroll);
        listBox = content.findViewById(R.id.inspiration_list);
        statusView = content.findViewById(R.id.inspiration_status);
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

    void refresh() {
        all.clear();
        all.addAll(InspirationStore.load(activity));
        Inspiration.sortNewestFirst(all);
        if (statusView != null) {
            statusView.setText(all.isEmpty()
                    ? "还没有灵感，点中间 + 保存一个吧"
                    : all.size() + " 条灵感 · 仅保存在本机，不会自动发布");
        }
        renderList();
    }

    int getScrollY() {
        return scroll == null ? 0 : scroll.getScrollY();
    }

    void restoreScroll(int y) {
        if (scroll != null) scroll.post(() -> scroll.scrollTo(0, y));
    }

    void rebuildForTheme() {
        int y = getScrollY();
        inflateContent();
        refresh();
        restoreScroll(y);
    }

    private void renderList() {
        if (listBox == null) return;
        listBox.removeAllViews();
        if (all.isEmpty()) {
            listBox.addView(buildEmptyState());
            return;
        }
        for (Inspiration d : all) listBox.addView(buildItem(d));
    }

    private View buildEmptyState() {
        GlassCard card = new GlassCard(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = Glass.dp(activity, 20);
        card.setPadding(pad, pad, pad, pad);
        TextView msg = new TextView(activity);
        msg.setText("把还没打算发出去的日记先存在这里，随时回来编辑、删除或发送至日记。");
        msg.setTextSize(14);
        msg.setTextColor(Glass.textSecondary(activity));
        msg.setLineSpacing(Glass.dp(activity, 2), 1f);
        M3.type(activity, msg, M3.BODY_MEDIUM);
        card.addView(msg, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = Glass.dp(activity, 12);
        card.setLayoutParams(clp);
        return card;
    }

    /** 单条灵感：左侧与日记同款的玻璃卡片 + 右侧统一胶囊图标栏（编辑 / 发送 / 删除）。 */
    private View buildItem(final Inspiration d) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = Glass.dp(activity, 12);
        row.setLayoutParams(rowLp);

        final GlassCard card = new GlassCard(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        int hPad = Glass.dp(activity, 16);
        int vPad = Glass.dp(activity, 14);
        card.setPadding(hPad, vPad, hPad, vPad);
        card.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), Glass.card(activity), null));
        card.setClickable(true);
        row.addView(card, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // 右侧统一胶囊操作栏（编辑 / 发送 / 删除）：浅色容器 + 三枚线性图标，不再是三个笨重文字块
        LinearLayout rail = new LinearLayout(activity);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        int railW = Glass.dp(activity, 42);
        int railColor = Glass.attr(activity, R.attr.icitySurfaceContainer,
                Glass.isM3(activity) ? 0xFFEDEDF4 : 0xFFF1F5FB);
        GradientDrawable railBg = new GradientDrawable();
        railBg.setColor(railColor);
        railBg.setCornerRadius(railW / 2f);
        rail.setBackground(railBg);
        rail.setPadding(0, Glass.dp(activity, 3), 0, Glass.dp(activity, 3));
        int accent = Glass.accent(activity);
        boolean dark = WidgetProvider.THEME_GXT.equals(ThemeManager.themeOf(activity));
        ImageView edit = quickButton("编辑", accent, false);
        edit.setContentDescription("编辑灵感");
        edit.setOnClickListener(v -> {
            if (host != null) host.edit(d);
        });
        ImageView send = quickButton("发送", accent, false);
        send.setContentDescription("发送至日记");
        send.setOnClickListener(v -> {
            if (host != null) host.sendToDiary(d);
        });
        ImageView del = quickButton("删除", dark ? 0xFFFF8A80 : 0xFFB3261E, true);
        del.setContentDescription("删除灵感");
        del.setOnClickListener(v -> confirmDelete(d));
        int btnH = Glass.dp(activity, 36);
        rail.addView(edit, new LinearLayout.LayoutParams(railW, btnH));
        rail.addView(railDivider());
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(railW, btnH);
        rail.addView(send, slp);
        rail.addView(railDivider());
        LinearLayout.LayoutParams rdlp = new LinearLayout.LayoutParams(railW, btnH);
        rail.addView(del, rdlp);
        LinearLayout.LayoutParams railLp = new LinearLayout.LayoutParams(
                railW, ViewGroup.LayoutParams.WRAP_CONTENT);
        railLp.leftMargin = Glass.dp(activity, 8);
        row.addView(rail, railLp);

        int primary = Glass.textPrimary(activity);
        int hint = Glass.textHint(activity);

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Activity.MODE_PRIVATE);
        String account = sp.getString(WidgetProvider.KEY_NICKNAME, WidgetProvider.DEFAULTS[0]);
        account = account == null ? "我" : account.replace("\n", " ").trim();
        if (account.isEmpty()) account = "我";

        TextView name = new TextView(activity);
        name.setText(account);
        name.setTextSize(15);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextColor(primary);
        M3.type(activity, name, M3.TITLE_MEDIUM);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tag = new TextView(activity);
        tag.setText("灵感");
        tag.setTextSize(11);
        tag.setTextColor(accent);
        tag.setPadding(Glass.dp(activity, 8), Glass.dp(activity, 2), Glass.dp(activity, 8), Glass.dp(activity, 2));
        GradientDrawable tg = new GradientDrawable();
        tg.setCornerRadius(Glass.dp(activity, 999));
        tg.setColor((accent & 0x00FFFFFF) | 0x24000000);
        tag.setBackground(tg);
        LinearLayout.LayoutParams tgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tgLp.leftMargin = Glass.dp(activity, 6);
        header.addView(tag, tgLp);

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
                timeCol.addView(time);
            }
            if (!dateLabel.isEmpty()) {
                TextView date = new TextView(activity);
                date.setText(dateLabel);
                date.setTextSize(10);
                date.setTextColor(hint);
                M3.type(activity, date, M3.LABEL_SMALL);
                date.setGravity(Gravity.END);
                LinearLayout.LayoutParams dlp2 = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (!timeLabel.isEmpty()) dlp2.topMargin = Glass.dp(activity, 2);
                timeCol.addView(date, dlp2);
            }
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.leftMargin = Glass.dp(activity, 8);
            header.addView(timeCol, tlp);
        }
        card.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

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

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        String mediaSummary = d.mediaSummary();
        if (!mediaSummary.isEmpty()) {
            TextView chip = new TextView(activity);
            chip.setText(mediaSummary);
            chip.setTextSize(11);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setTextColor(accent);
            M3.type(activity, chip, M3.LABEL_SMALL);
            chip.setPadding(Glass.dp(activity, 10), Glass.dp(activity, 3),
                    Glass.dp(activity, 10), Glass.dp(activity, 3));
            GradientDrawable cg = new GradientDrawable();
            cg.setCornerRadius(Glass.dp(activity, Glass.isM3(activity) ? 8 : 11));
            cg.setColor((accent & 0x00FFFFFF) | 0x24000000);
            chip.setBackground(cg);
            footer.addView(chip);
        }
        TextView more = new TextView(activity);
        more.setText("查看全文 ›");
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
            Intent i = new Intent(activity, InspirationDetailActivity.class);
            i.putExtra(InspirationDetailActivity.EXTRA_ID, d.id);
            NavTransitions.push(activity, i);
        });
        return row;
    }

    private View railDivider() {
        View sep = new View(activity);
        sep.setBackgroundColor(Glass.attr(activity, R.attr.icityDivider, 0xFFE1E2E9));
        int w = Glass.dp(activity, 18);
        int h = Math.max(1, Glass.dp(activity, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.topMargin = Glass.dp(activity, 2);
        lp.bottomMargin = Glass.dp(activity, 2);
        sep.setLayoutParams(lp);
        return sep;
    }

    /** 统一胶囊栏里的图标按钮：只显示 18dp 线性图标，文字仅作无障碍描述。 */
    private ImageView quickButton(String text, int color, boolean danger) {
        ImageView b = new ImageView(activity);
        int icon = "删除".equals(text) ? R.drawable.ic_insp_delete
                : ("发送".equals(text) ? R.drawable.ic_insp_send : R.drawable.ic_insp_edit);
        b.setImageResource(icon);
        b.setColorFilter(color);
        b.setContentDescription(text);
        b.setScaleType(ImageView.ScaleType.CENTER);
        b.setPadding(Glass.dp(activity, 8), Glass.dp(activity, 6),
                Glass.dp(activity, 8), Glass.dp(activity, 6));
        b.setClickable(true);
        b.setFocusable(true);
        TypedValue tv = new TypedValue();
        if (activity.getTheme().resolveAttribute(
                android.R.attr.selectableItemBackgroundBorderless, tv, true)) {
            b.setBackgroundResource(tv.resourceId);
        }
        M3.tap(b);
        return b;
    }

    private void confirmDelete(final Inspiration d) {
        new AlertDialog.Builder(activity)
                .setTitle("删除这条灵感？")
                .setMessage("删除后无法恢复（仅删除本机保存的灵感，不影响已发布的日记）。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (dialog, which) -> {
                    InspirationStore.delete(activity, d.id);
                    refresh();
                    Toast.makeText(activity, "已删除灵感", Toast.LENGTH_SHORT).show();
                })
                .show();
    }
}