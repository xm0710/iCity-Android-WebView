package com.icity.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

public class AppSettingsActivity extends Activity {

    private TextView themeValue;
    private AccountCardController accountCard;
    private boolean shownGxt;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        shownGxt = ThemeManager.isGxt(this);
        setContentView(R.layout.activity_app_settings);

        // 液态玻璃页面底 + 账号卡片（Container Transform）固定在设置页顶部插槽
        FrameLayout root = findViewById(R.id.settings_root);
        root.setBackground(Glass.page(this));
        ViewGroup slot = findViewById(R.id.account_card_slot);
        accountCard = new AccountCardController(this, root);
        accountCard.attach(slot);

        themeValue = findViewById(R.id.theme_value);

        // 主题行：弹出选择对话框（主题同时作用于设置页、首页原生 UI 与桌面小部件）
        findViewById(R.id.row_theme).setOnClickListener(v -> showThemeDialog());

        findViewById(R.id.row_edit_widget).setOnClickListener(v -> {
            Intent i = new Intent(this, WidgetConfigActivity.class);
            i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
            startActivity(i);
        });

        findViewById(R.id.row_update).setOnClickListener(v -> Updater.promptIfNew(this, true));

        findViewById(R.id.row_app_info).setOnClickListener(v -> {
            startActivity(new Intent(this, AppInfoActivity.class));
        });

        findViewById(R.id.row_license).setOnClickListener(v -> {
            startActivity(new Intent(this, LicenseActivity.class));
        });

        findViewById(R.id.row_clear_cache).setOnClickListener(v ->
                new AlertDialog.Builder(this)
                        .setTitle("清除网页缓存")
                        .setMessage("将清除 iCity 网页缓存（不会删除登录状态）。继续？")
                        .setPositiveButton("清除", (d, w) -> {
                            try {
                                CookieManager.getInstance().flush();
                                WebStorage.getInstance().deleteAllData();
                                clearCache(getCacheDir());
                                Toast.makeText(this, "缓存已清除", Toast.LENGTH_SHORT).show();
                            } catch (Exception e) {
                                Toast.makeText(this, "清除失败", Toast.LENGTH_SHORT).show();
                            }
                        })
                        .setNegativeButton("取消", null)
                        .show());

        // 底部导航：首页 / 日记 / 设置（当前）
        findViewById(R.id.nav_home).setOnClickListener(v -> goHome());
        findViewById(R.id.nav_diary).setOnClickListener(v -> {
            startActivity(new Intent(this, DiaryActivity.class));
            finish();
        });

        TextView footer = findViewById(R.id.version_footer);
        footer.setText("iCity " + Updater.currentVersionName(this) + " · 个人封装版");
        TextView updateValue = findViewById(R.id.update_value);
        updateValue.setText("当前版本 " + Updater.currentVersionName(this));

        refreshSelection();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从别处改了主题返回时，整套主题需要重建
        if (shownGxt != ThemeManager.isGxt(this)) {
            recreate();
            return;
        }
        refreshSelection();
        if (accountCard != null) accountCard.refresh();
    }

    @Override
    public void onBackPressed() {
        if (accountCard != null && accountCard.isExpanded()) {
            accountCard.collapse();
        } else {
            super.onBackPressed();
        }
    }

    private void showThemeDialog() {
        String[] items = {"原生浏览器风", "谷歌 · 推特风"};
        SharedPreferences sp = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE);
        String current = sp.getString(WidgetProvider.KEY_THEME, WidgetProvider.THEME_NATIVE);
        int checked = WidgetProvider.THEME_GXT.equals(current) ? 1 : 0;
        // 只放单选列表，不混用 setMessage（之前同时 setMessage + setSingleChoiceItems
        // 在部分 ROM 上对话框弹不出来）
        new AlertDialog.Builder(this)
                .setTitle("选择主题")
                .setSingleChoiceItems(items, checked, (d, which) -> {
                    d.dismiss();
                    selectTheme(which == 1 ? WidgetProvider.THEME_GXT : WidgetProvider.THEME_NATIVE);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void goHome() {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
        finish();
    }

    private void refreshSelection() {
        SharedPreferences sp = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE);
        String theme = sp.getString(WidgetProvider.KEY_THEME, WidgetProvider.THEME_NATIVE);
        boolean gxt = WidgetProvider.THEME_GXT.equals(theme);
        if (themeValue != null) {
            themeValue.setText(gxt ? "谷歌 · 推特风" : "原生浏览器风");
        }
    }

    private void selectTheme(String theme) {
        SharedPreferences sp = getSharedPreferences(WidgetProvider.PREFS, MODE_PRIVATE);
        String current = sp.getString(WidgetProvider.KEY_THEME, WidgetProvider.THEME_NATIVE);
        if (current.equals(theme)) {
            Toast.makeText(this, "已是当前主题", Toast.LENGTH_SHORT).show();
            return;
        }
        sp.edit().putString(WidgetProvider.KEY_THEME, theme).apply();
        refreshWidgets();
        Toast.makeText(this, "主题已切换，设置页、首页与小部件已更新", Toast.LENGTH_SHORT).show();
        // 设置页自身立即按新主题重绘
        recreate();
    }

    // 刷新所有桌面小部件，使其跟随新主题
    private void refreshWidgets() {
        AppWidgetManager mgr = AppWidgetManager.getInstance(this);
        ComponentName cn = new ComponentName(this, WidgetProvider.class);
        for (int id : mgr.getAppWidgetIds(cn)) {
            WidgetProvider.updateWidget(this, mgr, id);
        }
    }

    private void clearCache(java.io.File dir) {
        if (dir == null || !dir.exists()) return;
        java.io.File[] children = dir.listFiles();
        if (children == null) return;
        for (java.io.File child : children) {
            if (child.isDirectory()) clearCache(child);
            else child.delete();
        }
    }
}
