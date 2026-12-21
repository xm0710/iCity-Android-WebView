package com.icity.app;

/**
 * A 类测试（v1.23）：预设主题色精简为 6 套 + 6 套可独立保存的自定义颜色槽位。
 */
final class V123LogicTest {

    private V123LogicTest() {
    }

    static void run() {
        System.out.println("[A] V123LogicTest");
        presetsShrunk();
        multipleCustomSlots();
    }

    private static void presetsShrunk() {
        Assert.eq("预设主题色精简为 6 套", 6, ThemeColors.IDS.length);
        Assert.eq("预设名称共 6 个", 6, ThemeColors.LABELS.length);
        Assert.eq("颜色方案共 6 套", 6, ThemeColors.LABELS.length);
        Assert.ok("旧的 12 套附加色 id 已不再是预设",
                !"red".equals(ThemeColors.normalize("red"))
                        && !"brown".equals(ThemeColors.normalize("brown")));
    }

    private static void multipleCustomSlots() {
        Assert.eq("开放 6 套自定义颜色槽位", 6, ThemeColors.CUSTOM_IDS.length);
        Assert.eq("自定义槽位常量与 id 数量一致", 6, ThemeColors.CUSTOM_COUNT);
        Assert.ok("每个自定义槽位 id 唯一且都能 normalize 保留",
                unique(ThemeColors.CUSTOM_IDS)
                        && ThemeColors.CUSTOM.equals(ThemeColors.normalize("custom"))
                        && ThemeColors.customIdAt(5).equals(ThemeColors.normalize(ThemeColors.customIdAt(5))));
        Assert.ok("6 个自定义槽位默认色互不相同", defaultsUnique());

        // 分别给两个槽位设置不同颜色，互不影响
        ThemeColors.setCustomAt(0, 0xFFE91E63);
        ThemeColors.setCustomAt(1, 0xFF00AA55);
        ThemeColors.setCustomAt(2, 0xFF3366CC);
        Assert.eq("槽位 0 保存自己的颜色", 0xFFE91E63, ThemeColors.customAt(0));
        Assert.eq("槽位 1 保存自己的颜色", 0xFF00AA55, ThemeColors.customAt(1));
        Assert.eq("槽位 2 保存自己的颜色", 0xFF3366CC, ThemeColors.customAt(2));
        Assert.eq("custom() 仍返回槽位 0 兼容旧接口", 0xFFE91E63, ThemeColors.custom());
        Assert.eq("customOf 按 id 取对应槽位颜色", 0xFF00AA55, ThemeColors.customOf(ThemeColors.customIdAt(1)));
        Assert.eq("swatchOf 自定义槽位取对应颜色", 0xFF3366CC, ThemeColors.swatchOf(ThemeColors.customIdAt(2)));

        // 两个槽位颜色不同 => 推导主色不同；改一个不影响另一个
        String p0 = ThemeColors.hexPrimary(ThemeColors.customIdAt(0));
        String p1 = ThemeColors.hexPrimary(ThemeColors.customIdAt(1));
        Assert.ok("不同自定义槽位推导出不同主色", !p0.equals(p1));
        ThemeColors.setCustomAt(0, 0xFF222222);
        Assert.eq("修改槽位 0 不影响槽位 1", 0xFF00AA55, ThemeColors.customAt(1));
        Assert.eq("槽位 1 主色保持", p1, ThemeColors.hexPrimary(ThemeColors.customIdAt(1)));

        // 忽略 alpha、非法槽位安全兜底
        ThemeColors.setCustomAt(3, 0x00123456);
        Assert.eq("自定义槽位色值始终不透明", 0xFF123456, ThemeColors.customAt(3));
        ThemeColors.setCustomAt(99, 0xFF000000);
        ThemeColors.setCustomAt(-1, 0xFF000000);
        Assert.ok("越界槽位 set 不崩溃", ThemeColors.customAt(-1) == ThemeColors.defaultCustomAt(0));

        // 每个自定义槽位都走动态推导，且标签可区分
        for (int i = 0; i < ThemeColors.CUSTOM_COUNT; i++) {
            String id = ThemeColors.customIdAt(i);
            Assert.ok("自定义槽位 " + id + " 走动态色板", ThemeColors.usesDerivedPalette(id));
            Assert.eq("槽位下标反查", i, ThemeColors.customSlotOf(id));
            Assert.ok("自定义槽位标签非空", !ThemeColors.labelOf(id).isEmpty());
            Assert.ok("自定义槽位主色十六进制有效", ThemeColors.hexPrimary(id).matches("#[0-9A-F]{6}"));
        }
        Assert.ok("槽位 0 标签兼容旧测试", "自定义".equals(ThemeColors.labelOf(ThemeColors.CUSTOM)));
        Assert.ok("槽位持久化键互不重复",
                !ThemeColors.prefKeyForSlot(0).equals(ThemeColors.prefKeyForSlot(1))
                        && ThemeColors.PREF_CUSTOM_KEY.equals(ThemeColors.prefKeyForSlot(0)));

        // 恢复默认，避免影响后续用例
        for (int i = 0; i < ThemeColors.CUSTOM_COUNT; i++) {
            ThemeColors.setCustomAt(i, ThemeColors.defaultCustomAt(i));
        }
    }

    private static boolean unique(String[] arr) {
        for (int i = 0; i < arr.length; i++) {
            if (arr[i] == null || arr[i].isEmpty()) return false;
            for (int j = i + 1; j < arr.length; j++) {
                if (arr[i].equals(arr[j])) return false;
            }
        }
        return true;
    }

    private static boolean defaultsUnique() {
        for (int i = 0; i < ThemeColors.CUSTOM_COUNT; i++) {
            for (int j = i + 1; j < ThemeColors.CUSTOM_COUNT; j++) {
                if (ThemeColors.defaultCustomAt(i) == ThemeColors.defaultCustomAt(j)) return false;
            }
        }
        return true;
    }
}