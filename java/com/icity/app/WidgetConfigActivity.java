package com.icity.app;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

public class WidgetConfigActivity extends Activity {
    private int appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setResult(RESULT_CANCELED);

        Bundle extras = getIntent().getExtras();
        if (extras != null) {
            appWidgetId = extras.getInt(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
        }

        setContentView(R.layout.activity_widget_config);

        final EditText nickname = findViewById(R.id.input_nickname);
        final EditText account = findViewById(R.id.input_account);
        final EditText content = findViewById(R.id.input_content);
        final EditText weather = findViewById(R.id.input_weather);

        // 载入已有值
        SharedPreferences sp = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE);
        nickname.setText(sp.getString(WidgetProvider.KEY_NICKNAME, ""));
        account.setText(sp.getString(WidgetProvider.KEY_ACCOUNT, ""));
        content.setText(sp.getString(WidgetProvider.KEY_CONTENT, ""));
        weather.setText(sp.getString(WidgetProvider.KEY_WEATHER, ""));

        Button save = findViewById(R.id.btn_save);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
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
                    ComponentName cn = new ComponentName(WidgetConfigActivity.this, WidgetProvider.class);
                    for (int id : mgr.getAppWidgetIds(cn)) {
                        WidgetProvider.updateWidget(WidgetConfigActivity.this, mgr, id);
                    }
                }

                Toast.makeText(WidgetConfigActivity.this, "已添加到桌面", Toast.LENGTH_SHORT).show();

                Intent result = new Intent();
                result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
                setResult(RESULT_OK, result);
                finish();
            }
        });
    }
}
