package com.icity.app;

/**
 * A 类测试（v1.15）：主题颜色方案（ThemeColors）+ 网页皮肤换色 + 日记详情纯媒体判断。
 */
final class V115LogicTest {

    private V115LogicTest() {
    }

    static void run() {
        System.out.println("[A] V115LogicTest");
        colorSchemes();
        webCssFollowsPalette();
        pureMediaDiary();
    }

    private static void colorSchemes() {
        Assert.eq("默认颜色 = 海蓝", ThemeColors.DEFAULT, ThemeColors.normalize(null));
        Assert.eq("未知颜色回退海蓝", "blue", ThemeColors.normalize("not-a-color"));
        Assert.eq("合法颜色保持", "green", ThemeColors.normalize("green"));
        Assert.eq("颜色方案共 12 套（v1.21 扩充）", 12, ThemeColors.IDS.length);
        Assert.eq("颜色名共 12 个", 12, ThemeColors.LABELS.length);
        boolean uniqueIds = true, uniqueLabels = true;
        for (int i = 0; i < ThemeColors.IDS.length; i++) {
            Assert.ok("方案 id 非空且 label 非空：" + i,
                    ThemeColors.IDS[i] != null && !ThemeColors.IDS[i].isEmpty()
                            && ThemeColors.LABELS[i] != null && !ThemeColors.LABELS[i].isEmpty());
            for (int j = i + 1; j < ThemeColors.IDS.length; j++) {
                if (ThemeColors.IDS[i].equals(ThemeColors.IDS[j])) uniqueIds = false;
                if (ThemeColors.LABELS[i].equals(ThemeColors.LABELS[j])) uniqueLabels = false;
                if (ThemeColors.primary(ThemeColors.IDS[i]) == ThemeColors.primary(ThemeColors.IDS[j])) uniqueLabels = false;
            }
        }
        Assert.ok("方案 id 不重复", uniqueIds);
        Assert.ok("方案名称与主色互不重复", uniqueLabels);
        Assert.ok("海蓝为默认且主色 = M3 默认 #415F91",
                ThemeColors.isDefault("blue") && !ThemeColors.isDefault("green")
                        && ThemeColors.primary("blue") == 0xFF415F91
                        && ThemeColors.primaryContainer("blue") == 0xFFD6E3FF
                        && ThemeColors.onPrimaryContainer("blue") == 0xFF001B3E);
        Assert.eq("颜色转 CSS 十六进制（忽略 alpha）", "#386A20", ThemeColors.hexPrimary("green"));
        Assert.eq("容器色转十六进制", "#B7F0B1", ThemeColors.hexPrimaryContainer("green"));
        Assert.eq("深色组强调色可用", "#8BD98A", ThemeColors.hex(ThemeColors.darkAccent("green")));
        boolean allOpaque = true;
        for (String id : ThemeColors.IDS) {
            if ((ThemeColors.primary(id) >>> 24) != 0xFF || (ThemeColors.swatchOf(id) >>> 24) != 0xFF
                    || (ThemeColors.darkAccent(id) >>> 24) != 0xFF) allOpaque = false;
        }
        Assert.ok("所有色板颜色均为不透明实色", allOpaque);
    }

    private static void webCssFollowsPalette() {
        String def = WebThemeCss.buildCss();
        Assert.ok("默认网页皮肤仍使用海蓝主色组",
                def.contains("#415F91") && def.contains("#D6E3FF") && def.contains("#001B3E"));
        String green = WebThemeCss.buildCss(
                ThemeColors.hexPrimary("green"), ThemeColors.hexPrimaryContainer("green"),
                ThemeColors.hexOnPrimaryContainer("green"), ThemeColors.hexPrimaryDark("green"),
                ThemeColors.hexPrimaryDarker("green"));
        Assert.ok("换松绿后网页皮肤主色替换为松绿",
                green.contains("#386A20") && green.contains("#B7F0B1") && green.contains("#052100"));
        Assert.ok("换色后不再残留默认海蓝主色",
                !green.contains("#415F91") && !green.contains("#D6E3FF") && !green.contains("#001B3E"));
        Assert.ok("换色只动主色组：表面/文字/描边保持中性色",
                green.contains("#F9F9FF") && green.contains("#191C20") && green.contains("#E1E2E9")
                        && green.contains("#C4C6D0"));
        Assert.ok("换色后样式依然无单引号、无外部资源、花括号成对",
                !green.contains("'") && !green.contains("url(") && !green.contains("@import")
                        && count(green, "{") == count(green, "}") && count(green, "{") > 80);
        String js = WebThemeCss.buildApplyScript(green);
        Assert.ok("按色板生成的注入脚本仍为单行且带新主色",
                js.indexOf('\n') < 0 && js.contains("#386A20"));
        Assert.eq("仅传 CSS 时才注入指定样式（默认脚本仍包含海蓝）",
                true, WebThemeCss.buildApplyScript().contains("#415F91"));
    }

    private static void pureMediaDiary() {
        Diary img = new Diary();
        img.content = "";
        img.media = "image";
        Assert.ok("空正文 + 图片 = 纯媒体（详情不显示占位）", img.isPureMedia());
        Assert.eq("纯媒体在列表仍保留展示占位", "［图片］", img.displayContent());
        Diary video = new Diary();
        video.content = "   ";
        video.media = "video";
        Assert.ok("空正文 + 视频 = 纯媒体", video.isPureMedia());
        Diary mixed = new Diary();
        mixed.content = "海边";
        mixed.media = "image";
        mixed.images.add("https://example.com/a.jpg");
        Assert.ok("有文字 + 图片不是纯媒体", !mixed.isPureMedia());
        Diary textOnly = new Diary();
        textOnly.content = "今天";
        Assert.ok("纯文字不是纯媒体", !textOnly.isPureMedia());
        Diary empty = new Diary();
        Assert.ok("无正文无媒体不是纯媒体", !empty.isPureMedia());
    }

    private static int count(String s, String sub) {
        int n = 0, i = 0;
        while ((i = s.indexOf(sub, i)) >= 0) {
            n++;
            i += sub.length();
        }
        return n;
    }
}