package com.icity.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * 极简 FileProvider：暴露 cache 下两类文件——
 * 1) 更新包 cache/update/icity.apk → content://com.icity.app.updatefile/icity.apk（交给系统安装器）
 * 2) 网页上传的压缩图 cache/upload/upload_xxx.jpg → content://com.icity.app.updatefile/upload/upload_xxx.jpg（交给 WebView）
 * 不依赖 AndroidX。
 */
public class UpdateFileProvider extends ContentProvider {

    public static final String AUTHORITY = "com.icity.app.updatefile";
    public static final String APK_NAME = "icity.apk";
    public static final String UPLOAD_DIR = "upload/";
    public static final String MEDIA_DIR = "media/";

    public static Uri apkUri() {
        return Uri.parse("content://" + AUTHORITY + "/" + APK_NAME);
    }

    public static Uri uploadUri(File file) {
        return Uri.parse("content://" + AUTHORITY + "/" + UPLOAD_DIR + file.getName());
    }

    /** v1.19：本地灵感视频播放用（filesDir/inspiration_media/<name>）。 */
    public static Uri mediaUri(File file) {
        return Uri.parse("content://" + AUTHORITY + "/" + MEDIA_DIR + file.getName());
    }

    private File apkFile() {
        return new File(new File(getContext().getCacheDir(), "update"), APK_NAME);
    }

    /** 按 Uri 解析实际文件：upload/xxx → cache/upload/xxx；其余 → 更新包。 */
    private File resolve(Uri uri) {
        String path = uri == null ? "" : uri.getPath();
        if (path != null && path.startsWith("/" + UPLOAD_DIR)) {
            String name = path.substring(1 + UPLOAD_DIR.length());
            if (name.contains("/") || name.contains("..")) return null;
            return new File(new File(getContext().getCacheDir(), "upload"), name);
        }
        if (path != null && path.startsWith("/" + MEDIA_DIR)) {
            String name = path.substring(1 + MEDIA_DIR.length());
            if (name.contains("/") || name.contains("..")) return null;
            return new File(InspirationStore.mediaDir(getContext()), name);
        }
        return apkFile();
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        File f = resolve(uri);
        if (f == null) return null;
        if (projection == null) {
            projection = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        }
        String[] cols = new String[projection.length];
        Object[] vals = new Object[projection.length];
        for (int i = 0; i < projection.length; i++) {
            cols[i] = projection[i];
            if (OpenableColumns.DISPLAY_NAME.equals(projection[i])) {
                vals[i] = f.getName();
            } else if (OpenableColumns.SIZE.equals(projection[i])) {
                vals[i] = f.length();
            }
        }
        MatrixCursor c = new MatrixCursor(cols, 1);
        c.addRow(vals);
        return c;
    }

    @Override
    public String getType(Uri uri) {
        String path = uri == null ? "" : uri.getPath();
        if (path != null && path.startsWith("/" + UPLOAD_DIR)) {
            return path.toLowerCase().endsWith(".png") ? "image/png" : "image/jpeg";
        }
        if (path != null && path.startsWith("/" + MEDIA_DIR)) {
            String low = path.toLowerCase();
            if (low.endsWith(".mp4")) return "video/mp4";
            if (low.endsWith(".webm")) return "video/webm";
            if (low.endsWith(".3gp")) return "video/3gpp";
            if (low.endsWith(".mkv")) return "video/x-matroska";
            return "image/jpeg";
        }
        return "application/vnd.android.package-archive";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = resolve(uri);
        if (f == null) throw new FileNotFoundException("bad path");
        if (!f.exists()) throw new FileNotFoundException(f.getAbsolutePath());
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
