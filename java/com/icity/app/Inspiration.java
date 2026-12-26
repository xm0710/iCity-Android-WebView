package com.icity.app;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 灵感数据模型（v1.19，纯 Java 便于 JVM 测试）：保存在本机的未发布日记草稿。
 * 记录文字、图片列表（最多 9 张）或一段视频、时间；展示样式与 Diary 一致（不记头像）。
 */
public class Inspiration {
    public static final int MAX_IMAGES = 9;

    public String id = "";
    public String title = "";              // v0.46：标题（可选，与站点发布框一致）
    public String content = "";
    public String media = "";              // "" / "image" / "video"
    public final List<String> images = new ArrayList<String>(); // 本地图片文件路径
    public String videoPath = "";          // 本地视频文件路径
    public long timeMs = 0L;               // 创建/修改时间
    public String time = "";               // yyyy-MM-dd HH:mm

    public boolean hasMedia() {
        return ("video".equals(media) && videoPath != null && !videoPath.trim().isEmpty())
                || (images != null && !images.isEmpty());
    }

    public boolean isVideo() {
        return "video".equals(media) && videoPath != null && !videoPath.trim().isEmpty();
    }

    /** 标题（可选）：空串表示没填。 */
    public String displayTitle() {
        return title == null ? "" : title.trim();
    }

    /** 媒体标签：直接显示「图片」或「视频」。 */
    public String mediaLabel() {
        if (isVideo()) return "视频";
        if (images != null && !images.isEmpty()) return "图片";
        return "";
    }

    /** 媒体摘要：「图片 · 3 张」/「视频」/ 空。 */
    public String mediaSummary() {
        if (isVideo()) return "视频";
        int n = images == null ? 0 : images.size();
        if (n > 0) return n > 1 ? "图片 · " + n + " 张" : "图片";
        return "";
    }

    /** 展示用正文：纯媒体灵感给「［图片］/［视频］」占位（与 Diary 一致）。 */
    public String displayContent() {
        String c = content == null ? "" : content.trim();
        if (!c.isEmpty()) return c;
        if (hasMedia()) return "［" + mediaLabel() + "］";
        return "";
    }

    public boolean isPureMedia() {
        String c = content == null ? "" : content.trim();
        return c.isEmpty() && hasMedia();
    }

    public boolean isUsable() {
        return (content != null && !content.trim().isEmpty()) || hasMedia();
    }

    public String key() {
        return id == null ? "" : id;
    }

    public String timeLabel() {
        if (timeMs <= 0L) return "";
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(timeMs);
        int hh = c.get(Calendar.HOUR_OF_DAY);
        int mm = c.get(Calendar.MINUTE);
        return (hh < 10 ? "0" : "") + hh + ":" + (mm < 10 ? "0" : "") + mm;
    }

    public String dateLabel() {
        if (timeMs <= 0L) return "";
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(timeMs);
        return c.get(Calendar.YEAR) + "年" + (c.get(Calendar.MONTH) + 1) + "月"
                + c.get(Calendar.DAY_OF_MONTH) + "日";
    }

    public void stamp(long ms) {
        timeMs = ms;
        time = Diary.formatTime(ms);
    }

    /** 清理空内容/空路径并限制图片最多 9 张；保留顺序。 */
    public static Inspiration clean(Inspiration raw) {
        if (raw == null) return null;
        Inspiration out = new Inspiration();
        out.id = raw.id == null ? "" : raw.id.trim();
        out.title = raw.title == null ? "" : raw.title.trim();
        out.content = raw.content == null ? "" : raw.content.trim();
        out.media = raw.media == null ? "" : raw.media.trim();
        if (raw.images != null) {
            for (String p : raw.images) {
                if (p == null) continue;
                String t = p.trim();
                if (!t.isEmpty() && !out.images.contains(t)) out.images.add(t);
                if (out.images.size() >= MAX_IMAGES) break;
            }
        }
        out.videoPath = raw.videoPath == null ? "" : raw.videoPath.trim();
        if (!out.videoPath.isEmpty() && out.images.isEmpty()) {
            out.media = "video";
        } else if (!out.images.isEmpty()) {
            out.media = "image";
            out.videoPath = "";
        } else {
            out.media = "";
        }
        out.timeMs = raw.timeMs;
        out.time = raw.time == null ? "" : raw.time;
        if (out.timeMs > 0L && (out.time == null || out.time.isEmpty())) out.time = Diary.formatTime(out.timeMs);
        return out.isUsable() ? out : null;
    }

    /** 按时间从新到旧排序（无时间的保持原顺序排在后面）。 */
    public static void sortNewestFirst(List<Inspiration> list) {
        if (list == null || list.size() < 2) return;
        Collections.sort(list, new Comparator<Inspiration>() {
            @Override
            public int compare(Inspiration a, Inspiration b) {
                long ta = a == null ? 0L : a.timeMs;
                long tb = b == null ? 0L : b.timeMs;
                if (ta > 0L && tb > 0L) return ta == tb ? 0 : (ta > tb ? -1 : 1);
                if (ta > 0L) return -1;
                if (tb > 0L) return 1;
                return 0;
            }
        });
    }
}