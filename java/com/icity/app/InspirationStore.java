package com.icity.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 灵感本地存储（v1.19）：filesDir/inspirations.json，只保存在本机、不上传；
 * 图片/视频文件存放在 filesDir/inspiration_media/。
 */
public final class InspirationStore {
    private static final String FILE_NAME = "inspirations.json";
    private static final int SCHEMA = 1;

    private InspirationStore() {
    }

    public static File mediaDir(Context c) {
        File d = new File(c.getFilesDir(), "inspiration_media");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static File file(Context c) {
        return new File(c.getFilesDir(), FILE_NAME);
    }

    public static List<Inspiration> load(Context c) {
        List<Inspiration> out = new ArrayList<Inspiration>();
        File f = file(c);
        if (!f.exists()) return out;
        try {
            String json = new String(readAll(f), StandardCharsets.UTF_8).trim();
            JSONObject root = new JSONObject(json);
            if (root.optInt("version", 0) != SCHEMA) return out;
            JSONArray arr = root.optJSONArray("items");
            if (arr == null) return out;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Inspiration d = new Inspiration();
                d.id = o.optString("id", "");
                d.title = o.optString("title", "");
                d.content = o.optString("content", "");
                d.media = o.optString("media", "");
                d.videoPath = o.optString("video", "");
                d.timeMs = o.optLong("ts", 0L);
                d.time = o.optString("time", "");
                JSONArray imgs = o.optJSONArray("images");
                if (imgs != null) {
                    for (int j = 0; j < imgs.length(); j++) {
                        String p = imgs.optString(j, "").trim();
                        if (!p.isEmpty()) d.images.add(p);
                    }
                }
                Inspiration c1 = Inspiration.clean(d);
                if (c1 != null) out.add(c1);
            }
        } catch (Exception ignored) {
        }
        Inspiration.sortNewestFirst(out);
        return out;
    }

    public static void save(Context c, List<Inspiration> list) {
        try {
            JSONArray arr = new JSONArray();
            if (list != null) {
                for (Inspiration raw : list) {
                    Inspiration d = Inspiration.clean(raw);
                    if (d == null) continue;
                    JSONObject o = new JSONObject();
                    o.put("id", d.id);
                    o.put("title", d.title);
                    o.put("content", d.content);
                    o.put("media", d.media);
                    o.put("video", d.videoPath);
                    o.put("time", d.time);
                    o.put("ts", d.timeMs);
                    JSONArray imgs = new JSONArray();
                    for (String p : d.images) imgs.put(p);
                    o.put("images", imgs);
                    arr.put(o);
                }
            }
            JSONObject root = new JSONObject();
            root.put("version", SCHEMA);
            root.put("items", arr);
            writeAll(file(c), root.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }

    /** 新增或按 id 更新（更新时间戳并置顶），返回保存后的完整列表。 */
    public static List<Inspiration> upsert(Context c, Inspiration item) {
        List<Inspiration> all = load(c);
        Inspiration d = Inspiration.clean(item);
        if (d == null) return all;
        if (d.id == null || d.id.isEmpty()) d.id = "ins_" + System.currentTimeMillis();
        if (d.timeMs <= 0L) d.stamp(System.currentTimeMillis());
        List<Inspiration> next = new ArrayList<Inspiration>();
        next.add(d);
        for (Inspiration old : all) {
            if (old != null && !d.id.equals(old.id)) next.add(old);
        }
        Inspiration.sortNewestFirst(next);
        save(c, next);
        return next;
    }

    public static List<Inspiration> delete(Context c, String id) {
        List<Inspiration> all = load(c);
        List<Inspiration> next = new ArrayList<Inspiration>();
        for (Inspiration old : all) {
            if (old != null && id != null && id.equals(old.id)) {
                deleteFiles(old);
                continue;
            }
            if (old != null) next.add(old);
        }
        save(c, next);
        return next;
    }

    public static Inspiration find(Context c, String id) {
        if (id == null || id.isEmpty()) return null;
        for (Inspiration d : load(c)) {
            if (id.equals(d.id)) return d;
        }
        return null;
    }

    private static void deleteFiles(Inspiration d) {
        try {
            if (d == null) return;
            for (String p : d.images) deleteQuietly(p);
            deleteQuietly(d.videoPath);
        } catch (Exception ignored) {
        }
    }

    public static void deleteQuietly(String path) {
        if (path == null || path.trim().isEmpty()) return;
        try {
            File f = new File(path);
            if (f.exists() && f.isFile()) f.delete();
        } catch (Exception ignored) {
        }
    }

    private static byte[] readAll(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        } finally {
            in.close();
        }
    }

    private static void writeAll(File f, byte[] data) throws Exception {
        File tmp = new File(f.getParentFile(), FILE_NAME + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        try {
            out.write(data);
            out.flush();
        } finally {
            out.close();
        }
        if (f.exists() && !f.delete()) {
            FileOutputStream o2 = new FileOutputStream(f);
            try {
                o2.write(data);
                o2.flush();
            } finally {
                o2.close();
            }
            tmp.delete();
            return;
        }
        if (!tmp.renameTo(f)) {
            FileOutputStream o3 = new FileOutputStream(f);
            try {
                o3.write(data);
                o3.flush();
            } finally {
                o3.close();
            }
            tmp.delete();
        }
    }
}