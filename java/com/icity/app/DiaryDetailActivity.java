package com.icity.app;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * 日记次级页（v1.13 重做图文详情）：把单篇日记像朋友圈单独点开一样完整展示——
 * 账号名称 / 时间 / 全文 / 图片网格（1 张单列、2 张两列、3 张起三列并排，网格缩至 80% 宽居中、12dp 圆角、
 * 单图最高 400dp、顶部对齐裁切、多图居中裁切、缓存加载、点图全屏查看）/ 视频标签；不显示头像。可「查看原帖」回到首页 WebView。
 * M3 主题下：字阶（headlineSmall / titleLarge / bodyLarge / labelMedium）、大圆角图片，
 * 图片加载完成时弹性放大淡入（M3 Expressive，加载完成反馈，减弱动态下关闭）。
 */
public class DiaryDetailActivity extends NavActivity {

    public static final String EXTRA_KEY = "diary_key";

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

        final Diary diary = DiaryStore.find(this, getIntent().getStringExtra(EXTRA_KEY));
        if (diary == null) {
            Toast.makeText(this, "日记不存在或已失效", Toast.LENGTH_SHORT).show();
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

        String account = !diary.account.isEmpty() ? diary.account
                : getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE)
                .getString(WidgetProvider.KEY_NICKNAME, WidgetProvider.DEFAULTS[0]);
        accountView.setText(account);
        M3.type(this, titleView, M3.HEADLINE_SMALL);
        // v1.15 顶部账号区：账号名统一 18sp 加粗（去掉 M3 下 22sp 偏大覆盖），时间/日期收敛为 12sp / 11sp
        accountView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        accountView.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        timeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        dateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        M3.type(this, contentView, M3.BODY_LARGE);
        if (!diary.handle.isEmpty() && !diary.handle.equalsIgnoreCase("@" + account)) {
            handleView.setText(diary.handle);
            handleView.setVisibility(View.VISIBLE);
        } else {
            handleView.setVisibility(View.GONE);
        }
        String timeLabel = diary.timeLabel();
        if (!timeLabel.isEmpty()) {
            timeView.setText(timeLabel);
            timeView.setVisibility(View.VISIBLE);
        } else {
            timeView.setVisibility(View.GONE);
        }
        String dateLabel = diary.dateLabel();
        if (!dateLabel.isEmpty()) {
            dateView.setText(dateLabel);
            dateView.setVisibility(View.VISIBLE);
        } else {
            dateView.setVisibility(View.GONE);
        }
        contentView.setText(diary.displayContent());
        // v1.15：纯图片/视频日记不再显示「［图片］/［视频］」占位正文与分隔线，直接把媒体网格放到账号区下面
        boolean pureMedia = diary.isPureMedia();
        View divider = findViewById(R.id.detail_divider);
        if (pureMedia) {
            contentView.setVisibility(View.GONE);
            if (divider != null) divider.setVisibility(View.GONE);
        } else {
            contentView.setVisibility(View.VISIBLE);
            if (divider != null) divider.setVisibility(View.VISIBLE);
        }
        renderImages(diary);

        if (TextUtils.isEmpty(diary.url)) {
            openPost.setVisibility(View.GONE);
        } else {
            openPost.setVisibility(View.VISIBLE);
            openPost.setOnClickListener(v -> {
                Intent i = new Intent(this, MainActivity.class);
                i.putExtra("open_url", diary.url);
                NavTransitions.backToRoot(this, i);
            });
        }
    }

    /** 媒体标签 + 图片网格（旧缓存只有 media 标签时给出重新同步提示）。 */
    private void renderImages(final Diary diary) {
        final LinearLayout box = findViewById(R.id.detail_images);
        final List<String> urls = diary.images;
        if (urls == null || urls.isEmpty()) {
            box.setVisibility(View.GONE);
            if (diary.hasMedia()) {
                showMediaChip(diary.mediaLabel());
                if ("image".equals(diary.media)) {
                    mediaView.setText("图片 · 旧缓存未含图，回日记页点「同步」重新抓取后可在详情查看");
                }
            } else {
                mediaView.setVisibility(View.GONE);
            }
            return;
        }
        box.setVisibility(View.VISIBLE);
        // v1.15：图片网格直接展示，不再在图片上方加「图片 / 图片 · N 张」小标签；仅视频保留视频标签
        if ("video".equals(diary.media)) showMediaChip(diary.mediaSummary());
        else mediaView.setVisibility(View.GONE);
        final int cols = urls.size() == 1 ? 1 : (urls.size() == 2 ? 2 : 3);
        box.post(() -> {
            int w = box.getWidth();
            if (w <= 0) w = getResources().getDisplayMetrics().widthPixels - Glass.dp(this, 72);
            buildGrid(box, urls, cols, w);
        });
    }

    private void showMediaChip(String label) {
        if (label == null || label.isEmpty()) {
            mediaView.setVisibility(View.GONE);
            return;
        }
        mediaView.setText(label);
        int accent = Glass.accent(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Glass.dp(this, m3 ? 8 : 12));
        bg.setColor((accent & 0x00FFFFFF) | (m3 ? 0x2E000000 : 0x24000000));
        mediaView.setBackground(bg);
        mediaView.setVisibility(View.VISIBLE);
    }

    /** 朋友圈式网格：1 张单列、2 张两列、3 张起三列并排；整体缩到 80% 宽居中，12dp 圆角、单图顶部对齐、多图居中裁切 + 加载完成后淡入。 */
    private void buildGrid(LinearLayout box, final List<String> urls, int cols, int availW) {
        box.removeAllViews();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        final int gap = Glass.dp(this, 8);
        final int gridW = Math.max(1, Math.round(availW * 0.80f));
        final int cellW = cols == 1 ? gridW : (gridW - gap * (cols - 1)) / cols;
        final int radius = Glass.dp(this, 12);
        final int cellH = cols == 1
                ? Math.min(Math.round(cellW * 0.80f), Glass.dp(this, 400))
                : cellW;
        final int placeholder = Glass.attr(this, R.attr.icitySurfaceContainerHighest,
                m3 ? 0xFFE1E2E9 : 0xFFE8EEF5);
        final boolean reduce = NavTransitions.isReducedMotion(this);
        int rows = (urls.size() + cols - 1) / cols;
        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (r > 0) rlp.topMargin = gap;
            for (int c = 0; c < cols; c++) {
                final int idx = r * cols + c;
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(cellW, cellH);
                if (c > 0) clp.leftMargin = gap;
                if (idx >= urls.size()) {
                    View space = new View(this);
                    space.setLayoutParams(clp);
                    row.addView(space);
                    continue;
                }
                final String url = urls.get(idx);
                final ImageView iv = new ImageView(this);
                iv.setScaleType(ImageView.ScaleType.MATRIX);
                iv.setLayoutParams(clp);
                iv.setBackground(roundedFill(placeholder, radius));
                iv.setClipToOutline(true);
                iv.setOutlineProvider(roundOutline(radius));
                iv.setContentDescription("日记图片 " + (idx + 1));
                final int fw = cellW, fh = cellH;
                ImageLoader.load(this, iv, url, fw, fh, (bm, fromCache) -> {
                    if (bm == null) return;
                    iv.setImageMatrix(cols == 1 ? topCropMatrix(bm, fw, fh) : centerCropMatrix(bm, fw, fh));
                    if (fromCache) return;
                    if (m3 && !reduce) {
                        // 加载完成：弹性放大淡入（M3 Expressive 反馈）
                        iv.setAlpha(0f);
                        iv.setScaleX(0.9f);
                        iv.setScaleY(0.9f);
                        iv.animate().alpha(1f).scaleX(1f).scaleY(1f)
                                .setDuration(300).setInterpolator(new OvershootInterpolator(1.4f)).start();
                    } else if (!reduce) {
                        iv.setAlpha(0f);
                        iv.animate().alpha(1f).setDuration(180).start();
                    }
                });
                iv.setOnClickListener(v -> {
                    Bitmap bm = ImageLoader.cached(url);
                    if (bm == null) {
                        Toast.makeText(this, "图片还在加载，请稍候", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    showImageViewer(bm);
                });
                row.addView(iv);
            }
            box.addView(row, rlp);
        }
    }

    /** 图片顶部对齐裁切：宽度铺满、水平居中，纵向从顶部开始显示，长图不会截掉开头。 */
    private static Matrix topCropMatrix(Bitmap bm, int vw, int vh) {
        Matrix m = new Matrix();
        if (bm == null || bm.getWidth() <= 0 || bm.getHeight() <= 0) return m;
        float scale = Math.max((float) vw / bm.getWidth(), (float) vh / bm.getHeight());
        float dx = (vw - bm.getWidth() * scale) / 2f;
        m.setScale(scale, scale);
        m.postTranslate(dx, 0f);
        return m;
    }

    /** 缩略图固定居中裁切：正方形缩略图按中心裁切，多图并排时观感一致。 */
    private static Matrix centerCropMatrix(Bitmap bm, int vw, int vh) {
        Matrix m = new Matrix();
        if (bm == null || bm.getWidth() <= 0 || bm.getHeight() <= 0) return m;
        float scale = Math.max((float) vw / bm.getWidth(), (float) vh / bm.getHeight());
        float dx = (vw - bm.getWidth() * scale) / 2f;
        float dy = (vh - bm.getHeight() * scale) / 2f;
        m.setScale(scale, scale);
        m.postTranslate(dx, dy);
        return m;
    }

    /** 点图全屏查看（黑底、fitCenter，点一下关闭）。 */
    private void showImageViewer(Bitmap bm) {
        final Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(0xFF000000);
        final ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setImageBitmap(bm);
        frame.addView(iv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        frame.setOnClickListener(v -> d.dismiss());
        d.setContentView(frame);
        d.show();
        if (m3 && !NavTransitions.isReducedMotion(this)) {
            iv.setAlpha(0f);
            iv.setScaleX(0.92f);
            iv.setScaleY(0.92f);
            iv.animate().alpha(1f).scaleX(1f).scaleY(1f)
                    .setDuration(280).setInterpolator(new OvershootInterpolator(1.3f)).start();
        }
    }

    private static GradientDrawable roundedFill(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    private static ViewOutlineProvider roundOutline(final int radius) {
        return new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        };
    }
}
