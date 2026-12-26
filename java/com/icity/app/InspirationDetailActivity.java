package com.icity.app;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.List;

/** 灵感详情页（v1.19）：复用日记详情的视觉风格，展示本地文字与图片/视频。 */
public class InspirationDetailActivity extends NavActivity {

    public static final String EXTRA_ID = "inspiration_id";
    private boolean m3;
    private TextView mediaView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_diary_detail);
        installPopBack();
        m3 = Glass.isM3(this);
        Glass.tintAccentTree(this, findViewById(android.R.id.content));
        findViewById(R.id.detail_root).setBackground(Glass.page(this));
        findViewById(R.id.btn_detail_back).setOnClickListener(v -> NavTransitions.pop(this));
        TextView backList = findViewById(R.id.btn_back_list);
        backList.setOnClickListener(v -> NavTransitions.pop(this));
        backList.setBackground(Glass.ghostButton(this));
        TextView openPost = findViewById(R.id.btn_open_post);
        openPost.setBackground(Glass.button(this));
        M3.tap(backList);
        M3.tap(openPost);

        final Inspiration d = InspirationStore.find(this, getIntent().getStringExtra(EXTRA_ID));
        if (d == null) {
            Toast.makeText(this, "灵感不存在或已删除", Toast.LENGTH_SHORT).show();
            NavTransitions.pop(this);
            return;
        }

        TextView titleView = findViewById(R.id.detail_title);
        TextView accountView = findViewById(R.id.detail_account);
        TextView handleView = findViewById(R.id.detail_handle);
        TextView timeView = findViewById(R.id.detail_time);
        TextView dateView = findViewById(R.id.detail_date);
        TextView contentView = findViewById(R.id.detail_content);
        mediaView = findViewById(R.id.detail_media);
        titleView.setText("灵感详情");
        M3.type(this, titleView, M3.HEADLINE_SMALL);

        String account = LoginState.isLoggedIn(this)
                ? getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE)
                .getString(WidgetProvider.KEY_NICKNAME, "") : "";
        account = account == null ? "" : account.trim();
        if (account.isEmpty() || "未登录".equals(account)) account = "我";
        accountView.setText(account);
        accountView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        accountView.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        timeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        dateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        M3.type(this, contentView, M3.BODY_LARGE);
        handleView.setText("灵感 · 仅保存在本机");
        handleView.setVisibility(View.VISIBLE);
        if (!d.timeLabel().isEmpty()) {
            timeView.setText(d.timeLabel());
            timeView.setVisibility(View.VISIBLE);
        } else {
            timeView.setVisibility(View.GONE);
        }
        if (!d.dateLabel().isEmpty()) {
            dateView.setText(d.dateLabel());
            dateView.setVisibility(View.VISIBLE);
        } else {
            dateView.setVisibility(View.GONE);
        }
        // v0.46：标题（可选）按日记样式显示为链接蓝加粗，再空行接正文
        String inspTitle = d.displayTitle();
        String inspBody = d.displayContent();
        if (!inspTitle.isEmpty()) {
            android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
            int ts = sb.length();
            sb.append(inspTitle);
            sb.setSpan(new android.text.style.ForegroundColorSpan(0xFF4F7AC4), ts, sb.length(),
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), ts, sb.length(),
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new android.text.style.RelativeSizeSpan(1.12f), ts, sb.length(),
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (!inspBody.isEmpty()) sb.append("\n\n").append(inspBody);
            contentView.setText(sb);
        } else {
            contentView.setText(inspBody);
        }
        View divider = findViewById(R.id.detail_divider);
        if (d.isPureMedia() && inspTitle.isEmpty()) {
            contentView.setVisibility(View.GONE);
            if (divider != null) divider.setVisibility(View.GONE);
        } else {
            contentView.setVisibility(View.VISIBLE);
            if (divider != null) divider.setVisibility(View.VISIBLE);
        }
        renderMedia(d);

        TextView sendDiary = findViewById(R.id.btn_send_diary);
        sendDiary.setVisibility(View.VISIBLE);
        sendDiary.setText("发送至日记");
        sendDiary.setBackground(Glass.button(this));
        M3.tap(sendDiary);
        sendDiary.setOnClickListener(v -> {
            Intent i = new Intent(this, MainActivity.class);
            i.putExtra("send_inspiration_id", d.id);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
            finish();
        });

        if (d.isVideo()) {
            openPost.setText("播放视频");
            openPost.setVisibility(View.VISIBLE);
            openPost.setBackground(Glass.ghostButton(this));
            openPost.setOnClickListener(v -> playVideo(d.videoPath));
        } else {
            openPost.setVisibility(View.GONE);
        }
    }

    private void renderMedia(final Inspiration d) {
        final LinearLayout box = findViewById(R.id.detail_images);
        if (d.isVideo()) {
            box.setVisibility(View.GONE);
            mediaView.setVisibility(View.GONE);
            return;
        }
        final List<String> paths = d.images;
        if (paths == null || paths.isEmpty()) {
            box.setVisibility(View.GONE);
            mediaView.setVisibility(View.GONE);
            return;
        }
        box.setVisibility(View.VISIBLE);
        mediaView.setVisibility(View.GONE);
        final int cols = paths.size() == 1 ? 1 : (paths.size() <= 4 ? 2 : 3);
        box.post(() -> {
            int w = box.getWidth();
            if (w <= 0) w = getResources().getDisplayMetrics().widthPixels - Glass.dp(this, 72);
            buildGrid(box, paths, cols, w);
        });
    }

    private void buildGrid(LinearLayout box, final List<String> paths, int cols, int availW) {
        box.removeAllViews();
        final int gap = Glass.dp(this, 4);
        final int cellW = cols == 1 ? availW : (availW - gap * (cols - 1)) / cols;
        final int radius = Glass.dp(this, cols == 1 ? (m3 ? 20 : 16) : (m3 ? 12 : 10));
        final int cellH = cols == 1 ? Math.min(Math.round(cellW * 0.72f), Glass.dp(this, 340)) : cellW;
        LinearLayout row = null;
        for (int i = 0; i < paths.size(); i++) {
            if (i % cols == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rlp.topMargin = gap;
                box.addView(row, rlp);
            }
            final ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            GradientDrawable ph = new GradientDrawable();
            ph.setCornerRadius(radius);
            ph.setColor(Glass.attr(this, R.attr.icitySurfaceContainerHighest, 0xFFE7E8EE));
            iv.setBackground(ph);
            iv.setClipToOutline(true);
            iv.setOutlineProvider(ViewOutlineProviderCompat.roundRect(radius));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cellW, cellH);
            if (i % cols > 0) lp.leftMargin = gap;
            row.addView(iv, lp);
            final String p = paths.get(i);
            ImageLoader.load(this, iv, p, cellW, cellH, null);
            iv.setOnClickListener(v -> showImageViewer(p));
        }
    }

    private void showImageViewer(String path) {
        Bitmap bm = ImageLoader.cached(path);
        if (bm == null) {
            File f = new File(path);
            if (f.exists()) bm = android.graphics.BitmapFactory.decodeFile(path);
        }
        if (bm == null) return;
        Dialog dlg = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout box = new FrameLayout(this);
        box.setBackgroundColor(0xFF000000);
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(bm);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        box.addView(iv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        box.setOnClickListener(v -> dlg.dismiss());
        dlg.setContentView(box);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0xFF000000));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
        dlg.show();
    }

    private void playVideo(String path) {
        try {
            File f = new File(path);
            if (!f.exists()) {
                Toast.makeText(this, "视频文件不存在", Toast.LENGTH_SHORT).show();
                return;
            }
            Uri uri = UpdateFileProvider.mediaUri(f);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "video/*");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "没有可播放视频的应用", Toast.LENGTH_SHORT).show();
        }
    }

    /** 轻量圆角 OutlineProvider（不引入 AndroidX）。 */
    static final class ViewOutlineProviderCompat {
        static android.view.ViewOutlineProvider roundRect(final int radius) {
            return new android.view.ViewOutlineProvider() {
                @Override
                public void getOutline(View view, android.graphics.Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
                }
            };
        }
    }
}