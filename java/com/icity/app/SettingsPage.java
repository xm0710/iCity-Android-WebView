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

        void onNavStyleChanged();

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

    private void inflateAndBind() {
        content = LayoutInflater.from(activity).inflate(R.layout.activity_app_settings, pageRoot, false);
        pageRoot.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        pageRoot.setBackground(Glass.page(activity));
        // v1.16 自定义颜色：XML 里写死 ?attr/icityAccent 的文字/图标底/进度条就地换成动态色
        Glass.tintAccentTree(activity, content);

        scroll = content.findViewById(R.id.settings_scroll);
        applyBottomInset();
        ViewGroup slot = content.findViewById(R.id.account_card_slot);
        accountCard = new AccountCardController(activity, overlayRoot, () -> {
            if (host != null) host.openHomeTab();
        });
        accountCard.attach(slot);

        themeValue = content.findViewById(R.id.theme_value);
        updateValue = content.findViewById(R.id.update_value);
        hideWebValue = content.findViewById(R.id.hide_web_nav_value);

        // v1.20 外观行：弹出「外观」对话框（内含主题与导航栏两项）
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

    /** v1.19：底部悬浮底栏需要的设置页内容留白。 */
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
            // v1.15：主题 + 颜色一起显示（如「Material 3 · 松绿」；v1.16 自定义显示「自定义 #RRGGBB」）
            themeValue.setText(themeLabel(theme) + " · " + colorLabel(ThemeManager.colorOf(activity)));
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

    // ===== 外观（v1.20：主题 + 导航栏） =====

    /** 设置页「外观」入口：主题收纳在此，并提供导航栏风格（液态玻璃 / 经典胶囊）。 */
    private void showAppearanceDialog() {
        final AlertDialog[] holder = new AlertDialog[1];
        final LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Glass.dp(activity, 22);
        box.setPadding(pad, Glass.dp(activity, 8), pad, Glass.dp(activity, 4));
        box.setMinimumWidth(Glass.dp(activity, 280));

        box.addView(dialogSection("主题"), dialogLp(0));
        String themeSummary = themeLabel(ThemeManager.themeOf(activity)) + " · "
                + colorLabel(ThemeManager.colorOf(activity));
        LinearLayout themeRow = appearanceRow("主题与颜色", themeSummary, "更改 ›", v -> {
            if (holder[0] != null) holder[0].dismiss();
            showThemeDialog();
        });
        box.addView(themeRow, dialogLp(8));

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
        styleCaption.setText("液态玻璃：半透明折射高光 + 镜面描边，透出页面内容；经典胶囊：简洁半透明底 + 柔和投影。");
        box.addView(styleCaption, dialogLp(8));

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("外观")
                .setView(box)
                .setNegativeButton("关闭", null)
                .create();
        holder[0] = dialog;
        refreshChips.run();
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
        go.setPadding(Glass.dp(activity, 8), 0, 0, 0);
        row.addView(go);
        row.setOnClickListener(click);
        return row;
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

    /** 主题颜色方案（v1.15）：预设六色 + v1.16 自定义颜色。 */
    static String colorLabel(String colorId) {
        if (ThemeColors.isCustom(colorId)) return "自定义 " + ThemeColors.hex(ThemeColors.custom());
        return ThemeColors.labelOf(colorId);
    }

    /** 主题与颜色弹窗里需要随选中态刷新的视图引用。 */
    private static final class ThemeDialogUi {
        TextView[] themeChips;
        FrameLayout[] colorRings;
        FrameLayout customRing;
        View customDot;
        LinearLayout customRow;
        TextView customLabel;
        TextView customHex;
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
        LinearLayout[] colorRows = new LinearLayout[2];
        for (int r = 0; r < colorRows.length; r++) {
            colorRows[r] = new LinearLayout(activity);
            colorRows[r].setOrientation(LinearLayout.HORIZONTAL);
            colorRows[r].setGravity(Gravity.CENTER_VERTICAL);
            box.addView(colorRows[r], dialogLp(r == 0 ? 2 : 2));
        }
        int perRow = (ThemeColors.IDS.length + colorRows.length - 1) / colorRows.length;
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
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Glass.dp(activity, 46), 1f);
            colorRows[i / perRow].addView(cell, lp);
            ui.colorRings[i] = ring;
        }

        // v1.16 自定义颜色行
        ui.customRow = new LinearLayout(activity);
        ui.customRow.setOrientation(LinearLayout.HORIZONTAL);
        ui.customRow.setGravity(Gravity.CENTER_VERTICAL);
        ui.customRow.setPadding(Glass.dp(activity, 10), Glass.dp(activity, 4), Glass.dp(activity, 12), Glass.dp(activity, 4));
        ui.customRing = new FrameLayout(activity);
        ui.customDot = new View(activity);
        ui.customRing.addView(ui.customDot, new FrameLayout.LayoutParams(Glass.dp(activity, 16), Glass.dp(activity, 16), Gravity.CENTER));
        ui.customRow.addView(ui.customRing, new LinearLayout.LayoutParams(Glass.dp(activity, 30), Glass.dp(activity, 30)));
        ui.customLabel = new TextView(activity);
        ui.customLabel.setText("自定义颜色");
        ui.customLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Glass.dp(activity, 8);
        ui.customRow.addView(ui.customLabel, clp);
        ui.customHex = new TextView(activity);
        ui.customHex.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        ui.customRow.addView(ui.customHex);
        ui.customRow.setOnClickListener(v -> showCustomColorDialog(ui));
        box.addView(ui.customRow, dialogLp(6));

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
        // 自定义颜色行：未选中时显示彩虹色点（表示可任选），选中时显示当前自定义色
        int customColor = ThemeColors.custom();
        boolean customSel = ThemeColors.isCustom(curColor);
        int customDotColor = customSel ? customColor : ThemeColors.swatchOf(curColor);
        if (ui.customRing != null) {
            styleColorRing(ui.customRing, customDotColor, customSel);
        }
        if (ui.customDot != null) {
            ui.customDot.setBackground(customSel ? circle(customColor) : rainbowCircle());
        }
        if (ui.customRow != null) {
            GradientDrawable rowBg = new GradientDrawable();
            rowBg.setShape(GradientDrawable.RECTANGLE);
            rowBg.setCornerRadius(Glass.dp(activity, 14));
            rowBg.setColor(customSel ? container : 0x00000000);
            ui.customRow.setBackground(rowBg);
        }
        if (ui.customLabel != null) ui.customLabel.setTextColor(customSel ? onContainer : primaryText);
        if (ui.customHex != null) {
            ui.customHex.setTextColor(customSel ? onContainer : inactive);
            ui.customHex.setText(customSel ? ThemeColors.hex(customColor) : "选色");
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

    /** v1.16 自定义颜色选择器（v1.20 支持直接输入 #RRGGBB）：色相/饱和度/明度滑块 + 输入框 + 圆形预览。 */
    private void showCustomColorDialog(ThemeDialogUi ui) {
        String curId = ThemeManager.colorOf(activity);
        int start = (ThemeColors.isCustom(curId) ? ThemeColors.custom() : ThemeColors.swatchOf(curId)) | 0xFF000000;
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
                .setTitle("自定义颜色")
                .setView(box)
                .setPositiveButton("使用此颜色", (d, w) -> {
                    int color = Color.HSVToColor(hsv);
                    selectCustomColor(color);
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

    /** v1.16：使用自定义颜色（色相/饱和度/明度推导整套调色板）。 */
    private void selectCustomColor(int argb) {
        int c = 0xFF000000 | (argb & 0x00FFFFFF);
        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Activity.MODE_PRIVATE);
        sp.edit().putString(ThemeColors.PREF_KEY, ThemeColors.CUSTOM)
                .putInt(ThemeColors.PREF_CUSTOM_KEY, c).apply();
        ThemeColors.setCustom(c);
        refreshWidgets();
        Toast.makeText(activity, "已切换颜色：" + colorLabel(ThemeColors.CUSTOM), Toast.LENGTH_SHORT).show();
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
