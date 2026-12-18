package com.icity.app;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
    public long timeMs = 0L;     // 发布时间毫秒时间戳（0=未知，由站点 datetime/title 解析）
    public String url = "";       // 原帖链接（可空）

    private static final Pattern P_DATE_TIME = Pattern.compile(
            "^(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})(?:[ T]+(\\d{1,2}):(\\d{2})(?::(\\d{2}))?)?");
    private static final Pattern P_DATE_CN = Pattern.compile("^(\\d{4})年(\\d{1,2})月(\\d{1,2})日");

    /** 解析发布时间：优先 timeMs，其次从 time 原文解析（yyyy-MM-dd HH:mm / yyyy年M月D日等；相对时间返回 0）。 */
    public long timestampMs() {
        if (timeMs > 0) return timeMs;
        String raw = time == null ? "" : time.trim();
        if (raw.isEmpty()) return 0L;
        if (raw.matches("\\d{12,}")) {
            try {
                return Long.parseLong(raw);
            } catch (Exception ignored) {
            }
        }
        try {
            Matcher m = P_DATE_TIME.matcher(raw);
            int y, mo, d, hh = 0, mm = 0, ss = 0;
            if (m.find()) {
                y = Integer.parseInt(m.group(1));
                mo = Integer.parseInt(m.group(2));
                d = Integer.parseInt(m.group(3));
                if (m.group(4) != null) hh = Integer.parseInt(m.group(4));
                if (m.group(5) != null) mm = Integer.parseInt(m.group(5));
                if (m.group(6) != null) ss = Integer.parseInt(m.group(6));
            } else {
                m = P_DATE_CN.matcher(raw);
                if (!m.find()) return 0L;
                y = Integer.parseInt(m.group(1));
                mo = Integer.parseInt(m.group(2));
                d = Integer.parseInt(m.group(3));
            }
            if (mo < 1 || mo > 12 || d < 1 || d > 31) return 0L;
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(y, mo - 1, d, hh, mm, ss);
            return c.getTimeInMillis();
        } catch (Exception e) {
            return 0L;
        }
    }

    /** 年、月、日标签：如「2026年12月18日」；无法解析时返回空串。 */
    public String dateLabel() {
        long ms = timestampMs();
        if (ms <= 0L) return "";
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return c.get(Calendar.YEAR) + "年" + (c.get(Calendar.MONTH) + 1) + "月"
                + c.get(Calendar.DAY_OF_MONTH) + "日";
    }

    /** 第一行时间标签：绝对时间（yyyy-MM-dd HH:mm）只显示 HH:mm，日期交给下一行的 dateLabel()；相对时间原样显示。 */
    public String timeLabel() {
        String raw = time == null ? "" : time.trim();
        if (raw.isEmpty()) return "";
        Matcher m = P_DATE_TIME.matcher(raw);
        if (m.find()) {
            if (m.group(4) != null) {
                int hh = Integer.parseInt(m.group(4));
                return (hh < 10 ? "0" : "") + hh + ":" + m.group(5);
            }
            return ""; // 只有日期 → 由 dateLabel() 显示
        }
        return raw;
    }

    /** 按发布时间从新到旧稳定排序（新的在最上面）；无时间戳的条目保持原有相对顺序排在后面。 */
    public static void sortNewestFirst(List<Diary> list) {
        if (list == null || list.size() < 2) return;
        Collections.sort(list, new Comparator<Diary>() {
            @Override
            public int compare(Diary a, Diary b) {
                long ta = a == null ? 0L : a.timestampMs();
                long tb = b == null ? 0L : b.timestampMs();
                if (ta > 0L && tb > 0L) return ta == tb ? 0 : (ta > tb ? -1 : 1);
                if (ta > 0L) return -1;
                if (tb > 0L) return 1;
                return 0;
            }
        });
    }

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
        sortNewestFirst(out);
        return out;
    }
}
