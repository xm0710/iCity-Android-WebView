package com.icity.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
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
 * 软件更新（v1.9 改为设置 →「软件更新」二级页面，不再弹窗）：
 * - check：按所选更新源从 GitHub Releases 检查新版本，异步回调；
 * - autoCheck：启动时静默检查（6 小时限频），只缓存最新版本与公告，不弹任何对话框；
 * - download：镜像/直连候选逐条尝试下载 icity.apk，进度回调，完成后校验 SHA-256；
 * - install：调起系统安装器（纯原生实现，不依赖 AndroidX）。
 * 纯原生实现（HttpURLConnection + 自建 UpdateFileProvider）。
 */
public final class Updater {

    private static final String TAG = "iCityUpdater";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String KEY_LAST_AUTO_CHECK = "update_last_auto_check";
    private static final long AUTO_CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000; // 自动检查最多 6 小时一次

    // 缓存最近一次检查到的最新版本与公告（软件更新页离线也能先展示公告）
    private static final String KEY_CACHE_TAG = "update_cache_tag";
    private static final String KEY_CACHE_NOTES = "update_cache_notes";
    private static final String KEY_CACHE_URL = "update_cache_url";
    private static final String KEY_CACHE_SHA = "update_cache_sha";

    private Updater() {
    }

    public static String currentVersionName(Context c) {
        try {
            android.content.pm.PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionName == null ? "" : pi.versionName;
        } catch (Exception e) {
            return "";
        }
    }

    public static int currentVersionCode(Context c) {
        try {
            android.content.pm.PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return (int) pi.getLongVersionCode();
            }
            return pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    // ===== 更新源 =====

    public static String getSource(Context c) {
        SharedPreferences sp = c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        return sp.getString(UpdateChecker.SOURCE_ID_KEY, UpdateChecker.SOURCE_AUTO);
    }

    public static void setSource(Context c, String sourceId) {
        c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE).edit()
                .putString(UpdateChecker.SOURCE_ID_KEY, UpdateChecker.sourceById(sourceId).id).apply();
    }

    public static String sourceLabel(Context c) {
        return UpdateChecker.sourceById(getSource(c)).label;
    }

    // ===== 检查更新 =====

    /** 检查结果（主线程回调）。 */
    public static final class CheckResult {
        public final boolean ok;
        public final String error;
        public final UpdateChecker.Release release;
        public final String currentVersion;
        public final boolean hasUpdate;

        CheckResult(boolean ok, String error, UpdateChecker.Release release,
                    String currentVersion, boolean hasUpdate) {
            this.ok = ok;
            this.error = error;
            this.release = release;
            this.currentVersion = currentVersion;
            this.hasUpdate = hasUpdate;
        }
    }

    public interface CheckCallback {
        void onResult(CheckResult result);
    }

    /** 检查更新过程进度（主线程回调，用于更新页显示当前正在尝试的源）。 */
    public interface CheckProgress {
        void onProgress(String message);
    }

    /** 异步检查更新（按所选更新源）；成功时缓存最新版本与公告。 */
    public static void check(final Context ctx, final String sourceId, final CheckCallback cb) {
        check(ctx, sourceId, null, cb);
    }

    /** 异步检查更新（带进度回调：逐个候选源尝试时告知当前源）。 */
    public static void check(final Context ctx, final String sourceId,
                             final CheckProgress progress, final CheckCallback cb) {
        final Context app = ctx.getApplicationContext();
        final String cur = currentVersionName(app);
        new Thread(() -> {
            CheckResult result;
            try {
                if (progress != null) MAIN.post(() -> progress.onProgress("正在检查更新…"));
                String json = fetchReleases(sourceId, progress);
                if (progress != null) MAIN.post(() -> progress.onProgress("已获取版本信息，正在解析…"));
                UpdateChecker.Release rel = UpdateChecker.pickBest(json);
                boolean has = rel != null && rel.version > UpdateChecker.parseVersion(cur);
                if (rel != null) cacheRelease(app, rel);
                result = new CheckResult(true, null, rel, cur, has);
            } catch (Exception e) {
                result = new CheckResult(false, "检查更新失败，请检查网络", null, cur, false);
            }
            final CheckResult r = result;
            MAIN.post(() -> {
                if (cb != null) cb.onResult(r);
            });
        }).start();
    }

    /** 启动时静默检查（每 6 小时最多一次）：只更新缓存，不弹窗、不打断用户。 */
    public static void autoCheck(final Activity activity) {
        if (activity == null) return;
        final Context app = activity.getApplicationContext();
        SharedPreferences sp = app.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        long last = sp.getLong(KEY_LAST_AUTO_CHECK, 0L);
        long now = System.currentTimeMillis();
        if (now - last < AUTO_CHECK_INTERVAL_MS) return;
        sp.edit().putLong(KEY_LAST_AUTO_CHECK, now).apply();
        check(app, getSource(app), null);
    }

    private static void cacheRelease(Context c, UpdateChecker.Release rel) {
        c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_CACHE_TAG, rel.tag)
                .putString(KEY_CACHE_NOTES, rel.notes)
                .putString(KEY_CACHE_URL, rel.apkUrl)
                .putString(KEY_CACHE_SHA, rel.sha)
                .apply();
    }

    /** 最近一次检查到的最新 Release（仅本地缓存，可离线读取）；没有则返回 null。 */
    public static UpdateChecker.Release cachedRelease(Context c) {
        SharedPreferences sp = c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        String tag = sp.getString(KEY_CACHE_TAG, "");
        if (tag.isEmpty()) return null;
        UpdateChecker.Release r = new UpdateChecker.Release();
        r.tag = tag;
        r.version = UpdateChecker.parseVersion(tag);
        r.notes = sp.getString(KEY_CACHE_NOTES, "");
        r.apkUrl = sp.getString(KEY_CACHE_URL, "");
        r.sha = sp.getString(KEY_CACHE_SHA, "");
        return r;
    }

    public static String cachedTag(Context c) {
        return c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE)
                .getString(KEY_CACHE_TAG, "");
    }

    public static String cachedNotes(Context c) {
        return c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE)
                .getString(KEY_CACHE_NOTES, "");
    }

    /** 缓存的最新版本是否比当前安装版本新。 */
    public static boolean hasCachedUpdate(Context c) {
        String tag = cachedTag(c);
        if (tag == null || tag.isEmpty()) return false;
        return UpdateChecker.parseVersion(tag) > UpdateChecker.parseVersion(currentVersionName(c));
    }

    // ===== 下载并校验 =====

    public static final class DownloadResult {
        public final boolean ok;
        public final String error;

        DownloadResult(boolean ok, String error) {
            this.ok = ok;
            this.error = error;
        }
    }

    public interface DownloadCallback {
        void onProgress(int pct, long done, long total);

        void onComplete(DownloadResult result);
    }

    /**
     * 后台下载所选版本 APK：按所选更新源的候选地址顺序尝试（镜像优先、直连兜底），
     * 下载完成校验 SHA-256（公告带 SHA 时）；所有回调都在主线程。
     */
    public static void download(final Context ctx, final UpdateChecker.Release rel,
                                final String sourceId, final DownloadCallback cb) {
        final Context app = ctx.getApplicationContext();
        new Thread(() -> {
            File dir = new File(app.getCacheDir(), "update");
            if (!dir.exists()) dir.mkdirs();
            final File out = new File(dir, UpdateFileProvider.APK_NAME);
            boolean ok = false;
            for (final String cand : UpdateChecker.candidatesFor(sourceId, rel.apkUrl)) {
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
                                final long d = done, t = total;
                                MAIN.post(() -> {
                                    if (cb != null) cb.onProgress(pct, d, t);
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
                    if (cb != null) cb.onComplete(new DownloadResult(false, "下载失败，请检查网络后重试"));
                });
                return;
            }
            try {
                if (rel.sha != null && !rel.sha.isEmpty()) {
                    String actual = sha256(out);
                    if (!actual.equalsIgnoreCase(rel.sha)) {
                        out.delete();
                        MAIN.post(() -> {
                            if (cb != null) cb.onComplete(new DownloadResult(false, "安装包校验失败，请重试"));
                        });
                        return;
                    }
                }
                MAIN.post(() -> {
                    if (cb != null) cb.onComplete(new DownloadResult(true, null));
                });
            } catch (Exception e) {
                if (out.exists()) out.delete();
                MAIN.post(() -> {
                    if (cb != null) cb.onComplete(new DownloadResult(false, "安装包校验失败，请重试"));
                });
            }
        }).start();
    }

    /** 调起系统安装器（需要「安装未知应用」权限时引导到系统设置）。 */
    public static void install(final Activity activity) {
        if (activity == null || activity.isFinishing()) return;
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

    /** 按指定更新源拉取 Releases JSON（候选逐条尝试，任意一条成功即返回；逐条回调进度）。 */
    private static String fetchReleases(String sourceId, final CheckProgress progress) throws Exception {
        String[] cands = UpdateChecker.candidatesFor(sourceId, UpdateChecker.RELEASES_API);
        Exception last = null;
        for (int i = 0; i < cands.length; i++) {
            final String url = cands[i];
            final int idx = i + 1, total = cands.length;
            if (progress != null) {
                final String host = hostOf(url);
                MAIN.post(() -> progress.onProgress("正在检查更新…（" + host + "，第 " + idx + "/" + total + " 个源）"));
            }
            try {
                String json = httpGetString(url);
                if (json != null && json.trim().startsWith("[")) return json;
            } catch (Exception e) {
                last = e;
            }
        }
        throw last != null ? last : new Exception("releases fetch failed");
    }

    private static String hostOf(String url) {
        try {
            String h = new java.net.URL(url).getHost();
            return h == null ? url : h;
        } catch (Exception e) {
            return url;
        }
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
