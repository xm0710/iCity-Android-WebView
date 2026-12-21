package com.icity.app;

/**
 * A 类测试（v1.16）：主题自定义颜色（ThemeColors 推导）+ 网页皮肤换色 + 选中环/弹窗约定。
 */
final class V116LogicTest {

    private V116LogicTest() {
    }

    static void run() {
        System.out.println("[A] V116LogicTest");
        customColorScheme();
        customPalette();
        customWebCss();
    }

    private static void customColorScheme() {
        Assert.eq("custom 是合法颜色 id", "custom", ThemeColors.normalize(ThemeColors.CUSTOM));
        Assert.ok("custom 不是默认方案", !ThemeColors.isDefault(ThemeColors.CUSTOM));
        Assert.eq("custom 名称显示「自定义」", "自定义", ThemeColors.labelOf(ThemeColors.CUSTOM));
        Assert.eq("预设颜色保持 6 套，不受自定义槽位影响", 6, ThemeColors.IDS.length);
        ThemeColors.setCustom(0xFF3478F6);
        Assert.eq("自定义色值忽略 alpha 保存为不透明", 0xFF3478F6, ThemeColors.custom());
        Assert.eq("自定义色板圆点取所选颜色", 0xFF3478F6, ThemeColors.swatchOf(ThemeColors.CUSTOM));
        ThemeColors.setCustom(0x00123456);
        Assert.eq("自定义颜色始终不透明", 0xFF123456, ThemeColors.custom());
    }

    private static void customPalette() {
        // 亮黄色：浅色主色应被压暗以保证白底可读，深色强调色保持明亮
        ThemeColors.setCustom(0xFFFFCC00);
        int primary = ThemeColors.primary(ThemeColors.CUSTOM);
        int pc = ThemeColors.primaryContainer(ThemeColors.CUSTOM);
        int onPc = ThemeColors.onPrimaryContainer(ThemeColors.CUSTOM);
        int dark = ThemeColors.darkAccent(ThemeColors.CUSTOM);
        int night = ThemeColors.nightPrimary(ThemeColors.CUSTOM);
        Assert.ok("亮色自定义主色被压暗（适合白底）", luma(primary) <= 0.46f && luma(primary) < luma(0xFFCC00));
        Assert.ok("自定义容器色为浅色、onContainer 为深色", luma(pc) > 0.82f && luma(onPc) < 0.36f);
        Assert.ok("自定义深色主题强调色被提亮（适合深底）", luma(dark) > 0.52f);
        Assert.ok("自定义夜间主色为不透明亮色", (night >>> 24) == 0xFF && luma(night) > 0.52f);
        int[] all = {primary, ThemeColors.primaryDark(ThemeColors.CUSTOM), ThemeColors.primaryDarker(ThemeColors.CUSTOM),
                pc, onPc, ThemeColors.secondaryContainer(ThemeColors.CUSTOM),
                ThemeColors.onSecondaryContainer(ThemeColors.CUSTOM), ThemeColors.tertiaryContainer(ThemeColors.CUSTOM),
                ThemeColors.onTertiaryContainer(ThemeColors.CUSTOM), dark, ThemeColors.darkPrimaryContainer(ThemeColors.CUSTOM),
                ThemeColors.darkOnPrimaryContainer(ThemeColors.CUSTOM), ThemeColors.darkSecondaryContainer(ThemeColors.CUSTOM),
                ThemeColors.darkOnSecondaryContainer(ThemeColors.CUSTOM), ThemeColors.darkTertiaryContainer(ThemeColors.CUSTOM),
                ThemeColors.darkOnTertiaryContainer(ThemeColors.CUSTOM), night};
        boolean opaque = true;
        for (int c : all) if ((c >>> 24) != 0xFF) opaque = false;
        Assert.ok("自定义推导出的整套色板全部为不透明实色", opaque);
        Assert.eq("自定义主色十六进制可生成 CSS 色值",
                ThemeColors.hex(primary), ThemeColors.hexPrimary(ThemeColors.CUSTOM));

        // 换一个自定义色，推导结果应随之变化
        String before = ThemeColors.hexPrimary(ThemeColors.CUSTOM);
        ThemeColors.setCustom(0xFF00AA55);
        String after = ThemeColors.hexPrimary(ThemeColors.CUSTOM);
        Assert.ok("修改自定义色后主色随之改变", !before.equals(after));
        Assert.ok("暗色自定义色保持可读", luma(ThemeColors.primary(ThemeColors.CUSTOM)) <= 0.46f
                && luma(ThemeColors.darkAccent(ThemeColors.CUSTOM)) > 0.52f);

        // HSV 互转基本正确
        int round = ThemeColors.hsvToRgb(210f, 0.75f, 0.8f);
        float[] hsv = ThemeColors.rgbToHsv(round);
        Assert.ok("HSV 往返色相/饱和度/明度基本一致",
                Math.abs(hsv[0] - 210f) < 1f && Math.abs(hsv[1] - 0.75f) < 0.02f && Math.abs(hsv[2] - 0.8f) < 0.02f);
    }

    private static void customWebCss() {
        ThemeColors.setCustom(0xFF00AA55);
        String css = WebThemeCss.buildCss(
                ThemeColors.hexPrimary(ThemeColors.CUSTOM), ThemeColors.hexPrimaryContainer(ThemeColors.CUSTOM),
                ThemeColors.hexOnPrimaryContainer(ThemeColors.CUSTOM), ThemeColors.hexPrimaryDark(ThemeColors.CUSTOM),
                ThemeColors.hexPrimaryDarker(ThemeColors.CUSTOM));
        Assert.ok("自定义色生成网页皮肤后含推导主色且不残留默认海蓝",
                css.contains(ThemeColors.hexPrimary(ThemeColors.CUSTOM)) && !css.contains("#415F91"));
        Assert.ok("自定义色网页皮肤仍无单引号/外部资源且花括号成对",
                !css.contains("'") && !css.contains("url(") && !css.contains("@import")
                        && count(css, "{") == count(css, "}") && count(css, "{") > 80);
        String js = WebThemeCss.buildApplyScript(css);
        Assert.ok("自定义色注入脚本仍为单行", js.indexOf('\n') < 0
                && js.contains(ThemeColors.hexPrimary(ThemeColors.CUSTOM)));
        ThemeColors.setCustom(0xFF415F91);
    }

    private static float luma(int rgb) {
        return (0.299f * ((rgb >> 16) & 0xFF) + 0.587f * ((rgb >> 8) & 0xFF)
                + 0.114f * (rgb & 0xFF)) / 255f;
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