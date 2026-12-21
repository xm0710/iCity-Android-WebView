package com.icity.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.webkit.CookieManager;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 日记图片加载器（v1.13）：内存 LruCache + 磁盘缓存（cacheDir/diary_img）+ 下采样解码，
 * 不依赖第三方图片库。同一 ImageView 复用（tag 记录当前 URL）避免异步回调错位；
 * 返回的 Bitmap 可直接用于详情网格、全屏查看与圆角裁剪。
 */
public final class ImageLoader {

    private static final int MEM_BYTES = 16 * 1024 * 1024;
    private static final LruCache<String, Bitmap> MEM =
            new LruCache<String, Bitmap>(MEM_BYTES) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return value == null ? 0 : value.getByteCount();
                }
            };
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public interface Callback {
        /** bm 为 null 表示加载失败；fromCache 表示命中内存/磁盘缓存（不需要播放"加载完成"动效）。 */
        void onLoaded(Bitmap bm, boolean fromCache);
    }

    private ImageLoader() {
    }

    /** 取内存缓存（全屏查看时优先直接用）。 */
    public static Bitmap cached(String url) {
        return url == null ? null : MEM.get(url);
    }

    /**
     * 异步加载图片到 ImageView（下采样到 reqW × reqH 以内）。
     * @param reqW / reqH 目标尺寸（像素，<=0 表示不限）
     */
    public static void load(final Context ctx, final ImageView view, final String url,
                            final int reqW, final int reqH, final Callback cb) {
        if (view == null || url == null || url.trim().isEmpty()) return;
        final String key = url.trim();
        Bitmap hit = MEM.get(key);
        if (hit != null && !hit.isRecycled()) {
            view.setTag(key);
            view.setImageBitmap(hit);
            if (cb != null) cb.onLoaded(hit, true);
            return;
        }
        view.setTag(key);
        final Context app = ctx.getApplicationContext();
        POOL.execute(() -> {
            // v1.19：支持本地灵感图片（绝对路径或 file:// URI），直接解码不下载不写磁盘缓存
            boolean local = key.startsWith("/") || key.startsWith("file://");
            boolean fromDisk = !local && hasDisk(app, key);
            Bitmap bm;
            if (local) {
                String path = key.startsWith("file://") ? Uri.decode(key.substring(7)) : key;
                bm = decodeFileSampled(path, reqW, reqH);
            } else {
                bm = decodeDisk(app, key, reqW, reqH);
                if (bm == null) bm = download(app, key, reqW, reqH);
            }
            final Bitmap out = bm;
            final boolean cached = fromDisk;
            MAIN.post(() -> {
                if (out == null) {
                    if (cb != null) cb.onLoaded(null, false);
                    return;
                }
                MEM.put(key, out);
                if (key.equals(view.getTag())) view.setImageBitmap(out);
                if (cb != null) cb.onLoaded(out, cached);
            });
        });
    }

    // ===== 磁盘缓存 =====

    private static File cacheFile(Context c, String url) {
        File dir = new File(c.getCacheDir(), "diary_img");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, sha1(url) + ".img");
    }

    private static boolean hasDisk(Context c, String url) {
        File f = cacheFile(c, url);
        return f.exists() && f.length() > 0;
    }

    private static Bitmap decodeDisk(Context c, String url, int reqW, int reqH) {
        File f = cacheFile(c, url);
        if (!f.exists() || f.length() == 0) return null;
        try {
            return decodeFileSampled(f.getAbsolutePath(), reqW, reqH);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Bitmap download(Context c, String url, int reqW, int reqH) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(20000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Mobile");
            conn.setRequestProperty("Referer", "https://icity.ly/");
            String cookie = CookieManager.getInstance().getCookie("https://icity.ly");
            if (cookie != null && !cookie.isEmpty()) conn.setRequestProperty("Cookie", cookie);
            conn.connect();
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;
            InputStream in = conn.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            int total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > 12 * 1024 * 1024) break; // 单图上限 12MB
                bo.write(buf, 0, n);
            }
            in.close();
            if (total == 0 || total > 12 * 1024 * 1024) return null;
            byte[] data = bo.toByteArray();
            File f = cacheFile(c, url);
            File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
            FileOutputStream fos = new FileOutputStream(tmp);
            try {
                fos.write(data);
                fos.flush();
            } finally {
                fos.close();
            }
            if (tmp.exists()) {
                if (f.exists()) f.delete();
                if (!tmp.renameTo(f)) tmp.delete();
            }
            return decodeByteArraySampled(data, reqW, reqH);
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static Bitmap decodeFileSampled(String path, int reqW, int reqH) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH);
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(path, opts);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Bitmap decodeByteArraySampled(byte[] data, int reqW, int reqH) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH);
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeByteArray(data, 0, data.length, opts);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int sampleSize(int w, int h, int reqW, int reqH) {
        int s = 1;
        if (reqW <= 0 && reqH <= 0) return s;
        while (true) {
            int halfW = w / (s * 2);
            int halfH = h / (s * 2);
            boolean okW = reqW <= 0 || halfW >= reqW;
            boolean okH = reqH <= 0 || halfH >= reqH;
            if (okW && okH && halfW > 0 && halfH > 0) s *= 2;
            else break;
        }
        return s;
    }

    private static String sha1(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] d = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(s.hashCode());
        }
    }

    /** 清理磁盘图片缓存（设置页「清除网页缓存」可调用，当前未强制接入）。 */
    public static void clearDiskCache(Context c) {
        try {
            File dir = new File(c.getCacheDir(), "diary_img");
            File[] fs = dir.listFiles();
            if (fs != null) for (File f : fs) f.delete();
        } catch (Throwable ignored) {
        }
    }
}
