package com.icity.app;

/**
 * 主题颜色方案（v1.15）：设置 → 主题 里除主题风（原生 / 推特 / Material 3）外还可选强调色。
 *
 * - 默认「海蓝」= 各主题原有配色（不在主题上叠加任何覆盖样式，原有视觉与守卫断言保持不变）；
 * - 其余 5 套（松绿 / 青碧 / 靛紫 / 暖橙 / 玫红）在 ThemeManager.apply 里通过主题 overlay
 *   （res/values/styles.xml 的 AppColor.* 样式）覆盖 icityAccent / icityPrimaryContainer 等语义色 attr，
 *   浅色主题（native / m3）用浅色组，深色主题（gxt）用深色组；
 * - Material 3 下的网页皮肤、桌面小部件、存为图片也读取这里的 M3 主色，保证内外配色一致。
 *
 * 纯 Java（不 import Android）：JVM 逻辑测试可直接编译校验，WebThemeCss 也复用这里的色值。
 */
public final class ThemeColors {

    private ThemeColors() {
    }

    /** SharedPreferences 键（与 WidgetProvider.PREFS 同一个文件）。 */
    public static final String PREF_KEY = "theme_color";

    public static final String DEFAULT = "blue";
    public static final String[] IDS = {"blue", "green", "teal", "purple", "orange", "rose"};
    public static final String[] LABELS = {"海蓝", "松绿", "青碧", "靛紫", "暖橙", "玫红"};

    /** 色板圆点颜色（与浅色 M3 primary 一致）。 */
    private static final int[] SWATCH = {
            0xFF415F91, 0xFF386A20, 0xFF006A6A, 0xFF6750A4, 0xFF8B5000, 0xFF9C414F
    };

    // ===== 浅色组（native / m3 / 网页皮肤 / 小部件）=====
    private static final int[] PRIMARY = {
            0xFF415F91, 0xFF386A20, 0xFF006A6A, 0xFF6750A4, 0xFF8B5000, 0xFF9C414F
    };
    private static final int[] PRIMARY_DARK = {
            0xFF34496F, 0xFF2C5518, 0xFF005454, 0xFF554294, 0xFF764300, 0xFF85323F
    };
    private static final int[] PRIMARY_DARKER = {
            0xFF293B5B, 0xFF224312, 0xFF003F3F, 0xFF45347A, 0xFF613600, 0xFF6E2733
    };
    private static final int[] PRIMARY_CONTAINER = {
            0xFFD6E3FF, 0xFFB7F0B1, 0xFF9CF0ED, 0xFFEADDFF, 0xFFFFDCBE, 0xFFFFD9DE
    };
    private static final int[] ON_PRIMARY_CONTAINER = {
            0xFF001B3E, 0xFF052100, 0xFF002020, 0xFF21005D, 0xFF2D1600, 0xFF3F0017
    };
    private static final int[] SECONDARY_CONTAINER = {
            0xFFDAE2F9, 0xFFD7E8CD, 0xFFCCE8E7, 0xFFE8DEF8, 0xFFFFDCC2, 0xFFF8D8DF
    };
    private static final int[] ON_SECONDARY_CONTAINER = {
            0xFF131C2B, 0xFF121F0F, 0xFF0B1F1F, 0xFF1D192B, 0xFF2B1700, 0xFF2F1219
    };
    private static final int[] TERTIARY_CONTAINER = {
            0xFFFAD8FD, 0xFFDCE8C0, 0xFFCDE9F5, 0xFFFFD8E4, 0xFFF5E0C3, 0xFFE9DDFF
    };
    private static final int[] ON_TERTIARY_CONTAINER = {
            0xFF28132E, 0xFF152014, 0xFF001E2B, 0xFF31111D, 0xFF28180A, 0xFF26143F
    };

    // ===== 深色组（gxt）=====
    private static final int[] DARK_ACCENT = {
            0xFF1D9BF0, 0xFF8BD98A, 0xFF5FD5D3, 0xFFCFBDFE, 0xFFFFB86B, 0xFFFFB1BE
    };
    private static final int[] DARK_PRIMARY_CONTAINER = {
            0xFF1C3B55, 0xFF1E3A20, 0xFF163C3C, 0xFF352A52, 0xFF4A2B00, 0xFF55202B
    };
    private static final int[] DARK_ON_PRIMARY_CONTAINER = {
            0xFFCFE8FF, 0xFFB7F0B1, 0xFF9CF0ED, 0xFFEADDFF, 0xFFFFDCBE, 0xFFFFD9DE
    };
    private static final int[] DARK_SECONDARY_CONTAINER = {
            0xFF26384A, 0xFF253528, 0xFF1E3434, 0xFF2E2640, 0xFF3D2814, 0xFF3E2228
    };
    private static final int[] DARK_ON_SECONDARY_CONTAINER = {
            0xFFE7E9EA, 0xFFD7E8CD, 0xFFCCE8E7, 0xFFE8DEF8, 0xFFFFDCC2, 0xFFF8D8DF
    };
    private static final int[] DARK_TERTIARY_CONTAINER = {
            0xFF3A2E4A, 0xFF26382A, 0xFF22343C, 0xFF42283A, 0xFF3B2C1A, 0xFF35284A
    };
    private static final int[] DARK_ON_TERTIARY_CONTAINER = {
            0xFFF0DCF7, 0xFFDCE8C0, 0xFFCDE9F5, 0xFFFFD8E4, 0xFFF5E0C3, 0xFFE9DDFF
    };

    // ===== 小部件夜间主色（M3）=====
    private static final int[] NIGHT_PRIMARY = {
            0xFFAAC7FF, 0xFFA4D79A, 0xFF7FD6D3, 0xFFD5C2FF, 0xFFFFB86B, 0xFFFFB1BE
    };

    /** 非法或空值回退到默认「海蓝」。 */
    public static String normalize(String id) {
        if (id != null) {
            for (int i = 0; i < IDS.length; i++) {
                if (IDS[i].equals(id)) return IDS[i];
            }
        }
        return DEFAULT;
    }

    public static int indexOf(String id) {
        String n = normalize(id);
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i].equals(n)) return i;
        }
        return 0;
    }

    /** 是否为默认方案（默认方案不叠加覆盖样式，保留各主题原有配色）。 */
    public static boolean isDefault(String id) {
        return DEFAULT.equals(normalize(id));
    }

    public static String labelOf(String id) {
        return LABELS[indexOf(id)];
    }

    public static int swatchOf(String id) {
        return SWATCH[indexOf(id)];
    }

    public static int primary(String id) {
        return PRIMARY[indexOf(id)];
    }

    public static int primaryDark(String id) {
        return PRIMARY_DARK[indexOf(id)];
    }

    public static int primaryDarker(String id) {
        return PRIMARY_DARKER[indexOf(id)];
    }

    public static int primaryContainer(String id) {
        return PRIMARY_CONTAINER[indexOf(id)];
    }

    public static int onPrimaryContainer(String id) {
        return ON_PRIMARY_CONTAINER[indexOf(id)];
    }

    public static int secondaryContainer(String id) {
        return SECONDARY_CONTAINER[indexOf(id)];
    }

    public static int onSecondaryContainer(String id) {
        return ON_SECONDARY_CONTAINER[indexOf(id)];
    }

    public static int tertiaryContainer(String id) {
        return TERTIARY_CONTAINER[indexOf(id)];
    }

    public static int onTertiaryContainer(String id) {
        return ON_TERTIARY_CONTAINER[indexOf(id)];
    }

    public static int darkAccent(String id) {
        return DARK_ACCENT[indexOf(id)];
    }

    public static int darkPrimaryContainer(String id) {
        return DARK_PRIMARY_CONTAINER[indexOf(id)];
    }

    public static int darkOnPrimaryContainer(String id) {
        return DARK_ON_PRIMARY_CONTAINER[indexOf(id)];
    }

    public static int darkSecondaryContainer(String id) {
        return DARK_SECONDARY_CONTAINER[indexOf(id)];
    }

    public static int darkOnSecondaryContainer(String id) {
        return DARK_ON_SECONDARY_CONTAINER[indexOf(id)];
    }

    public static int darkTertiaryContainer(String id) {
        return DARK_TERTIARY_CONTAINER[indexOf(id)];
    }

    public static int darkOnTertiaryContainer(String id) {
        return DARK_ON_TERTIARY_CONTAINER[indexOf(id)];
    }

    public static int nightPrimary(String id) {
        return NIGHT_PRIMARY[indexOf(id)];
    }

    /** 颜色转 CSS 十六进制（#RRGGBB，忽略 alpha）。 */
    public static String hex(int color) {
        return String.format("#%06X", color & 0x00FFFFFF);
    }

    public static String hexPrimary(String id) {
        return hex(primary(id));
    }

    public static String hexPrimaryContainer(String id) {
        return hex(primaryContainer(id));
    }

    public static String hexOnPrimaryContainer(String id) {
        return hex(onPrimaryContainer(id));
    }

    public static String hexPrimaryDark(String id) {
        return hex(primaryDark(id));
    }

    public static String hexPrimaryDarker(String id) {
        return hex(primaryDarker(id));
    }
}