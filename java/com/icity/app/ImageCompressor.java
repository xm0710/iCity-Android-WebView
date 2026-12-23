package com.icity.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;
import android.database.Cursor;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * 图片处理：网页上传时超过 5MB 自动压缩成 JPEG（缓存到 cache/upload，经 UpdateFileProvider 交给 WebView）；
 * 以及头像的方形裁剪。
 */
public final class ImageCompressor {

    /** 网页上传体积上限：超过就压。 */
    public static final long MAX_UPLOAD_BYTES = 5L * 1024 * 1024;
    private static final int MAX_EDGE = 2560;

    private ImageCompressor() {
    }

    /** 取文件字节数，取不到返回 -1。 */
    public static long sizeOf(Context ctx, Uri uri) {
        try (Cursor c = ctx.getContentResolver().query(uri,
                new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.SIZE);
                if (idx >= 0 && !c.isNull(idx)) return c.getLong(idx);
            }
        } catch (Exception ignored) {
        }
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is == null) return -1;
            byte[] buf = new byte[8192];
            long total = 0;
            int n;
            while ((n = is.read(buf)) > 0) total += n;
            return total;
        } catch (Exception e) {
            return -1;
        }
    }

    /**
     * 超过 5MB 的图片自动压缩为 JPEG（必要时降质 + 缩边），返回压缩后的 content Uri；
     * 不大于 5MB 或无法读取时原样返回。
     */
    public static Uri compressIfNeeded(Context ctx, Uri uri) {
        try {
            long size = sizeOf(ctx, uri);
            if (size >= 0 && size <= MAX_UPLOAD_BYTES) return uri;

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(is, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return uri;

            int sample = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / sample > MAX_EDGE) sample *= 2;
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inSampleSize = sample;
            Bitmap bm;
            try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
                bm = BitmapFactory.decodeStream(is, null, opt);
            }
            if (bm == null) return uri;
            bm = applyExif(ctx, uri, bm);

            File out = newUploadFile(ctx);
            int quality = 88;
            for (int attempt = 0; attempt < 10; attempt++) {
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    bm.compress(Bitmap.CompressFormat.JPEG, quality, fos);
                }
                if (out.length() <= MAX_UPLOAD_BYTES) break;
                if (quality > 78) {
                    quality -= 8;
                } else {
                    int w = Math.max(1, bm.getWidth() * 4 / 5);
                    int h = Math.max(1, bm.getHeight() * 4 / 5);
                    bm = Bitmap.createScaledBitmap(bm, w, h, true);
                    quality = 80;
                }
            }
            if (out.length() > MAX_UPLOAD_BYTES) {
                out.delete();
                return uri;
            }
            return UpdateFileProvider.uploadUri(out);
        } catch (Exception e) {
            return uri;
        }
    }

    /** 需要时把上传压缩结果放这里（cache/upload）。 */
    static File newUploadFile(Context ctx) {
        File dir = new File(ctx.getCacheDir(), "upload");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, "upload_" + System.currentTimeMillis() + ".jpg");
    }

    /**
     * 加号发布面板从相册选图后的本地文件压缩：超过 5MB 自动压成 JPEG（降质 + 必要时缩边），
     * 返回压缩后的新文件；不大于 5MB 或压缩失败时原样返回 src。
     */
    public static File compressFileIfNeeded(File src) {
        if (src == null || !src.isFile() || src.length() <= MAX_UPLOAD_BYTES) return src;
        Bitmap bm = null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(src.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return src;
            int sample = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / sample > MAX_EDGE) sample *= 2;
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inSampleSize = sample;
            bm = BitmapFactory.decodeFile(src.getAbsolutePath(), opt);
            if (bm == null) return src;
            bm = applyExifFile(src, bm);
            File out = new File(src.getParentFile(),
                    "compressed_" + System.currentTimeMillis() + "_" + src.getName().replace('.', '_') + ".jpg");
            int quality = 88;
            for (int attempt = 0; attempt < 10; attempt++) {
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    bm.compress(Bitmap.CompressFormat.JPEG, quality, fos);
                }
                if (out.length() <= MAX_UPLOAD_BYTES) break;
                if (quality > 78) {
                    quality -= 8;
                } else {
                    int w = Math.max(1, bm.getWidth() * 4 / 5);
                    int h = Math.max(1, bm.getHeight() * 4 / 5);
                    Bitmap scaled = Bitmap.createScaledBitmap(bm, w, h, true);
                    if (scaled != bm) bm.recycle();
                    bm = scaled;
                    quality = 80;
                }
            }
            if (out.length() > MAX_UPLOAD_BYTES) {
                out.delete();
                return src;
            }
            return out;
        } catch (Exception e) {
            return src;
        } finally {
            if (bm != null && !bm.isRecycled()) bm.recycle();
        }
    }

    private static Bitmap applyExifFile(File file, Bitmap bm) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return bm;
        try (InputStream is = new FileInputStream(file)) {
            int deg;
            switch (new android.media.ExifInterface(is)
                    .getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,
                            android.media.ExifInterface.ORIENTATION_NORMAL)) {
                case android.media.ExifInterface.ORIENTATION_ROTATE_90: deg = 90; break;
                case android.media.ExifInterface.ORIENTATION_ROTATE_180: deg = 180; break;
                case android.media.ExifInterface.ORIENTATION_ROTATE_270: deg = 270; break;
                default: return bm;
            }
            Matrix m = new Matrix();
            m.postRotate(deg);
            Bitmap r = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), m, true);
            if (r != bm) bm.recycle();
            return r;
        } catch (Exception e) {
            return bm;
        }
    }


    /**
     * 从相册/文件选图并保存为正方形的头像 PNG（居中裁剪 + 缩放），写到 dest。
     */
    public static boolean saveSquareAvatar(Context ctx, Uri uri, File dest, int px) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(is, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false;
            int sample = 1;
            while (Math.min(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2;
            BitmapFactory.Options opt = new BitmapFactory.Options();
            opt.inSampleSize = sample;
            Bitmap bm;
            try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
                bm = BitmapFactory.decodeStream(is, null, opt);
            }
            if (bm == null) return false;
            bm = applyExif(ctx, uri, bm);

            Bitmap out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(out);
            float side = Math.min(bm.getWidth(), bm.getHeight());
            int left = (int) ((bm.getWidth() - side) / 2f);
            int top = (int) ((bm.getHeight() - side) / 2f);
            Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
            canvas.drawBitmap(bm,
                    new Rect(left, top, left + (int) side, top + (int) side),
                    new RectF(0, 0, px, px), paint);
            try (FileOutputStream fos = new FileOutputStream(dest)) {
                out.compress(Bitmap.CompressFormat.PNG, 100, fos);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static Bitmap applyExif(Context ctx, Uri uri, Bitmap bm) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return bm;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is == null) return bm;
            int deg;
            switch (new android.media.ExifInterface(is)
                    .getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,
                            android.media.ExifInterface.ORIENTATION_NORMAL)) {
                case android.media.ExifInterface.ORIENTATION_ROTATE_90: deg = 90; break;
                case android.media.ExifInterface.ORIENTATION_ROTATE_180: deg = 180; break;
                case android.media.ExifInterface.ORIENTATION_ROTATE_270: deg = 270; break;
                default: return bm;
            }
            Matrix m = new Matrix();
            m.postRotate(deg);
            Bitmap r = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), m, true);
            if (r != bm) bm.recycle();
            return r;
        } catch (Exception e) {
            return bm;
        }
    }
}
