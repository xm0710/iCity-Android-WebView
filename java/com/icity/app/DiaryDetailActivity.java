package com.icity.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 日记次级页：展示单篇日记的完整内容（列表里被淡化省略的正文在这里全文显示），
 * 同时显示账号名称、时间与「图片」/「视频」标签（不显示头像）；可「查看原帖」回到首页 WebView。
 */
public class DiaryDetailActivity extends NavActivity {

    public static final String EXTRA_KEY = "diary_key";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_diary_detail);
        installPopBack();

        findViewById(R.id.detail_root).setBackground(Glass.page(this));
        findViewById(R.id.btn_detail_back).setOnClickListener(v -> NavTransitions.pop(this));
        findViewById(R.id.btn_back_list).setOnClickListener(v -> NavTransitions.pop(this));
        findViewById(R.id.btn_back_list).setBackground(Glass.ghostButton(this));
        TextView openPost = findViewById(R.id.btn_open_post);
        openPost.setBackground(Glass.button(this));

        final Diary diary = DiaryStore.find(this, getIntent().getStringExtra(EXTRA_KEY));
        if (diary == null) {
            Toast.makeText(this, "日记不存在或已失效", Toast.LENGTH_SHORT).show();
            NavTransitions.pop(this);
            return;
        }

        TextView accountView = findViewById(R.id.detail_account);
        TextView handleView = findViewById(R.id.detail_handle);
        TextView timeView = findViewById(R.id.detail_time);
        TextView dateView = findViewById(R.id.detail_date);
        TextView contentView = findViewById(R.id.detail_content);
        TextView mediaView = findViewById(R.id.detail_media);

        String account = !diary.account.isEmpty() ? diary.account
                : getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE)
                .getString(WidgetProvider.KEY_NICKNAME, WidgetProvider.DEFAULTS[0]);
        accountView.setText(account);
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

        if (diary.hasMedia()) {
            mediaView.setText(diary.mediaLabel());
            int accent = Glass.accent(this);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(Glass.dp(this, 12));
            bg.setColor((accent & 0x00FFFFFF) | 0x24000000);
            mediaView.setBackground(bg);
            mediaView.setVisibility(View.VISIBLE);
        } else {
            mediaView.setVisibility(View.GONE);
        }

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
}
