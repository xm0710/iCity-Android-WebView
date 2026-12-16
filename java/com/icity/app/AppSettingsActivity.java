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
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class AppSettingsActivity extends NavActivity {

    private static final String STATE_SCROLL = "settings_scroll_y";

    private TextView themeValue;
    private AccountCardController accountCard;
    private ScrollView settingsScroll;
    private boolean shownGxt;
    private boolean recreating;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        shownGxt = ThemeManager.isGxt(this);
        setContentView(R.layout.activity_app_settings);

        // 液态玻璃页面底 + 账号卡片（Container Transform）固定在设置页顶部插槽
        FrameLayout root = findViewById(R.id.settings_root);
        root.setBackground(Glass.page(this));
        settingsScroll = findViewById(R.id.settings_scroll);
        if (savedInstanceState != null && settingsScroll != null) {
            final int y = savedInstanceState.getInt(STATE_SCROLL, 0);
            settingsScroll.post(() -> settingsScroll.scrollTo(0, y));
        }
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
            NavTransitions.push(this, i);
        });

        findViewById(R.id.row_update).setOnClickListener(v -> Updater.promptIfNew(this, true));

        findViewById(R.id.row_app_info).setOnClickListener(v ->
                NavTransitions.push(this, new Intent(this, AppInfoActivity.class)));

        findViewById(R.id.row_license).setOnClickListener(v ->
                NavTransitions.push(this, new Intent(this, LicenseActivity.class)));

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
        // 设置 → 日记是向左的底栏切换：按返回方向（pop）反向播放
        findViewById(R.id.nav_diary).setOnClickListener(v ->
                NavTransitions.backToRoot(this, new Intent(this, DiaryActivity.class)));

        TextView footer = findViewById(R.id.version_footer);
        footer.setText("iCity " + Updater.currentVersionName(this) + " · 个人封装版");
        TextView updateValue = findViewById(R.id.update_value);
        updateValue.setText("当前版本 " + Updater.currentVersionName(this));

        refreshSelection();
        installSettingsBack();
    }

    private void installSettingsBack() {
        final PageBack pageBack = new PageBack(this);
        installBack(new NavBack() {
            @Override
            public void onBack() {
                if (accountCard != null && accountCard.isExpanded()) accountCard.collapse();
                else NavTransitions.pop(AppSettingsActivity.this);
            }

            @Override
            public boolean canDriveGesture() {
                // 卡片展开时手势只负责收起卡片，不退出设置页
                return !(accountCard != null && accountCard.isExpanded());
            }

            @Override
            public void onGestureStart() {
                pageBack.onGestureStart();
            }

            @Override
            public void onGestureProgress(float progress) {
                pageBack.onGestureProgress(progress);
            }

            @Override
            public void onGestureCancel() {
                pageBack.onGestureCancel();
            }

            @Override
            public void onGestureInvoke() {
                pageBack.onGestureInvoke();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从别处改了主题返回时，整套主题只重建一次
        if (!recreating && shownGxt != ThemeManager.isGxt(this)) {
            recreating = true;
            recreate();
            return;
        }
        recreating = false;
        refreshSelection();
        if (accountCard != null) accountCard.refresh();
    }

    @Override
    protected void onStop() {
        super.onStop();
        // 离屏时无动画复位为普通收起卡片（进入编辑页再返回不会重播收起动画）
        if (accountCard != null) accountCard.resetCollapsed();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (settingsScroll != null) outState.putInt(STATE_SCROLL, settingsScroll.getScrollY());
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
        NavTransitions.backToRoot(this, new Intent(this, MainActivity.class));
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
        // 设置页自身立即按新主题重绘（只重建一次，滚动位置由 onSaveInstanceState 保留）
        recreating = true;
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
