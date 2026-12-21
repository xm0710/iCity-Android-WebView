package com.icity.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A 类测试（v1.19）：灵感模型 Inspiration（清理/媒体摘要/展示占位/排序/时间）。
 */
final class V119LogicTest {

    private V119LogicTest() {
    }

    static void run() {
        System.out.println("[A] V119LogicTest");
        cleanAndMedia();
        displayAndLabels();
        sortAndStamp();
    }

    private static void cleanAndMedia() {
        Assert.ok("null 清理返回 null", Inspiration.clean(null) == null);
        Inspiration empty = new Inspiration();
        Assert.ok("空内容不可用", Inspiration.clean(empty) == null);

        Inspiration text = new Inspiration();
        text.content = "  只在心里的想法  ";
        Inspiration c1 = Inspiration.clean(text);
        Assert.ok("纯文字可用并 trim", c1 != null && "只在心里的想法".equals(c1.content) && !c1.hasMedia());

        Inspiration img = new Inspiration();
        img.content = "配图灵感";
        img.media = "image";
        img.images.add(" /a/1.jpg ");
        img.images.add("/a/1.jpg");
        img.images.add("/a/2.jpg");
        img.images.add("");
        img.videoPath = "/a/v.mp4";
        Inspiration c2 = Inspiration.clean(img);
        Assert.eq("图片去重去空保留两张", 2, c2.images.size());
        Assert.ok("有图时忽略视频并归为 image", "image".equals(c2.media) && c2.videoPath.isEmpty());
        Assert.eq("图片摘要", "图片 · 2 张", c2.mediaSummary());
        Assert.eq("单图摘要", "图片", singleImage().mediaSummary());

        Inspiration vid = new Inspiration();
        vid.content = "";
        vid.media = "video";
        vid.videoPath = " /a/v.mp4 ";
        Inspiration c3 = Inspiration.clean(vid);
        Assert.ok("纯视频可用（有媒体）", c3 != null && c3.isUsable() && c3.isVideo());
        Assert.eq("视频摘要", "视频", c3.mediaSummary());
        Assert.eq("视频展示占位", "［视频］", c3.displayContent());
        Assert.ok("纯视频标记", c3.isPureMedia());

        Inspiration many = new Inspiration();
        many.content = "x";
        for (int i = 0; i < 15; i++) many.images.add("/p/" + i + ".jpg");
        Assert.eq("图片最多 9 张", Inspiration.MAX_IMAGES, Inspiration.clean(many).images.size());
    }

    private static Inspiration singleImage() {
        Inspiration d = new Inspiration();
        d.content = "c";
        d.images.add("/1.jpg");
        d.media = "image";
        return Inspiration.clean(d);
    }

    private static void displayAndLabels() {
        Inspiration d = new Inspiration();
        d.media = "image";
        d.images.add("/1.jpg");
        Assert.ok("纯图标记", d.isPureMedia());
        Assert.eq("纯图展示占位", "［图片］", d.displayContent());
        Assert.eq("图片标签", "图片", d.mediaLabel());
        d.content = "正文";
        Assert.eq("有文字直接展示正文", "正文", d.displayContent());
        Assert.ok("非纯图", !d.isPureMedia());
        Assert.ok("无媒体时标签为空", new Inspiration().mediaLabel().isEmpty());
    }

    private static void sortAndStamp() {
        Inspiration a = new Inspiration();
        a.content = "旧"; a.timeMs = 1000L;
        Inspiration b = new Inspiration();
        b.content = "新"; b.timeMs = 3000L;
        Inspiration c = new Inspiration();
        c.content = "中"; c.timeMs = 2000L;
        List<Inspiration> list = new ArrayList<Inspiration>(Arrays.asList(a, b, c));
        Inspiration.sortNewestFirst(list);
        Assert.eq("按时间降序", "新", list.get(0).content);
        Assert.eq("中间居中", "中", list.get(1).content);
        Assert.eq("最旧在最后", "旧", list.get(2).content);

        Inspiration s = new Inspiration();
        s.stamp(1792500000000L);
        Assert.ok("stamp 写入时间与格式化", s.timeMs > 0 && s.time != null && s.time.length() == 16
                && s.timeLabel().length() == 5 && s.dateLabel().contains("2026"));
    }
}