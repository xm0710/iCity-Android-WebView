package com.icity.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputFilter;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * 软件更新：从 GitHub Releases 检查新版本 → 弹公告 → 下载 APK → 校验 SHA-256 → 调系统安装器。
 * 纯原生实现（HttpURLConnection + 自建 UpdateFileProvider），不依赖 AndroidX。
 */
public final class Updater {

    private static final String TAG = "iCityUpdater";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String KEY_LAST_AUTO_CHECK = "update_last_auto_check";
    private static final long AUTO_CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000; // 自动检查最多 6 小时一次

    private Updater() {
    }

    public static String currentVersionName(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionName == null ? "" : pi.versionName;
        } catch (Exception e) {
            return "";
        }
    }

    public static int currentVersionCode(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return (int) pi.getLongVersionCode();
            }
            return pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * 检查更新并弹窗。
     * @param manual true = 用户点了「软件更新」（无更新/失败也要有提示）；
     *               false = 启动时静默检查（仅在发现新版本时弹窗）。
     */
    public static void promptIfNew(final Activity activity, final boolean manual) {
        if (activity == null || activity.isFinishing()) return;
        final String cur = currentVersionName(activity);
        new Thread(() -> {
            try {
                String json = fetchReleases();
                final UpdateChecker.Release rel = UpdateChecker.pickBest(json);
                final boolean hasUpdate = rel != null
                        && rel.version > UpdateChecker.parseVersion(cur);
                MAIN.post(() -> {
                    if (activity.isFinishing()) return;
                    if (hasUpdate) {
                        showUpdateDialog(activity, rel, cur);
                    } else if (manual) {
                        new AlertDialog.Builder(activity)
                                .setTitle("软件更新")
                                .setMessage(rel == null
                                        ? "检查更新失败：仓库暂无可用版本"
                                        : "当前已是最新版本（" + cur + "）")
                                .setPositiveButton("知道了", null)
                                .show();
                    }
                });
            } catch (Exception e) {
                MAIN.post(() -> {
                    if (manual && !activity.isFinishing()) {
                        Toast.makeText(activity, "检查更新失败，请检查网络", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    /** 启动时静默检查（每 6 小时最多一次，有新版才弹窗） */
    public static void autoCheck(final Activity activity) {
        if (activity == null) return;
        SharedPreferences sp = activity.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        long last = sp.getLong(KEY_LAST_AUTO_CHECK, 0L);
        long now = System.currentTimeMillis();
        if (now - last < AUTO_CHECK_INTERVAL_MS) return;
        sp.edit().putLong(KEY_LAST_AUTO_CHECK, now).apply();
        promptIfNew(activity, false);
    }

    private static void showUpdateDialog(final Activity activity,
                                         final UpdateChecker.Release rel, String cur) {
        String msg = "当前版本：" + cur + "\n最新版本：" + rel.tag.replaceFirst("^[vV]", "") + "\n\n"
                + (rel.notes.isEmpty() ? "发现新版本，是否立即更新？" : rel.notes);
        new AlertDialog.Builder(activity)
                .setTitle("发现新版本 " + rel.tag)
                .setMessage(msg)
                .setPositiveButton("立即更新", (d, w) -> downloadAndInstall(activity, rel))
                .setNegativeButton("稍后再说", null)
                .show();
    }

    private static void downloadAndInstall(final Activity activity, final UpdateChecker.Release rel) {
        final LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 22,
                activity.getResources().getDisplayMetrics());
        box.setPadding(pad, pad, pad, pad * 2 / 3);

        final TextView tip = new TextView(activity);
        tip.setText("正在通过镜像下载…");
        tip.setTextSize(14f);
        box.addView(tip);

        final ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = pad / 2;
        bar.setLayoutParams(lp);
        box.addView(bar);

        final AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle("正在下载 " + rel.tag)
                .setView(box)
                .setCancelable(false)
                .create();
        dlg.show();

        new Thread(() -> {
            File dir = new File(activity.getCacheDir(), "update");
            if (!dir.exists()) dir.mkdirs();
            final File out = new File(dir, UpdateFileProvider.APK_NAME);
            // 镜像优先、直连兜底：逐条尝试，直到有一条下完
            boolean ok = false;
            for (final String cand : UpdateChecker.mirrorCandidates(rel.apkUrl)) {
                HttpURLConnection conn = null;
                try {
                    conn = open(cand);
                    long total = conn.getContentLength();
                    try (InputStream in = conn.getInputStream();
                         FileOutputStream fos = new FileOutputStream(out)) {
                        byte[] buf = new byte[8192];
                        int n;
                        long done = 0;
                        int lastPct = -1;
                        while ((n = in.read(buf)) > 0) {
                            fos.write(buf, 0, n);
                            done += n;
                            final int pct = total > 0 ? (int) (done * 100 / total) : 0;
                            if (pct != lastPct) {
                                lastPct = pct;
                                MAIN.post(() -> {
                                    bar.setProgress(pct);
                                    tip.setText("已下载 " + pct + "%");
                                });
                            }
                        }
                    }
                    ok = true;
                    break;
                } catch (Exception e) {
                    if (out.exists()) out.delete();
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }
            if (!ok) {
                if (out.exists()) out.delete();
                MAIN.post(() -> {
                    if (dlg.isShowing()) dlg.dismiss();
                    Toast.makeText(activity, "下载失败，请检查网络", Toast.LENGTH_SHORT).show();
                });
                return;
            }
            try {
                if (!rel.sha.isEmpty()) {
                    String actual = sha256(out);
                    if (!actual.equalsIgnoreCase(rel.sha)) {
                        out.delete();
                        MAIN.post(() -> {
                            if (!dlg.isShowing()) return;
                            dlg.dismiss();
                            Toast.makeText(activity, "安装包校验失败，请重试", Toast.LENGTH_LONG).show();
                        });
                        return;
                    }
                }
                MAIN.post(() -> {
                    if (dlg.isShowing()) dlg.dismiss();
                    install(activity);
                });
            } catch (Exception e) {
                if (out.exists()) out.delete();
                MAIN.post(() -> {
                    if (dlg.isShowing()) dlg.dismiss();
                    Toast.makeText(activity, "安装包校验失败，请重试", Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private static void install(final Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            boolean allowed = activity.getPackageManager().canRequestPackageInstalls();
            if (!allowed) {
                Toast.makeText(activity, "请允许 iCity 安装未知应用后重试", Toast.LENGTH_LONG).show();
                try {
                    activity.startActivity(new Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + activity.getPackageName())));
                } catch (Exception ignored) {
                }
                return;
            }
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(UpdateFileProvider.apkUri(),
                    "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(activity, "无法启动安装程序", Toast.LENGTH_SHORT).show();
        }
    }

    // ===== 网络与校验 =====

    /** 镜像优先拉取 Releases JSON（任意一条成功即返回），全部失败抛异常。 */
    private static String fetchReleases() throws Exception {
        Exception last = null;
        for (String url : UpdateChecker.mirrorCandidates(UpdateChecker.RELEASES_API)) {
            try {
                String json = httpGetString(url);
                if (json != null && json.trim().startsWith("[")) return json;
            } catch (Exception e) {
                last = e;
            }
        }
        throw last != null ? last : new Exception("releases fetch failed");
    }

    private static HttpURLConnection open(String urlStr) throws Exception {
        String current = urlStr;
        for (int redirect = 0; redirect < 5; redirect++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(20000);
            conn.setRequestProperty("User-Agent", "iCity-Updater");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null) throw new Exception("redirect without Location");
                current = loc.startsWith("http") ? loc : new URL(new URL(current), loc).toString();
                continue;
            }
            if (code != 200) {
                conn.disconnect();
                throw new Exception("HTTP " + code);
            }
            return conn;
        }
        throw new Exception("too many redirects");
    }

    private static String httpGetString(String urlStr) throws Exception {
        HttpURLConnection conn = open(urlStr);
        try {
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append('\n');
            }
            return sb.toString();
        } finally {
            conn.disconnect();
        }
    }

    private static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
