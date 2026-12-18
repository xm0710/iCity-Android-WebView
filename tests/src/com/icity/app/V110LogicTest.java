package com.icity.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A 类测试（v1.10）：日记时间戳/年月日标签/最新在前排序，个人资料同步脚本与结果解析（纯逻辑）。 */
final class V110LogicTest {

    private V110LogicTest() {
    }

    static void run() {
        System.out.println("[A] V110LogicTest");
        diaryDates();
        profileSync();
    }

    private static void diaryDates() {
        // 解析站点 ts（毫秒）并生成年月日
        DiaryScraper.Result r = DiaryScraper.parse("{\"items\":["
                + "{\"id\":\"1\",\"content\":\"a\",\"time\":\"2024-05-01 10:00\",\"ts\":1714536000000},"
                + "{\"id\":\"2\",\"content\":\"b\",\"time\":\"2024-04-20\",\"ts\":1713571200},"
                + "{\"id\":\"3\",\"content\":\"c\",\"time\":\"3小时前\",\"ts\":1715000000000}"
                + "]}");
        Assert.eq("解析 3 条带时间的日记", 3, r.items.size());
        Diary d1 = r.items.get(0);
        Assert.eq("毫秒 ts 原样保存", 1714536000000L, d1.timeMs);
        Diary d2 = r.items.get(1);
        Assert.eq("秒级 ts 归一化为毫秒", 1713571200000L, d2.timeMs);

        Diary m = new Diary();
        m.content = "x";
        m.time = "2024-05-01 10:00";
        Assert.eq("绝对时间显示为 HH:mm", "10:00", m.timeLabel());
        Assert.eq("日期显示年、月、日", "2024年5月1日", m.dateLabel());
        Assert.ok("解析 yyyy-MM-dd HH:mm 时间戳", m.timestampMs() > 0L);

        Diary dayOnly = new Diary();
        dayOnly.content = "x";
        dayOnly.time = "2024-04-20";
        Assert.eq("仅日期时第一行时间为空", "", dayOnly.timeLabel());
        Assert.eq("仅日期时仍显示年月日", "2024年4月20日", dayOnly.dateLabel());

        Diary cn = new Diary();
        cn.content = "x";
        cn.time = "2025年3月7日";
        Assert.eq("中文日期可解析并格式化", "2025年3月7日", cn.dateLabel());
        Assert.eq("中文日期原样作为时间行（date 不再重复）", "2025年3月7日", cn.timeLabel());

        Diary rel = new Diary();
        rel.content = "x";
        rel.time = "3小时前";
        rel.timeMs = 1715000000000L;
        Assert.eq("相对时间原样显示在第一行", "3小时前", rel.timeLabel());
        Assert.ok("相对时间下面仍显示准确年月日", rel.dateLabel().matches("\\d{4}年\\d{1,2}月\\d{1,2}日"));
        Assert.eq("无时间信息时 dateLabel 为空", "", new Diary().dateLabel());
        Assert.eq("无效时间不产生标签", "", invalidDiary().dateLabel());

        // 排序：新的在最上面
        List<Diary> list = new ArrayList<Diary>(Arrays.asList(
                diary("旧", "2024-01-01 08:00", 0L),
                diary("新", "2024-12-31 23:00", 0L),
                diary("中", "", 1715000000000L)));
        Diary.sortNewestFirst(list);
        Assert.eq("按时间从新到旧排序（新在最上）", "新", list.get(0).content);
        Assert.eq("中间时间戳排在第二", "中", list.get(1).content);
        Assert.eq("最旧排在最后", "旧", list.get(2).content);

        // 合并后依然最新在前
        List<Diary> merged = Diary.merge(
                Arrays.asList(diary("旧日记", "2024-01-01 08:00", 0L)),
                Arrays.asList(diary("新日记", "2024-12-31 23:00", 0L),
                        diary("中日记", "2024-06-01 12:00", 0L)));
        Assert.eq("merge 后最新日记在最上面", "新日记", merged.get(0).content);
        Assert.eq("merge 后按时间降序", "中日记", merged.get(1).content);
        Assert.eq("merge 后旧日记在最后", "旧日记", merged.get(2).content);
        Assert.eq("两条无时间条目的相对顺序稳定（去重仍生效）", 2,
                Diary.merge(Arrays.asList(diary("旧", "", 0L)), Arrays.asList(diary("新", "", 0L))).size());
        List<Diary> noTime = Diary.merge(Arrays.asList(diary("旧", "", 0L)),
                Arrays.asList(diary("新1", "", 0L), diary("新2", "", 0L)));
        Assert.eq("无时间戳时保持原顺序（新抓取在前）", "新1", noTime.get(0).content);
        Assert.eq("无时间戳时旧缓存保留在后", "旧", noTime.get(2).content);

        // 抓取脚本带出时间戳
        Assert.ok("SCRAPE_JS 提取发布时间戳 ts", DiaryScraper.SCRAPE_JS.contains("ts:ts")
                && DiaryScraper.SCRAPE_JS.contains("getTime()"));
        Assert.ok("SCRAPE_JS 解析绝对时间（datetime / 日期分隔 / 相对 / 仅时分）",
                DiaryScraper.SCRAPE_JS.contains("datetime") && DiaryScraper.SCRAPE_JS.contains("icParseAbsTime")
                        && DiaryScraper.SCRAPE_JS.contains("icParseDay") && DiaryScraper.SCRAPE_JS.contains("icParseClock"));
    }

    private static Diary invalidDiary() {
        Diary d = new Diary();
        d.content = "x";
        d.time = "不知道什么时候";
        return d;
    }

    private static Diary diary(String content, String time, long ts) {
        Diary d = new Diary();
        d.content = content;
        d.time = time;
        d.timeMs = ts;
        d.url = "https://icity.ly/a/" + Math.abs(content.hashCode());
        return d;
    }

    private static void profileSync() {
        // JS 字符串转义
        Assert.eq("jsQuote 转义单引号与换行", "'a\\'b\\nc'", ProfileSync.jsQuote("a'b\nc"));
        Assert.ok("jsQuote 转义尖括号避免破坏标记",
                ProfileSync.jsQuote("<b>").contains("\\u003c") && ProfileSync.jsQuote("<b>").contains("\\u003e"));

        String script = ProfileSync.buildApplyScript("新昵称", "AAAA");
        Assert.ok("同步脚本在站点编辑页内用表单提交（FormData + fetch + 同源 Cookie）",
                script.contains("new FormData(form)") && script.contains("fetch(")
                        && script.contains("credentials:'same-origin'"));
        Assert.ok("同步脚本只用稳定属性定位控件（name/id/placeholder/aria-label/label）",
                script.contains("attr(el,'name')") && script.contains("attr(el,'placeholder')")
                        && script.contains("attr(el,'aria-label')") && script.contains("el.labels")
                        && !script.contains("getBoundingClientRect") && !script.contains(":nth-child")
                        && !script.contains("xpath"));
        Assert.ok("同步脚本按昵称/头像语义匹配且排除用户名/密码字段",
                script.contains("nick|昵称") && script.contains("user.?name|login|email|password")
                        && script.contains("avatar|头像"));
        Assert.ok("同步脚本识别未登录页", script.contains("/users/sign_in") && script.contains("needLogin:true"));
        Assert.ok("同步脚本写入结果变量 " + ProfileSync.RESULT_VAR,
                script.contains(ProfileSync.RESULT_VAR) && script.contains("JSON.stringify(o)"));
        Assert.ok("同步脚本输出找不到字段的原因",
                script.contains("nickname_not_found") && script.contains("avatar_not_found")
                        && script.contains("no_form_fields"));
        Assert.ok("同步脚本对 /users 表单补 _method=patch",
                script.contains("_method") && script.contains("'patch'"));
        Assert.ok("未改昵称/头像时不下发对应字段",
                ProfileSync.buildApplyScript("", "").contains("var wantNick=''")
                        && ProfileSync.buildApplyScript("", "").contains("var b64=''"));

        // 结果解析
        ProfileSync.Result ok = ProfileSync.parseResult(
                "{\"needLogin\":false,\"ok\":true,\"changed\":true,\"nickFound\":true,\"avatarFound\":true,"
                        + "\"nickTried\":true,\"avatarTried\":true,\"nickDone\":true,\"avatarDone\":true,"
                        + "\"nickField\":\"icty_user[nickname]\",\"avatarField\":\"icty_user[avatar]\",\"errors\":\"\"}");
        Assert.ok("结果解析：成功且昵称/头像均已提交", ok.ok && ok.changed && ok.nickDone && ok.avatarDone
                && ok.nickField.contains("nickname") && ok.avatarField.contains("avatar"));
        ProfileSync.Result login = ProfileSync.parseResult("{\"needLogin\":true,\"ok\":false}");
        Assert.ok("结果解析：未登录", login.needLogin && !login.ok);
        ProfileSync.Result missing = ProfileSync.parseResult(
                "{\"ok\":false,\"changed\":false,\"errors\":\"nickname_not_found,avatar_not_found\"}");
        Assert.ok("结果解析：字段缺失错误", !missing.ok && missing.errors.contains("nickname_not_found")
                && missing.errors.contains("avatar_not_found"));
        Assert.eq("结果解析：支持 evaluateJavascript 带引号字符串",
                "icty_user[nickname]", ProfileSync.parseResult(
                        "\"{\\\"ok\\\":true,\\\"nickField\\\":\\\"icty_user[nickname]\\\"}\"").nickField);
        Assert.eq("unquote 处理 null → 空", "", ProfileSync.unquote("null"));
        Assert.ok("空结果解析为未成功", !ProfileSync.parseResult("").ok);

        // 登录页 / 站点判断
        Assert.ok("识别登录重定向 URL", ProfileSync.isLoginUrl("https://icity.ly/users/sign_in")
                && ProfileSync.isLoginUrl("https://icity.ly/welcome"));
        Assert.ok("编辑页不是登录页", !ProfileSync.isLoginUrl(ProfileSync.USERS_EDIT_URL));
        Assert.ok("只信任 icity.ly 页面", ProfileSync.isCityUrl(ProfileSync.USERS_EDIT_URL)
                && !ProfileSync.isCityUrl("https://evil.example/users/edit"));
        Assert.eq("资料同步目标为站点自己的资料编辑页", "https://icity.ly/users/edit", ProfileSync.USERS_EDIT_URL);

        // 同步成功标记只消费一次
        ProfileSync.consumeAccountDirty();
        Assert.eq("初始无待刷新标记", false, ProfileSync.consumeAccountDirty());
        ProfileSync.markAccountDirty();
        Assert.eq("同步成功后首次消费返回 true", true, ProfileSync.consumeAccountDirty());
        Assert.eq("再次消费返回 false", false, ProfileSync.consumeAccountDirty());
    }
}
