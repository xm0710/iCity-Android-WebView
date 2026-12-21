package com.icity.app;

/**
 * 主题颜色方案（v1.15；v1.16 支持自定义颜色）：
 * - 默认「海蓝」= 各主题原有配色（不在主题上叠加任何覆盖样式，原有视觉与守卫断言保持不变）；
 * - 其余 5 套预设（松绿 / 青碧 / 靛紫 / 暖橙 / 玫红）在 ThemeManager.apply 里通过主题 overlay
 *   （res/values/styles.xml 的 AppColor.* 样式）覆盖 icityAccent / icityPrimaryContainer 等语义色 attr，
 *   浅色主题（native / m3）用浅色组，深色主题（gxt）用深色组；
 * - v1.16「自定义」：用户在设置里用色相/饱和度/明度滑块任选一种颜色（id = custom，ARGB 存 theme_color_custom），
 *   调色板由所选颜色按 HSV 规则实时推导（primary / 容器 / 深色组 / 夜间主色），
 *   由 Glass.attr / ThemeManager.customAttr 动态提供，网页皮肤、小部件、存为图片同样复用推导结果。
 *
 * 纯 Java（不 import Android）：JVM 逻辑测试可直接编译校验，WebThemeCss 也复用这里的色值。
 */
public final class ThemeColors {

    private ThemeColors() {
    }

    /** SharedPreferences 键（与 WidgetProvider.PREFS 同一个文件）。 */
    public static final String PREF_KEY = "theme_color";
    /** 自定义颜色的 ARGB 值（仅 id = custom 时生效）。 */
    public static final String PREF_CUSTOM_KEY = "theme_color_custom";

    public static final String DEFAULT = "blue";
    public static final String CUSTOM = "custom";
    /** v1.23：6 套预设色 + 6 套可自定义颜色（每个槽位独立保存，可随时改色）。 */
    public static final String[] IDS = {"blue", "green", "teal", "purple", "orange", "rose"};
    public static final String[] LABELS = {"海蓝", "松绿", "青碧", "靛紫", "暖橙", "玫红"};
    public static final String[] CUSTOM_IDS = {"custom", "custom2", "custom3", "custom4", "custom5", "custom6"};
    public static final int CUSTOM_COUNT = 6;

    /** 自定义槽位默认色（槽位 0 兼容 v1.16 的单一自定义色默认值）。 */
    private static final int[] CUSTOM_DEFAULTS = {
            0xFF415F91, 0xFFF9A825, 0xFF9C27B0, 0xFFFF7043, 0xFF00A884, 0xFF1E88E5
    };

    /** 前 6 套使用 styles.xml 静态 overlay；自定义色走动态推导整套色板。 */
    private static final int STATIC_COUNT = 6;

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

    /** v1.16：自定义色（槽位 0，0xFFRRGGBB），由 ThemeManager.colorOf 从偏好写入。 */
    private static volatile int sCustom = 0xFF415F91;
    /** v1.23：6 个自定义颜色槽位，各自独立保存。 */
    private static final int[] sCustoms = CUSTOM_DEFAULTS.clone();

    /** 设置当前自定义颜色（槽位 0，兼容旧调用；忽略 alpha，始终不透明）。 */
    public static void setCustom(int argb) {
        setCustomAt(0, argb);
    }

    /** 设置第 slot 个自定义槽位的颜色（忽略 alpha，始终不透明）。 */
    public static void setCustomAt(int slot, int argb) {
        if (slot < 0 || slot >= CUSTOM_COUNT) return;
        sCustoms[slot] = 0xFF000000 | (argb & 0x00FFFFFF);
        if (slot == 0) sCustom = sCustoms[0];
    }

    /** 当前自定义颜色（槽位 0，0xFFRRGGBB）。 */
    public static int custom() {
        return sCustom;
    }

    /** 第 slot 个自定义槽位的当前颜色（默认色兜底）。 */
    public static int customAt(int slot) {
        if (slot < 0 || slot >= CUSTOM_COUNT) return CUSTOM_DEFAULTS[0];
        return sCustoms[slot];
    }

    /** 自定义槽位的默认颜色。 */
    public static int defaultCustomAt(int slot) {
        if (slot < 0 || slot >= CUSTOM_COUNT) return CUSTOM_DEFAULTS[0];
        return CUSTOM_DEFAULTS[slot];
    }

    /** 自定义槽位 id（slot 0 为历史 "custom"）。 */
    public static String customIdAt(int slot) {
        if (slot < 0 || slot >= CUSTOM_COUNT) return CUSTOM;
        return CUSTOM_IDS[slot];
    }

    /** 自定义槽位下标（0..5）；不是自定义 id 返回 -1。 */
    public static int customSlotOf(String id) {
        if (id != null) {
            for (int i = 0; i < CUSTOM_COUNT; i++) {
                if (CUSTOM_IDS[i].equals(id)) return i;
            }
        }
        return -1;
    }

    /** 自定义颜色对应的 SharedPreferences 键（槽位 0 兼容旧键）。 */
    public static String prefKeyForSlot(int slot) {
        return slot <= 0 ? PREF_CUSTOM_KEY : PREF_CUSTOM_KEY + "_" + (slot + 1);
    }

    /** 某个自定义 id 的实际色值。 */
    public static int customOf(String id) {
        int slot = customSlotOf(id);
        return slot < 0 ? sCustom : sCustoms[slot];
    }

    public static boolean isCustom(String id) {
        return customSlotOf(id) >= 0;
    }

    /** 是否走动态推导色板：全部自定义槽位走动态推导；6 套预设均有静态 overlay。 */
    public static boolean usesDerivedPalette(String id) {
        return isCustom(id);
    }

    /** 动态推导的基准色。 */
    private static int baseColorOf(String id) {
        if (isCustom(id)) return customOf(id);
        return SWATCH[indexOf(id)];
    }

    /** 解析用户输入的 #RRGGBB / RRGGBB（忽略 # 与大小写）；非法返回 null。 */
    public static Integer parseHex(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.startsWith("#")) s = s.substring(1);
        if (s.length() != 6) return null;
        for (int i = 0; i < 6; i++) {
            char ch = s.charAt(i);
            boolean hex = (ch >= '0' && ch <= '9') || (ch >= 'a' && ch <= 'f') || (ch >= 'A' && ch <= 'F');
            if (!hex) return null;
        }
        try {
            return 0xFF000000 | Integer.parseInt(s, 16);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 非法或空值回退到默认「海蓝」；任意自定义槽位均合法保留。 */
    public static String normalize(String id) {
        if (isCustom(id)) return id;
        if (id != null) {
            for (String s : IDS) {
                if (s.equals(id)) return s;
            }
        }
        return DEFAULT;
    }

    /** 预设下标；自定义或未知返回 -1（用之前先 normalize）。 */
    public static int indexOf(String id) {
        if (id == null) return 0;
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i].equals(id)) return i;
        }
        return isCustom(id) ? -1 : 0;
    }

    /** 是否为默认方案（默认方案不叠加覆盖样式，保留各主题原有配色）。 */
    public static boolean isDefault(String id) {
        return DEFAULT.equals(normalize(id));
    }

    public static String labelOf(String id) {
        int slot = customSlotOf(id);
        if (slot >= 0) return slot == 0 ? "自定义" : "自定义 " + (slot + 1);
        return LABELS[indexOf(id)];
    }

    public static int swatchOf(String id) {
        int slot = customSlotOf(id);
        if (slot >= 0) return sCustoms[slot];
        return SWATCH[indexOf(id)];
    }

    public static int primary(String id) {
        if (usesDerivedPalette(id)) return derivePrimary(baseColorOf(id));
        return PRIMARY[indexOf(id)];
    }

    public static int primaryDark(String id) {
        if (usesDerivedPalette(id)) {
            float[] hsv = rgbToHsv(derivePrimary(baseColorOf(id)));
            return hsvToRgb(hsv[0], hsv[1], clamp(hsv[2] * 0.82f, 0.08f, 1f));
        }
        return PRIMARY_DARK[indexOf(id)];
    }

    public static int primaryDarker(String id) {
        if (usesDerivedPalette(id)) {
            float[] hsv = rgbToHsv(derivePrimary(baseColorOf(id)));
            return hsvToRgb(hsv[0], hsv[1], clamp(hsv[2] * 0.66f, 0.06f, 1f));
        }
        return PRIMARY_DARKER[indexOf(id)];
    }

    public static int primaryContainer(String id) {
        if (usesDerivedPalette(id)) {
            float[] hsv = rgbToHsv(derivePrimary(baseColorOf(id)));
            return hsvToRgb(hsv[0], clamp(hsv[1] * 0.55f, 0.08f, 1f), 0.94f);
        }
        return PRIMARY_CONTAINER[indexOf(id)];
    }

    public static int onPrimaryContainer(String id) {
        if (usesDerivedPalette(id)) {
            float[] hsv = rgbToHsv(derivePrimary(baseColorOf(id)));
            return hsvToRgb(hsv[0], hsv[1], clamp(hsv[2] * 0.38f, 0.14f, 0.32f));
        }
        return ON_PRIMARY_CONTAINER[indexOf(id)];
    }

    public static int secondaryContainer(String id) {
        if (usesDerivedPalette(id)) {
            float[] hsv = rgbToHsv(derivePrimary(baseColorOf(id)));
            return hsvToRgb(hsv[0], clamp(hsv[1] * 0.36f, 0.05f, 0.42f), 0.90f);
        }
        return SECONDARY_CONTAINER[indexOf(id)];
    }

    public static int onSecondaryContainer(String id) {
        if (usesDerivedPalette(id)) {
            float[] hsv = rgbToHsv(derivePrimary(baseColorOf(id)));
            return hsvToRgb(hsv[0], clamp(hsv[1] * 0.55f, 0.08f, 0.6f), 0.22f);
        }
        return ON_SECONDARY_CONTAINER[indexOf(id)];
    }

    public static int tertiaryContainer(String id) {
        if (usesDerivedPalette(id)) {
            float[] hsv = rgbToHsv(derivePrimary(baseColorOf(id)));
            return hsvToRgb((hsv[0] + 55f) % 360f, clamp(hsv[1] * 0.5f, 0.08f, 0.5f), 0.94f);
        }
        return TERTIARY_CONTAINER[indexOf(id)];
    }

    public static int onTertiaryContainer(String id) {
        if (usesDerivedPalette(id)) {
            float[] hsv = rgbToHsv(derivePrimary(baseColorOf(id)));
            return hsvToRgb((hsv[0] + 55f) % 360f, clamp(hsv[1] * 0.7f, 0.1f, 0.7f), 0.25f);
        }
        return ON_TERTIARY_CONTAINER[indexOf(id)];
    }

    public static int darkAccent(String id) {
        if (usesDerivedPalette(id)) return deriveDarkAccent(baseColorOf(id));
        return DARK_ACCENT[indexOf(id)];
    }

    public static int darkPrimaryContainer(String id) {
        if (usesDerivedPalette(id)) {
            float[] hsv = rgbToHsv(derivePrimary(baseColorOf(id)));
            return hsvToRgb(hsv[0], clamp(hsv[1] * 0.55f, 0.08f, 0.6f),
                    clamp(hsv[2] * 0.44f, 0.16f, 0.3f));
        }
        return DARK_PRIMARY_CONTAINER[indexOf(id)];
    }

    public static int darkOnPrimaryContainer(String id) {
        if (usesDerivedPalette(id)) {
            float[] hsv = rgbToHsv(derivePrimary(baseColorOf(id)));
            return hsvToRgb(hsv[0], clamp(hsv[1] * 0.55f, 0.08f, 0.5f), 0.92f);
        }
        return DARK_ON_PRIMARY_CONTAINER[indexOf(id)];
    }

    public static int darkSecondaryContainer(String id) {
        if (usesDerivedPalette(id)) {
            float[] hsv = rgbToHsv(derivePrimary(baseColorOf(id)));
            return hsvToRgb(hsv[0], clamp(hsv[1] * 0.4f, 0.06f, 0.42f), 0.21f);
        }
        return DARK_SECONDARY_CONTAINER[indexOf(id)];
    }

    public static int darkOnSecondaryContainer(String id) {
        if (usesDerivedPalette(id)) {
            float[] hsv = rgbToHsv(derivePrimary(baseColorOf(id)));
            return hsvToRgb(hsv[0], clamp(hsv[1] * 0.36f, 0.05f, 0.42f), 0.88f);
        }
        return DARK_ON_SECONDARY_CONTAINER[indexOf(id)];
    }

    public static int darkTertiaryContainer(String id) {
        if (usesDerivedPalette(id)) {
            float[] hsv = rgbToHsv(derivePrimary(baseColorOf(id)));
            return hsvToRgb((hsv[0] + 55f) % 360f, clamp(hsv[1] * 0.36f, 0.06f, 0.4f), 0.22f);
        }
        return DARK_TERTIARY_CONTAINER[indexOf(id)];
    }

    public static int darkOnTertiaryContainer(String id) {
        if (usesDerivedPalette(id)) {
            float[] hsv = rgbToHsv(derivePrimary(baseColorOf(id)));
            return hsvToRgb((hsv[0] + 55f) % 360f, clamp(hsv[1] * 0.46f, 0.06f, 0.45f), 0.90f);
        }
        return DARK_ON_TERTIARY_CONTAINER[indexOf(id)];
    }

    public static int nightPrimary(String id) {
        if (usesDerivedPalette(id)) {
            float[] hsv = rgbToHsv(deriveDarkAccent(baseColorOf(id)));
            return hsvToRgb(hsv[0], clamp(hsv[1] * 0.72f, 0.08f, 0.72f), 0.96f);
        }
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

    // ===== v1.16 自定义颜色推导（纯 Java 数学，不依赖 Android Color）=====

    /** 浅色主题主色：保留色相，过亮时压暗到适合白底阅读/白字按钮。 */
    static int derivePrimary(int color) {
        int rgb = color & 0x00FFFFFF;
        float lum = luminance(rgb);
        if (lum > 0.42f) {
            float[] hsv = rgbToHsv(rgb);
            float v = hsv[2] * (0.42f / lum);
            return hsvToRgb(hsv[0], hsv[1], clamp(v, 0.16f, 0.9f));
        }
        return 0xFF000000 | rgb;
    }

    /** 深色主题强调色：保留色相，过暗时混白提亮到适合深底阅读。 */
    static int deriveDarkAccent(int color) {
        int rgb = color & 0x00FFFFFF;
        float lum = luminance(rgb);
        if (lum < 0.52f) {
            float[] hsv = rgbToHsv(rgb);
            // 提亮但保留一定饱和度，避免变灰
            float target = 0.52f + (0.52f - lum) * 0.6f;
            float v = Math.min(1f, hsv[2] + target * 0.75f);
            float s = hsv[1] * (1f - 0.35f * target);
            int out = hsvToRgb(hsv[0], clamp(s, 0.12f, 1f), clamp(v, 0.5f, 1f));
            if (luminance(out) < 0.52f) {
                out = mixRgb(out, 0xFFFFFF, 0.35f);
            }
            return 0xFF000000 | out;
        }
        return 0xFF000000 | rgb;
    }

    private static float luminance(int rgb) {
        return (0.299f * ((rgb >> 16) & 0xFF) + 0.587f * ((rgb >> 8) & 0xFF)
                + 0.114f * (rgb & 0xFF)) / 255f;
    }

    private static int mixRgb(int a, int b, float t) {
        float w = clamp(t, 0f, 1f);
        int r = Math.round(((a >> 16) & 0xFF) * (1 - w) + ((b >> 16) & 0xFF) * w);
        int g = Math.round(((a >> 8) & 0xFF) * (1 - w) + ((b >> 8) & 0xFF) * w);
        int bl = Math.round((a & 0xFF) * (1 - w) + (b & 0xFF) * w);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    /** RGB(0xRRGGBB) → HSV（h 0..360，s/v 0..1）。 */
    static float[] rgbToHsv(int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float d = max - min;
        float h = 0f;
        if (d > 0f) {
            if (max == r) h = 60f * (((g - b) / d) % 6f);
            else if (max == g) h = 60f * ((b - r) / d + 2f);
            else h = 60f * ((r - g) / d + 4f);
            if (h < 0f) h += 360f;
        }
        float s = max == 0f ? 0f : d / max;
        return new float[]{h, s, max};
    }

    /** HSV(h 0..360, s/v 0..1) → 不透明 ARGB。 */
    static int hsvToRgb(float h, float s, float v) {
        float hh = ((h % 360f) + 360f) % 360f;
        float ss = clamp(s, 0f, 1f);
        float vv = clamp(v, 0f, 1f);
        float c = vv * ss;
        float x = c * (1f - Math.abs((hh / 60f) % 2f - 1f));
        float m = vv - c;
        float r = 0, g = 0, b = 0;
        if (hh < 60f) { r = c; g = x; }
        else if (hh < 120f) { r = x; g = c; }
        else if (hh < 180f) { g = c; b = x; }
        else if (hh < 240f) { g = x; b = c; }
        else if (hh < 300f) { r = x; b = c; }
        else { r = c; b = x; }
        int ri = Math.round((r + m) * 255f);
        int gi = Math.round((g + m) * 255f);
        int bi = Math.round((b + m) * 255f);
        return 0xFF000000 | (ri << 16) | (gi << 8) | bi;
    }
}