package com.icity.app;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.UnderlineSpan;
import android.text.style.URLSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * 软件更新二级页面（v1.9：原设置页「软件更新」弹窗改为二级页面）：
 * - 第一块卡片：更新区域 —— 当前版本 / 状态、选择更新源、检查更新、下载并安装、下载进度；
 * - 第二块卡片：更新公告 —— 用 {@link MarkdownNotes} 解析 GitHub Release 正文并渲染 Markdown 格式。
 * 进入页面自动检查一次；不弹更新提示框。返回走统一 pop 反向转场。
 */
public class UpdateActivity extends NavActivity {

    private TextView currentView, statusView, sourceValue, btnCheck, btnDownload, progressText;
    private ProgressBar progressBar;
    private ProgressBar checkProgress;
    private View progressBox;
    private LinearLayout notesBox;

    private boolean checking;
    private boolean downloading;
    private UpdateChecker.Release pendingRelease;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_update);
        installPopBack();
        Glass.tintAccentTree(this, findViewById(android.R.id.content));

        findViewById(R.id.update_root).setBackground(Glass.page(this));
        findViewById(R.id.update_back).setOnClickListener(v -> NavTransitions.pop(this));

        currentView = findViewById(R.id.update_current);
        statusView = findViewById(R.id.update_status);
        sourceValue = findViewById(R.id.update_source_value);
        btnCheck = findViewById(R.id.btn_check_update);
        btnDownload = findViewById(R.id.btn_download_update);
        progressBar = findViewById(R.id.update_progress);
        checkProgress = findViewById(R.id.update_check_progress);
        progressText = findViewById(R.id.update_progress_text);
        progressBox = findViewById(R.id.update_progress_box);
        notesBox = findViewById(R.id.update_notes);

        btnCheck.setBackground(Glass.button(this));
        btnCheck.setTextColor(0xFFFFFFFF);
        btnDownload.setBackground(Glass.ghostButton(this));
        btnDownload.setTextColor(Glass.accent(this));
        attachPressFeedback(btnCheck);
        attachPressFeedback(btnDownload);

        currentView.setText("当前版本 " + Updater.currentVersionName(this));
        sourceValue.setText(Updater.sourceLabel(this));

        findViewById(R.id.row_update_source).setOnClickListener(v -> showSourceDialog());
        btnCheck.setOnClickListener(v -> checkNow(false));
        btnDownload.setOnClickListener(v -> startDownload());

        // 先用本地缓存的最新公告/版本占位（无网络也能看到上次公告），再自动检查一次
        String cachedNotes = Updater.cachedNotes(this);
        renderNotes(cachedNotes);
        UpdateChecker.Release cached = Updater.cachedRelease(this);
        if (cached != null && Updater.hasCachedUpdate(this)) {
            pendingRelease = cached;
            statusView.setText("发现新版本 " + cached.tag + "（当前 " + Updater.currentVersionName(this) + "）");
            btnDownload.setText("下载并安装 " + cached.tag);
            btnDownload.setVisibility(View.VISIBLE);
        }
        checkNow(true);
    }

    private boolean invalid() {
        return isFinishing() || (Build.VERSION.SDK_INT >= 17 && isDestroyed());
    }

    // ===== 更新源选择 =====

    private void showSourceDialog() {
        if (downloading) {
            Toast.makeText(this, "正在下载，请稍候再切换更新源", Toast.LENGTH_SHORT).show();
            return;
        }
        if (checking) {
            Toast.makeText(this, "正在检查更新，请稍候…", Toast.LENGTH_SHORT).show();
            return;
        }
        final UpdateChecker.Source[] sources = UpdateChecker.SOURCES;
        String[] labels = new String[sources.length];
        int checked = 0;
        String current = Updater.getSource(this);
        for (int i = 0; i < sources.length; i++) {
            labels[i] = sources[i].label;
            if (sources[i].id.equals(current)) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("选择更新源")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    Updater.setSource(this, sources[which].id);
                    sourceValue.setText(sources[which].label);
                    pendingRelease = null;
                    btnDownload.setVisibility(View.GONE);
                    progressBox.setVisibility(View.GONE);
                    checkNow(false);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ===== 检查更新 =====

    private void checkNow(final boolean silent) {
        if (checking) {
            if (!silent) Toast.makeText(this, "正在检查更新，请稍候…", Toast.LENGTH_SHORT).show();
            return;
        }
        if (downloading) {
            if (!silent) Toast.makeText(this, "正在下载更新，请稍候…", Toast.LENGTH_SHORT).show();
            return;
        }
        checking = true;
        setCheckUi(true, "正在检查更新…");

        Updater.check(this, Updater.getSource(this),
                msg -> {
                    if (invalid() || !checking) return;
                    statusView.setText(msg);
                },
                result -> {
                    if (invalid()) return;
                    checking = false;
                    setCheckUi(false, null);
                    if (!result.ok) {
                        statusView.setText(pendingRelease != null
                                ? "检查更新失败，显示上次缓存（" + pendingRelease.tag + "）" : result.error);
                        if (!silent) Toast.makeText(this, result.error, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    UpdateChecker.Release rel = result.release;
                    if (rel == null) {
                        pendingRelease = null;
                        btnDownload.setVisibility(View.GONE);
                        statusView.setText("仓库暂无可用版本");
                        if (!silent) Toast.makeText(this, "仓库暂无可用版本", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    renderNotes(rel.notes);
                    if (result.hasUpdate) {
                        pendingRelease = rel;
                        statusView.setText("发现新版本 " + rel.tag + "（当前 " + result.currentVersion + "）");
                        btnDownload.setText("下载并安装 " + rel.tag);
                        btnDownload.setVisibility(View.VISIBLE);
                        if (!silent) {
                            M3.pop(statusView);
                            Toast.makeText(this, "发现新版本 " + rel.tag, Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        pendingRelease = null;
                        statusView.setText("当前已是最新版本（" + result.currentVersion + "）");
                        btnDownload.setVisibility(View.GONE);
                        if (!silent) {
                            M3.pop(statusView);
                            Toast.makeText(this, "当前已是最新版本", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
    }

    /** 检查更新按钮/进度条状态：检查中显示不确定进度条并改写按钮文案，结束后恢复。 */
    private void setCheckUi(boolean on, String status) {
        if (checkProgress != null) checkProgress.setVisibility(on ? View.VISIBLE : View.GONE);
        btnCheck.setText(on ? "正在检查更新…" : "检查更新");
        btnCheck.setAlpha(on ? 0.72f : 1f);
        if (status != null && statusView != null) statusView.setText(status);
    }

    /** 按下缩放 + 背景涟漪反馈（不拦截点击，返回 false 交给按钮自身处理）。 */
    private static void attachPressFeedback(final View v) {
        if (v == null) return;
        v.setOnTouchListener((view, ev) -> {
            int action = ev.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_DOWN) {
                view.animate().cancel();
                view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(80).start();
            } else if (action == android.view.MotionEvent.ACTION_UP
                    || action == android.view.MotionEvent.ACTION_CANCEL) {
                view.animate().cancel();
                view.animate().scaleX(1f).scaleY(1f).setDuration(150).start();
            }
            return false;
        });
    }

    // ===== 下载并安装 =====

    private void startDownload() {
        if (downloading || pendingRelease == null) return;
        if (checking) {
            Toast.makeText(this, "正在检查更新，请稍候…", Toast.LENGTH_SHORT).show();
            return;
        }
        final UpdateChecker.Release rel = pendingRelease;
        downloading = true;
        btnCheck.setAlpha(0.6f);
        btnDownload.setEnabled(false);
        btnDownload.setAlpha(0.6f);
        progressBox.setVisibility(View.VISIBLE);
        progressBar.setProgress(0);
        progressText.setText("准备下载 " + rel.tag + "…");
        statusView.setText("正在下载 " + rel.tag + "…");

        Updater.download(this, rel, Updater.getSource(this), new Updater.DownloadCallback() {
            @Override
            public void onProgress(int pct, long done, long total) {
                if (invalid()) return;
                progressBar.setProgress(pct);
                if (total > 0) {
                    progressText.setText("已下载 " + pct + "%（" + readable(done) + " / " + readable(total) + "）");
                } else {
                    progressText.setText("已下载 " + pct + "%（" + readable(done) + "）");
                }
            }

            @Override
            public void onComplete(Updater.DownloadResult r) {
                if (invalid()) return;
                downloading = false;
                btnCheck.setAlpha(1f);
                btnDownload.setEnabled(true);
                btnDownload.setAlpha(1f);
                if (r.ok) {
                    progressBar.setProgress(100);
                    progressText.setText("已下载 100%，校验通过，正在调起安装…");
                    statusView.setText("下载完成 " + rel.tag);
                    Updater.install(UpdateActivity.this);
                } else {
                    progressBox.setVisibility(View.GONE);
                    statusView.setText(r.error);
                    Toast.makeText(UpdateActivity.this, r.error, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private static String readable(long bytes) {
        if (bytes <= 0) return "0 KB";
        if (bytes < 1024 * 1024) return String.format("%.0f KB", bytes / 1024f);
        return String.format("%.2f MB", bytes / (1024f * 1024f));
    }

    // ===== 更新公告 Markdown 渲染 =====

    private void renderNotes(String md) {
        notesBox.removeAllViews();
        int primary = Glass.textPrimary(this);
        int secondary = Glass.textSecondary(this);
        int accent = Glass.accent(this);
        List<MarkdownNotes.Block> blocks = MarkdownNotes.parse(md);
        if (blocks.isEmpty()) {
            notesBox.addView(plain("暂无更新公告，检查更新后显示最新版本说明", 13, secondary));
            return;
        }
        // 公告正文以「更新公告」开头，卡片标题已有同名文案，这里跳过首段避免重复显示
        int start = 0;
        if (blocks.get(0).type == MarkdownNotes.Type.PARAGRAPH
                && "更新公告".equals(blocks.get(0).text.trim())) {
            start = 1;
        }
        for (int i = start; i < blocks.size(); i++) {
            MarkdownNotes.Block b = blocks.get(i);
            switch (b.type) {
                case H1:
                    notesBox.addView(heading(b.text, 19, primary, accent, 14));
                    break;
                case H2:
                    notesBox.addView(heading(b.text, 16, primary, accent, 14));
                    break;
                case H3:
                    notesBox.addView(heading(b.text, 14, primary, accent, 10));
                    break;
                case QUOTE:
                    notesBox.addView(quote(b.text, secondary));
                    break;
                case BULLET:
                    notesBox.addView(listItem(b, false, primary, secondary, accent));
                    break;
                case NUMBERED:
                    notesBox.addView(listItem(b, true, primary, secondary, accent));
                    break;
                case CODE:
                    notesBox.addView(code(b.text, primary));
                    break;
                case RULE:
                    notesBox.addView(rule());
                    break;
                case PARAGRAPH:
                default: {
                    TextView p = rich(b.text, 13, secondary, accent);
                    p.setLineSpacing(Glass.dp(this, 2), 1f);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lp.topMargin = Glass.dp(this, 8);
                    notesBox.addView(p, lp);
                }
            }
        }
    }

    private TextView plain(String text, float sizeSp, int color) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        return tv;
    }

    private TextView rich(String text, float sizeSp, int color, int accent) {
        TextView tv = plain("", sizeSp, color);
        tv.setText(inline(text, accent));
        if (text != null && text.contains("](")) {
            tv.setMovementMethod(LinkMovementMethod.getInstance());
            tv.setHighlightColor(0x00000000);
        }
        return tv;
    }

    private TextView heading(String text, float sizeSp, int color, int accent, int marginTopDp) {
        TextView tv = plain("", sizeSp, color);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setText(inline(text, accent));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Glass.dp(this, marginTopDp);
        tv.setLayoutParams(lp);
        return tv;
    }

    private View quote(String text, int secondary) {
        TextView tv = plain("", 13, secondary);
        tv.setTypeface(Typeface.DEFAULT, Typeface.ITALIC);
        tv.setText(inline(text, secondary));
        tv.setLineSpacing(Glass.dp(this, 2), 1f);
        int pad = Glass.dp(this, 12);
        tv.setPadding(pad, Glass.dp(this, 9), pad, Glass.dp(this, 9));
        tv.setBackground(Glass.field(this));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Glass.dp(this, 10);
        tv.setLayoutParams(lp);
        return tv;
    }

    private View listItem(MarkdownNotes.Block b, boolean numbered, int primary, int secondary, int accent) {
        String marker = "•";
        String body = b.text;
        if (numbered) {
            int sp = body.indexOf(' ');
            if (sp > 0) {
                marker = body.substring(0, sp);
                body = body.substring(sp + 1).trim();
            } else if (b.text.length() <= 3) {
                marker = b.text;
                body = "";
            }
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = Glass.dp(this, 6);
        rowLp.leftMargin = Glass.dp(this, b.level * 14);
        row.setLayoutParams(rowLp);

        TextView mk = plain(marker, 13, accent);
        mk.setTypeface(Typeface.DEFAULT_BOLD);
        mk.setGravity(Gravity.CENTER_HORIZONTAL);
        mk.setMinWidth(Glass.dp(this, 18));
        row.addView(mk, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView tv = rich(body, 13, primary, accent);
        tv.setLineSpacing(Glass.dp(this, 2), 1f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Glass.dp(this, 6);
        row.addView(tv, tlp);
        return row;
    }

    private View code(String text, int primary) {
        TextView tv = plain(text, 12, primary);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setLineSpacing(Glass.dp(this, 2), 1f);
        int pad = Glass.dp(this, 12);
        tv.setPadding(pad, pad, pad, pad);
        tv.setBackground(Glass.field(this));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Glass.dp(this, 10);
        tv.setLayoutParams(lp);
        return tv;
    }

    private View rule() {
        View v = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Glass.attr(this, R.attr.icityDivider, 0xFFE0E0E0));
        v.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Glass.dp(this, 1));
        lp.topMargin = Glass.dp(this, 10);
        lp.bottomMargin = Glass.dp(this, 4);
        v.setLayoutParams(lp);
        return v;
    }

    /** 行内 Markdown：**加粗** / `代码` / [文字](链接) / *斜体*。 */
    static CharSequence inline(String raw, int accent) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        String s = raw == null ? "" : raw;
        int i = 0;
        while (i < s.length()) {
            if (s.startsWith("**", i)) {
                int end = s.indexOf("**", i + 2);
                if (end > i + 2) {
                    int start = sb.length();
                    sb.append(s, i + 2, end);
                    sb.setSpan(new StyleSpan(Typeface.BOLD), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 2;
                    continue;
                }
            }
            char c = s.charAt(i);
            if (c == '`') {
                int end = s.indexOf('`', i + 1);
                if (end > i + 1) {
                    int start = sb.length();
                    sb.append(s, i + 1, end);
                    int e = sb.length();
                    sb.setSpan(new TypefaceSpan("monospace"), start, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new RelativeSizeSpan(0.92f), start, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new ForegroundColorSpan(accent), start, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 1;
                    continue;
                }
            }
            if (c == '[') {
                int mid = s.indexOf("](", i + 1);
                if (mid > i) {
                    int end = s.indexOf(')', mid + 2);
                    if (end > mid + 2) {
                        String label = s.substring(i + 1, mid);
                        String url = s.substring(mid + 2, end);
                        int start = sb.length();
                        sb.append(label);
                        int e = sb.length();
                        sb.setSpan(new URLSpan(url), start, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        sb.setSpan(new ForegroundColorSpan(accent), start, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        sb.setSpan(new UnderlineSpan(), start, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        i = end + 1;
                        continue;
                    }
                }
            }
            if (c == '*' && i + 1 < s.length() && s.charAt(i + 1) != ' ') {
                int end = s.indexOf('*', i + 1);
                if (end > i + 1) {
                    int start = sb.length();
                    sb.append(s, i + 1, end);
                    sb.setSpan(new StyleSpan(Typeface.ITALIC), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 1;
                    continue;
                }
            }
            sb.append(c);
            i++;
        }
        return sb;
    }
}
