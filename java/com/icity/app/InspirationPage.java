package com.icity.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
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

    /** 单条灵感：卡片尺寸与日记卡片一致，右缘内侧悬浮毛玻璃左箭头（最高图层），点击向左弹出卡片菜单。 */
    private View buildItem(final Inspiration d) {
        FrameLayout holder = new FrameLayout(activity);
        holder.setClipChildren(false);
        holder.setClipToPadding(false);
        LinearLayout.LayoutParams holderLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        holderLp.bottomMargin = Glass.dp(activity, 12);
        holder.setLayoutParams(holderLp);

        final GlassCard card = new GlassCard(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        int hPad = Glass.dp(activity, 16);
        int vPad = Glass.dp(activity, 14);
        card.setPadding(hPad, vPad, Glass.dp(activity, 46), vPad);
        card.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), Glass.card(activity), null));
        card.setClickable(true);
        holder.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final boolean dark = Glass.isGxt(activity);
        int accent = Glass.accent(activity);
        final ImageView arrow = new ImageView(activity);
        arrow.setImageResource(R.drawable.ic_insp_arrow_left);
        arrow.setColorFilter(accent);
        arrow.setContentDescription("灵感操作");
        arrow.setScaleType(ImageView.ScaleType.CENTER);
        arrow.setPadding(Glass.dp(activity, 10), Glass.dp(activity, 10),
                Glass.dp(activity, 10), Glass.dp(activity, 10));
        // 毛玻璃 trigger：半透明白/浅灰渐变 + 极细半透明描边 + 柔和投影，完全嵌入卡片右缘内侧
        GradientDrawable glassBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                dark ? new int[]{0xE6304152, 0xCC1F2C3A} : new int[]{0xE8FFFFFF, 0xCCF1F5FA});
        glassBg.setShape(GradientDrawable.OVAL);
        glassBg.setStroke(Math.max(1, Glass.dp(activity, 1)), dark ? 0x55FFFFFF : 0x66FFFFFF);
        arrow.setBackground(new RippleDrawable(
                ColorStateList.valueOf(dark ? 0x33FFFFFF : 0x22000000), glassBg, null));
        arrow.setElevation(Glass.dp(activity, 8));
        arrow.setTranslationZ(Glass.dp(activity, 8));
        arrow.setClickable(true);
        arrow.setFocusable(true);
        final int nudge = Glass.dp(activity, 2);
        arrow.setOnHoverListener((v, ev) -> {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_HOVER_ENTER) {
                v.animate().cancel();
                v.animate().scaleX(0.94f).scaleY(0.94f).alpha(0.84f)
                        .translationX(-nudge).setDuration(120).start();
            } else if (action == MotionEvent.ACTION_HOVER_EXIT) {
                v.animate().cancel();
                v.animate().scaleX(1f).scaleY(1f).alpha(1f)
                        .translationX(0f).setDuration(160).start();
            }
            return false;
        });
        arrow.setOnTouchListener((v, ev) -> {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.animate().cancel();
                v.animate().scaleX(0.90f).scaleY(0.90f).alpha(0.82f)
                        .translationX(-nudge).setDuration(110).start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.animate().cancel();
                v.animate().scaleX(1f).scaleY(1f).alpha(1f)
                        .translationX(0f).setDuration(160).start();
            }
            return false;
        });
        int arrowSize = Glass.dp(activity, 36);
        FrameLayout.LayoutParams arrowLp = new FrameLayout.LayoutParams(
                arrowSize, arrowSize, Gravity.END | Gravity.CENTER_VERTICAL);
        arrowLp.rightMargin = Glass.dp(activity, 4);
        arrow.setOnClickListener(v -> showInspirationMenu(v, d));
        holder.addView(arrow, arrowLp);
        arrow.bringToFront();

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
        return holder;
    }

    /** 点击卡片右缘毛玻璃箭头：在箭头左侧平滑弹出卡片式菜单（编辑 / 发送 / 删除）。 */
    private void showInspirationMenu(final View anchor, final Inspiration d) {
        final boolean dark = Glass.isGxt(activity);
        int textColor = Glass.textPrimary(activity);
        int deleteColor = dark ? 0xFFFF8A80 : 0xFFD93025;
        final LinearLayout menu = new LinearLayout(activity);
        menu.setOrientation(LinearLayout.VERTICAL);
        int pad = Glass.dp(activity, 6);
        menu.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Glass.dp(activity, 12));
        bg.setColor(dark ? 0xF222303F : 0xF7FFFFFF);
        bg.setStroke(Math.max(1, Glass.dp(activity, 1)), dark ? 0x33FFFFFF : 0x26000000);
        menu.setBackground(bg);
        menu.setElevation(Glass.dp(activity, 12));
        int menuW = Glass.dp(activity, 164);
        addMenuRow(menu, "编辑", textColor);
        addMenuRow(menu, "发送", textColor);
        addMenuRow(menu, "删除", deleteColor);

        final PopupWindow popup = new PopupWindow(menu, menuW,
                ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        popup.setElevation(Glass.dp(activity, 12));
        popup.setAnimationStyle(R.style.InspirationPopupAnim);
        menu.measure(View.MeasureSpec.makeMeasureSpec(menuW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int mh = menu.getMeasuredHeight();
        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        int[] loc = new int[2];
        anchor.getLocationOnScreen(loc);
        int gap = Glass.dp(activity, 8);
        int x = loc[0] - menuW - gap;
        if (x < Glass.dp(activity, 10)) x = Glass.dp(activity, 10);
        int y = loc[1] + (anchor.getHeight() - mh) / 2;
        int minY = Glass.dp(activity, 48);
        int maxY = dm.heightPixels - mh - Glass.dp(activity, 48);
        if (maxY < minY) maxY = minY;
        if (y < minY) y = minY;
        if (y > maxY) y = maxY;
        for (int i = 0; i < menu.getChildCount(); i++) {
            View row = menu.getChildAt(i);
            row.setTag(i + 1);
            row.setOnClickListener(v -> {
                popup.dismiss();
                int action = (Integer) v.getTag();
                if (action == 1) {
                    if (host != null) host.edit(d);
                } else if (action == 2) {
                    if (host != null) host.sendToDiary(d);
                } else {
                    confirmDelete(d);
                }
            });
        }
        popup.showAtLocation(anchor, Gravity.TOP | Gravity.START, Math.max(0, x), Math.max(0, y));
    }

    private void addMenuRow(LinearLayout menu, String label, int color) {
        TextView row = new TextView(activity);
        row.setText(label);
        row.setTextSize(15);
        row.setTextColor(color);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setIncludeFontPadding(false);
        row.setPadding(Glass.dp(activity, 16), 0, Glass.dp(activity, 16), 0);
        row.setClickable(true);
        row.setFocusable(true);
        boolean dark = Glass.isGxt(activity);
        GradientDrawable normal = new GradientDrawable();
        normal.setCornerRadius(Glass.dp(activity, 8));
        normal.setColor(Color.TRANSPARENT);
        GradientDrawable hovered = new GradientDrawable();
        hovered.setCornerRadius(Glass.dp(activity, 8));
        hovered.setColor(dark ? 0x22FFFFFF : 0x12000000);
        GradientDrawable pressed = new GradientDrawable();
        pressed.setCornerRadius(Glass.dp(activity, 8));
        pressed.setColor(dark ? 0x33FFFFFF : 0x1F000000);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, pressed);
        states.addState(new int[]{android.R.attr.state_hovered}, hovered);
        states.addState(new int[]{android.R.attr.state_activated}, hovered);
        states.addState(new int[]{}, normal);
        row.setBackground(states);
        row.setOnHoverListener((v, ev) -> {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_HOVER_ENTER) v.setActivated(true);
            else if (action == MotionEvent.ACTION_HOVER_EXIT) v.setActivated(false);
            return false;
        });
        menu.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Glass.dp(activity, 44)));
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