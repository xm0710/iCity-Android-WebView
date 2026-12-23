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
    public final List<String> images = new ArrayList<String>(); // 图片原图 URL（最多 9 张）
    public String time = "";      // 发布时间（站点原文，可空）
    public long timeMs = 0L;     // 发布时间毫秒时间戳（0=未知，由站点 datetime/title 解析）
    public String url = "";       // 原帖链接（可空）

    private static final Pattern P_DATE_TIME = Pattern.compile(
            "^(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})(?:[ T]+(\\d{1,2}):(\\d{2})(?::(\\d{2}))?)?");
    private static final Pattern P_DATE_CN = Pattern.compile("^(\\d{4})年(\\d{1,2})月(\\d{1,2})日");
    private static final Pattern P_DATE_MD_CN = Pattern.compile(
            "^(\\d{1,2})月(\\d{1,2})日(?:\\s*(\\d{1,2}):(\\d{2}))?");
    private static final Pattern P_CLOCK = Pattern.compile("^(\\d{1,2}):(\\d{2})(?::(\\d{2}))?$");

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
            boolean noYear = false;
            if (m.find()) {
                y = Integer.parseInt(m.group(1));
                mo = Integer.parseInt(m.group(2));
                d = Integer.parseInt(m.group(3));
                if (m.group(4) != null) hh = Integer.parseInt(m.group(4));
                if (m.group(5) != null) mm = Integer.parseInt(m.group(5));
                if (m.group(6) != null) ss = Integer.parseInt(m.group(6));
            } else if ((m = P_DATE_CN.matcher(raw)).find()) {
                y = Integer.parseInt(m.group(1));
                mo = Integer.parseInt(m.group(2));
                d = Integer.parseInt(m.group(3));
            } else if ((m = P_DATE_MD_CN.matcher(raw)).find()) {
                y = Calendar.getInstance().get(Calendar.YEAR);
                noYear = true;
                mo = Integer.parseInt(m.group(1));
                d = Integer.parseInt(m.group(2));
                if (m.group(3) != null) hh = Integer.parseInt(m.group(3));
                if (m.group(4) != null) mm = Integer.parseInt(m.group(4));
            } else {
                return 0L;
            }
            if (mo < 1 || mo > 12 || d < 1 || d > 31) return 0L;
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(y, mo - 1, d, hh, mm, ss);
            long ms = c.getTimeInMillis();
            if (noYear && ms > System.currentTimeMillis() + 86400000L) {
                c.set(y - 1, mo - 1, d, hh, mm, ss);
                ms = c.getTimeInMillis();
            }
            return ms;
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
        m = P_DATE_MD_CN.matcher(raw);
        if (m.find()) {
            if (m.group(3) != null) {
                int hh = Integer.parseInt(m.group(3));
                return (hh < 10 ? "0" : "") + hh + ":" + m.group(4);
            }
            return ""; // 无年份、只有日期 → 由 dateLabel() 显示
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

    /** 毫秒时间戳格式化为「yyyy-MM-dd HH:mm」（本地时区，供 timeLabel 再取 HH:mm）。 */
    public static String formatTime(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return c.get(Calendar.YEAR) + "-" + pad2(c.get(Calendar.MONTH) + 1) + "-"
                + pad2(c.get(Calendar.DAY_OF_MONTH)) + " " + pad2(c.get(Calendar.HOUR_OF_DAY))
                + ":" + pad2(c.get(Calendar.MINUTE));
    }

    private static String pad2(int n) {
        return n < 10 ? "0" + n : String.valueOf(n);
    }

    /**
     * 兜底推断缺失的时间戳（抓取脚本未拿到绝对时间时）：
     * 按列表原有顺序（新的在前）处理，仅时分的按上一条的日期补齐（超出上一条则回退一天），
     * 相对时间（刚刚 / N 分钟前 / N 小时前 / N 天前）按当前时间回推。原地写回 timeMs 与 time。
     */
    public static void fillMissingTimes(List<Diary> list, long nowMs) {
        if (list == null || list.isEmpty()) return;
        long prev = 0L;
        for (Diary d : list) {
            if (d == null) continue;
            long ts = d.timestampMs();
            if (ts <= 0L) {
                String raw = d.time == null ? "" : d.time.trim();
                ts = parseRelative(raw, nowMs);
                if (ts <= 0L) ts = parseClockOnly(raw, prev, nowMs);
                if (ts > 0L) {
                    d.timeMs = ts;
                    d.time = formatTime(ts);
                }
            }
            if (ts > 0L) prev = ts;
        }
    }

    /** 解析「刚刚 / N 秒前 / N 分钟前 / N 小时前 / N 天前 / N 周前 / N 个月前 / N 年前」为毫秒时间戳；不匹配返回 0。 */
    private static long parseRelative(String raw, long nowMs) {
        if (raw.isEmpty()) return 0L;
        String s = raw.replace(" ", "").replace("\u00a0", "");
        if (s.equals("刚刚") || s.equals("刚才")) return nowMs;
        Matcher m = Pattern.compile("^(\\d+)(秒|分钟|小时|天|周|个月|月|年)前$").matcher(s);
        if (!m.find()) return 0L;
        int n;
        try {
            n = Integer.parseInt(m.group(1));
        } catch (Exception e) {
            return 0L;
        }
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(nowMs);
        String unit = m.group(2);
        if ("秒".equals(unit)) c.add(Calendar.SECOND, -n);
        else if ("分钟".equals(unit)) c.add(Calendar.MINUTE, -n);
        else if ("小时".equals(unit)) c.add(Calendar.HOUR_OF_DAY, -n);
        else if ("天".equals(unit)) c.add(Calendar.DAY_OF_YEAR, -n);
        else if ("周".equals(unit)) c.add(Calendar.DAY_OF_YEAR, -7 * n);
        else if ("个月".equals(unit) || "月".equals(unit)) c.add(Calendar.MONTH, -n);
        else if ("年".equals(unit)) c.add(Calendar.YEAR, -n);
        else return 0L;
        return c.getTimeInMillis();
    }

    /** 仅时分（HH:mm[:ss]）按上一条日期（或今天）补齐为完整时间戳。 */
    private static long parseClockOnly(String raw, long prevTs, long nowMs) {
        Matcher m = P_CLOCK.matcher(raw);
        if (!m.find()) return 0L;
        int hh, mm, ss = 0;
        try {
            hh = Integer.parseInt(m.group(1));
            mm = Integer.parseInt(m.group(2));
            if (m.group(3) != null) ss = Integer.parseInt(m.group(3));
        } catch (Exception e) {
            return 0L;
        }
        if (hh > 23 || mm > 59 || ss > 59) return 0L;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(prevTs > 0L ? prevTs : nowMs);
        c.set(Calendar.HOUR_OF_DAY, hh);
        c.set(Calendar.MINUTE, mm);
        c.set(Calendar.SECOND, ss);
        c.set(Calendar.MILLISECOND, 0);
        long cand = c.getTimeInMillis();
        if (prevTs > 0L) {
            for (int i = 0; i < 32 && cand > prevTs; i++) cand -= 86400000L;
        } else if (cand > nowMs + 300000L) {
            cand -= 86400000L;
        }
        return cand;
    }

    public boolean hasMedia() {
        return "image".equals(media) || "video".equals(media)
                || (images != null && !images.isEmpty());
    }

    /** 媒体标签：直接显示「图片」或「视频」。 */
    public String mediaLabel() {
        if ("video".equals(media)) return "视频";
        if ("image".equals(media) || (images != null && !images.isEmpty())) return "图片";
        return "";
    }

    /** 媒体摘要：列表/详情用，「图片 · 3 张」/「视频」/ 空。 */
    public String mediaSummary() {
        if ("video".equals(media)) return "视频";
        int n = images == null ? 0 : images.size();
        if (n > 0) return n > 1 ? "图片 · " + n + " 张" : "图片";
        return "image".equals(media) ? "图片" : "";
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

    /** 只有媒体、没有文字正文（纯图片/视频日记）：详情页不显示「［图片］」占位，直接展示图片/视频。 */
    public boolean isPureMedia() {
        String c = content == null ? "" : content.trim();
        return c.isEmpty() && hasMedia();
    }

    /** 展示用正文：纯媒体日记没有文字时，用「［图片］」/「［视频］」占位。 */
    public String displayContent() {
        String c = content == null ? "" : content.trim();
        if (!c.isEmpty()) return c;
        if (hasMedia()) return "［" + mediaLabel() + "］";
        return "";
    }

    /**
     * 全量同步对账（v0.33）：以本次成功抓取的列表为准，站点上已删除的日记同步移除；
     * 同一条目缺少时间戳/图片时沿用旧缓存补全。仅在抓取确认完整（无 warning）时调用。
     */
    public static List<Diary> reconcile(List<Diary> fresh, List<Diary> cached) {
        List<Diary> out = new ArrayList<Diary>();
        Set<String> seen = new HashSet<String>();
        if (fresh != null) {
            for (Diary d : fresh) {
                if (d != null && d.isUsable() && seen.add(d.key())) {
                    enrichFromExisting(d, cached);
                    out.add(d);
                }
            }
        }
        sortNewestFirst(out);
        return out;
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
                if (d != null && d.isUsable() && seen.add(d.key())) {
                    enrichFromExisting(d, existing);
                    out.add(d);
                }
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

    /** 新抓取条目缺少时间戳/时间原文时，沿用旧缓存里同一条目的信息，避免同步后日期消失。 */
    private static void enrichFromExisting(Diary d, List<Diary> existing) {
        if (existing == null || existing.isEmpty()) return;
        String key = d.key();
        for (Diary e : existing) {
            if (e == null || !key.equals(e.key())) continue;
            boolean importedTs = e.timestampMs() > 0L;
            if (d.timestampMs() <= 0L && importedTs) {
                d.timeMs = e.timeMs > 0L ? e.timeMs : e.timestampMs();
                if (d.time == null || d.time.trim().isEmpty()) d.time = e.time;
            }
            if ((d.time == null || d.time.trim().isEmpty()) && e.time != null) d.time = e.time;
            if ((d.account == null || d.account.isEmpty()) && e.account != null) d.account = e.account;
            if ((d.handle == null || d.handle.isEmpty()) && e.handle != null) d.handle = e.handle;
            // 新抓取没带图片 URL 时沿用旧缓存的图片，避免同步后详情页图片消失
            if (d.images.isEmpty() && e.images != null && !e.images.isEmpty()) {
                d.images.addAll(e.images);
            }
            return;
        }
    }
}
