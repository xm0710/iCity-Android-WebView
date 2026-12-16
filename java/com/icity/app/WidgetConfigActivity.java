package com.icity.app;

import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

/**
 * 小部件内容编辑页：
 * - 从 App 设置页进入（无 appWidgetId）：按普通二级页处理，跟随 App 主题、使用统一 push/pop 转场；
 * - 从桌面小部件选择器进入（带 appWidgetId）：保留系统对话框主题形态。
 */
public class WidgetConfigActivity extends NavActivity {

    private int appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    private boolean fromSettings;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Bundle extras = getIntent() != null ? getIntent().getExtras() : null;
        if (extras != null) {
            appWidgetId = extras.getInt(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
        }
        fromSettings = appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID;
        if (fromSettings) {
            ThemeManager.apply(this); // App 内入口：跟随当前主题，按普通页面推入
        } else {
            setTheme(R.style.AppTheme_WidgetDialog); // 桌面添加小部件：保留系统对话框形态
        }
        super.onCreate(savedInstanceState);
        setResult(RESULT_CANCELED);
        setContentView(R.layout.activity_widget_config);

        if (fromSettings) {
            installPopBack();
        } else {
            installBack(new NavBack() {
                @Override
                public void onBack() {
                    finish();
                }

                @Override
                public boolean canDriveGesture() {
                    return false;
                }

                @Override
                public void onGestureStart() {
                }

                @Override
                public void onGestureProgress(float progress) {
                }

                @Override
                public void onGestureCancel() {
                }

                @Override
                public void onGestureInvoke() {
                }
            });
        }

        final EditText nickname = findViewById(R.id.input_nickname);
        final EditText account = findViewById(R.id.input_account);
        final EditText content = findViewById(R.id.input_content);
        final EditText weather = findViewById(R.id.input_weather);
        styleField(nickname);
        styleField(account);
        styleField(content);
        styleField(weather);

        // 载入已有值
        SharedPreferences sp = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE);
        nickname.setText(sp.getString(WidgetProvider.KEY_NICKNAME, ""));
        account.setText(sp.getString(WidgetProvider.KEY_ACCOUNT, ""));
        content.setText(sp.getString(WidgetProvider.KEY_CONTENT, ""));
        weather.setText(sp.getString(WidgetProvider.KEY_WEATHER, ""));

        Button save = findViewById(R.id.btn_save);
        save.setBackground(Glass.button(this));
        save.setTextColor(Color.WHITE);
        save.setOnClickListener(v -> {
            String n = nickname.getText().toString().trim();
            String a = account.getText().toString().trim();
            String c = content.getText().toString().trim();
            String w = weather.getText().toString().trim();

            SharedPreferences.Editor e = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE).edit();
            if (!n.isEmpty()) e.putString(WidgetProvider.KEY_NICKNAME, n);
            if (!a.isEmpty()) e.putString(WidgetProvider.KEY_ACCOUNT, a);
            if (!c.isEmpty()) e.putString(WidgetProvider.KEY_CONTENT, c);
            // 天气允许留空（清空后小部件隐藏天气行）
            e.putString(WidgetProvider.KEY_WEATHER, w);
            e.apply();

            // 刷新小部件
            AppWidgetManager mgr = AppWidgetManager.getInstance(WidgetConfigActivity.this);
            WidgetProvider.updateWidget(WidgetConfigActivity.this, mgr,
                    appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID
                            ? -1 : appWidgetId);
            if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
                android.content.ComponentName cn = new android.content.ComponentName(
                        WidgetConfigActivity.this, WidgetProvider.class);
                for (int id : mgr.getAppWidgetIds(cn)) {
                    WidgetProvider.updateWidget(WidgetConfigActivity.this, mgr, id);
                }
            }

            Toast.makeText(WidgetConfigActivity.this, "已添加到桌面", Toast.LENGTH_SHORT).show();

            Intent result = new Intent();
            result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
            setResult(RESULT_OK, result);
            if (fromSettings) {
                NavTransitions.pop(WidgetConfigActivity.this);
            } else {
                finish();
            }
        });
    }

    private void styleField(EditText e) {
        e.setBackground(Glass.field(this));
        int h = Glass.dp(this, 12);
        int v = Glass.dp(this, 10);
        e.setPadding(h, v, h, v);
        e.setTextColor(Glass.textPrimary(this));
        e.setHintTextColor(Glass.textHint(this));
    }
}
