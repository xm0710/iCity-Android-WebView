package com.icity.app;

/**
 * A 类测试（v1.14）：网页内 Material 3 皮肤（WebTheme）—— 只在 m3 主题注入 / 脚本幂等 /
 * 移除脚本 / 样式覆盖 M3 颜色角色与站点稳定选择器。
 */
final class V114LogicTest {

    private V114LogicTest() {
    }

    static void run() {
        System.out.println("[A] V114LogicTest");
        onlyM3Applies();
        applyScriptIsIdempotentStyleInjection();
        cssCoversM3RolesAndSiteSelectors();
    }

    private static void onlyM3Applies() {
        Assert.ok("Material 3 主题注入网页皮肤", WebThemeCss.shouldApply(WebThemeCss.THEME_M3_ID));
        Assert.ok("原生浏览器风不注入（网页保持原色）", !WebThemeCss.shouldApply("native"));
        Assert.ok("谷歌·推特风不注入（网页保持原色）", !WebThemeCss.shouldApply("gxt"));
        Assert.ok("未知主题一律按不注入处理", !WebThemeCss.shouldApply("unknown") && !WebThemeCss.shouldApply(null));
    }

    private static void applyScriptIsIdempotentStyleInjection() {
        String js = WebThemeCss.buildApplyScript();
        Assert.ok("脚本用固定 id 创建 style 节点",
                js.contains("document.createElement('style')") && js.contains("s.id=id")
                        && js.contains("var id='" + WebThemeCss.STYLE_ID + "'"));
        Assert.ok("注入前先移除同 id 旧节点（重复调用不叠加）",
                js.contains("document.getElementById(id)") && js.contains("old.parentNode.removeChild(old)"));
        Assert.ok("样式写入 textContent 并挂到 head/documentElement",
                js.contains("s.textContent=") && js.contains("(document.head||document.documentElement).appendChild(s)"));
        Assert.ok("脚本是单行 JS（CSS 里的换行已转义成 \\n）", js.indexOf('\n') < 0);
        Assert.ok("注入脚本不刷新页面、不改 body 内容、不绑定事件",
                !js.contains("location.reload") && !js.contains("document.write")
                        && !js.contains("body.innerHTML") && !js.contains("addEventListener"));

        String rm = WebThemeCss.buildRemoveScript();
        Assert.ok("移除脚本按固定 id 找到皮肤节点并摘除",
                rm.contains("getElementById('" + WebThemeCss.STYLE_ID + "')")
                        && rm.contains("old.parentNode.removeChild(old)"));
        Assert.ok("移除脚本同样是单行 JS", rm.indexOf('\n') < 0);

        String css = WebThemeCss.buildCss();
        Assert.eq("样式里不出现单引号（避免打断 JS 字符串）", 0, count(css, "'"));
        Assert.ok("样式里不出现 </style（不会被网页当成结束标签）", !css.toLowerCase().contains("</style"));
        Assert.ok("样式里不出现 url( / @import（不加载外部资源）",
                !css.contains("url(") && !css.contains("@import"));
        int open = count(css, "{");
        int close = count(css, "}");
        Assert.ok("样式花括号成对平衡", open == close && open > 80);
    }

    private static void cssCoversM3RolesAndSiteSelectors() {
        String css = WebThemeCss.buildCss();
        // M3 颜色角色（与 styles.xml AppTheme.M3 一致）
        Assert.ok("使用 M3 primary #415F91 与 onPrimary 白字",
                css.contains("#415F91") && css.contains("color:#FFFFFF !important"));
        Assert.ok("使用 M3 surface #F9F9FF / onSurface #191C20",
                css.contains("background:#F9F9FF !important") && css.contains("color:#191C20 !important"));
        Assert.ok("使用 M3 primaryContainer #D6E3FF / onPrimaryContainer #001B3E",
                css.contains("#D6E3FF") && css.contains("#001B3E"));
        Assert.ok("使用 M3 outlineVariant #E1E2E9 / outline #C4C6D0 做描边",
                css.contains("#E1E2E9") && css.contains("#C4C6D0"));
        Assert.ok("去掉网页原有蓝色链接色覆盖为 M3 primary", css.contains("color:#415F91"));

        // 站点稳定语义 class（来自 icity.ly 实际 DOM / CSS，不是临时哈希）
        String[] selectors = {
                ".navbar-major", ".mw-box.tp", ".post-composer.dropdown",
                "ul.nav-wm>li.active>a", ".mw-box.tp>.cntr>ul.posts-list>li", "ul.posts-list>li.day-cut",
                "a.user", ".line .comment", ".meta>a.liked", ".photos .photo-one",
                ".post-composer.reply .content-cntr", ".btn-primary", ".form-control",
                ".login-box", ".icty-welcome .head", "#user-header"
        };
        for (String sel : selectors) {
            Assert.ok("样式覆盖站点选择器 " + sel, css.contains(sel));
        }
        Assert.ok("date-cut 规则特异性压过信息流卡片规则（透明底标签而不是白卡片）",
                css.contains(".mw-box.tp>.cntr>ul.replies-list>li.day-cut{background:transparent !important"));
        Assert.ok("样式覆盖不隐藏或移除网页原有元素（无 display:none 作用于信息流/导航/发布框）",
                !css.contains(".post-composer{display:none") && !css.contains("ul.posts-list{display:none")
                        && !css.contains(".navbar-major{display:none"));
    }

    private static int count(String s, String sub) {
        int n = 0, i = 0;
        while ((i = s.indexOf(sub, i)) >= 0) {
            n++;
            i += sub.length();
        }
        return n;
    }

    private static int count(String s, char ch) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == ch) n++;
        return n;
    }
}