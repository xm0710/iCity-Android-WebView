package com.icity.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A 类测试：日记抓取结果解析、去重合并、媒体标签等纯逻辑（不依赖 Android）。 */
final class DiaryTest {

    private DiaryTest() {
    }

    static void run() {
        System.out.println("[A] DiaryTest");

        // ---- 抓取结果解析 ----
        String payload = "{\"needLogin\":false,\"items\":["
                + "{\"id\":\"101\",\"account\":\"希望永远自由\",\"handle\":\"@YuleBest\",\"content\":\"今天天气很好，出门走了走\",\"media\":\"image\",\"time\":\"2024-05-01 10:00\",\"url\":\"https://icity.ly/a/101\"},"
                + "{\"id\":\"102\",\"account\":\"希望永远自由\",\"handle\":\"\",\"content\":\"一段视频日记\",\"media\":\"video\",\"time\":\"\",\"url\":\"https://icity.ly/a/102\"},"
                + "{\"id\":\"103\",\"account\":\"希望永远自由\",\"handle\":\"@YuleBest\",\"content\":\"只有文字\",\"media\":\"gif\",\"time\":\"2024-04-20\",\"url\":\"\"}"
                + "]}";
        DiaryScraper.Result r = DiaryScraper.parse(payload);
        Assert.eq("parse 不是登录态", false, r.needLogin);
        Assert.eq("parse 错误为空", "", r.error);
        Assert.eq("parse 解析出 3 条日记", 3, r.items.size());
        Diary d0 = r.items.get(0);
        Assert.eq("日记记录账号名称", "希望永远自由", d0.account);
        Assert.eq("日记记录账号标识", "@YuleBest", d0.handle);
        Assert.eq("日记记录完整正文", "今天天气很好，出门走了走", d0.content);
        Assert.eq("图片日记 media=image", "image", d0.media);
        Assert.eq("图片标签直接显示「图片」", "图片", d0.mediaLabel());
        Assert.eq("图片日记 hasMedia=true", true, d0.hasMedia());
        Diary d1 = r.items.get(1);
        Assert.eq("视频日记 media=video", "video", d1.media);
        Assert.eq("视频标签直接显示「视频」", "视频", d1.mediaLabel());
        Diary d2 = r.items.get(2);
        Assert.eq("未知 media 归一化为空", "", d2.media);
        Assert.eq("无媒体标签为空", "", d2.mediaLabel());
        Assert.eq("无媒体 hasMedia=false", false, d2.hasMedia());
        Assert.eq("保留原帖链接", "https://icity.ly/a/101", d0.url);

        // ---- 登录失效 / 异常 / 空内容 ----
        DiaryScraper.Result login = DiaryScraper.parse("{\"needLogin\":true,\"items\":[]}");
        Assert.eq("欢迎页 → needLogin=true", true, login.needLogin);
        Assert.eq("needLogin 时无条目", 0, login.items.size());
        DiaryScraper.Result err = DiaryScraper.parse("{\"error\":\"boom\",\"items\":[]}");
        Assert.ok("error 字段被解析", err.error.contains("boom"));
        Assert.eq("非法 JSON → parse failed", "parse failed", DiaryScraper.parse("not json").error);
        Assert.eq("空串 → error=empty", "empty", DiaryScraper.parse("").error);
        Assert.eq("null → error=empty", "empty", DiaryScraper.parse(null).error);
        DiaryScraper.Result blank = DiaryScraper.parse("{\"items\":[{\"content\":\"   \"},{\"content\":\"有效\"}]}");
        Assert.eq("空正文条目被丢弃", 1, blank.items.size());
        Assert.eq("保留有效正文", "有效", blank.items.get(0).content);

        // ---- evaluateJavascript 返回值（带引号的 JSON 字符串） ----
        String jsValue = "\"{\\\"needLogin\\\":false,\\\"items\\\":[{\\\"id\\\":\\\"9\\\",\\\"account\\\":\\\"A\\\",\\\"content\\\":\\\"来自 JS 的正文\\\",\\\"media\\\":\\\"video\\\",\\\"url\\\":\\\"https://icity.ly/a/9\\\"}]}\"";
        DiaryScraper.Result decoded = DiaryScraper.decodeAndParse(jsValue);
        Assert.eq("decodeAndParse 剥掉外层引号", 1, decoded.items.size());
        Assert.eq("decodeAndParse 正文正确", "来自 JS 的正文", decoded.items.get(0).content);
        Assert.eq("decodeAndParse 媒体=video", "视频", decoded.items.get(0).mediaLabel());
        Assert.eq("decodeAndParse 兼容未加引号 JSON", 3, DiaryScraper.decodeAndParse(payload).items.size());
        Assert.eq("decodeAndParse null → empty", "empty", DiaryScraper.decodeAndParse(null).error);

        // ---- 注入脚本关键内容 ----
        Assert.ok("SCRAPE_JS 针对 ul.posts-list 列表", DiaryScraper.SCRAPE_JS.contains("ul.posts-list"));
        Assert.ok("SCRAPE_JS 识别登录失效（icty-welcome）", DiaryScraper.SCRAPE_JS.contains("icty-welcome"));
        Assert.ok("SCRAPE_JS 输出 media=video 判断", DiaryScraper.SCRAPE_JS.contains("video"));
        Assert.ok("SCRAPE_JS 排除 avatar 头像图片", DiaryScraper.SCRAPE_JS.contains("avatar"));
        Assert.ok("SCRAPE_JS 跳过表情图片", DiaryScraper.SCRAPE_JS.contains("emoji"));
        Assert.ok("SCRAPE_JS 返回 JSON 字符串", DiaryScraper.SCRAPE_JS.contains("JSON.stringify"));
        Assert.ok("SCRAPE_JS 抽取 .comment 正文", DiaryScraper.SCRAPE_JS.contains(".comment"));

        // ---- 全量翻页脚本与工具（v1.4）----
        Assert.ok("SCRAPE_ALL_JS 使用站点 IC-Load-More 头翻页",
                DiaryScraper.SCRAPE_ALL_JS.contains("IC-Load-More"));
        Assert.ok("SCRAPE_ALL_JS 识别「载入更多」游标参数",
                DiaryScraper.SCRAPE_ALL_JS.contains("load-more-trigger")
                        && DiaryScraper.SCRAPE_ALL_JS.contains("online_bottom_time"));
        Assert.ok("SCRAPE_ALL_JS 用 fetch 在页面内逐页拉取",
                DiaryScraper.SCRAPE_ALL_JS.contains("fetch(") && DiaryScraper.SCRAPE_ALL_JS.contains("DOMParser"));
        Assert.ok("SCRAPE_ALL_JS 把结果写入 window.__icityDiaryResult",
                DiaryScraper.SCRAPE_ALL_JS.contains("window.__icityDiaryResult"));
        Assert.ok("SCRAPE_ALL_JS 进度写入 window.__icityDiaryStatus",
                DiaryScraper.SCRAPE_ALL_JS.contains("window.__icityDiaryStatus"));
        Assert.ok("翻页脚本按 url/id 去重", DiaryScraper.SCRAPE_ALL_JS.contains("seen[key]"));
        Assert.ok("时间选择器排除回复区", DiaryScraper.SCRAPE_JS.contains(".comment,.comments,.replies"));
        Assert.ok("CAPTURE_JS 抓取当前日记并返回 JSON", DiaryScraper.CAPTURE_JS.contains("JSON.stringify")
                && DiaryScraper.CAPTURE_JS.contains("avatar"));

        // ---- unquote / 纯媒体占位 ----
        Assert.eq("unquote 剥掉 JS 字符串引号", "{\"a\":1}", DiaryScraper.unquote("\"{\\\"a\\\":1}\""));
        Assert.eq("unquote 处理 undefined → 空", "", DiaryScraper.unquote("undefined"));
        Assert.eq("unquote 处理 null → 空", "", DiaryScraper.unquote("null"));
        Assert.eq("unquote 空值 → 空", "", DiaryScraper.unquote(null));
        Assert.eq("decodeAndParse 解析剥引号后的结果", 1,
                DiaryScraper.decodeAndParse("\"{\\\"items\\\":[{\\\"content\\\":\\\"x\\\"}]}\"").items.size());
        Diary imgOnly = new Diary();
        imgOnly.media = "image";
        Assert.eq("纯图片日记 isUsable=true", true, imgOnly.isUsable());
        Assert.eq("纯图片日记 displayContent=［图片］", "［图片］", imgOnly.displayContent());
        Diary vidOnly = new Diary();
        vidOnly.media = "video";
        Assert.eq("纯视频日记 displayContent=［视频］", "［视频］", vidOnly.displayContent());
        Diary withText = new Diary();
        withText.media = "image";
        withText.content = "有字有图";
        Assert.eq("有正文时 displayContent 返回正文", "有字有图", withText.displayContent());
        Diary emptyD = new Diary();
        Assert.eq("空日记 isUsable=false", false, emptyD.isUsable());
        Assert.eq("空日记 displayContent 为空", "", emptyD.displayContent());

        // ---- 去重合并 ----
        Diary a = diary("https://icity.ly/a/1", "1", "第一条");
        Diary b = diary("https://icity.ly/a/2", "2", "第二条");
        Diary c = diary("", "3", "第三条无链接");
        Diary bAgain = diary("https://icity.ly/a/2", "2", "第二条（更新后）");
        List<Diary> merged = Diary.merge(Arrays.asList(a, b), Arrays.asList(bAgain, c));
        Assert.eq("merge 去重后共 3 条", 3, merged.size());
        Assert.eq("merge 新抓取排在最前", "2", merged.get(0).id);
        Assert.eq("merge 重复条目取新内容", "第二条（更新后）", merged.get(0).content);
        Assert.eq("merge 其余新抓取条目紧随其后", "3", merged.get(1).id);
        Assert.eq("merge 旧缓存未重复的保留在尾部", "1", merged.get(2).id);

        // 全量对账：新列表里不存在的旧日记要同步删除；同 key 的用新内容
        List<Diary> reconciled = Diary.reconcile(Arrays.asList(a, bAgain), Arrays.asList(a, b, c));
        Assert.eq("reconcile 按站点全量列表裁剪，已删除的 c 不再保留", 2, reconciled.size());
        String secondContent = "";
        for (Diary d : reconciled) if ("2".equals(d.id)) secondContent = d.content;
        Assert.eq("reconcile 重复条目取新内容", "第二条（更新后）", secondContent);
        Assert.eq("reconcile 新列表里的条目都在", "1", reconciled.get(0).id);
        List<Diary> cleared = Diary.reconcile(null, Arrays.asList(a, b));
        Assert.eq("reconcile 空列表代表全部删除", 0, cleared.size());

        // 无链接无 id 时按正文哈希去重
        Diary x1 = diary("", "", "相同正文");
        Diary x2 = diary("", "", "相同正文");
        Diary x3 = diary("", "", "不同正文");
        List<Diary> byContent = Diary.merge(Arrays.asList(x1), Arrays.asList(x2, x3));
        Assert.eq("merge 无链接无 id 时按正文去重", 2, byContent.size());

        // 空正文不进入结果
        Diary empty = new Diary();
        empty.content = "  ";
        Assert.eq("merge 丢弃空正文", 1, Diary.merge(Arrays.asList(a), Arrays.asList(empty)).size());
        Assert.eq("merge 空列表安全", 0, Diary.merge(null, null).size());

        // key 优先级：url > id > 正文
        Assert.eq("key 优先用 url", "u:https://icity.ly/a/1", a.key());
        Assert.eq("key 其次用 id", "i:3", c.key());
        Diary onlyText = diary("", "", "纯正文");
        Assert.ok("key 最后用正文哈希", onlyText.key().startsWith("c:"));
    }

    private static Diary diary(String url, String id, String content) {
        Diary d = new Diary();
        d.url = url;
        d.id = id;
        d.content = content;
        d.account = "账号";
        return d;
    }
}
