package com.icity.app;

/**
 * 网页内 Material 3 皮肤（v1.14）。
 *
 * 首页 WebView 加载的 icity.ly 是第三方页面，这里不改网站源码、不改 DOM 结构与事件，
 * 只在主题为 Material 3 时向页面注入一个 <style id="icity-m3-web-skin"> 覆盖层：
 * 导航栏 / 发布框 / 日记·朋友·通知标签 / 信息流卡片 / 按钮 / 输入框 / 登录页
 * 统一换成 M3 颜色角色（primary #415F91、surface #F9F9FF、primaryContainer #D6E3FF…）、
 * 大圆角与系统字体层级。
 *
 * - native / gxt 主题不注入（或切回时移除皮肤），网页保持原色：
 *   仍然禁止 WebView 算法暗化，也不加 CSS 滤镜。
 * - 只用站点稳定的语义 class 选择器，不用坐标、比例或哈希 class。
 * 纯 Java 逻辑（不依赖 Android），供 WebTheme 注入，也便于 JVM 单元测试直接验证。
 */
public final class WebThemeCss {

    /** 注入样式节点的固定 id（移除/替换都按它找）。 */
    public static final String STYLE_ID = "icity-m3-web-skin";

    /** 与 WidgetProvider.THEME_M3 相同的主题 id（这里不引用 Android 类，保持纯 Java 可测）。 */
    public static final String THEME_M3_ID = "m3";

    // v1.15：默认「海蓝」M3 主色组（与 res/values/styles.xml AppTheme.M3 一致）；换色时按方案色替换
    public static final String DEFAULT_PRIMARY = "#415F91";
    public static final String DEFAULT_PRIMARY_CONTAINER = "#D6E3FF";
    public static final String DEFAULT_ON_PRIMARY_CONTAINER = "#001B3E";
    public static final String DEFAULT_PRIMARY_DARK = "#34496F";
    public static final String DEFAULT_PRIMARY_DARKER = "#293B5B";

    private WebThemeCss() {
    }

    /** 只有 Material 3 主题才给网页套皮肤；其余主题保持网页原样。 */
    public static boolean shouldApply(String themeId) {
        return THEME_M3_ID.equals(themeId);
    }

    /** 注入脚本（默认海蓝色板）：已有同 id 样式先移除，再写入最新 CSS。 */
    public static String buildApplyScript() {
        return buildApplyScript(buildCss());
    }

    /** 注入脚本（v1.15：可传入按主题颜色方案生成的 CSS，换色后即时重注入皮肤）。 */
    public static String buildApplyScript(String css) {
        return "(function(){try{var id='" + STYLE_ID + "';"
                + "var old=document.getElementById(id);if(old&&old.parentNode){old.parentNode.removeChild(old);}"
                + "var s=document.createElement('style');s.id=id;s.type='text/css';"
                + "s.textContent='" + escapeJs(css) + "';"
                + "(document.head||document.documentElement).appendChild(s);"
                + "return 'applied:'+s.textContent.length;}catch(e){return 'error:'+e;}})()";
    }

    /** 移除脚本：切回 native / gxt 主题时把皮肤节点拿掉，网页恢复原来的样子。 */
    public static String buildRemoveScript() {
        return "(function(){try{var old=document.getElementById('" + STYLE_ID + "');"
                + "if(old&&old.parentNode){old.parentNode.removeChild(old);return 'removed';}"
                + "return 'none';}catch(e){return 'error:'+e;}})()";
    }

    private static String escapeJs(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("'", "\\'").replace("\r", "")
                .replace("\n", "\\n");
    }

    /**
     * M3 网页皮肤样式（浅色）。颜色与 AppTheme.M3 保持一致：
     * primary #415F91 / onPrimary #FFFFFF / primaryContainer #D6E3FF / onPrimaryContainer #001B3E
     * secondaryContainer #DAE2F9 / tertiaryContainer #FAD8FD / surface #F9F9FF
     * surfaceContainer #EDEDF4 / surfaceContainerHighest #E1E2E9 / outlineVariant #C4C6D0
     * onSurface #191C20 / onSurfaceVariant #44474E / outline #74777F
     */
    public static String buildCss() {
        return buildCss(DEFAULT_PRIMARY, DEFAULT_PRIMARY_CONTAINER, DEFAULT_ON_PRIMARY_CONTAINER,
                DEFAULT_PRIMARY_DARK, DEFAULT_PRIMARY_DARKER);
    }

    /**
     * v1.15：按主题颜色方案生成网页皮肤 —— 把默认海蓝主色组替换为所选方案的主色组
     * （primary / primaryContainer / onPrimaryContainer / 按压深色 / 渐变最深色）。
     * 表面/文字/描边（surface #F9F9FF、onSurface #191C20 等）保持中性不随颜色变化。
     */
    public static String buildCss(String primary, String primaryContainer, String onPrimaryContainer,
                                  String primaryDark, String primaryDarker) {
        String out = CSS;
        if (primary != null && !DEFAULT_PRIMARY.equals(primary)) {
            out = out.replace(DEFAULT_PRIMARY, primary);
        }
        if (primaryContainer != null && !DEFAULT_PRIMARY_CONTAINER.equals(primaryContainer)) {
            out = out.replace(DEFAULT_PRIMARY_CONTAINER, primaryContainer);
        }
        if (onPrimaryContainer != null && !DEFAULT_ON_PRIMARY_CONTAINER.equals(onPrimaryContainer)) {
            out = out.replace(DEFAULT_ON_PRIMARY_CONTAINER, onPrimaryContainer);
        }
        if (primaryDark != null && !DEFAULT_PRIMARY_DARK.equals(primaryDark)) {
            out = out.replace(DEFAULT_PRIMARY_DARK, primaryDark);
        }
        if (primaryDarker != null && !DEFAULT_PRIMARY_DARKER.equals(primaryDarker)) {
            out = out.replace(DEFAULT_PRIMARY_DARKER, primaryDarker);
        }
        return out;
    }


    /** v0.49：6 套 UI 风格都作用到网页内容（不再只有旧 M3）。 */
    public static boolean shouldApplyStyle(String style) {
        if (style == null) return false;
        return "expressive".equals(style) || "editorial".equals(style)
                || "bento".equals(style) || "journal".equals(style) || "icity".equals(style);
    }

    /** v0.49：按 UI 风格生成网页皮肤；v0.50 为 Expressive 追加更鲜明的 M3 Expressive 覆盖。 */
    public static String buildCssForStyle(String style, String primary, String primaryContainer,
                                          String onPrimaryContainer, String primaryDark, String primaryDarker) {
        String p = primary == null || primary.isEmpty() ? "#415F91" : primary;
        String pc = primaryContainer == null || primaryContainer.isEmpty() ? "#D6E3FF" : primaryContainer;
        String opc = onPrimaryContainer == null || onPrimaryContainer.isEmpty() ? "#001B3E" : onPrimaryContainer;
        String pd = primaryDark == null || primaryDark.isEmpty() ? "#34496F" : primaryDark;
        String pdd = primaryDarker == null || primaryDarker.isEmpty() ? "#293B5B" : primaryDarker;
        if (style == null || "expressive".equals(style)) {
            String base = buildCss(p, pc, opc, pd, pdd);
            return base + "\n/* v0.50 M3 Expressive */\n"
                    + fillTokens(expressiveExtraCss(), p, pc, opc, pd, pdd);
        }
        return fillTokens(themedCss(style), p, pc, opc, pd, pdd);
    }

    /** 把皮肤模板里的主题色占位符一次性替换为当前配色，避免各分支重复拼接。 */
    private static String fillTokens(String css, String p, String pc, String opc, String pd, String pdd) {
        return css.replace("{{P}}", p).replace("{{PC}}", pc).replace("{{OPC}}", opc)
                .replace("{{PD}}", pd).replace("{{PDD}}", pdd);
    }

    /** 1 号 M3 Expressive 的网页覆盖：彩色渐变底、大圆角白卡、实色胶囊选中、粗字重与弹性按钮。 */
    private static String expressiveExtraCss() {
        return "html,body,body.icty{background:linear-gradient(160deg,#F1E9FF 0%,#FFF4FB 48%,#E9F3FF 100%) !important;}"
                + ".navbar-major{background:rgba(255,255,255,0.88) !important;border-bottom:1.5px solid #D9D0FF !important;}"
                + ".mw-box{border-radius:28px !important;border:1.5px solid #D9D0FF !important;}"
                + ".mw-box.tp>ul.nav-wm{background:rgba(255,255,255,0.94) !important;border:1.5px solid #D9D0FF !important;border-radius:24px !important;padding:6px !important;}"
                + "ul.nav-wm>li>a{font-weight:700 !important;padding:9px 8px !important;}"
                + "ul.nav-wm>li.active>a{background:{{P}} !important;color:#FFFFFF !important;font-weight:800 !important;box-shadow:0 4px 12px rgba(0,0,0,0.12) !important;}"
                + ".mw-box.tp>.cntr>ul.posts-list>li,.mw-box.tp>.cntr>ul.activities-list>li,.mw-box.tp>.cntr>ul.notifications-list>li,.mw-box.tp>.cntr>ul.replies-list>li{border-radius:26px !important;border:1.5px solid #D9D0FF !important;box-shadow:0 6px 18px rgba(76,95,191,0.10) !important;}"
                + "ul.posts-list>li a.user,ul.activities-list>li a.user{font-weight:800 !important;font-size:16px !important;}"
                + "ul.posts-list>li .line .comment,ul.activities-list>li .line .comment{font-weight:500 !important;}"
                + ".post-composer.dropdown{border-radius:26px !important;border:1.5px solid #C9BEFF !important;box-shadow:0 6px 20px rgba(76,95,191,0.12) !important;}"
                + ".post-composer.dropdown .actions{display:flex !important;align-items:center !important;justify-content:space-between !important;gap:10px !important;height:auto !important;min-height:62px !important;box-sizing:border-box !important;padding:10px 12px 12px 12px !important;margin:0 !important;}"
                + ".post-composer.dropdown .actions a.action,.post-composer.dropdown .actions a.btn{float:none !important;flex:1 1 0 !important;width:auto !important;min-width:0 !important;margin:0 !important;height:44px !important;padding:0 12px !important;display:inline-flex !important;align-items:center !important;justify-content:center !important;}"
                + ".post-composer.dropdown .actions .privacy{display:none !important;}"
                + ".post-composer.dropdown .actions a.btn.submit{background:{{P}} !important;border-radius:999px !important;box-shadow:0 4px 12px rgba(76,95,191,0.25) !important;}"
                + ".post-composer.dropdown .actions a.btn-default{background:#E5DEFF !important;color:#2A2470 !important;border-radius:999px !important;}"
                + ".btn-primary,.btn-success{background-color:{{P}} !important;border-radius:999px !important;}"
                + ".btn-default:not(.btn-primary){background-color:#E5DEFF !important;color:#2A2470 !important;}"
                + ".mw-box.tp>.cntr>ul.posts-list>li.day-cut,.mw-box.tp>.cntr>ul.activities-list>li.day-cut{color:{{P}} !important;font-weight:800 !important;}";
    }

    private static String themedCss(String style) {
        String bg, bg2, card, border, text, sub, hint, accent, accentSoft, accentText, radius, ctrlRadius;
        String bodyFont, headFont, cardExtra, buttonExtra, extra, pageExtra;
        if ("editorial".equals(style)) {
            // 3 号 极简杂志（v0.50）：暖白纸底 + 清爽无衬线 + 16px 柔和圆角，不再用宋体和尖角
            bg = "#FAF8F4"; bg2 = "#F3EFE8"; card = "#FFFFFF"; border = "#E2DAD0";
            text = "#26231F"; sub = "#6B665E"; hint = "#938C82";
            accent = "{{P}}"; accentSoft = "{{PC}}"; accentText = "{{OPC}}";
            radius = "16px"; ctrlRadius = "12px";
            bodyFont = "system-ui,-apple-system,\"MiSans\",\"HarmonyOS Sans SC\",\"PingFang SC\",\"Noto Sans SC\",sans-serif";
            headFont = bodyFont;
            cardExtra = "box-shadow:0 2px 10px rgba(70,60,45,0.05) !important;";
            buttonExtra = "border-radius:12px !important;font-weight:700 !important;";
            pageExtra = "html,body,body.icty{background:#FAF8F4 !important;}";
            extra = ".navbar-major{background:rgba(250,248,244,0.96) !important;border-bottom:1px solid #E2DAD0 !important;}"
                    + ".mw-box>.box-head h2,.mw-box>.box-head h2 a,ul.posts-list>li a.user{font-weight:700 !important;letter-spacing:0 !important;}"
                    + "ul.posts-list>li .line .comment{font-size:15px !important;line-height:1.8 !important;}"
                    + "ul.posts-list>li .meta{font-style:normal !important;}"
                    + "ul.nav-wm>li>a{border-radius:12px !important;border-bottom:0 !important;letter-spacing:0 !important;padding:9px 8px !important;}"
                    + "ul.nav-wm>li.active>a{background:#EFE8DE !important;color:#2B2926 !important;border-bottom:0 !important;}"
                    + ".post-composer.dropdown{border-radius:16px !important;border:1px solid #E2DAD0 !important;}"
                    + ".post-composer.dropdown .actions a.btn{border-radius:12px !important;letter-spacing:0 !important;}"
                    + ".btn-primary,.btn-success{background:#2B2926 !important;border-radius:12px !important;}"
                    + ".btn-default:not(.btn-primary){background:#F1ECE4 !important;color:#3A3530 !important;border-radius:12px !important;}";
        } else if ("bento".equals(style)) {
            // 4 号 Bento（v0.50）：更柔和契合的奶油粉彩便当块，去掉粗黑硬边与硬投影
            bg = "#FFF9F3"; bg2 = "#FFFDF9"; card = "#FFFFFF"; border = "#EFE4D8";
            text = "#25221E"; sub = "#6C6258"; hint = "#9A8F82";
            accent = "{{P}}"; accentSoft = "{{PC}}"; accentText = "{{OPC}}";
            radius = "22px"; ctrlRadius = "14px";
            bodyFont = "system-ui,-apple-system,\"MiSans\",\"HarmonyOS Sans SC\",\"Noto Sans SC\",sans-serif";
            headFont = bodyFont;
            cardExtra = "box-shadow:0 3px 12px rgba(120,95,60,0.08) !important;";
            buttonExtra = "border-radius:14px !important;font-weight:700 !important;box-shadow:none !important;";
            pageExtra = "html,body,body.icty{background:linear-gradient(165deg,#FFF9F3 0%,#FFF1E4 48%,#F3F7FF 100%) !important;}";
            extra = ".mw-box.tp>.cntr>ul.posts-list>li:nth-child(3n+1){background:#FFEBD6 !important;}"
                    + ".mw-box.tp>.cntr>ul.posts-list>li:nth-child(3n+2){background:#E4F4EC !important;}"
                    + ".mw-box.tp>.cntr>ul.posts-list>li:nth-child(3n){background:#ECE7FF !important;}"
                    + ".mw-box>.box-head h2,.mw-box>.box-head h2 a,ul.posts-list>li a.user{font-weight:700 !important;color:#25221E !important;}"
                    + ".post-composer.dropdown{background:#FFF3E2 !important;border:1.5px solid #EADBC8 !important;box-shadow:0 4px 14px rgba(120,95,60,0.08) !important;border-radius:22px !important;}"
                    + "ul.nav-wm>li>a{border-radius:14px !important;font-weight:600 !important;}"
                    + "ul.nav-wm>li.active>a{background:#FFE7C2 !important;color:#3A2A12 !important;box-shadow:none !important;}"
                    + ".post-composer.dropdown .actions a.btn.submit{background:{{P}} !important;color:#FFFFFF !important;border-radius:14px !important;}"
                    + ".post-composer.dropdown .actions a.btn-default{background:#FFE6D2 !important;color:#5A3A20 !important;border-radius:14px !important;}";
        } else if ("journal".equals(style)) {
            // 5 号 手账治愈：保持 v0.49 原样，不做改动
            bg = "#FFF9EF"; bg2 = "#FBF1DF"; card = "#FFFDF8"; border = "#E2CFB3";
            text = "#4A382A"; sub = "#8B6F58"; hint = "#A89480";
            accent = "{{P}}"; accentSoft = "{{PC}}"; accentText = "{{OPC}}";
            radius = "18px"; ctrlRadius = "16px";
            bodyFont = "\"Kaiti SC\",\"STKaiti\",\"Yuanti SC\",\"PingFang SC\",system-ui,sans-serif";
            headFont = bodyFont;
            cardExtra = "border-style:dashed !important;border-width:1.5px !important;box-shadow:0 3px 0 rgba(180,140,90,0.12) !important;";
            buttonExtra = "box-shadow:0 3px 0 rgba(150,100,60,0.25) !important;";
            pageExtra = "html,body,body.icty{background-color:#FFF9EF !important;background-image:radial-gradient(#EBD9BD 0.8px,transparent 0.8px) !important;background-size:16px 16px !important;}";
            extra = ".navbar-major{background:rgba(255,249,239,0.94) !important;border-bottom:1px dashed #E2CFB3 !important;}"
                    + "ul.posts-list>li a.user{color:#7A5236 !important;font-weight:700 !important;}"
                    + ".post-composer.dropdown{background:#FFFDF8 !important;border:1.5px dashed #D9BE99 !important;}"
                    + "ul.nav-wm>li.active>a{background:#F5E3C8 !important;color:#5A3E28 !important;}";
        } else {
            // 6 号 iCity 原版（v0.50）：更贴近 iOS 版 iCity——浅灰分组底、白色圆角卡、iOS 蓝、分段式标签
            bg = "#F2F2F7"; bg2 = "#FFFFFF"; card = "#FFFFFF"; border = "#E5E5EA";
            text = "#1C1C1E"; sub = "#6C6C70"; hint = "#8E8E93";
            accent = "{{P}}"; accentSoft = "{{PC}}"; accentText = "{{OPC}}";
            radius = "16px"; ctrlRadius = "12px";
            bodyFont = "\"MiSans\",system-ui,-apple-system,\"PingFang SC\",\"Noto Sans SC\",sans-serif";
            headFont = bodyFont;
            cardExtra = "box-shadow:0 1px 3px rgba(0,0,0,0.04) !important;";
            buttonExtra = "border-radius:12px !important;font-weight:600 !important;";
            pageExtra = "html,body,body.icty{background:#F2F2F7 !important;}";
            extra = ".navbar-major{background:rgba(255,255,255,0.94) !important;border-bottom:0.5px solid #D1D1D6 !important;}"
                    + ".mw-box>.wide-link{background:#E9F2FF !important;color:{{P}} !important;}"
                    + "ul.nav-wm{background:#EFEFF4 !important;border:0 !important;padding:3px !important;border-radius:12px !important;}"
                    + "ul.nav-wm>li>a{border-radius:10px !important;margin:3px !important;padding:8px 8px !important;font-weight:600 !important;}"
                    + "ul.nav-wm>li.active>a{background:#FFFFFF !important;color:{{P}} !important;box-shadow:0 1px 4px rgba(0,0,0,0.12) !important;}"
                    + "ul.posts-list>li a.user{font-weight:700 !important;font-size:16px !important;}"
                    + "ul.posts-list>li a.user span{color:#8E8E93 !important;font-weight:400 !important;}"
                    + ".mw-box.tp>.cntr>ul.posts-list>li{background:#FFFFFF !important;border:0.5px solid #E5E5EA !important;border-radius:16px !important;box-shadow:0 1px 3px rgba(0,0,0,0.04) !important;margin-bottom:8px !important;}"
                    + ".post-composer.dropdown{background:#FFFFFF !important;border:0.5px solid #E5E5EA !important;border-radius:16px !important;box-shadow:0 1px 3px rgba(0,0,0,0.05) !important;}"
                    + ".post-composer.dropdown .actions a.btn.submit{background:{{P}} !important;color:#FFFFFF !important;border-radius:12px !important;}"
                    + ".post-composer.dropdown .actions a.btn-default{background:#E9F2FF !important;color:{{P}} !important;border-radius:12px !important;}"
                    + ".btn-primary,.btn-success{background-color:{{P}} !important;border-radius:12px !important;}"
                    + ".btn-default:not(.btn-primary){background-color:#E9F2FF !important;color:{{P}} !important;border-radius:12px !important;}"
                    + ".form-control{background:#F2F2F7 !important;border:0 !important;border-radius:10px !important;}"
                    + ".login-box{border-radius:16px !important;border:0.5px solid #E5E5EA !important;box-shadow:0 2px 10px rgba(0,0,0,0.06) !important;}";
        }
        StringBuilder b = new StringBuilder(12288);
        b.append("/* v0.50 theme: ").append(style).append(" */\n");
        b.append("html{color-scheme:light;}\n");
        b.append("html,body,body.icty{background:").append(bg).append(" !important;color:").append(text).append(" !important;font-family:").append(bodyFont).append(" !important;font-size:15px !important;line-height:1.65 !important;-webkit-text-size-adjust:100% !important;}\n");
        b.append("body.icty a{color:").append(accent).append(" !important;}\n");
        b.append("body.icty input,body.icty textarea,body.icty select,body.icty button{font-family:inherit !important;}\n");
        b.append(".navbar-major{background:").append(card).append(" !important;box-shadow:none !important;border-bottom:1px solid ").append(border).append(" !important;}\n");
        b.append(".navbar-major .navbar-nav>li>a,.navbar-major .navbar-nav>li>a>i.fic{color:").append(sub).append(" !important;}\n");
        b.append(".navbar-major .navbar-nav>li>a:hover,.navbar-major .navbar-nav>li.active>a,.navbar-major .navbar-nav>li>a:hover>i.fic,.navbar-major .navbar-nav>li.active>a>i.fic{color:").append(accent).append(" !important;}\n");
        b.append(".dropdown-menu,.navbar-major .navbar-nav .dropdown-menu{background:").append(card).append(" !important;border:1px solid ").append(border).append(" !important;border-radius:").append(radius).append(" !important;box-shadow:0 8px 24px rgba(25,28,32,0.12) !important;padding:6px !important;}\n");
        b.append(".dropdown-menu>li>a,.navbar-major .navbar-nav .dropdown-menu>li>a{color:").append(text).append(" !important;border-radius:10px !important;padding:8px 14px !important;}\n");
        b.append(".dropdown-menu>li>a:hover,.dropdown-menu>li>a:focus,.navbar-major .navbar-nav .dropdown-menu>li>a:hover{background:").append(accentSoft).append(" !important;color:").append(accentText).append(" !important;}\n");
        b.append(".breadcrumb>li,.breadcrumb>li a{color:").append(hint).append(" !important;}\n.breadcrumb>.active{color:").append(text).append(" !important;}\n");
        b.append(".mw-box{background:").append(card).append(" !important;border:1px solid ").append(border).append(" !important;border-radius:").append(radius).append(" !important;").append(cardExtra).append("}\n");
        b.append(".mw-box.tp{background:transparent !important;border:0 !important;border-radius:0 !important;box-shadow:none !important;}\n");
        b.append(".mw-box>.box-head,.mw-box>ul.nav-wm{background-image:none !important;background-color:transparent !important;filter:none !important;border-bottom:1px solid ").append(border).append(" !important;}\n");
        b.append(".mw-box>.box-head h2,.mw-box>.box-head h2 a{color:").append(text).append(" !important;font-family:").append(headFont).append(" !important;}\n");
        b.append(".mw-box .wide-link{background:").append(accentSoft).append(" !important;color:").append(accent).append(" !important;font-weight:600 !important;}\n");
        b.append(".mw-box .wide-link.wl-bottom{border-radius:0 0 ").append(radius).append(" ").append(radius).append(" !important;}\n");
        b.append(".mw-box.tp>ul.nav-wm{background:").append(card).append(" !important;border:1px solid ").append(border).append(" !important;border-radius:").append(radius).append(" !important;box-shadow:none !important;margin:0 0 12px 0 !important;}\n");
        b.append("ul.nav-wm>li+li:before{display:none !important;}\n");
        b.append("ul.nav-wm>li>a{color:").append(sub).append(" !important;font-weight:600 !important;margin:6px !important;padding:8px 8px !important;border-radius:999px !important;}\n");
        b.append("ul.nav-wm>li>a:hover,ul.nav-wm>li>a:focus{background:").append(accentSoft).append(" !important;color:").append(accentText).append(" !important;}\n");
        b.append("ul.nav-wm>li.active>a{background:").append(accentSoft).append(" !important;color:").append(accentText).append(" !important;font-weight:700 !important;}\n");
        b.append(".mw-box.tp>.cntr>ul.posts-list>li,.mw-box.tp>.cntr>ul.activities-list>li,.mw-box.tp>.cntr>ul.notifications-list>li,.mw-box.tp>.cntr>ul.replies-list>li{background:").append(card).append(" !important;border:1px solid ").append(border).append(" !important;border-radius:").append(radius).append(" !important;").append(cardExtra).append("margin-bottom:10px !important;}\n");
        b.append(".mw-box.tp>.cntr>ul.posts-list>li:after,.mw-box.tp>.cntr>ul.activities-list>li:after,.mw-box.tp>.cntr>ul.notifications-list>li:after,.mw-box.tp>.cntr>ul.replies-list>li:after{display:none !important;}\n");
        b.append("ul.posts-list>li+li:before,ul.activities-list>li+li:before,ul.notifications-list>li+li:before,ul.replies-list>li+li:before{display:none !important;}\n");
        b.append("ul.posts-list>li a.user,ul.activities-list>li a.user{color:").append(text).append(" !important;font-weight:700 !important;font-size:15px !important;}\n");
        b.append("ul.posts-list>li a.user span,ul.activities-list>li a.user span{color:").append(hint).append(" !important;font-weight:400 !important;font-size:13px !important;}\n");
        b.append("ul.posts-list>li .line .comment,ul.activities-list>li .line .comment{color:").append(text).append(" !important;font-size:15px !important;line-height:1.75 !important;padding:6px 4px 6px 0 !important;}\n");
        b.append("ul.posts-list>li .line .comment .grey{color:").append(hint).append(" !important;}\n");
        b.append("ul.posts-list>li .meta,ul.activities-list>li .meta,ul.posts-list>li .meta a,ul.posts-list>li .meta>span,ul.posts-list>li .meta>div,ul.posts-list>li .meta time{color:").append(sub).append(" !important;font-size:12px !important;line-height:30px !important;}\n");
        b.append("ul.posts-list>li .meta>a.liked i.fic{color:#D64545 !important;}ul.posts-list>li .meta>a.commented i.fic{color:").append(accent).append(" !important;}\n");
        b.append("ul.posts-list>li .photos{gap:6px !important;padding:8px 0 4px 0 !important;}ul.posts-list>li .photos .photo-one,ul.posts-list>li .photos .photo-one img{border-radius:").append(ctrlRadius).append(" !important;}\n");
        b.append(".mw-box.tp>.cntr>ul.posts-list>li.day-cut,.mw-box.tp>.cntr>ul.activities-list>li.day-cut{background:transparent !important;border:0 !important;box-shadow:none !important;margin:2px 0 4px 0 !important;padding:8px 14px 2px 14px !important;text-align:left !important;font-size:12px !important;font-weight:800 !important;color:").append(accent).append(" !important;letter-spacing:0.06em !important;}\n");
        b.append("ul.posts-list>li.day-cut i.fic-ic-dot{display:none !important;}\n");
        b.append("ul.posts-list>li .expand{background:").append(bg2).append(" !important;border-radius:0 0 ").append(radius).append(" ").append(radius).append(" !important;}\nul.replies-list>li,ul.replies-list>li a.user{color:").append(text).append(" !important;}\n");
        // 发布框（网页原框；原生内联编辑时被宿主占位隐藏）
        b.append(".post-composer.dropdown{background:").append(card).append(" !important;border:1px solid ").append(border).append(" !important;border-radius:").append(radius).append(" !important;box-shadow:none !important;margin-bottom:12px !important;}\n");
        b.append(".post-composer.dropdown .title-cntr:after{border-bottom:1px solid ").append(border).append(" !important;}\n");
        b.append(".post-composer input.title,.post-composer input.content,.post-composer textarea.content{color:").append(text).append(" !important;font-size:15px !important;}\n");
        b.append(".post-composer input.title::-webkit-input-placeholder,.post-composer input.content::-webkit-input-placeholder,.post-composer textarea.content::-webkit-input-placeholder{color:").append(hint).append(" !important;}\n");
        b.append(".post-composer.dropdown input.title,.post-composer.dropdown input.content,.post-composer.dropdown textarea.content{transform:none !important;transition:none !important;-webkit-transition:none !important;filter:none !important;will-change:auto !important;}\n");
        // v0.50：发布框按钮行统一 flex 等宽居中，修复添加照片/发布左右不齐、被圆角边框裁切
        b.append(".post-composer.dropdown .actions{display:flex !important;align-items:center !important;justify-content:space-between !important;gap:10px !important;height:auto !important;min-height:62px !important;box-sizing:border-box !important;padding:10px 12px 12px 12px !important;margin:0 !important;}\n");
        b.append(".post-composer.dropdown .actions a.action,.post-composer.dropdown .actions a.btn{float:none !important;flex:1 1 0 !important;width:auto !important;min-width:0 !important;display:inline-flex !important;align-items:center !important;justify-content:center !important;gap:8px !important;height:44px !important;box-sizing:border-box !important;border-radius:").append(ctrlRadius).append(" !important;padding:0 12px !important;line-height:1 !important;margin:0 !important;font-size:14px !important;font-weight:700 !important;box-shadow:none !important;text-shadow:none !important;background-image:none !important;}\n");
        b.append(".post-composer.dropdown .actions .privacy{display:none !important;}\n");
        b.append(".post-composer.dropdown .actions a.btn.submit{background:").append(accent).append(" !important;color:#FFFFFF !important;}\n");
        b.append(".post-composer.dropdown .actions a.btn-default{background:").append(accentSoft).append(" !important;color:").append(accentText).append(" !important;}\n");
        b.append(".post-composer.reply .content-cntr{border:1px solid ").append(border).append(" !important;border-radius:").append(ctrlRadius).append(" !important;background:").append(card).append(" !important;}\n");
        b.append(".post-composer.reply input.content,.post-composer.reply textarea.content{background:").append(card).append(" !important;color:").append(text).append(" !important;}\n");
        b.append(".btn{background-image:none !important;border:0 !important;border-radius:999px !important;box-shadow:none !important;text-shadow:none !important;font-weight:700 !important;padding:9px 18px !important;font-size:14px !important;}\n");
        b.append(".btn-primary,.btn-success{background-color:").append(accent).append(" !important;color:#FFFFFF !important;").append(buttonExtra).append("}\n");
        b.append(".btn-primary:hover,.btn-primary:focus,.btn-primary:active,.btn-success:hover,.btn-success:focus,.btn-success:active{background-color:").append(accent).append(" !important;color:#FFFFFF !important;opacity:0.9 !important;}\n");
        b.append(".btn-default:not(.btn-primary){background-color:").append(accentSoft).append(" !important;color:").append(accentText).append(" !important;}\n");
        b.append(".btn-link{background:transparent !important;color:").append(accent).append(" !important;}\n");
        b.append(".form-control{background:").append(bg2).append(" !important;border:1px solid ").append(border).append(" !important;border-radius:").append(ctrlRadius).append(" !important;box-shadow:none !important;color:").append(text).append(" !important;min-height:44px !important;padding:10px 14px !important;font-size:15px !important;}\n");
        b.append(".form-control:focus{background:").append(card).append(" !important;border-color:").append(accent).append(" !important;outline:none !important;}\n");
        b.append(".form-control::-webkit-input-placeholder{color:").append(hint).append(" !important;}\n.help-block{color:").append(hint).append(" !important;}\n");
        b.append(".login-box{background:").append(card).append(" !important;border:1px solid ").append(border).append(" !important;border-radius:").append(radius).append(" !important;padding:24px !important;box-shadow:none !important;max-width:340px !important;}\n");
        b.append(".login-box .btn{font-size:15px !important;width:100% !important;padding:12px 18px !important;}\n");
        b.append("#user-header .nickname{color:").append(text).append(" !important;font-weight:700 !important;}\n#user-header .username,#user-header .bio,#user-header>ul.tps,#user-header>ul.tps a{color:").append(sub).append(" !important;}\n.foot,.foot a{color:").append(hint).append(" !important;}\n");
        b.append(pageExtra).append("\n");
        b.append(extra).append("\n");
        return b.toString();
    }

    private static final String CSS =
            // ---------- 基础：M3 surface / onSurface / 字体 ----------
            "html{color-scheme:light;}\n"
            + "html,body,body.icty{background:#F9F9FF !important;color:#191C20 !important;}\n"
            + "body,body.icty{font-family:system-ui,-apple-system,\"MiSans\",\"MiSans VF\",\"MiSans Normal\",\"HarmonyOS Sans SC\",\"Noto Sans CJK SC\",\"Noto Sans SC\",\"Source Han Sans SC\",\"PingFang SC\",\"Microsoft YaHei\",sans-serif !important;font-size:15px !important;line-height:1.6 !important;-webkit-text-size-adjust:100% !important;text-size-adjust:100% !important;}\n"
            + "body.icty input,body.icty textarea,body.icty select,body.icty button{font-family:inherit !important;}\n"
            + "body.icty a{color:#415F91;}\n"
            + "body.icty a:hover,body.icty a:focus{color:#34496F;text-decoration:none;}\n"

            // ---------- 顶部导航栏：surface 底、去掉投影改描边 ----------
            + ".navbar-major{background:#F9F9FF !important;box-shadow:none !important;border-bottom:1px solid #E1E2E9 !important;}\n"
            + ".navbar-major .navbar-nav>li>a{color:#44474E !important;}\n"
            + ".navbar-major .navbar-nav>li>a>i.fic{color:#44474E !important;}\n"
            + ".navbar-major .navbar-nav>li>a:hover,.navbar-major .navbar-nav>li.active>a,\n"
            + ".navbar-major .navbar-nav>li>a:hover>i.fic,.navbar-major .navbar-nav>li.active>a>i.fic{color:#415F91 !important;}\n"
            + ".navbar-major .navbar-nav .dropdown-menu{background:#F3F3FA !important;border:1px solid #E1E2E9 !important;border-radius:16px !important;box-shadow:0 8px 24px rgba(25,28,32,0.12) !important;padding:6px !important;margin-top:2px !important;}\n"
            + ".navbar-major .navbar-nav .dropdown-menu:before{display:none !important;}\n"
            + ".navbar-major .navbar-nav .dropdown-menu>li>a,.dropdown-menu>li>a{color:#191C20 !important;border-radius:10px !important;padding:8px 14px !important;}\n"
            + ".navbar-major .navbar-nav .dropdown-menu>li>a:hover,.dropdown-menu>li>a:hover,.dropdown-menu>li>a:focus{background:#D6E3FF !important;color:#001B3E !important;text-decoration:none !important;}\n"
            + ".dropdown-menu{background:#F3F3FA !important;border:1px solid #E1E2E9 !important;border-radius:16px !important;box-shadow:0 8px 24px rgba(25,28,32,0.12) !important;padding:6px !important;}\n"
            + ".dropdown-menu>.divider,.navbar-major .navbar-nav .dropdown-menu .divider{background:#E1E2E9 !important;}\n"

            // ---------- 面包屑 ----------
            + ".breadcrumb{background:transparent !important;border-radius:0 !important;padding:8px 0 !important;}\n"
            + ".breadcrumb>li,.breadcrumb>li a{color:#74777F !important;}\n"
            + ".breadcrumb>.active{color:#191C20 !important;}\n"

            // ---------- 卡片容器 ----------
            + ".mw-box{background:#FFFFFF !important;border:1px solid #E7E8EE !important;border-radius:24px !important;box-shadow:none !important;}\n"
            + ".mw-box.tp{background:transparent !important;border:0 !important;border-radius:0 !important;box-shadow:none !important;}\n"
            + ".mw-box>.box-head,.mw-box>ul.nav-wm{background-image:none !important;background-color:transparent !important;filter:none !important;border-bottom:1px solid #E1E2E9 !important;}\n"
            + ".mw-box>.box-head{border-radius:24px 24px 0 0 !important;}\n"
            + ".mw-box>.box-head h2,.mw-box>.box-head h2 a{color:#191C20 !important;}\n"
            + ".mw-box .wide-link{background:#EDEDF4 !important;color:#415F91 !important;font-weight:600 !important;}\n"
            + ".mw-box .wide-link.wl-bottom{border-radius:0 0 24px 24px !important;}\n"

            // ---------- 日记 / 朋友 / 通知 标签：M3 圆角胶囊 ----------
            + ".mw-box.tp>ul.nav-wm{background:#FFFFFF !important;border:1px solid #E7E8EE !important;border-radius:20px !important;box-shadow:none !important;margin:0 0 12px 0 !important;}\n"
            + "ul.nav-wm>li+li:before{display:none !important;}\n"
            + "ul.nav-wm>li>a{color:#44474E !important;font-weight:500 !important;margin:6px !important;padding:8px 8px !important;border-radius:999px !important;}\n"
            + "ul.nav-wm>li>a:hover,ul.nav-wm>li>a:focus{background:#F3F3FA !important;color:#001B3E !important;}\n"
            + "ul.nav-wm>li.active>a{background:#D6E3FF !important;color:#001B3E !important;font-weight:600 !important;}\n"

            // ---------- 信息流：每条日记一张大圆角卡片 ----------
            + ".mw-box.tp>.cntr>ul.posts-list>li,.mw-box.tp>.cntr>ul.activities-list>li,.mw-box.tp>.cntr>ul.notifications-list>li,.mw-box.tp>.cntr>ul.replies-list>li{background:#FFFFFF !important;border:1px solid #E7E8EE !important;border-radius:20px !important;box-shadow:none !important;margin-bottom:10px !important;}\n"
            + ".mw-box.tp>.cntr>ul.posts-list>li:after,.mw-box.tp>.cntr>ul.activities-list>li:after,.mw-box.tp>.cntr>ul.notifications-list>li:after,.mw-box.tp>.cntr>ul.replies-list>li:after{display:none !important;}\n"
            + "ul.posts-list>li+li:before,ul.activities-list>li+li:before,ul.notifications-list>li+li:before,ul.replies-list>li+li:before{display:none !important;}\n"
            + "ul.posts-list>li a.user{color:#191C20 !important;font-weight:600 !important;}\n"
            + "ul.posts-list>li a.user span{color:#74777F !important;font-weight:400 !important;font-size:13px !important;}\n"
            + "ul.posts-list>li .line .comment{color:#191C20 !important;font-size:15px !important;line-height:1.7 !important;padding:6px 4px 6px 0 !important;}\n"
            + "ul.posts-list>li .line .comment .grey{color:#74777F !important;}\n"
            + "ul.posts-list>li .meta{color:#74777F !important;line-height:30px !important;}\n"
            + "ul.posts-list>li .meta a,ul.posts-list>li .meta>a,ul.posts-list>li .meta>span,ul.posts-list>li .meta>div{color:#74777F !important;}\n"
            + "ul.posts-list>li .meta>a.liked i.fic,ul.posts-list>li .meta>a.like:hover i.fic{color:#BA1A1A !important;}\n"
            + "ul.posts-list>li .meta>a.commented i.fic{color:#415F91 !important;}\n"
            + "ul.posts-list>li .meta>.dropdown-more>a{color:#74777F !important;border-radius:8px !important;}\n"
            + "ul.posts-list>li .meta>.dropdown-more.open>a{background:#EDEDF4 !important;}\n"
            + "ul.posts-list>li .photos{gap:6px !important;padding:8px 0 4px 0 !important;}\n"
            + "ul.posts-list>li .photos .photo-one{border-radius:16px !important;overflow:hidden !important;}\n"
            + "ul.posts-list>li .photos .photo-one img{display:block !important;border-radius:16px !important;}\n"

            // 日期分隔：小号 primary 标签（选择器要压过上面的卡片规则，保持透明不占卡片底）
            + ".mw-box.tp>.cntr>ul.posts-list>li.day-cut,.mw-box.tp>.cntr>ul.activities-list>li.day-cut,.mw-box.tp>.cntr>ul.notifications-list>li.day-cut,.mw-box.tp>.cntr>ul.replies-list>li.day-cut{background:transparent !important;border:0 !important;border-radius:0 !important;box-shadow:none !important;margin:2px 0 4px 0 !important;padding:8px 14px 2px 14px !important;text-align:left !important;font-size:12px !important;font-weight:700 !important;color:#415F91 !important;letter-spacing:0.04em !important;}\n"
            + "ul.posts-list>li.day-cut i.fic-ic-dot{display:none !important;}\n"

            // 展开的评论 / 回复区
            + "ul.posts-list>li .expand{background:#F3F3FA !important;border-radius:0 0 20px 20px !important;}\n"
            + "ul.replies-list>li{color:#191C20 !important;}\n"
            + "ul.replies-list>li a.user{color:#191C20 !important;}\n"

            // ---------- 发布框：大圆角输入容器 + 胶囊按钮 ----------
            + ".post-composer.dropdown{background:#FFFFFF !important;border:1px solid #E1E2E9 !important;border-radius:24px !important;box-shadow:none !important;margin-bottom:12px !important;}\n"
            + ".post-composer.dropdown .title-cntr:after{border-bottom:1px solid #E7E8EE !important;}\n"
            + ".post-composer input.title,.post-composer input.content,.post-composer textarea.content{color:#191C20 !important;font-size:15px !important;}\n"
            + ".post-composer input.title::-webkit-input-placeholder,.post-composer input.content::-webkit-input-placeholder,.post-composer textarea.content::-webkit-input-placeholder{color:#74777F;}\n"
            + ".post-composer.dropdown input.title,.post-composer.dropdown input.content,.post-composer.dropdown textarea.content{transform:none !important;transition:none !important;-webkit-transition:none !important;filter:none !important;-webkit-backdrop-filter:none !important;backdrop-filter:none !important;will-change:auto !important;}\n"
            + ".post-composer.dropdown .photos-queue .photo-one{background:#EDEDF4 !important;border-radius:12px !important;overflow:hidden !important;}\n"
            + ".post-composer.dropdown .actions{height:50px !important;box-sizing:border-box !important;padding:0 12px 10px 12px !important;}\n"
            + ".post-composer.dropdown .actions a.action,.post-composer.dropdown .actions a.btn{display:inline-flex !important;align-items:center !important;justify-content:center !important;gap:8px !important;height:40px !important;box-sizing:border-box !important;border-radius:999px !important;padding:0 18px !important;line-height:1 !important;margin:0 6px !important;font-size:14px !important;font-weight:600 !important;box-shadow:none !important;text-shadow:none !important;background-image:none !important;}\n"
            + ".post-composer.dropdown .actions a.btn>i.fic{margin:0 !important;font-size:16px !important;line-height:1 !important;display:inline-flex !important;align-items:center !important;justify-content:center !important;}\n"
            + ".post-composer.reply{padding:0 0 16px 38px !important;contain:none !important;}\n"
            + ".post-composer.reply .avatar img{border-radius:50% !important;}\n"
            + ".post-composer.reply .content-cntr{position:relative !important;width:100% !important;border:1px solid #C4C6D0 !important;border-radius:22px !important;background:#FFFFFF !important;box-shadow:none !important;overflow:visible !important;filter:none !important;transform:none !important;}\n"
            + ".post-composer.reply input.content,.post-composer.reply textarea.content{display:block !important;box-sizing:border-box !important;width:100% !important;min-height:40px !important;height:40px;border:0 !important;background:#FFFFFF !important;border-radius:20px !important;box-shadow:none !important;padding:9px 72px 9px 16px !important;line-height:22px !important;resize:none !important;overflow-y:hidden;transform:none !important;transition:none !important;filter:none !important;backdrop-filter:none !important;}\n"
            + ".post-composer.reply input.content{height:40px !important;}\n"
            + ".post-composer.reply textarea.content{max-height:160px !important;}\n"
            + ".post-composer.reply.focused .content-cntr{border-color:#415F91 !important;box-shadow:none !important;}\n"
            + ".post-composer.reply .content-cntr a.btn.submit,.post-composer.reply .content-cntr .btn.submit{position:absolute !important;top:auto !important;right:5px !important;bottom:4px !important;margin:0 !important;padding:0 14px !important;height:32px !important;line-height:32px !important;border:0 !important;border-radius:16px !important;font-size:14px !important;font-weight:600 !important;transform:none !important;transition:none !important;}\n"

            // ---------- 按钮：M3 filled / tonal / 文字胶囊 ----------
            + ".btn{background-image:none !important;border:0 !important;border-radius:999px !important;box-shadow:none !important;text-shadow:none !important;font-weight:600 !important;padding:9px 18px !important;font-size:14px !important;}\n"
            + ".btn:focus,.btn:active:focus,.btn.active:focus,.btn.focus{outline:none !important;box-shadow:none !important;}\n"
            + ".btn-primary,.btn-success{background-color:#415F91 !important;color:#FFFFFF !important;}\n"
            + ".btn-primary:hover,.btn-primary:focus,.btn-primary:active,.btn-primary.active,.btn-success:hover,.btn-success:focus,.btn-success:active,.btn-success.active{background-color:#34496F !important;color:#FFFFFF !important;border:0 !important;}\n"
            + ".btn-primary:active,.btn-success:active{background-color:#293B5B !important;}\n"
            + ".btn-default:not(.btn-primary){background-color:#E1E2E9 !important;color:#191C20 !important;}\n"
            + ".btn-default:not(.btn-primary):hover,.btn-default:not(.btn-primary):focus,.btn-default:not(.btn-primary):active,.btn-default:not(.btn-primary).active{background-color:#D7D9E2 !important;color:#191C20 !important;border:0 !important;}\n"
            + ".btn-link{background:transparent !important;color:#415F91 !important;padding:6px 10px !important;}\n"
            + ".label,.badge{border-radius:999px !important;text-shadow:none !important;}\n"

            // ---------- 输入框 ----------
            + ".form-control{background:#F3F3FA !important;border:1px solid #C4C6D0 !important;border-radius:14px !important;box-shadow:none !important;color:#191C20 !important;height:auto !important;min-height:44px !important;padding:10px 14px !important;font-size:15px !important;}\n"
            + ".form-control:focus{background:#FFFFFF !important;border-color:#415F91 !important;box-shadow:0 0 0 1px #415F91 !important;outline:none !important;}\n"
            + ".form-control::-webkit-input-placeholder{color:#74777F !important;}\n"
            + ".help-block{color:#74777F !important;}\n"

            // ---------- 登录页 / 欢迎页 ----------
            + ".login-box{background:#FFFFFF !important;border:1px solid #E1E2E9 !important;border-radius:28px !important;padding:24px !important;box-shadow:none !important;max-width:340px !important;}\n"
            + ".login-box .btn{font-size:15px !important;line-height:1.4 !important;width:100% !important;padding:12px 18px !important;}\n"
            + ".login-box .alt-links a,.login-box .alt-links .btn-default{color:#415F91 !important;}\n"
            + ".icty.login,.icty-welcome{background:#F9F9FF !important;}\n"
            // 欢迎页主视觉：深 primary 渐变底 + onPrimary 白字（保留白色 logo 精灵的对比度）
            + ".icty-welcome .head{background-image:linear-gradient(160deg,#415F91 0%,#34496F 60%,#293B5B 100%) !important;background-color:#415F91 !important;color:#FFFFFF !important;}\n"
            + ".icty-welcome .head h2{color:#E8EEF9 !important;}\n"
            + ".icty-welcome .head .cell h4{color:#FFFFFF !important;}\n"
            + ".icty-welcome .head .cell p{color:#D6E3FF !important;}\n"
            + ".icty-welcome .head .checkbox label{color:#E8EEF9 !important;}\n"
            + ".icty-welcome .content{background:transparent !important;}\n"
            + ".icty-welcome .content .features li{background:#FFFFFF !important;border:1px solid #E7E8EE !important;border-radius:24px !important;box-shadow:none !important;}\n"
            + ".icty-welcome .content .features h3,.icty-welcome .content .features h4{color:#191C20 !important;}\n"
            + ".icty-welcome .content .features p{color:#44474E !important;}\n"
            + ".icty-welcome .caption p{color:#44474E !important;}\n"
            + ".icty-welcome .apps .app{background:#FFFFFF !important;border:1px solid #E7E8EE !important;border-radius:20px !important;box-shadow:none !important;}\n"
            + ".icty-welcome .apps .app .title{color:#191C20 !important;}\n"
            + ".icty-welcome .apps .app .sub{color:#74777F !important;}\n"
            + ".icty-welcome .apps .app .btn-download{background:#D6E3FF !important;color:#001B3E !important;border-radius:999px !important;}\n"

            // ---------- 个人主页头部 / 页脚 ----------
            + "#user-header .nickname{color:#191C20 !important;font-weight:600 !important;}\n"
            + "#user-header .username{color:#74777F !important;}\n"
            + "#user-header .bio{color:#191C20 !important;}\n"
            + "#user-header .badge{border-radius:999px !important;}\n"
            + "#user-header>ul.tps,#user-header>ul.tps a{color:#74777F !important;}\n"
            + ".foot,.foot a{color:#74777F !important;}\n";
}