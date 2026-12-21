package com.icity.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A 类测试（v1.13）：日记图片 URL 解析 / 合并保留 / 媒体摘要。 */
final class V113LogicTest {

    private V113LogicTest() {
    }

    static void run() {
        System.out.println("[A] V113LogicTest");
        diaryImagesParse();
        diaryImagesMerge();
        diaryMediaSummary();
    }

    private static void diaryImagesParse() {
        String json = "{\"needLogin\":false,\"items\":["
                + "{\"id\":\"1\",\"account\":\"小明\",\"handle\":\"@xm\",\"content\":\"今天拍了三张\","
                + "\"media\":\"image\",\"images\":[\"https://img.icitycdn.com/a.jpg\","
                + "\"https://img.icitycdn.com/b.jpg\",\"https://img.icitycdn.com/c.jpg\"],"
                + "\"time\":\"2026-12-18 21:14\",\"ts\":0,\"url\":\"https://icity.ly/a/1\"},"
                + "{\"id\":\"2\",\"content\":\"\",\"media\":\"\","
                + "\"images\":[\"https://img.icitycdn.com/d.jpg\"],\"url\":\"https://icity.ly/a/2\"},"
                + "{\"id\":\"3\",\"content\":\"视频日记\",\"media\":\"video\","
                + "\"images\":[],\"url\":\"https://icity.ly/a/3\"}"
                + "]}";
        DiaryScraper.Result r = DiaryScraper.parse(json);
        Assert.eq("解析出 3 条日记", 3, r.items.size());
        Diary a = r.items.get(0);
        Assert.eq("抓取脚本返回的图片 URL 全部解析进模型", 3, a.images.size());
        Assert.eq("图片顺序保持不变", "https://img.icitycdn.com/b.jpg", a.images.get(1));
        Assert.ok("有图片即视为媒体日记", a.hasMedia());
        Assert.eq("多图摘要显示张数", "图片 · 3 张", a.mediaSummary());
        Diary b = r.items.get(1);
        Assert.ok("纯图片日记（无 media 字段但有图片）也算可用条目", b.isUsable() && b.hasMedia());
        Assert.eq("纯图片日记占位文案为［图片］", "［图片］", b.displayContent());
        Assert.eq("单图摘要显示「图片」", "图片", b.mediaSummary());
        Diary c = r.items.get(2);
        Assert.eq("视频日记无图片", 0, c.images.size());
        Assert.eq("视频摘要", "视频", c.mediaSummary());

        // 超过 9 张只保留前 9 张；空串/重复的忽略由抓取脚本与解析共同保证
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            if (i > 0) sb.append(",");
            sb.append("\"https://img.icitycdn.com/p").append(i).append(".jpg\"");
        }
        String many = "{\"items\":[{\"id\":\"9\",\"content\":\"很多图\",\"media\":\"image\",\"images\":["
                + sb + "]}]}";
        DiaryScraper.Result r2 = DiaryScraper.parse(many);
        Assert.eq("单条最多保留 9 张图片", 9, r2.items.get(0).images.size());
    }

    private static void diaryImagesMerge() {
        Diary oldOne = new Diary();
        oldOne.id = "x1";
        oldOne.content = "旧日记";
        oldOne.media = "image";
        oldOne.url = "https://icity.ly/a/x1";
        oldOne.images.add("https://img.icitycdn.com/old.jpg");

        Diary fresh = new Diary();
        fresh.id = "x1";
        fresh.content = "旧日记";
        fresh.media = "image";
        fresh.url = "https://icity.ly/a/x1";
        // 新抓取没有带出图片 URL（例如图片区懒加载失败）

        List<Diary> merged = Diary.merge(new ArrayList<Diary>(Arrays.asList(oldOne)),
                new ArrayList<Diary>(Arrays.asList(fresh)));
        Assert.eq("同一条日记合并后不重复", 1, merged.size());
        Assert.eq("新抓取缺图片时沿用旧缓存图片", 1, merged.get(0).images.size());
        Assert.eq("沿用旧缓存图片地址", "https://img.icitycdn.com/old.jpg", merged.get(0).images.get(0));
    }

    private static void diaryMediaSummary() {
        Diary d = new Diary();
        d.content = "纯文字";
        Assert.ok("纯文字日记 hasMedia=false", !d.hasMedia());
        Assert.eq("纯文字摘要为空", "", d.mediaSummary());
        d.images.add("https://img.icitycdn.com/1.jpg");
        d.images.add("https://img.icitycdn.com/2.jpg");
        Assert.eq("两张图摘要", "图片 · 2 张", d.mediaSummary());
        Assert.eq("mediaLabel 在只有图片 URL 时也返回图片", "图片", d.mediaLabel());
        Assert.ok("媒体标签与摘要互相覆盖到所有情况",
                d.mediaSummary().contains("2") && d.hasMedia() && d.isUsable());
    }
}
