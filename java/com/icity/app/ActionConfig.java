package com.icity.app;

/**
 * 底部导航「首页 / 日记 / 设置」三个动作的统一配置（纯 Java，无 Android 依赖，便于 JVM 测试）。
 *
 * 以后更换 UI / 图标 / 颜色 / 布局 / 动作，只改本配置类（或对应 UI），
 * 不改 {@link ActionExecutor} 与 WebView 执行逻辑。
 *
 * 每个动作包含：
 * - actionId            动作唯一标识（home / diary / settings）
 * - targetUrl           目标 URL（有稳定地址的优先走 loadUrl；原生页面为空）
 * - selectors           原网页入口的稳定选择器（只用 href / aria-label / data-* 等稳定属性，
 *                       禁止固定坐标、屏幕比例、哈希 class、纯视觉位置）
 * - mode                执行方式：URL = loadUrl；JS_CLICK = 页面加载后点击原元素；NATIVE = 打开封装应用原生页
 * - allowHideOriginal   是否允许隐藏网页原有底部入口（只 visibility:hidden，不删元素与事件）
 * - hideSelectors       网页原有底部入口的选择器（仅在隐藏开关开启时使用）
 * - fallback            失败回退：KEEP_PAGE 保留当前页 / LOAD_URL 打开回退地址 / NATIVE 打开原生页
 * - fallbackUrl         回退地址（LOAD_URL 时生效）
 * - maxRetries          JS 定位失败的最多重试次数（低频重试，避免反复注入）
 * - matchPaths          网页内部跳转时用于同步底部导航选中状态的路径匹配
 * - navIndex            底部导航中的索引（首页 0 / 日记 1 / 设置 2）
 */
public final class ActionConfig {

    public static final String HOME_URL = "https://icity.ly/";
    public static final String USERS_EDIT_URL = "https://icity.ly/users/edit";
    /** 站内账号设置页（右上角头像菜单「设置」同一地址）。 */
    public static final String SETTINGS_USER_URL = "https://icity.ly/settings/user/index";

    public enum Mode { URL, JS_CLICK, NATIVE }

    public enum Fallback { KEEP_PAGE, LOAD_URL, NATIVE }

    public static final class Action {
        public final String actionId;
        public final String targetUrl;
        public final String[] selectors;
        public final Mode mode;
        public final boolean allowHideOriginal;
        public final String[] hideSelectors;
        public final Fallback fallback;
        public final String fallbackUrl;
        public final int maxRetries;
        public final String[] matchPaths;
        public final int navIndex;

        Action(String actionId, String targetUrl, String[] selectors, Mode mode,
               boolean allowHideOriginal, String[] hideSelectors, Fallback fallback,
               String fallbackUrl, int maxRetries, String[] matchPaths, int navIndex) {
            this.actionId = actionId;
            this.targetUrl = targetUrl == null ? "" : targetUrl;
            this.selectors = selectors == null ? new String[0] : selectors;
            this.mode = mode;
            this.allowHideOriginal = allowHideOriginal;
            this.hideSelectors = hideSelectors == null ? new String[0] : hideSelectors;
            this.fallback = fallback;
            this.fallbackUrl = fallbackUrl == null ? "" : fallbackUrl;
            this.maxRetries = maxRetries < 1 ? 1 : maxRetries;
            this.matchPaths = matchPaths == null ? new String[0] : matchPaths;
            this.navIndex = navIndex;
        }
    }

    /**
     * home：首页。实时信息流、发布框、添加照片、日记/朋友/通知切换、点赞评论都在网页内，
     * 优先使用稳定 URL 回到首页；网页内具体操作仍由网页原元素处理，不自行拼接接口。
     */
    public static final Action HOME = new Action(
            "home", HOME_URL,
            new String[]{
                    "a[href='" + HOME_URL + "']",
                    "a[href='/']",
                    "a[aria-label='首页']",
                    "[data-nav='home']",
                    "[data-action='home']"
            },
            Mode.URL, true,
            new String[]{"nav a[href='/']", "nav a[aria-label='首页']", "[data-nav='home']"},
            Fallback.LOAD_URL, HOME_URL, 2,
            new String[]{"/", "/home", "/timeline"}, 0);

    /**
     * diary：日记。往期归档、同步、图片标记、查看全文由应用原生日记页承载
     * （同步用隐藏 WebView 走站点原页面与「载入更多」游标，查看全文打开原生详情）。
     * 记录原网页「日记」入口的稳定选择器，供后续 JS_CLICK 配置与诊断使用；
     * 当前执行方式为 NATIVE，找不到/无原生处理时回退 NATIVE。
     */
    public static final Action DIARY = new Action(
            "diary", "",
            new String[]{
                    "a[aria-label='日记']",
                    "a[data-nav='diary']",
                    "a[data-action='diary']",
                    "a[href*='/diary']",
                    "a[href$='/posts']"
            },
            Mode.NATIVE, true,
            new String[]{"nav a[aria-label='日记']", "[data-nav='diary']"},
            Fallback.NATIVE, "", 2,
            new String[]{"/diary", "/posts"}, 1);

    /**
     * settings：设置。主题、应用名称、语言、小组件、清除网页缓存、软件更新、应用介绍等
     * 都是封装应用自身能力，不映射成网页操作；账号资料入口仍走网页版编辑（USERS_EDIT_URL / 原按钮）。
     */
    public static final Action SETTINGS = new Action(
            "settings", "",
            new String[]{
                    "a[aria-label='设置']",
                    "a[data-nav='settings']",
                    "a[data-action='settings']",
                    "a[href='" + USERS_EDIT_URL + "']",
                    "a[href*='/settings']"
            },
            Mode.NATIVE, true,
            new String[]{"nav a[aria-label='设置']", "[data-nav='settings']"},
            Fallback.NATIVE, "", 2,
            new String[]{"/settings", "/users/edit", "/account"}, 2);

    public static final Action[] ALL = {HOME, DIARY, SETTINGS};

    private ActionConfig() {
    }

    public static Action byId(String actionId) {
        if (actionId == null) return null;
        for (Action a : ALL) if (a.actionId.equals(actionId)) return a;
        return null;
    }

    public static int indexOf(Action action) {
        if (action == null) return -1;
        for (int i = 0; i < ALL.length; i++) if (ALL[i] == action) return i;
        return -1;
    }

    /** 站点路径归一化：去掉协议/域名/查询串/锚点，统一小写；解析失败返回 null。 */
    static String pathOf(String url) {
        if (url == null) return null;
        String s = url.trim();
        if (s.isEmpty()) return null;
        int hash = s.indexOf('#');
        if (hash >= 0) s = s.substring(0, hash);
        int q = s.indexOf('?');
        if (q >= 0) s = s.substring(0, q);
        int scheme = s.indexOf("://");
        if (scheme >= 0) {
            int slash = s.indexOf('/', scheme + 3);
            s = slash >= 0 ? s.substring(slash) : "/";
        }
        if (!s.startsWith("/")) s = "/" + s;
        return s.toLowerCase();
    }

    /**
     * 网页内部切换页面后，按当前 URL 匹配对应动作（用于同步底部导航选中状态）。
     * 先匹配更具体的 diary / settings，再匹配根路径 home；不匹配返回 null。
     */
    public static Action actionForUrl(String url) {
        String path = pathOf(url);
        if (path == null) return null;
        for (int i = 0; i < ALL.length; i++) {
            Action a = ALL[i];
            if (a == HOME) continue;
            if (matches(a, path)) return a;
        }
        return matches(HOME, path) ? HOME : null;
    }

    private static boolean matches(Action a, String path) {
        for (String p : a.matchPaths) {
            if (p == null || p.isEmpty()) continue;
            String needle = p.toLowerCase();
            if ("/posts".equals(needle)) {
                if (path.endsWith("/posts") || path.contains("/posts/")) return true;
            } else if (path.equals(needle) || path.startsWith(needle + "/")) {
                return true;
            }
        }
        return false;
    }
}
