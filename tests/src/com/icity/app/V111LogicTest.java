package com.icity.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

/** A 类测试（v1.11）：日记时间补齐（仅时分/相对时间/合并保留时间戳）与抓取脚本关键逻辑。 */
final class V111LogicTest {

    private V111LogicTest() {
    }

    static void run() {
        System.out.println("[A] V111LogicTest");
        diaryTimeFill();
        scraperScript();
    }

    private static long ts(int y, int mo, int d, int hh, int mm) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, mo - 1, d, hh, mm, 0);
        return c.getTimeInMillis();
    }

    private static Diary diary(String content, String time, long timeMs) {
        Diary d = new Diary();
        d.id = content;
        d.content = content;
        d.time = time;
        d.timeMs = timeMs;
        d.url = "https://icity.ly/a/" + content;
        return d;
    }

    private static void diaryTimeFill() {
        // 无年份中文时间（12月18日 21:14）也能解析并显示 HH:mm
        Diary cn = diary("cn", "12月18日 21:14", 0L);
        Assert.ok("无年份中文时间能解析出日期", cn.timestampMs() > 0L
                && cn.dateLabel().matches("\\d{4}年12月18日"));
        Assert.eq("无年份中文时间第一行显示 HH:mm", "21:14", cn.timeLabel());

        // 仅时分：按上一条（更新的一条）日期补齐，超过上一条则回退一天
        long now = ts(2026, 12, 19, 0, 36);
        Diary a = diary("a", "2026-12-18 22:00", 0L);
        Diary b = diary("b", "21:14", 0L);
        Diary c = diary("c", "01:43", 0L);
        Diary e = diary("e", "22:00", 0L);
        List<Diary> list = new ArrayList<Diary>(Arrays.asList(a, b, c, e));
        Diary.fillMissingTimes(list, now);
        Assert.eq("仅时分补齐：沿用上一条日期", ts(2026, 12, 18, 21, 14), b.timeMs);
        Assert.eq("仅时分补齐：回写完整时间文本", "2026-12-18 21:14", b.time);
        Assert.eq("仅时分补齐：凌晨仍按上一条日期", ts(2026, 12, 18, 1, 43), c.timeMs);
        Assert.eq("仅时分补齐：晚于上一条则回退一天", ts(2026, 12, 17, 22, 0), e.timeMs);
        Diary.sortNewestFirst(list);
        Assert.eq("补齐后排序首位 a", "a", list.get(0).id);
        Assert.eq("补齐后排序次位 b", "b", list.get(1).id);
        Assert.eq("补齐后排序第三 c", "c", list.get(2).id);
        Assert.eq("补齐后排序末位 e（前一天 22:00）", "e", list.get(3).id);

        // 相对时间按当前时间回推
        Diary r1 = diary("r1", "3小时前", 0L);
        Diary r2 = diary("r2", "5分钟前", 0L);
        Diary r3 = diary("r3", "刚刚", 0L);
        Diary r4 = diary("r4", "2天前", 0L);
        List<Diary> rel = new ArrayList<Diary>(Arrays.asList(r1, r2, r3, r4));
        Diary.fillMissingTimes(rel, now);
        Assert.eq("相对时间：3小时前", now - 3L * 3600000L, r1.timeMs);
        Assert.eq("相对时间：5分钟前", now - 5L * 60000L, r2.timeMs);
        Assert.eq("相对时间：刚刚", now, r3.timeMs);
        Assert.eq("相对时间：2天前", now - 2L * 86400000L, r4.timeMs);
        Assert.ok("相对时间补齐后 time 写为绝对格式",
                r1.time.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}"));

        // 无法识别的文本不被瞎猜
        Diary bad = diary("bad", "不知道什么时候", 0L);
        List<Diary> badList = new ArrayList<Diary>(Arrays.asList(bad));
        Diary.fillMissingTimes(badList, now);
        Assert.eq("未知时间文本不推断时间戳", 0L, bad.timeMs);

        // 新抓取条目缺时间戳时沿用旧缓存同条目的时间戳
        Diary old = diary("keep", "2026-12-18 21:14", ts(2026, 12, 18, 21, 14));
        Diary fresh = new Diary();
        fresh.content = "keep";
        fresh.url = "https://icity.ly/a/keep";
        fresh.time = "21:14";
        List<Diary> merged = Diary.merge(Arrays.asList(old), Arrays.asList(fresh));
        Assert.eq("merge：新条目缺时间时保留旧缓存时间戳", ts(2026, 12, 18, 21, 14), merged.get(0).timeMs);
        Assert.eq("merge：保留后仍能显示年月日", "2026年12月18日", merged.get(0).dateLabel());
    }

    private static void scraperScript() {
        String js = DiaryScraper.SCRAPE_ALL_JS;
        Assert.ok("抓取脚本解析 day-cut 日期分隔并记录分组日期",
                js.contains("day-cut") && js.contains("icParseDay") && js.contains("st.dayMs"));
        Assert.ok("抓取脚本跨页共享日期/上一条时间状态",
                js.contains("var state={dayMs:0,lastTs:0,now:") && js.contains("icCollect(document,state)")
                        && js.contains("icCollect(doc,state)"));
        Assert.ok("抓取脚本兼容 datetime / 标题 / 相对时间 / 仅时分",
                js.contains("icParseAbsTime") && js.contains("icParseCnNoYear")
                        && js.contains("icParseRelTime") && js.contains("icParseClock")
                        && js.contains("icResolveTime"));
        Assert.ok("抓取脚本优先解析绝对时间不误取「21:14」式 title",
                js.contains("if(ts<=0&&clk)") && js.contains("if(ts<=0&&rel>0)ts=rel;"));
        Assert.ok("抓取脚本输出格式化绝对时间与 ts",
                js.contains("ts:ts") && js.contains("icFmtMs(ts)"));
    }
}
