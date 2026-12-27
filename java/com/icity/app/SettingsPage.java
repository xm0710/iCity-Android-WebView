package com.icity.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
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

        /** 外观 → 导航栏风格切换（液态玻璃 / 经典胶囊）后立即刷新底栏。 */
        void onNavStyleChanged();

        void openUpdatePage();

        void openHomeTab();

        void openAccountSettings();

        /** v0.49.11：清除网页缓存 / 登录态后同步清理账号资料、头像与往期日记缓存。 */
        void onAccountCleared();
    }

    private final Activity activity;
    private final FrameLayout overlayRoot; // MainActivity 根容器：账号卡片展开层（全屏变暗 + 容器变换）
    private final Host host;
    private final FrameLayout pageRoot;    // 稳定根视图，主题变化时只替换内部 content
    private View content;
    private ScrollView scroll;
    private AccountCardController accountCard;
    private TextView themeValue, updateValue, hideWebValue;
    private int bottomInset = 0;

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

    /** 悬浮底栏内容避让：底部留白 = 导航高度 + 边距 + 安全区 + 16dp（由 MainActivity 计算）。 */
    void setBottomInset(int px) {
        bottomInset = Math.max(0, px);
        applyBottomInset();
    }

    private void applyBottomInset() {
        if (scroll == null) return;
        scroll.setClipToPadding(false);
        scroll.setPadding(scroll.getPaddingLeft(), scroll.getPaddingTop(),
                scroll.getPaddingRight(), Math.max(Glass.dp(activity, 24), bottomInset));
    }

    private void inflateAndBind() {
        content = LayoutInflater.from(activity).inflate(R.layout.activity_app_settings, pageRoot, false);
        pageRoot.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        pageRoot.setBackground(Glass.page(activity));
        // v1.16 自定义颜色：XML 里写死 ?attr/icityAccent 的文字/图标底/进度条就地换成动态色
        Glass.tintAccentTree(activity, content);
        // v0.48：设置页行图标按当前 UI 风格套底块（便当彩色块 / 手账虚线贴纸 / 杂志无底色 / 玻璃半透明 / Expressive 主题容器）
        int[] iconIds = {R.id.icon_theme, R.id.icon_app_name, R.id.icon_language, R.id.icon_hide_nav,
                R.id.icon_widget, R.id.icon_cache, R.id.icon_update, R.id.icon_info, R.id.icon_license};
        for (int i = 0; i < iconIds.length; i++) {
            ImageView iv = content.findViewById(iconIds[i]);
            UiStyle.styleIconTile(activity, iv, i);
        }

        scroll = content.findViewById(R.id.settings_scroll);
        applyBottomInset();
        ViewGroup slot = content.findViewById(R.id.account_card_slot);
        accountCard = new AccountCardController(activity, overlayRoot, new AccountCardController.Host() {
            @Override
            public void openHomeTab() {
                if (host != null) host.openHomeTab();
            }

            @Override
            public void openAccountSettings() {
                if (host != null) host.openAccountSettings();
            }
        });
        accountCard.attach(slot);

        themeValue = content.findViewById(R.id.theme_value);
        updateValue = content.findViewById(R.id.update_value);
        hideWebValue = content.findViewById(R.id.hide_web_nav_value);

        // v1.20 外观行：弹出「外观」对话框（主题与颜色 + 导航栏风格）
        content.findViewById(R.id.row_theme).setOnClickListener(v -> showAppearanceDialog());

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
            Toast.makeText(activity, next ? "已开启：隐藏网页底部入口并补充底部留白" : "已关闭：恢复网页底部入口并移除额外留白",
                    Toast.LENGTH_SHORT).show();
        });

        TextView footer = content.findViewById(R.id.version_footer);
        footer.setText("iCity " + Updater.currentVersionName(activity) + " · 个人封装版");
        refresh();
    }

    // ===== 生命周期回调（由 MainActivity 转发） =====

    /** v0.49.11：网页账号同步/清理后刷新顶部账号卡片。 */
    void refreshAccountCard() {
        if (accountCard != null) accountCard.refresh();
    }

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
            // v0.48：显示「界面风格 · 颜色」（如「1号 Expressive · 松绿」）；风格内部已含主题基底
            themeValue.setText(UiStyle.shortLabel(activity) + " · " + colorLabel(ThemeManager.colorOf(activity)));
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

    // ===== 外观（主题与颜色 + 导航栏风格：液态玻璃 / 经典胶囊） =====

    /** 设置页「外观」入口：主题与颜色、导航栏风格都收纳在此。 */
    private void showAppearanceDialog() {
        final AlertDialog[] holder = new AlertDialog[1];
        final LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Glass.dp(activity, 22);
        box.setPadding(pad, Glass.dp(activity, 8), pad, Glass.dp(activity, 4));
        box.setMinimumWidth(Glass.dp(activity, 280));

        // ===== v0.48：界面风格 1~5 号（动作接口不变，只换配色 / 形状 / 字体 / 图标容器 / 底栏材质）=====
        box.addView(dialogSection("界面风格"), dialogLp(0));
        int sAccent = Glass.accent(activity);
        int sContainer = Glass.attr(activity, R.attr.icityPrimaryContainer, 0xFFD6E3FF);
        int sOn = Glass.attr(activity, R.attr.icityOnPrimaryContainer, 0xFF001B3E);
        int sOff = Glass.attr(activity, R.attr.icitySurfaceContainerHighest, 0xFFE1E2E9);
        TextView[] styleChips = new TextView[UiStyle.IDS.length];
        final Runnable[] refreshStyleChips = new Runnable[1];
        refreshStyleChips[0] = () -> {
            String cur = UiStyle.current(activity);
            for (int i = 0; i < UiStyle.IDS.length; i++) {
                TextView chip = styleChips[i];
                if (chip == null) continue;
                boolean sel = UiStyle.IDS[i].equals(cur);
                chip.setTextColor(sel ? sOn : Glass.textSecondary(activity));
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.RECTANGLE);
                bg.setCornerRadius(Glass.dp(activity, 14));
                bg.setColor(sel ? sContainer : sOff);
                if (sel) bg.setStroke(Math.max(1, Glass.dp(activity, 1)), sAccent);
                chip.setBackground(bg);
            }
        };
        // 3 + 3 两行排列，保证每个名字都能读全（含 iCity 原版风）
        int[][] rows = {{0, 1, 2}, {3, 4, 5}};
        for (int[] rowIdx : rows) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int k = 0; k < rowIdx.length; k++) {
                final int idx = rowIdx[k];
                final String sid = UiStyle.IDS[idx];
                TextView chip = new TextView(activity);
                chip.setText(UiStyle.SHORT[idx]);
                chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                chip.setGravity(Gravity.CENTER);
                chip.setSingleLine(true);
                chip.setIncludeFontPadding(false);
                chip.setPadding(Glass.dp(activity, 2), Glass.dp(activity, 9), Glass.dp(activity, 2), Glass.dp(activity, 9));
                chip.setOnClickListener(v -> {
                    if (sid.equals(UiStyle.current(activity))) return;
                    UiStyle.select(activity, sid);
                    refreshWidgets();
                    Toast.makeText(activity, "已切换到「" + UiStyle.label(activity) + "」", Toast.LENGTH_SHORT).show();
                    if (holder[0] != null) holder[0].dismiss();
                    if (host != null) host.onThemeChanged();
                    refreshStyleChips[0].run();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (k > 0) lp.setMargins(Glass.dp(activity, 6), 0, 0, 0);
                row.addView(chip, lp);
                styleChips[idx] = chip;
            }
            LinearLayout.LayoutParams rlp = dialogLp(rowIdx[0] == 0 ? 8 : 6);
            box.addView(row, rlp);
        }
        TextView styleDesc = new TextView(activity);
        styleDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        styleDesc.setTextColor(Glass.textSecondary(activity));
        styleDesc.setText(UiStyle.desc(activity) + "\n点选即切换；所有风格共用同一套动作接口，只换外观。");
        box.addView(styleDesc, dialogLp(8));

        box.addView(dialogSection("主题"), dialogLp(16));
        String themeSummary = themeLabel(ThemeManager.themeOf(activity)) + " · "
                + colorLabel(ThemeManager.colorOf(activity));
        LinearLayout themeRow = appearanceRow("主题与颜色", themeSummary, "更改", v -> {
            if (holder[0] != null) holder[0].dismiss();
            showThemeDialog();
        });
        box.addView(themeRow, dialogLp(8));

        // 导航栏：液态玻璃（采样后方内容 + 折射高光）/ 经典胶囊（稳定半透明底）
        box.addView(dialogSection("导航栏"), dialogLp(16));
        final String[] styleIds = {BottomNavBar.STYLE_GLASS, BottomNavBar.STYLE_CLASSIC};
        final String[] styleLabels = {"液态玻璃", "经典胶囊"};
        final TextView[] chips = new TextView[styleIds.length];
        LinearLayout styleRow = new LinearLayout(activity);
        styleRow.setOrientation(LinearLayout.HORIZONTAL);
        int accent = Glass.accent(activity);
        int container = Glass.attr(activity, R.attr.icityPrimaryContainer, 0xFFD6E3FF);
        int onContainer = Glass.attr(activity, R.attr.icityOnPrimaryContainer, 0xFF001B3E);
        int inactive = Glass.textSecondary(activity);
        int chipOff = Glass.attr(activity, R.attr.icitySurfaceContainerHighest, 0xFFE1E2E9);
        final Runnable refreshChips = () -> {
            String cur = BottomNavBar.styleOf(activity);
            for (int i = 0; i < chips.length; i++) {
                TextView chip = chips[i];
                if (chip == null) continue;
                boolean sel = styleIds[i].equals(cur);
                chip.setTextColor(sel ? onContainer : inactive);
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.RECTANGLE);
                bg.setCornerRadius(Glass.dp(activity, 14));
                bg.setColor(sel ? container : chipOff);
                chip.setBackground(bg);
            }
        };
        for (int i = 0; i < styleIds.length; i++) {
            final String id = styleIds[i];
            TextView chip = new TextView(activity);
            chip.setText(styleLabels[i]);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            chip.setGravity(Gravity.CENTER);
            chip.setSingleLine(true);
            chip.setPadding(Glass.dp(activity, 4), Glass.dp(activity, 9), Glass.dp(activity, 4), Glass.dp(activity, 9));
            chip.setOnClickListener(v -> {
                if (id.equals(BottomNavBar.styleOf(activity))) return;
                BottomNavBar.setStyle(activity, id);
                if (host != null) host.onNavStyleChanged();
                refreshChips.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.setMargins(Glass.dp(activity, 6), 0, 0, 0);
            styleRow.addView(chip, lp);
            chips[i] = chip;
        }
        box.addView(styleRow, dialogLp(8));
        TextView styleCaption = new TextView(activity);
        styleCaption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        styleCaption.setTextColor(inactive);
        styleCaption.setText("液态玻璃：采样导航栏后方内容并模糊折射（1 号 Expressive、2 号液态玻璃生效）；经典胶囊：稳定半透明底，不采样背景（3/4/5 号与 iCity 原版自动改用各自的实体底栏材质）。");
        box.addView(styleCaption, dialogLp(8));

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("外观")
                .setView(box)
                .setNegativeButton("关闭", null)
                .create();
        holder[0] = dialog;
        refreshChips.run();
        refreshStyleChips[0].run();
        dialog.show();
        if (dialog.getButton(AlertDialog.BUTTON_NEGATIVE) != null) {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(accent);
        }
    }

    private LinearLayout appearanceRow(String title, String value, String action, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Glass.dp(activity, 14), Glass.dp(activity, 12), Glass.dp(activity, 12), Glass.dp(activity, 12));
        row.setClickable(true);
        row.setFocusable(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(Glass.dp(activity, 14));
        bg.setColor(Glass.attr(activity, R.attr.icitySurfaceContainerHighest, 0xFFE1E2E9));
        row.setBackground(bg);
        TextView label = new TextView(activity);
        label.setText(title);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        label.setTextColor(Glass.textPrimary(activity));
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView val = new TextView(activity);
        val.setText(value);
        val.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        val.setTextColor(Glass.textSecondary(activity));
        val.setSingleLine(true);
        row.addView(val);
        TextView go = new TextView(activity);
        go.setText(action);
        go.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        go.setTextColor(Glass.accent(activity));
        go.setGravity(Gravity.CENTER_VERTICAL);
        go.setPadding(Glass.dp(activity, 8), 0, 0, 0);
        AppIcons.setEndIcon(go, R.drawable.ic_v2_chevron_right, Glass.accent(activity), Glass.dp(activity, 2));
        row.addView(go);
        row.setOnClickListener(click);
        return row;
    }

    // ===== 主题选择 =====

    /** 主题 id → 显示名（v1.13 注册 Material 3；默认仍为原生浏览器风，由用户手动切换）。 */
    static String themeLabel(String theme) {
        if (WidgetProvider.THEME_GXT.equals(theme)) return "谷歌 · 推特风";
        if (WidgetProvider.THEME_M3.equals(theme)) return "Material 3";
        // v0.48：原「原生浏览器风」改为 iCity 原版应用风
        return "iCity 原版风";
    }

    private static final String[] THEME_IDS = {
            WidgetProvider.THEME_NATIVE,
            WidgetProvider.THEME_GXT,
            WidgetProvider.THEME_M3
    };

    /** 主题颜色方案（v1.15）：预设六色 + v1.16 自定义颜色。 */
    static String colorLabel(String colorId) {
        if (ThemeColors.isCustom(colorId)) return "自定义 " + ThemeColors.hex(ThemeColors.customOf(colorId));
        return ThemeColors.labelOf(colorId);
    }

    /** 主题与颜色弹窗里需要随选中态刷新的视图引用。 */
    private static final class ThemeDialogUi {
        TextView[] themeChips;
        FrameLayout[] colorRings;
        FrameLayout[] customRings;
        View[] customDots;
        TextView caption;
        AlertDialog dialog;
    }

    /**
     * v1.15 主题与颜色对话框：一张自绘弹窗里同时选「主题风」与「颜色」。
     * - 主题：原生浏览器风 / 谷歌 · 推特风 / Material 3（点选后立即生效，弹窗按新主题重开）；
     * - 颜色：六色圆形色点 + 「自定义颜色」行（v1.16）；点选立即生效，弹窗不关方便继续试色。
     * 选中指示：与所选中圆点同色的圆环 + 中间留白，不再用椭圆框。
     * 不用 setSingleChoiceItems + setMessage 混搭（部分 ROM 弹不出来）。
     */
    private void showThemeDialog() {
        final ThemeDialogUi ui = new ThemeDialogUi();
        final AlertDialog[] holder = new AlertDialog[1];
        final LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Glass.dp(activity, 22);
        box.setPadding(pad, Glass.dp(activity, 8), pad, Glass.dp(activity, 4));
        box.setMinimumWidth(Glass.dp(activity, 280));

        box.addView(dialogSection("主题"), dialogLp(0));
        ui.themeChips = new TextView[THEME_IDS.length];
        LinearLayout themeRow = new LinearLayout(activity);
        themeRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < THEME_IDS.length; i++) {
            final String id = THEME_IDS[i];
            TextView chip = new TextView(activity);
            chip.setText(themeLabel(id));
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            chip.setGravity(Gravity.CENTER);
            chip.setSingleLine(true);
            chip.setPadding(Glass.dp(activity, 4), Glass.dp(activity, 9), Glass.dp(activity, 4), Glass.dp(activity, 9));
            chip.setOnClickListener(v -> {
                String before = ThemeManager.themeOf(activity);
                // v0.48：旧主题 chip 反向映射到界面风格——
                // Material 3 → 1 号 Expressive；原生（现 iCity 原版风）→ 6 号 iCity 原版；谷歌·推特 → 2 号液态玻璃（深色）
                String mapped = WidgetProvider.THEME_M3.equals(id) ? UiStyle.EXPRESSIVE
                        : (WidgetProvider.THEME_NATIVE.equals(id) ? UiStyle.ICITY : UiStyle.GLASS);
                if (!mapped.equals(UiStyle.current(activity))) {
                    // 先写目标主题（native / gxt / m3），再覆盖风格偏好；不用 UiStyle.select 以免把推特风压回 native
                    activity.getSharedPreferences(WidgetProvider.PREFS, Activity.MODE_PRIVATE).edit()
                            .putString(WidgetProvider.KEY_THEME, id)
                            .putString(UiStyle.KEY, mapped).apply();
                    refreshWidgets();
                    Toast.makeText(activity, "已切换到「" + themeLabel(id) + "」主题", Toast.LENGTH_SHORT).show();
                    if (holder[0] != null) holder[0].dismiss();
                    if (host != null) host.onThemeChanged();
                    return;
                }
                selectTheme(id);
                // 主题真的切换后：整页按新主题重绘，弹窗也重开，保证配色一致
                if (!before.equals(ThemeManager.themeOf(activity))) {
                    if (holder[0] != null) holder[0].dismiss();
                    showThemeDialog();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.setMargins(Glass.dp(activity, 6), 0, 0, 0);
            themeRow.addView(chip, lp);
            ui.themeChips[i] = chip;
        }
        box.addView(themeRow, dialogLp(8));

        box.addView(dialogSection("颜色"), dialogLp(16));
        ui.caption = new TextView(activity);
        ui.caption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        ui.colorRings = new FrameLayout[ThemeColors.IDS.length];
        LinearLayout presetRow = new LinearLayout(activity);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        presetRow.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(presetRow, dialogLp(2));
        for (int i = 0; i < ThemeColors.IDS.length; i++) {
            final String cid = ThemeColors.IDS[i];
            FrameLayout cell = new FrameLayout(activity);
            cell.setContentDescription("颜色 " + ThemeColors.LABELS[i]);
            FrameLayout ring = new FrameLayout(activity);
            View dot = new View(activity);
            GradientDrawable fill = new GradientDrawable();
            fill.setShape(GradientDrawable.OVAL);
            fill.setColor(ThemeColors.swatchOf(cid));
            dot.setBackground(fill);
            // 圆点 22dp；外环 40dp 描边，中间留白（不再被拉成椭圆）
            ring.addView(dot, new FrameLayout.LayoutParams(Glass.dp(activity, 22), Glass.dp(activity, 22), Gravity.CENTER));
            cell.addView(ring, new FrameLayout.LayoutParams(Glass.dp(activity, 40), Glass.dp(activity, 40), Gravity.CENTER));
            cell.setOnClickListener(v -> {
                selectColor(cid);
                refreshThemeDialog(ui);
            });
            presetRow.addView(cell, new LinearLayout.LayoutParams(0, Glass.dp(activity, 46), 1f));
            ui.colorRings[i] = ring;
        }

        // v1.23：6 套预设 + 6 套可改色自定义槽位
        box.addView(dialogSection("自定义颜色"), dialogLp(14));
        TextView customHint = new TextView(activity);
        customHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        customHint.setTextColor(Glass.textSecondary(activity));
        customHint.setText("点色点直接使用；点右下角「改」可单独改色并保存");
        box.addView(customHint, dialogLp(4));
        ui.customRings = new FrameLayout[ThemeColors.CUSTOM_COUNT];
        ui.customDots = new View[ThemeColors.CUSTOM_COUNT];
        LinearLayout customRow = new LinearLayout(activity);
        customRow.setOrientation(LinearLayout.HORIZONTAL);
        customRow.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(customRow, dialogLp(4));
        for (int slot = 0; slot < ThemeColors.CUSTOM_COUNT; slot++) {
            final int s = slot;
            final String cid = ThemeColors.customIdAt(slot);
            FrameLayout cell = new FrameLayout(activity);
            cell.setContentDescription("自定义颜色 " + (slot + 1));
            FrameLayout ring = new FrameLayout(activity);
            View dot = new View(activity);
            ring.addView(dot, new FrameLayout.LayoutParams(Glass.dp(activity, 22), Glass.dp(activity, 22), Gravity.CENTER));
            TextView edit = new TextView(activity);
            edit.setText("改");
            edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
            edit.setGravity(Gravity.CENTER);
            edit.setIncludeFontPadding(false);
            edit.setPadding(0, 0, 0, 0);
            edit.setTextColor(Glass.textPrimary(activity));
            GradientDrawable badge = new GradientDrawable();
            badge.setShape(GradientDrawable.OVAL);
            badge.setColor(Glass.attr(activity, R.attr.icitySurfaceContainerHighest, 0xFFE1E2E9));
            badge.setStroke(Math.max(1, Glass.dp(activity, 1)), Glass.attr(activity, R.attr.icitySurfaceContainer, 0xFFF1F5FB));
            edit.setBackground(badge);
            edit.setClickable(true);
            edit.setOnClickListener(v -> showCustomColorDialog(ui, s));
            int badgeSize = Glass.dp(activity, 18);
            ring.addView(edit, new FrameLayout.LayoutParams(badgeSize, badgeSize, Gravity.END | Gravity.BOTTOM));
            FrameLayout.LayoutParams ringLp = new FrameLayout.LayoutParams(
                    Glass.dp(activity, 40), Glass.dp(activity, 40), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            ringLp.topMargin = Glass.dp(activity, 2);
            cell.addView(ring, ringLp);
            TextView name = new TextView(activity);
            name.setText("自定 " + (slot + 1));
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            name.setGravity(Gravity.CENTER);
            name.setSingleLine(true);
            name.setTextColor(Glass.textSecondary(activity));
            cell.addView(name, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
            cell.setOnClickListener(v -> {
                selectColor(cid);
                refreshThemeDialog(ui);
            });
            customRow.addView(cell, new LinearLayout.LayoutParams(0, Glass.dp(activity, 66), 1f));
            ui.customRings[slot] = ring;
            ui.customDots[slot] = dot;
        }

        box.addView(ui.caption, dialogLp(8));

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("主题与颜色")
                .setView(box)
                .setNegativeButton("关闭", null)
                .create();
        ui.dialog = dialog;
        holder[0] = dialog;
        refreshThemeDialog(ui);
        dialog.show();
        if (dialog.getButton(AlertDialog.BUTTON_NEGATIVE) != null) {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Glass.accent(activity));
        }
    }

    /** 刷新主题/颜色弹窗的选中态（颜色切换后弹窗不关，直接局部更新；选中环颜色 = 该圆点自身颜色）。 */
    private void refreshThemeDialog(ThemeDialogUi ui) {
        if (ui == null) return;
        String curTheme = ThemeManager.themeOf(activity);
        int accent = Glass.accent(activity);
        if (ui.dialog != null && ui.dialog.getButton(AlertDialog.BUTTON_NEGATIVE) != null) {
            ui.dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(accent);
        }
        int container = Glass.attr(activity, R.attr.icityPrimaryContainer, 0xFFD6E3FF);
        int onContainer = Glass.attr(activity, R.attr.icityOnPrimaryContainer, 0xFF001B3E);
        int inactive = Glass.textSecondary(activity);
        int primaryText = Glass.textPrimary(activity);
        int chipOff = Glass.attr(activity, R.attr.icitySurfaceContainerHighest, 0xFFE1E2E9);
        if (ui.themeChips != null) {
            for (int i = 0; i < ui.themeChips.length; i++) {
                TextView chip = ui.themeChips[i];
                if (chip == null) continue;
                boolean sel = THEME_IDS[i].equals(curTheme);
                chip.setTextColor(sel ? onContainer : inactive);
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.RECTANGLE);
                bg.setCornerRadius(Glass.dp(activity, 14));
                bg.setColor(sel ? container : chipOff);
                chip.setBackground(bg);
            }
        }
        String curColor = ThemeManager.colorOf(activity);
        if (ui.colorRings != null) {
            for (int i = 0; i < ui.colorRings.length; i++) {
                FrameLayout ring = ui.colorRings[i];
                if (ring == null) continue;
                boolean sel = ThemeColors.IDS[i].equals(curColor);
                int dotColor = ThemeColors.swatchOf(ThemeColors.IDS[i]);
                styleColorRing(ring, dotColor, sel);
            }
        }
        // v1.23：6 个自定义槽位各自显示保存的颜色，选中槽位按当前颜色描环
        if (ui.customRings != null) {
            for (int slot = 0; slot < ThemeColors.CUSTOM_COUNT && slot < ui.customRings.length; slot++) {
                String cid = ThemeColors.customIdAt(slot);
                boolean sel = cid.equals(curColor);
                int dotColor = ThemeColors.customAt(slot);
                FrameLayout ring = ui.customRings[slot];
                if (ring != null) styleColorRing(ring, dotColor, sel);
                if (ui.customDots != null && slot < ui.customDots.length && ui.customDots[slot] != null) {
                    ui.customDots[slot].setBackground(circle(dotColor));
                }
            }
        }
        if (ui.caption != null) {
            ui.caption.setTextColor(inactive);
            ui.caption.setText("当前颜色：" + colorLabel(curColor)
                    + (ThemeManager.isM3(activity) ? "（同步网页皮肤、小部件与存图）" : "（应用到按钮、底栏与图标强调色）"));
        }
    }

    /** 选中指示：与圆点同色的圆形描边环，内部留白。 */
    private void styleColorRing(FrameLayout ring, int dotColor, boolean selected) {
        GradientDrawable ringBg = new GradientDrawable();
        ringBg.setShape(GradientDrawable.OVAL);
        ringBg.setColor(0x00000000);
        if (selected) ringBg.setStroke(Glass.dp(activity, 2), dotColor);
        ring.setBackground(ringBg);
    }

    private GradientDrawable circle(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    private GradientDrawable rainbowCircle() {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{
                0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF43A047, 0xFF1E88E5, 0xFF8E24AA, 0xFFE53935
        });
        g.setShape(GradientDrawable.OVAL);
        return g;
    }

    /** v1.16 自定义颜色选择器（v1.20 支持直接输入 #RRGGBB，v1.23 每个自定义槽位独立选色）：色相/饱和度/明度滑块 + 输入框 + 圆形预览。 */
    private void showCustomColorDialog(ThemeDialogUi ui, int slot) {
        if (slot < 0 || slot >= ThemeColors.CUSTOM_COUNT) slot = 0;
        final int targetSlot = slot;
        int start = ThemeColors.customAt(slot) | 0xFF000000;
        final float[] hsv = new float[3];
        Color.colorToHSV(start, hsv);

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Glass.dp(activity, 22);
        box.setPadding(pad, Glass.dp(activity, 6), pad, Glass.dp(activity, 2));

        final View preview = new View(activity);
        preview.setBackground(circle(start));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(Glass.dp(activity, 56), Glass.dp(activity, 56));
        plp.gravity = Gravity.CENTER_HORIZONTAL;
        plp.topMargin = Glass.dp(activity, 2);
        box.addView(preview, plp);

        // 十六进制输入行：可直接输入 #RRGGBB / RRGGBB
        LinearLayout hexRow = new LinearLayout(activity);
        hexRow.setOrientation(LinearLayout.HORIZONTAL);
        hexRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView hexLabel = new TextView(activity);
        hexLabel.setText("输入颜色");
        hexLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        hexLabel.setTextColor(Glass.textPrimary(activity));
        hexRow.addView(hexLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final EditText hexInput = new EditText(activity);
        hexInput.setSingleLine(true);
        hexInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        hexInput.setGravity(Gravity.CENTER);
        hexInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        hexInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        hexInput.setHint("#RRGGBB");
        hexInput.setHintTextColor(Glass.textSecondary(activity));
        hexInput.setTextColor(Glass.textPrimary(activity));
        hexInput.setSelectAllOnFocus(true);
        GradientDrawable hexBg = new GradientDrawable();
        hexBg.setShape(GradientDrawable.RECTANGLE);
        hexBg.setCornerRadius(Glass.dp(activity, 12));
        hexBg.setColor(Glass.attr(activity, R.attr.icitySurfaceContainerHighest, 0xFFE1E2E9));
        hexInput.setBackground(hexBg);
        hexInput.setPadding(Glass.dp(activity, 10), Glass.dp(activity, 8), Glass.dp(activity, 10), Glass.dp(activity, 8));
        hexRow.addView(hexInput, new LinearLayout.LayoutParams(Glass.dp(activity, 132), Glass.dp(activity, 42)));
        box.addView(hexRow, dialogLp(12));

        final SeekBar[] bars = new SeekBar[3];
        final TextView[] vals = new TextView[3];
        final int[] maxes = {360, 100, 100};
        final String[] labels = {"色相", "饱和度", "明度"};
        final float[] init = {hsv[0], hsv[1] * 100f, hsv[2] * 100f};
        final Runnable[] updater = new Runnable[1];
        final boolean[] syncing = {false};
        int textPrimary = Glass.textPrimary(activity);
        int textSecondary = Glass.textSecondary(activity);
        for (int i = 0; i < 3; i++) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = new TextView(activity);
            label.setText(labels[i]);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            label.setTextColor(textPrimary);
            row.addView(label, new LinearLayout.LayoutParams(Glass.dp(activity, 54), ViewGroup.LayoutParams.WRAP_CONTENT));
            SeekBar sb = new SeekBar(activity);
            sb.setMax(maxes[i]);
            sb.setProgress(Math.round(init[i]));
            row.addView(sb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView val = new TextView(activity);
            val.setGravity(Gravity.END);
            val.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            val.setTextColor(textSecondary);
            row.addView(val, new LinearLayout.LayoutParams(Glass.dp(activity, 42), ViewGroup.LayoutParams.WRAP_CONTENT));
            box.addView(row, dialogLp(i == 0 ? 10 : 4));
            bars[i] = sb;
            vals[i] = val;
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (!syncing[0] && updater[0] != null) updater[0].run();
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) { }
                @Override public void onStopTrackingTouch(SeekBar seekBar) { }
            });
        }
        final Runnable renderPreview = () -> {
            int color = Color.HSVToColor(hsv);
            preview.setBackground(circle(color));
            vals[0].setText(bars[0].getProgress() + "°");
            vals[1].setText(bars[1].getProgress() + "%");
            vals[2].setText(bars[2].getProgress() + "%");
            for (SeekBar b : bars) {
                b.setProgressTintList(ColorStateList.valueOf(color));
                b.setThumbTintList(ColorStateList.valueOf(color));
            }
        };
        updater[0] = () -> {
            hsv[0] = bars[0].getProgress();
            hsv[1] = bars[1].getProgress() / 100f;
            hsv[2] = bars[2].getProgress() / 100f;
            renderPreview.run();
            int color = Color.HSVToColor(hsv);
            syncing[0] = true;
            hexInput.setText(ThemeColors.hex(color));
            hexInput.setSelection(hexInput.getText().length());
            syncing[0] = false;
        };
        hexInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                if (syncing[0]) return;
                Integer parsed = ThemeColors.parseHex(s.toString());
                if (parsed == null) {
                    hexInput.setTextColor(Glass.textSecondary(activity));
                    return;
                }
                hexInput.setTextColor(Glass.textPrimary(activity));
                float[] h = new float[3];
                Color.colorToHSV(parsed, h);
                hsv[0] = h[0];
                hsv[1] = h[1];
                hsv[2] = h[2];
                syncing[0] = true;
                bars[0].setProgress(Math.round(h[0]));
                bars[1].setProgress(Math.round(h[1] * 100f));
                bars[2].setProgress(Math.round(h[2] * 100f));
                syncing[0] = false;
                renderPreview.run();
            }
        });
        updater[0].run();

        AlertDialog picker = new AlertDialog.Builder(activity)
                .setTitle("自定义颜色 " + (targetSlot + 1))
                .setView(box)
                .setPositiveButton("使用此颜色", (d, w) -> {
                    int color = Color.HSVToColor(hsv);
                    selectCustomColor(targetSlot, color);
                    refreshThemeDialog(ui);
                })
                .setNegativeButton("取消", null)
                .create();
        picker.show();
        if (picker.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
            picker.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Glass.accent(activity));
            picker.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Glass.accent(activity));
        }
    }

    private TextView dialogSection(String text) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        tv.setTextColor(Glass.textPrimary(activity));
        return tv;
    }

    private LinearLayout.LayoutParams dialogLp(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Glass.dp(activity, topDp);
        return lp;
    }

    private void selectTheme(String theme) {
        String current = ThemeManager.themeOf(activity);
        if (current.equals(theme)) return;
        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Activity.MODE_PRIVATE);
        sp.edit().putString(WidgetProvider.KEY_THEME, theme).apply();
        refreshWidgets();
        Toast.makeText(activity, "已切换到「" + themeLabel(theme) + "」主题", Toast.LENGTH_SHORT).show();
        if (host != null) host.onThemeChanged();
    }

    /** v1.15：选择主题颜色（预设方案）；默认海蓝保持各主题原色。 */
    private void selectColor(String colorId) {
        String cid = ThemeColors.normalize(colorId);
        String current = ThemeManager.colorOf(activity);
        if (current.equals(cid)) return;
        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Activity.MODE_PRIVATE);
        sp.edit().putString(ThemeColors.PREF_KEY, cid).apply();
        refreshWidgets();
        Toast.makeText(activity, "已切换颜色：" + colorLabel(cid), Toast.LENGTH_SHORT).show();
        if (host != null) host.onThemeChanged();
    }

    /** v1.23：写入并启用某个自定义槽位的颜色（色相/饱和度/明度推导整套调色板）。 */
    private void selectCustomColor(int slot, int argb) {
        if (slot < 0 || slot >= ThemeColors.CUSTOM_COUNT) slot = 0;
        int c = 0xFF000000 | (argb & 0x00FFFFFF);
        String id = ThemeColors.customIdAt(slot);
        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Activity.MODE_PRIVATE);
        sp.edit().putString(ThemeColors.PREF_KEY, id)
                .putInt(ThemeColors.prefKeyForSlot(slot), c).apply();
        ThemeColors.setCustomAt(slot, c);
        refreshWidgets();
        Toast.makeText(activity, "已切换颜色：" + colorLabel(id), Toast.LENGTH_SHORT).show();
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
                .setMessage("将清除 iCity 网页缓存并退出当前网页登录，同时清理本地保存的账号资料、头像与往期日记缓存。继续？")
                .setPositiveButton("清除", (d, w) -> {
                    try {
                        CookieManager cm = CookieManager.getInstance();
                        cm.removeAllCookies(null);
                        cm.flush();
                        WebStorage.getInstance().deleteAllData();
                        try {
                            android.webkit.WebViewDatabase wdb = android.webkit.WebViewDatabase.getInstance(activity);
                            wdb.clearFormData();
                            wdb.clearHttpAuthUsernamePassword();
                        } catch (Throwable ignored) {
                        }
                        clearCache(activity.getCacheDir());
                        if (host != null) host.onAccountCleared();
                        Toast.makeText(activity, "网页缓存与登录状态已清除", Toast.LENGTH_SHORT).show();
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
