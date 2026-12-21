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
        Assert.eq("预设主题色扩充到 12 套", 12, ThemeColors.IDS.length);
        Assert.eq("颜色名称共 12 个", 12, ThemeColors.LABELS.length);
        Assert.ok("前 6 套沿用静态 overlay，后 6 套走动态推导",
                !ThemeColors.usesDerivedPalette("blue")
                        && !ThemeColors.usesDerivedPalette("rose")
                        && ThemeColors.usesDerivedPalette("red")
                        && ThemeColors.usesDerivedPalette("brown")
                        && ThemeColors.usesDerivedPalette(ThemeColors.CUSTOM));
        Assert.eq("新增朱红色板圆点为朱红", 0xFFC62828, ThemeColors.swatchOf("red"));
        for (int i = 6; i < ThemeColors.IDS.length; i++) {
            String id = ThemeColors.IDS[i];
            int p = ThemeColors.primary(id);
            int pc = ThemeColors.primaryContainer(id);
            int onPc = ThemeColors.onPrimaryContainer(id);
            int dark = ThemeColors.darkAccent(id);
            int night = ThemeColors.nightPrimary(id);
            Assert.ok("新增色 " + id + " 主色适合浅底且容器色明显更浅、文字深",
                    luma(p) <= 0.46f && luma(pc) > luma(p) + 0.15f && luma(pc) > 0.55f
                            && luma(onPc) < 0.36f && luma(pc) > luma(onPc) + 0.25f);
            Assert.ok("新增色 " + id + " 深色强调色与夜间主色可读且不透明",
                    (dark >>> 24) == 0xFF && luma(dark) > 0.52f
                            && (night >>> 24) == 0xFF && luma(night) > 0.52f);
            Assert.ok("新增色 " + id + " 主色十六进制有效", ThemeColors.hexPrimary(id).matches("#[0-9A-F]{6}"));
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
        Assert.ok("12 套色的 id 与圆点色互不重复", unique);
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