package com.icity.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 设置标签页（v1.9 由原 AppSettingsActivity 改为并列顶层标签页控制器，由 MainActivity 的 TabHost 承载）：
 * 页面视图常驻内存（切换标签不销毁），滚动位置、账号卡片状态在标签间切换时保留；
 * 底部导航由 MainActivity 统一承载，不随标签切换滑动。
 *
 * 二级入口（应用介绍 / 开源许可 / 小部件编辑 / 软件更新）仍从本页 push 进入，返回时回到设置标签原状态；
 * 主题切换会通知宿主重新套用主题并重绘底栏与页面（保留滚动）。
 */
final class SettingsPage {

    interface Host {
        void onThemeChanged();

        void openUpdatePage();

        void openHomeTab();
    }

    private final Activity activity;
    private final FrameLayout overlayRoot; // MainActivity 根容器：账号卡片展开层（全屏变暗 + 容器变换）
    private final Host host;
    private final FrameLayout pageRoot;    // 稳定根视图，主题变化时只替换内部 content
    private View content;
    private ScrollView scroll;
    private AccountCardController accountCard;
    private TextView themeValue, updateValue, hideWebValue;

    SettingsPage(Activity activity, FrameLayout overlayRoot, Host host) {
        this.activity = activity;
        this.overlayRoot = overlayRoot;
        this.host = host;
        this.pageRoot = new FrameLayout(activity);
        inflateAndBind();
    }

    View view() {
        return pageRoot;
    }

    private void inflateAndBind() {
        content = LayoutInflater.from(activity).inflate(R.layout.activity_app_settings, pageRoot, false);
        pageRoot.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        pageRoot.setBackground(Glass.page(activity));

        scroll = content.findViewById(R.id.settings_scroll);
        ViewGroup slot = content.findViewById(R.id.account_card_slot);
        accountCard = new AccountCardController(activity, overlayRoot, () -> {
            if (host != null) host.openHomeTab();
        });
        accountCard.attach(slot);

        themeValue = content.findViewById(R.id.theme_value);
        updateValue = content.findViewById(R.id.update_value);
        hideWebValue = content.findViewById(R.id.hide_web_nav_value);

        // 主题行：弹出选择对话框（主题同时作用于设置页、首页、日记页与桌面小部件）
        content.findViewById(R.id.row_theme).setOnClickListener(v -> showThemeDialog());

        content.findViewById(R.id.row_edit_widget).setOnClickListener(v -> {
            Intent i = new Intent(activity, WidgetConfigActivity.class);
            i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
            NavTransitions.push(activity, i);
        });

        // 软件更新：进入二级页面（v1.9 起不再弹窗）
        content.findViewById(R.id.row_update).setOnClickListener(v -> {
            if (host != null) host.openUpdatePage();
        });

        content.findViewById(R.id.row_app_info).setOnClickListener(v ->
                NavTransitions.push(activity, new Intent(activity, AppInfoActivity.class)));

        content.findViewById(R.id.row_license).setOnClickListener(v ->
                NavTransitions.push(activity, new Intent(activity, LicenseActivity.class)));

        content.findViewById(R.id.row_clear_cache).setOnClickListener(v -> confirmClearCache());

        // 隐藏网页原有底部入口：单独开关（只隐藏不删元素）；默认关闭
        content.findViewById(R.id.row_hide_web_nav).setOnClickListener(v -> {
            boolean next = !ActionExecutor.isHideWebNavEnabled(activity);
            ActionExecutor.setHideWebNavEnabled(activity, next);
            refreshHideValue();
            Toast.makeText(activity, next ? "已开启：网页底部入口将被隐藏（不删除）" : "已关闭：恢复显示网页底部入口",
                    Toast.LENGTH_SHORT).show();
        });

        TextView footer = content.findViewById(R.id.version_footer);
        footer.setText("iCity " + Updater.currentVersionName(activity) + " · 个人封装版");
        refresh();
    }

    // ===== 生命周期回调（由 MainActivity 转发） =====

    /** 页面回到前台（从二级页返回 / 切到设置标签）：刷新主题文案、更新提示与账号卡片。 */
    void onShown() {
        refresh();
        if (accountCard != null) accountCard.refresh();
    }

    /** 页面被压到二级页下方：离屏无动画复位为收起态卡片。 */
    void onHidden() {
        if (accountCard != null) accountCard.resetCollapsed();
    }

    int getScrollY() {
        return scroll == null ? 0 : scroll.getScrollY();
    }

    void restoreScroll(int y) {
        if (scroll != null) scroll.post(() -> scroll.scrollTo(0, y));
    }

    boolean isCardExpanded() {
        return accountCard != null && accountCard.isExpanded();
    }

    void collapseCard() {
        if (accountCard != null) accountCard.collapse();
    }

    /** 主题已变化：重新套用主题色重绘设置页（保留滚动位置）。 */
    void rebuildForTheme() {
        if (content == null) return;
        int y = getScrollY();
        if (accountCard != null) accountCard.resetCollapsed();
        pageRoot.removeAllViews();
        content = null;
        inflateAndBind();
        restoreScroll(y);
    }

    // ===== 内容刷新 =====

    private void refresh() {
        if (content == null) return;
        String theme = ThemeManager.themeOf(activity);
        if (themeValue != null) {
            themeValue.setText(themeLabel(theme));
        }
        TextView title = content.findViewById(R.id.settings_title);
        M3.type(activity, title, M3.HEADLINE_SMALL);
        if (updateValue != null) {
            String v = "当前版本 " + Updater.currentVersionName(activity);
            if (Updater.hasCachedUpdate(activity)) {
                v = "发现新版本 " + Updater.cachedTag(activity);
            }
            updateValue.setText(v);
        }
        refreshHideValue();
    }

    private void refreshHideValue() {
        if (hideWebValue == null) return;
        hideWebValue.setText(ActionExecutor.isHideWebNavEnabled(activity) ? "已开启" : "已关闭");
    }

    // ===== 主题选择 =====

    /** 主题 id → 显示名（v1.13 注册 Material 3；默认仍为原生浏览器风，由用户手动切换）。 */
    static String themeLabel(String theme) {
        if (WidgetProvider.THEME_GXT.equals(theme)) return "谷歌 · 推特风";
        if (WidgetProvider.THEME_M3.equals(theme)) return "Material 3";
        return "原生浏览器风";
    }

    private static final String[] THEME_IDS = {
            WidgetProvider.THEME_NATIVE,
            WidgetProvider.THEME_GXT,
            WidgetProvider.THEME_M3
    };

    private void showThemeDialog() {
        String[] items = new String[THEME_IDS.length];
        for (int i = 0; i < THEME_IDS.length; i++) items[i] = themeLabel(THEME_IDS[i]);
        String current = ThemeManager.themeOf(activity);
        int checked = 0;
        for (int i = 0; i < THEME_IDS.length; i++) {
            if (THEME_IDS[i].equals(current)) checked = i;
        }
        // 只放单选列表，不混用 setMessage（部分 ROM 同时 setMessage + setSingleChoiceItems 弹不出来）
        new AlertDialog.Builder(activity)
                .setTitle("选择主题")
                .setSingleChoiceItems(items, checked, (d, which) -> {
                    d.dismiss();
                    selectTheme(THEME_IDS[which]);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void selectTheme(String theme) {
        String current = ThemeManager.themeOf(activity);
        if (current.equals(theme)) {
            Toast.makeText(activity, "已是当前主题", Toast.LENGTH_SHORT).show();
            return;
        }
        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Activity.MODE_PRIVATE);
        sp.edit().putString(WidgetProvider.KEY_THEME, theme).apply();
        refreshWidgets();
        Toast.makeText(activity, "已切换到「" + themeLabel(theme) + "」主题", Toast.LENGTH_SHORT).show();
        if (host != null) host.onThemeChanged();
    }

    private void refreshWidgets() {
        AppWidgetManager mgr = AppWidgetManager.getInstance(activity);
        ComponentName cn = new ComponentName(activity, WidgetProvider.class);
        for (int id : mgr.getAppWidgetIds(cn)) {
            WidgetProvider.updateWidget(activity, mgr, id);
        }
    }

    private void confirmClearCache() {
        new AlertDialog.Builder(activity)
                .setTitle("清除网页缓存")
                .setMessage("将清除 iCity 网页缓存（不会删除登录状态）。继续？")
                .setPositiveButton("清除", (d, w) -> {
                    try {
                        CookieManager.getInstance().flush();
                        WebStorage.getInstance().deleteAllData();
                        clearCache(activity.getCacheDir());
                        Toast.makeText(activity, "缓存已清除", Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        Toast.makeText(activity, "清除失败", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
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
