package com.icity.app;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 日记数据模型（纯 Java，无 Android 依赖，便于 JVM 测试）。
 * 记录：账号名称 / 正文 / 媒体类型（图片或视频）/ 时间 / 原帖链接；按需求不记录头像。
 */
public class Diary {
    public String id = "";
    public String account = "";   // 账号名称（站点昵称）
    public String handle = "";    // @账号标识（可选）
    public String content = "";   // 日记正文（完整内容）
    public String media = "";     // "" / "image" / "video"
    public String time = "";      // 发布时间（站点原文，可空）
    public String url = "";       // 原帖链接（可空）

    public boolean hasMedia() {
        return "image".equals(media) || "video".equals(media);
    }

    /** 媒体标签：直接显示「图片」或「视频」。 */
    public String mediaLabel() {
        return "video".equals(media) ? "视频" : ("image".equals(media) ? "图片" : "");
    }

    /** 去重键：优先原帖链接，其次站点 id，最后用正文哈希兜底。 */
    public String key() {
        if (url != null && !url.isEmpty()) return "u:" + url;
        if (id != null && !id.isEmpty()) return "i:" + id;
        String c = content == null ? "" : content.trim();
        return "c:" + c.hashCode() + ":" + c.length();
    }

    /** 有正文或有媒体（纯图片/视频日记也算一条，不记录头像）。 */
    public boolean isUsable() {
        return (content != null && !content.trim().isEmpty()) || hasMedia();
    }

    /** 展示用正文：纯媒体日记没有文字时，用「［图片］」/「［视频］」占位。 */
    public String displayContent() {
        String c = content == null ? "" : content.trim();
        if (!c.isEmpty()) return c;
        if (hasMedia()) return "［" + mediaLabel() + "］";
        return "";
    }

    /**
     * 合并旧缓存与新抓取结果：incoming 在前（保持「最新在前」的列表顺序），
     * existing 中未重复的条目保留在后（翻页失败或停更时也不丢往期记录）。
     */
    public static List<Diary> merge(List<Diary> existing, List<Diary> incoming) {
        List<Diary> out = new ArrayList<Diary>();
        Set<String> seen = new HashSet<String>();
        if (incoming != null) {
            for (Diary d : incoming) {
                if (d != null && d.isUsable() && seen.add(d.key())) out.add(d);
            }
        }
        if (existing != null) {
            for (Diary d : existing) {
                if (d != null && d.isUsable() && seen.add(d.key())) out.add(d);
            }
        }
        return out;
    }
}
