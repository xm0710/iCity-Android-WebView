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
 * 往期日记本地缓存（filesDir/diaries.json）。
 * 首页同步前先展示缓存，离线也能翻看往期日记；同步成功后合并写回。
 * v2 格式：{"version":2,"items":[...]}；旧版（直接数组）缓存视为无效并丢弃，避免 v1.3 抓错的旧数据残留。
 */
public final class DiaryStore {

    private static final String FILE_NAME = "diaries.json";
    private static final int SCHEMA = 2;

    private DiaryStore() {
    }

    private static File file(Context c) {
        return new File(c.getFilesDir(), FILE_NAME);
    }

    /** v0.49.11：换账号 / 退出登录 / 清理缓存时删除当前账号的往期日记本地缓存。 */
    public static void clear(Context c) {
        if (c == null) return;
        try {
            File f = file(c);
            if (f.exists()) f.delete();
        } catch (Throwable ignored) {
        }
    }

    public static List<Diary> load(Context c) {
        List<Diary> out = new ArrayList<Diary>();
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
                Diary d = new Diary();
                d.id = o.optString("id", "");
                d.account = o.optString("account", "");
                d.handle = o.optString("handle", "");
                d.content = o.optString("content", "");
                d.media = o.optString("media", "");
                d.time = o.optString("time", "");
                d.timeMs = o.optLong("ts", 0L);
                d.url = o.optString("url", "");
                JSONArray imgs = o.optJSONArray("images");
                if (imgs != null) {
                    for (int j = 0; j < imgs.length() && d.images.size() < 9; j++) {
                        String u = imgs.optString(j, "").trim();
                        if (!u.isEmpty() && !d.images.contains(u)) d.images.add(u);
                    }
                }
                if (d.isUsable()) out.add(d);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void save(Context c, List<Diary> list) {
        try {
            JSONArray arr = new JSONArray();
            if (list != null) {
                for (Diary d : list) {
                    if (d == null || !d.isUsable()) continue;
                    JSONObject o = new JSONObject();
                    o.put("id", d.id);
                    o.put("account", d.account);
                    o.put("handle", d.handle);
                    o.put("content", d.content);
                    o.put("media", d.media);
                    o.put("time", d.time);
                    o.put("ts", d.timestampMs());
                    o.put("url", d.url);
                    JSONArray imgs = new JSONArray();
                    if (d.images != null) {
                        for (String u : d.images) {
                            if (u != null && !u.trim().isEmpty()) imgs.put(u.trim());
                        }
                    }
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

    public static int count(Context c) {
        return load(c).size();
    }

    /** 按去重键（或 id）查找某篇日记，供次级详情页展示全文。 */
    public static Diary find(Context c, String key) {
        if (key == null || key.isEmpty()) return null;
        for (Diary d : load(c)) {
            if (key.equals(d.key()) || key.equals(d.id)) return d;
        }
        return null;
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
            // 删不掉旧文件时直接覆盖写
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
