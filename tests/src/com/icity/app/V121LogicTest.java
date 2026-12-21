package com.icity.app;

/**
 * A 类测试（v1.21）：扩充预设主题色 + 自定义十六进制输入解析 + 动态色板推导。
 */
final class V121LogicTest {

    private V121LogicTest() {
    }

    static void run() {
        System.out.println("[A] V121LogicTest");
        morePresets();
        hexInput();
    }

    private static void morePresets() {
        Assert.eq("预设主题色保留 6 套（v1.23 从 12 精简回 6）", 6, ThemeColors.IDS.length);
        Assert.eq("预设颜色名称共 6 个", 6, ThemeColors.LABELS.length);
        Assert.ok("6 套预设均走静态 overlay，仅自定义槽位走动态推导",
                !ThemeColors.usesDerivedPalette("blue")
                        && !ThemeColors.usesDerivedPalette("rose")
                        && ThemeColors.usesDerivedPalette(ThemeColors.CUSTOM)
                        && ThemeColors.usesDerivedPalette(ThemeColors.customIdAt(ThemeColors.CUSTOM_COUNT - 1)));
        for (int i = 0; i < ThemeColors.IDS.length; i++) {
            String id = ThemeColors.IDS[i];
            Assert.ok("预设色 " + id + " 主色、容器与十六进制有效",
                    ThemeColors.hexPrimary(id).matches("#[0-9A-F]{6}")
                            && luma(ThemeColors.primary(id)) <= 0.46f
                            && (ThemeColors.darkAccent(id) >>> 24) == 0xFF
                            && (ThemeColors.nightPrimary(id) >>> 24) == 0xFF);
        }
        boolean unique = true;
        for (int i = 0; i < ThemeColors.IDS.length; i++) {
            for (int j = i + 1; j < ThemeColors.IDS.length; j++) {
                if (ThemeColors.IDS[i].equals(ThemeColors.IDS[j])
                        || ThemeColors.swatchOf(ThemeColors.IDS[i]) == ThemeColors.swatchOf(ThemeColors.IDS[j])) {
                    unique = false;
                }
            }
        }
        Assert.ok("6 套预设色的 id 与圆点色互不重复", unique);
    }

    private static void hexInput() {
        Assert.eq("带 # 的六位十六进制可解析", 0xFFE91E63, ThemeColors.parseHex("#E91E63"));
        Assert.eq("不带 # 与小写也可解析", 0xFF00AA55, ThemeColors.parseHex("00aa55"));
        Assert.eq("前后空格可忽略", 0xFF123456, ThemeColors.parseHex("  #123456  "));
        Assert.ok("位数不足判非法", ThemeColors.parseHex("#12345") == null);
        Assert.ok("位数过多判非法", ThemeColors.parseHex("#1234567") == null);
        Assert.ok("非十六进制字符判非法", ThemeColors.parseHex("#GGGGGG") == null);
        Assert.ok("空值判非法", ThemeColors.parseHex(null) == null && ThemeColors.parseHex("") == null);
    }

    private static float luma(int rgb) {
        return (0.299f * ((rgb >> 16) & 0xFF) + 0.587f * ((rgb >> 8) & 0xFF)
                + 0.114f * (rgb & 0xFF)) / 255f;
    }
}