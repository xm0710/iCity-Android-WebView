package com.icity.app;

import android.content.Context;
import android.webkit.WebView;

/**
 * 网页内 Material 3 皮肤的 Android 注入入口（v1.14）：样式与脚本在纯 Java 的 {@link WebThemeCss}。
 *
 * 页面加载完成 / 主题切换时调用 {@link #apply(Context, WebView)}：
 * - 当前主题是 Material 3 → 注入（或刷新）<style id="icity-m3-web-skin">
 * - 其他主题 → 移除皮肤节点，网页恢复原样（保持网页原色，不强制暗化、不加滤镜）
 */
public final class WebTheme {

    private WebTheme() {
    }

    /** 页面加载完成 / 主题切换时调用：M3 → 注入或刷新皮肤；其他主题 → 移除皮肤。 */
    public static void apply(Context c, WebView webView) {
        if (webView == null) return;
        String theme = c != null ? ThemeManager.themeOf(c) : WidgetProvider.THEME_NATIVE;
        String style = c != null ? UiStyle.current(c) : UiStyle.EXPRESSIVE;
        String js;
        // v0.49：6 套 UI 风格都作用到网页（不只看旧 M3 主题；默认 1 号也会真正换掉网页样式与字阶）
        if (WebThemeCss.shouldApply(theme) || WebThemeCss.shouldApplyStyle(style)) {
            // v1.15：网页皮肤跟随主题颜色方案（默认海蓝与 v1.14 完全一致）
            String color = c != null ? ThemeManager.colorOf(c) : ThemeColors.DEFAULT;
            String css = WebThemeCss.buildCssForStyle(style,
                    ThemeColors.hexPrimary(color), ThemeColors.hexPrimaryContainer(color),
                    ThemeColors.hexOnPrimaryContainer(color), ThemeColors.hexPrimaryDark(color),
                    ThemeColors.hexPrimaryDarker(color));
            js = WebThemeCss.buildApplyScript(css);
        } else {
            js = WebThemeCss.buildRemoveScript();
        }
        try {
            webView.evaluateJavascript(js, null);
        } catch (Throwable ignored) {
        }
        // v0.33：所有主题都注入基础修补（禁回弹 + 回复框伸缩），M3 样式单独套用
        try {
            webView.evaluateJavascript(buildComposerEnhanceScript(), null);
        } catch (Throwable ignored) {
        }
    }

    /** v0.33：网页通用修补——禁止回弹/过滚，回复框随输入自动伸缩且避免抖动与发虚。
     *  v0.35：日记详情正文在上、多图在下方并排。
     *  v0.36：只作用于不含用户名的详情页 .line，避免首页信息流头像/昵称/正文被强制竖排。
     *  v0.37：日记详情图片缩小并居中，始终两列并排（单图 1 列）。
     *  v0.38：详情图片 80% 宽圆角限高居中、字阶与评论区排版、底部吸底回复栏、点击看大图。
     *  v0.39：多图三列方图居中裁切；吸底回复栏与顶栏隐藏仅在详情页（.icity-detail）生效。
     *  v0.40：回复区排版收窄到详情页、多图方图改绝对定位居中裁切、光箱显式定位、面包屑左避让、回复栏去毛玻璃。
     *  v0.41：展开评论点赞回正、淡入动画、顶部「收起」箭头（v0.41 因 CSS 单引号未转义整体失效，v0.42 修复）。
     *  v0.42：注入脚本对样式文本做 JS 转义；点赞回正覆盖 .meta / .meta-top / .meta-bottom。
     *  v0.43：展开评论隐藏点赞者名单行（.expand .likes），「收起」箭头改为左对齐。
     *  v0.44：删掉站点自带的大关闭箭头（.expand>.cntr .close），展开区左内边距 56px→24px 把空出的位置让给评论。
     *  v0.47：网页主发布框点击/聚焦改为唤起本地发布面板（window.iCityNative.openComposer），不再在网页里打字。 */
    public static String buildComposerEnhanceScript() {
        String fixCss = "html,body{overscroll-behavior-y:none !important;}"
                + "ul.posts-list>li>.line:not(:has(>a.user)),ul.activities-list>li>.line:not(:has(>a.user)){display:flex !important;flex-direction:column !important;align-items:stretch !important;width:100% !important;}"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.comment,ul.activities-list>li>.line:not(:has(>a.user))>.comment{order:1 !important;width:100% !important;box-sizing:border-box !important;padding:8px 4px 6px 0 !important;}"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos,ul.activities-list>li>.line:not(:has(>a.user))>.photos{order:2 !important;width:80% !important;max-width:80% !important;margin:10px auto 16px auto !important;box-sizing:border-box !important;display:grid !important;grid-template-columns:repeat(3,minmax(0,1fr)) !important;gap:8px !important;align-items:start !important;padding:12px 0 6px 0 !important;}"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos.oo,ul.activities-list>li>.line:not(:has(>a.user))>.photos.oo,"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos.ov,ul.activities-list>li>.line:not(:has(>a.user))>.photos.ov,"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos:has(.photo-one:only-child),ul.activities-list>li>.line:not(:has(>a.user))>.photos:has(.photo-one:only-child){grid-template-columns:1fr !important;}"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos:has(>.photo-one:nth-child(2):last-child),ul.activities-list>li>.line:not(:has(>a.user))>.photos:has(>.photo-one:nth-child(2):last-child){grid-template-columns:repeat(2,minmax(0,1fr)) !important;}"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos .photo-one,ul.activities-list>li>.line:not(:has(>a.user))>.photos .photo-one{position:relative !important;display:block !important;width:100% !important;max-width:100% !important;border-radius:12px !important;overflow:hidden !important;background:#F2F3F5 !important;aspect-ratio:1/1 !important;}"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos .photo-one img,ul.activities-list>li>.line:not(:has(>a.user))>.photos .photo-one img{position:absolute !important;top:0 !important;left:0 !important;width:100% !important;height:100% !important;object-fit:cover !important;object-position:center !important;border-radius:12px !important;margin:0 !important;}"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos.oo .photo-one,ul.activities-list>li>.line:not(:has(>a.user))>.photos.oo .photo-one,"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos.ov .photo-one,ul.activities-list>li>.line:not(:has(>a.user))>.photos.ov .photo-one,"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos:has(.photo-one:only-child) .photo-one,ul.activities-list>li>.line:not(:has(>a.user))>.photos:has(.photo-one:only-child) .photo-one{position:static !important;display:flex !important;justify-content:center !important;width:100% !important;height:auto !important;aspect-ratio:auto !important;background:transparent !important;}"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos.oo .photo-one img,ul.activities-list>li>.line:not(:has(>a.user))>.photos.oo .photo-one img,"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos.ov .photo-one img,ul.activities-list>li>.line:not(:has(>a.user))>.photos.ov .photo-one img,"
                + "ul.posts-list>li>.line:not(:has(>a.user))>.photos:has(.photo-one:only-child) .photo-one img,ul.activities-list>li>.line:not(:has(>a.user))>.photos:has(.photo-one:only-child) .photo-one img{position:static !important;width:auto !important;max-width:100% !important;height:auto !important;max-height:400px !important;object-fit:contain !important;object-position:top center !important;}"
                // v0.49.5：详情页主帖无论照片容器嵌套在哪一层，只要超过 3 张图，都统一为 3 列方形缩略图
                + "body.icity-detail ul.posts-list>li .photos.photos.photos:has(.photo-one:nth-child(4)),"
                + "body.icity-detail ul.activities-list>li .photos.photos.photos:has(.photo-one:nth-child(4)),"
                + "body.icity-detail .photos.photos.photos:has(.photo-one:nth-child(4)){display:grid !important;grid-template-columns:repeat(3,minmax(0,1fr)) !important;gap:8px !important;align-items:start !important;width:80% !important;max-width:80% !important;margin:10px auto 16px auto !important;padding:8px 0 6px 0 !important;box-sizing:border-box !important;}"
                + "body.icity-detail ul.posts-list>li .photos.photos.photos:has(.photo-one:nth-child(4)) .photo-one,"
                + "body.icity-detail ul.activities-list>li .photos.photos.photos:has(.photo-one:nth-child(4)) .photo-one,"
                + "body.icity-detail .photos.photos.photos:has(.photo-one:nth-child(4)) .photo-one{position:relative !important;display:block !important;width:100% !important;max-width:100% !important;height:auto !important;max-height:none !important;aspect-ratio:1/1 !important;float:none !important;margin:0 !important;border-radius:12px !important;overflow:hidden !important;background:#F2F3F5 !important;}"
                + "body.icity-detail ul.posts-list>li .photos.photos.photos:has(.photo-one:nth-child(4)) .photo-one img,"
                + "body.icity-detail ul.activities-list>li .photos.photos.photos:has(.photo-one:nth-child(4)) .photo-one img,"
                + "body.icity-detail .photos.photos.photos:has(.photo-one:nth-child(4)) .photo-one img{position:absolute !important;top:0 !important;left:0 !important;width:100% !important;height:100% !important;max-width:none !important;max-height:none !important;object-fit:cover !important;object-position:center !important;border-radius:12px !important;margin:0 !important;}"
                + "ul.posts-list>li:has(>.line:not(:has(>a.user)))>.meta,ul.activities-list>li:has(>.line:not(:has(>a.user)))>.meta{color:#999999 !important;font-size:12px !important;line-height:1.8 !important;}"
                + "ul.posts-list>li:has(>.line:not(:has(>a.user)))>.meta a,ul.activities-list>li:has(>.line:not(:has(>a.user)))>.meta a,"
                + "ul.posts-list>li:has(>.line:not(:has(>a.user)))>.meta span,ul.activities-list>li:has(>.line:not(:has(>a.user)))>.meta span,"
                + "ul.posts-list>li:has(>.line:not(:has(>a.user)))>.meta time,ul.activities-list>li:has(>.line:not(:has(>a.user)))>.meta time{color:#999999 !important;font-size:12px !important;}"
                + ".icity-detail ul.activities-list>li .expand,.icity-detail ul.posts-list>li .expand{margin-top:14px !important;}"
                + ".icity-detail ul.replies-list>li{position:relative !important;padding:12px 14px 12px 50px !important;}"
                + ".icity-detail ul.replies-list>li+li{border-top:1px solid #EEEEEE !important;}"
                + ".icity-detail ul.replies-list>li>.fl,.icity-detail ul.replies-list>li>a.avatar{position:absolute !important;left:14px !important;top:14px !important;float:none !important;margin:0 !important;z-index:2 !important;}"
                + ".icity-detail ul.replies-list>li>.fl img,.icity-detail ul.replies-list>li>a.avatar img{display:block !important;width:28px !important;height:28px !important;border-radius:50% !important;object-fit:cover !important;}"
                + ".icity-detail ul.replies-list>li>.line,.icity-detail ul.replies-list>li>.meta{margin-left:0 !important;padding-left:0 !important;padding-right:0 !important;}"
                + ".icity-detail ul.replies-list>li a.user{color:#333333 !important;font-size:14px !important;font-weight:600 !important;}"
                + ".icity-detail ul.replies-list>li a.user span{color:#999999 !important;font-size:12px !important;}"
                + ".icity-detail ul.replies-list>li .line .comment.comment,.icity-detail ul.posts-list>li .expand ul.replies-list>li .line .comment,.icity-detail ul.activities-list>li .expand ul.replies-list>li .line .comment{font-size:14px !important;line-height:1.5 !important;color:#555555 !important;background:#F5F5F6 !important;border-left:3px solid #D9D9DE !important;border-radius:0 8px 8px 0 !important;padding:8px 10px !important;}"
                + ".icity-detail ul.replies-list>li .line .comment a,.icity-detail ul.replies-list>li .line .comment .grey{color:#777777 !important;font-size:14px !important;}"
                + ".icity-detail .navbar.navbar-major{display:none !important;}"
                + ".icity-detail .breadcrumb{padding-left:44px !important;box-sizing:border-box !important;}"
                + ".icity-detail{padding-bottom:calc(168px + env(safe-area-inset-bottom)) !important;}"
                + ".icity-detail .post-composer.reply{position:fixed !important;left:0 !important;right:0 !important;bottom:0 !important;top:auto !important;width:100% !important;margin:0 !important;padding:10px 14px calc(10px + env(safe-area-inset-bottom)) 50px !important;box-sizing:border-box !important;z-index:9998 !important;background:#FFFFFF !important;border-top:1px solid #EEEEEE !important;border-radius:20px 20px 0 0 !important;box-shadow:0 -6px 18px rgba(0,0,0,0.06) !important;}"
                + ".icity-detail .post-composer.reply .avatar{left:14px !important;top:14px !important;}"
                + ".icity-detail .post-composer.reply .avatar img{display:block !important;width:30px !important;height:30px !important;border-radius:50% !important;object-fit:cover !important;}"
                + ".icity-detail .post-composer.reply input.content,.icity-detail .post-composer.reply textarea.content{font-size:14px !important;line-height:1.5 !important;color:#333333 !important;}"
                + ".icity-detail .post-composer.reply input.content::-webkit-input-placeholder,.icity-detail .post-composer.reply textarea.content::-webkit-input-placeholder{color:#999999 !important;}"
                + ".icity-detail .post-composer.reply .content-cntr{border-color:#E2E3E8 !important;background:rgba(255,255,255,0.96) !important;box-shadow:0 1px 3px rgba(0,0,0,0.04) !important;}"
                + ".icity-detail .post-composer.reply.focused .content-cntr,.icity-detail .post-composer.reply:focus-within .content-cntr{border-color:#415F91 !important;box-shadow:0 0 0 2px rgba(65,95,145,0.14) !important;}"
                + ".icity-detail .post-composer.reply .content-cntr a.btn.submit,.icity-detail .post-composer.reply .content-cntr .btn.submit{display:block !important;opacity:0.38 !important;background:#D6E3FF !important;color:#415F91 !important;box-shadow:none !important;transition:opacity .16s ease,background .16s ease,color .16s ease !important;}"
                + ".icity-detail .post-composer.reply.focused .content-cntr a.btn.submit,.icity-detail .post-composer.reply:focus-within .content-cntr a.btn.submit{opacity:1 !important;background:#415F91 !important;color:#FFFFFF !important;box-shadow:0 2px 8px rgba(65,95,145,0.28) !important;}"
                + ".icity-img-lightbox{position:fixed;top:0;left:0;right:0;bottom:0;width:100vw;height:100vh;z-index:2147483000;background:rgba(0,0,0,0.92);display:flex;align-items:center;justify-content:center;opacity:0;pointer-events:none;transition:opacity .2s ease;}"
                + ".icity-img-lightbox.show{opacity:1;pointer-events:auto;}"
                + ".icity-img-lightbox img{max-width:94vw;max-height:88vh;border-radius:8px;object-fit:contain;box-shadow:0 12px 40px rgba(0,0,0,0.5);transform:scale(0.94);transition:transform .2s ease;}"
                + ".icity-img-lightbox.show img{transform:scale(1);}"
                + "ul.posts-list>li.expanded>.meta a.like,ul.posts-list>li.expanded>.meta-top a.like,ul.posts-list>li.expanded>.meta-bottom a.like,"
                + "ul.activities-list>li.expanded>.meta a.like,ul.activities-list>li.expanded>.meta-top a.like,ul.activities-list>li.expanded>.meta-bottom a.like,"
                + "ul.replies-list>li.expanded>.meta a.like,ul.replies-list>li.expanded>.meta-top a.like,ul.replies-list>li.expanded>.meta-bottom a.like{position:static !important;left:auto !important;top:auto !important;}"
                + "ul.posts-list>li .expand:not(:empty),ul.activities-list>li .expand:not(:empty){animation:icityExpandIn .22s ease !important;}"
                + "@keyframes icityExpandIn{from{opacity:0;transform:translateY(-6px)}to{opacity:1;transform:none}}"
                + "ul.posts-list>li.expanded .expand .likes,ul.activities-list>li.expanded .expand .likes,ul.replies-list>li.expanded .expand .likes{display:none !important;}"
                + "ul.posts-list>li .expand>.cntr .close,ul.activities-list>li .expand>.cntr .close,ul.replies-list>li .expand>.cntr .close{display:none !important;}"
                + "ul.posts-list>li .expand>.cntr,ul.activities-list>li .expand>.cntr,ul.replies-list>li .expand>.cntr{padding-left:24px !important;}"
                + ".icity-collapse{display:flex !important;align-items:center !important;justify-content:flex-start !important;width:100% !important;border:0 !important;background:transparent !important;color:#999999 !important;font-size:12px !important;line-height:1.4 !important;padding:4px 0 10px 24px !important;margin:0 !important;cursor:pointer !important;box-shadow:none !important;}"
                + ".dropdown-more .dropdown-menu .icity-pin-menu-link{cursor:pointer !important;}"
                + ".icity-collapse:before{content:\"\\2039\" !important;display:inline-block !important;transform:rotate(90deg) !important;margin-right:5px !important;font-size:13px !important;line-height:1 !important;}"
                // v0.49.10：首页原生内联发布框宿主——占住网页发布框原位，高度由原生面板同步，内容隐藏
                + ".post-composer.dropdown:not(.reply){cursor:pointer !important;}"
                + ".post-composer.dropdown.icity-inline-host{transition:height .22s cubic-bezier(.2,0,0,1) !important;}"
                // 未展开时无论宿主类是否存在，都把网页原发布框统一收成 54px 单行占位（覆盖站点首页默认的 170px .lg 大框）
                + ".post-composer.dropdown:not(.reply):not(.icity-inline-active){height:54px !important;min-height:54px !important;max-height:54px !important;overflow:hidden !important;box-sizing:border-box !important;box-shadow:0 2px 7px rgba(80,66,48,.07) !important;}"
                + ".post-composer.dropdown:not(.reply):not(.icity-inline-active) .title-cntr,"
                + ".post-composer.dropdown:not(.reply):not(.icity-inline-active) .actions,"
                + ".post-composer.dropdown:not(.reply):not(.icity-inline-active) .dropdown.privacy,"
                + ".post-composer.dropdown:not(.reply):not(.icity-inline-active) .photos-queue,"
                + ".post-composer.dropdown:not(.reply):not(.icity-inline-active) .photos-queue-cntr{display:none !important;}"
                + ".post-composer.dropdown:not(.reply):not(.icity-inline-active) input.content,"
                + ".post-composer.dropdown:not(.reply):not(.icity-inline-active) textarea.content{height:54px !important;line-height:54px !important;min-height:54px !important;max-height:54px !important;padding:0 16px 0 52px !important;margin:0 !important;box-sizing:border-box !important;}"
                + ".post-composer.dropdown.icity-inline-active{background:transparent !important;border-color:transparent !important;box-shadow:none !important;overflow:hidden !important;}"
                + ".post-composer.dropdown.icity-inline-active>*{visibility:hidden !important;pointer-events:none !important;}"
                // 网页原操作行兜底：两按钮等宽同一行，「发布」严格贴右
                + ".post-composer.dropdown:not(.reply) .actions{display:flex !important;align-items:center !important;justify-content:space-between !important;gap:10px !important;width:100% !important;box-sizing:border-box !important;}"
                + ".post-composer.dropdown:not(.reply) .actions a.action,"
                + ".post-composer.dropdown:not(.reply) .actions a.add-photo,"
                + ".post-composer.dropdown:not(.reply) .actions a.btn{flex:1 1 0 !important;width:auto !important;min-width:0 !important;margin:0 !important;}"
                + ".post-composer.dropdown:not(.reply) .actions a.submit{margin-left:auto !important;float:none !important;}"
                // v0.49.10：顶部「日记 / 朋友 / 通知」上滑缩略为居中图标胶囊（保持原占位盒尺寸，避免回落改变滚动位置）
                + "ul.nav-wm.nav-home{box-sizing:border-box !important;}"
                + "ul.nav-wm.nav-home>li>a{-webkit-transition:background-color .2s ease,border-color .2s ease,box-shadow .2s ease !important;transition:background-color .2s ease,border-color .2s ease,box-shadow .2s ease !important;}"
                + "ul.nav-wm.nav-home.icity-tabs-instant>li>a{-webkit-transition:none !important;transition:none !important;}"
                + ".mw-box.tp>ul.nav-wm.nav-home.icity-tabs-compact{display:flex !important;align-items:center !important;justify-content:center !important;gap:8px !important;width:100% !important;min-width:100% !important;max-width:100% !important;height:54px !important;min-height:54px !important;max-height:54px !important;padding:0 !important;box-sizing:border-box !important;border-color:transparent !important;border-radius:0 !important;background:transparent !important;box-shadow:none !important;overflow:visible !important;float:none !important;}"
                + ".mw-box.tp>ul.nav-wm.nav-home.icity-tabs-compact>li{display:block !important;position:relative !important;flex:0 0 36px !important;width:36px !important;height:36px !important;float:none !important;padding:0 !important;margin:0 !important;}"
                + ".mw-box.tp>ul.nav-wm.nav-home.icity-tabs-compact>li+li:before{display:none !important;}"
                + ".mw-box.tp>ul.nav-wm.nav-home.icity-tabs-compact>li>a{display:flex !important;align-items:center !important;justify-content:center !important;width:36px !important;height:36px !important;line-height:36px !important;margin:0 !important;padding:0 !important;border-radius:999px !important;box-sizing:border-box !important;font-size:0 !important;border:1px solid rgba(130,120,110,.18) !important;box-shadow:0 2px 6px rgba(80,70,60,.10) !important;}"
                + ".mw-box.tp>ul.nav-wm.nav-home.icity-tabs-compact>li:not(.active)>a{background:rgba(255,253,248,.92) !important;}"
                + ".mw-box.tp>ul.nav-wm.nav-home.icity-tabs-compact>li.active>a{box-shadow:0 2px 8px rgba(80,70,60,.14) !important;}"
                + ".mw-box.tp>ul.nav-wm.nav-home>li>a>span,"
                + ".mw-box.tp>ul.nav-wm.nav-home>li>a>.sprt-icon{display:inline-block !important;-webkit-transition:opacity .2s ease,transform .24s cubic-bezier(.2,0,0,1),max-width .24s cubic-bezier(.2,0,0,1) !important;transition:opacity .2s ease,transform .24s cubic-bezier(.2,0,0,1),max-width .24s cubic-bezier(.2,0,0,1) !important;}"
                + ".mw-box.tp>ul.nav-wm.nav-home.icity-tabs-compact>li>a>span,"
                + ".mw-box.tp>ul.nav-wm.nav-home.icity-tabs-compact>li>a>.sprt-icon{opacity:0 !important;transform:scale(.55) !important;max-width:0 !important;overflow:hidden !important;vertical-align:middle !important;}"
                // v0.49.12：完整态去掉文字前的彩色小图标，只保留纯文字；缩略态才用 ::before 绘制线性图标
                + ".mw-box.tp>ul.nav-wm.nav-home:not(.icity-tabs-compact)>li>a>.sprt-icon{display:none !important;}"
                + ".mw-box.tp>ul.nav-wm.nav-home>li>a>span{display:inline-block !important;transform-origin:center !important;-webkit-transition:opacity .16s ease,transform .28s cubic-bezier(.34,1.56,.64,1) !important;transition:opacity .16s ease,transform .28s cubic-bezier(.34,1.56,.64,1) !important;}"
                + "@keyframes icityTabIconPop{0%{opacity:0;transform:scale(.28)}68%{opacity:1;transform:scale(1.16)}100%{transform:scale(1);opacity:.88}}"
                + "@keyframes icityTabLabelIn{0%{opacity:0;transform:scale(.72)}70%{opacity:1;transform:scale(1.06)}100%{opacity:1;transform:none}}"
                + "ul.nav-wm.nav-home.icity-tabs-labels-in>li>a>span{animation:icityTabLabelIn .32s cubic-bezier(.34,1.56,.64,1) both !important;}"
                + ".mw-box.tp>ul.nav-wm.nav-home.icity-tabs-compact>li>a::before{content:\"\" !important;display:block !important;width:18px !important;height:18px !important;background-color:currentColor !important;opacity:.88 !important;animation:icityTabIconPop .34s cubic-bezier(.34,1.56,.64,1) both !important;-webkit-mask-repeat:no-repeat !important;-webkit-mask-position:center !important;-webkit-mask-size:contain !important;mask-repeat:no-repeat !important;mask-position:center !important;mask-size:contain !important;}"
                + ".mw-box.tp>ul.nav-wm.nav-home.icity-tabs-compact>li:nth-child(1)>a::before{-webkit-mask-image:url(data:image/svg+xml,%3Csvg%20xmlns%3D%27http%3A%2F%2Fwww.w3.org%2F2000%2Fsvg%27%20viewBox%3D%270%200%2024%2024%27%20fill%3D%27none%27%20stroke%3D%27black%27%20stroke-width%3D%272%27%20stroke-linecap%3D%27round%27%20stroke-linejoin%3D%27round%27%3E%3Cpath%20d%3D%27M5%204h11a3%203%200%200%201%203%203v13H8a3%203%200%200%201-3-3z%27%2F%3E%3Cpath%20d%3D%27M5%2016a3%203%200%200%201%203-3h11%27%2F%3E%3C%2Fsvg%3E) !important;mask-image:url(data:image/svg+xml,%3Csvg%20xmlns%3D%27http%3A%2F%2Fwww.w3.org%2F2000%2Fsvg%27%20viewBox%3D%270%200%2024%2024%27%20fill%3D%27none%27%20stroke%3D%27black%27%20stroke-width%3D%272%27%20stroke-linecap%3D%27round%27%20stroke-linejoin%3D%27round%27%3E%3Cpath%20d%3D%27M5%204h11a3%203%200%200%201%203%203v13H8a3%203%200%200%201-3-3z%27%2F%3E%3Cpath%20d%3D%27M5%2016a3%203%200%200%201%203-3h11%27%2F%3E%3C%2Fsvg%3E) !important;}"
                + ".mw-box.tp>ul.nav-wm.nav-home.icity-tabs-compact>li:nth-child(2)>a::before{-webkit-mask-image:url(data:image/svg+xml,%3Csvg%20xmlns%3D%27http%3A%2F%2Fwww.w3.org%2F2000%2Fsvg%27%20viewBox%3D%270%200%2024%2024%27%20fill%3D%27none%27%20stroke%3D%27black%27%20stroke-width%3D%272%27%20stroke-linecap%3D%27round%27%20stroke-linejoin%3D%27round%27%3E%3Ccircle%20cx%3D%279%27%20cy%3D%278%27%20r%3D%273%27%2F%3E%3Cpath%20d%3D%27M3%2020c0-3.3%202.7-6%206-6s6%202.7%206%206%27%2F%3E%3Cpath%20d%3D%27M16%205.5a3%203%200%200%201%200%205.8%27%2F%3E%3Cpath%20d%3D%27M17%2014.2c2.4.8%204%203%204%205.8%27%2F%3E%3C%2Fsvg%3E) !important;mask-image:url(data:image/svg+xml,%3Csvg%20xmlns%3D%27http%3A%2F%2Fwww.w3.org%2F2000%2Fsvg%27%20viewBox%3D%270%200%2024%2024%27%20fill%3D%27none%27%20stroke%3D%27black%27%20stroke-width%3D%272%27%20stroke-linecap%3D%27round%27%20stroke-linejoin%3D%27round%27%3E%3Ccircle%20cx%3D%279%27%20cy%3D%278%27%20r%3D%273%27%2F%3E%3Cpath%20d%3D%27M3%2020c0-3.3%202.7-6%206-6s6%202.7%206%206%27%2F%3E%3Cpath%20d%3D%27M16%205.5a3%203%200%200%201%200%205.8%27%2F%3E%3Cpath%20d%3D%27M17%2014.2c2.4.8%204%203%204%205.8%27%2F%3E%3C%2Fsvg%3E) !important;}"
                + ".mw-box.tp>ul.nav-wm.nav-home.icity-tabs-compact>li:nth-child(3)>a::before{-webkit-mask-image:url(data:image/svg+xml,%3Csvg%20xmlns%3D%27http%3A%2F%2Fwww.w3.org%2F2000%2Fsvg%27%20viewBox%3D%270%200%2024%2024%27%20fill%3D%27none%27%20stroke%3D%27black%27%20stroke-width%3D%272%27%20stroke-linecap%3D%27round%27%20stroke-linejoin%3D%27round%27%3E%3Cpath%20d%3D%27M18%208a6%206%200%200%200-12%200c0%207-3%207-3%209h18c0-2-3-2-3-9%27%2F%3E%3Cpath%20d%3D%27M10%2021h4%27%2F%3E%3C%2Fsvg%3E) !important;mask-image:url(data:image/svg+xml,%3Csvg%20xmlns%3D%27http%3A%2F%2Fwww.w3.org%2F2000%2Fsvg%27%20viewBox%3D%270%200%2024%2024%27%20fill%3D%27none%27%20stroke%3D%27black%27%20stroke-width%3D%272%27%20stroke-linecap%3D%27round%27%20stroke-linejoin%3D%27round%27%3E%3Cpath%20d%3D%27M18%208a6%206%200%200%200-12%200c0%207-3%207-3%209h18c0-2-3-2-3-9%27%2F%3E%3Cpath%20d%3D%27M10%2021h4%27%2F%3E%3C%2Fsvg%3E) !important;}";
                // v0.49.12：首页左上装饰字 icity 精灵图替换为干净的现代无衬线字，浅色且 100% 不透明
        // v0.51：首页品牌字更小更克制，并与「说点什么」拉开呼吸间距
        // v0.52：品牌字再缩小一号，并与顶部其他图标垂直居中对齐（导航栏高 48px，图标行高 28px）
        fixCss += "body.icty .navbar-major{padding-bottom:0 !important;}"
                + "body.icty .navbar-major ul.navbar-right li.dropdown.open>ul.dropdown-menu{display:block !important;}"
                + "body.icty .navbar-major .navbar-brand{display:flex !important;align-items:center !important;height:48px !important;line-height:28px !important;padding:10px 15px !important;margin-left:-15px !important;box-sizing:border-box !important;}"
                + "body.icty .navbar-brand>a.icty-sprt-c1-logo{display:inline-flex !important;align-items:center !important;gap:5px !important;width:auto !important;min-width:0 !important;height:28px !important;line-height:28px !important;padding:0 !important;margin:0 !important;text-indent:0 !important;overflow:visible !important;background:none !important;background-image:none !important;font-family:system-ui,-apple-system,MiSans,HarmonyOS Sans SC,Noto Sans SC,sans-serif !important;font-size:19px !important;font-weight:700 !important;letter-spacing:.2px !important;color:#887C6E !important;opacity:1 !important;font-style:normal !important;text-transform:none !important;float:none !important;text-shadow:none !important;}"
                + "body.icty .navbar-brand>a.icty-sprt-c1-logo::before{content:\"\" !important;display:inline-block !important;width:6px !important;height:6px !important;border-radius:50% !important;background:var(--ic-brand-accent,#B79A73) !important;box-shadow:0 0 0 3px rgba(255,255,255,.72) !important;margin:0 !important;flex:0 0 auto !important;}"
                + "body.icty .navbar-brand>a.icty-sprt-c1-logo::after{content:\"\" !important;display:inline-block !important;width:10px !important;height:2px !important;border-radius:999px !important;background:var(--ic-brand-accent,#B79A73) !important;opacity:.55 !important;margin-left:1px !important;transform:translateY(1.5px) !important;flex:0 0 auto !important;}"
                + "body.icty .post-composer.dropdown:not(.reply){margin-top:14px !important;}"
                + "body.icty .post-composer.dropdown:not(.reply)+.mw-box{margin-top:14px !important;}"
                + "body.icty ul.posts-list>li a.user{font-family:system-ui,-apple-system,MiSans,HarmonyOS Sans SC,Noto Sans SC,sans-serif !important;font-weight:600 !important;letter-spacing:0 !important;color:#6E6459 !important;opacity:1 !important;}"
                + "body.icty ul.posts-list>li a.user span{font-family:inherit !important;font-weight:400 !important;color:#A39686 !important;opacity:1 !important;}";
        // v0.51：未登录欢迎页 / 登录页精简为干净的 App 登录界面（所有主题共用，仅取当前主题色与圆角）
        fixCss += buildLoginSkinCss().replace("\n", " ");
        String fixCssJs = fixCss.replace("\\", "\\\\").replace("'", "\\'");
        return "(function(){try{"
                + "var id='icity-app-web-fix';"
                + "var st=document.getElementById(id);"
                + "if(!st){st=document.createElement('style');st.id=id;(document.head||document.documentElement).appendChild(st);}"
                + "st.textContent='" + fixCssJs + "';"
                // v0.47：网页主发布框（.post-composer.dropdown，不含详情页吸底回复框 .reply）不聚焦网页输入框，
                // 点击/聚焦时拦截并唤起本地发布面板，原生输入不发虚；发布时仍走站点发布接口。
                + "if(!window.__icityWebCompose){window.__icityWebCompose=true;"
                + "var __icBusy=false;"
                + "function __icCompose(ev){try{var t=ev.target;if(!t||!t.closest)return;"
                // v0.49：提交时由脚本回填后触发网页自己的 .submit；这些操作按钮不拦截
                + "if(t.closest('.actions')||t.closest('.submit')||t.closest('.add-photo')||t.closest('.photo-file')||t.closest('.remove')||t.closest('.privacy'))return;"
                + "var c=t.closest('.post-composer.dropdown:not(.reply)');"
                + "if(!c){if(ev.type==='click'||ev.type==='mousedown'){var ha=document.querySelector('.post-composer.dropdown.icity-inline-active');if(ha){try{if(window.iCityNative&&window.iCityNative.closeInlineComposer)window.iCityNative.closeInlineComposer();}catch(e0){}}}return;}"
                + "ev.preventDefault();ev.stopPropagation();if(ev.stopImmediatePropagation)ev.stopImmediatePropagation();if(ev.type==='focusin'&&t.blur){try{t.blur();}catch(e1){}}if(__icBusy)return;__icBusy=true;setTimeout(function(){__icBusy=false;},450);try{if(window.iCityNative&&window.iCityNative.openComposer)window.iCityNative.openComposer();}catch(e2){}}catch(e3){}}"
                + "document.addEventListener('mousedown',__icCompose,true);"
                + "document.addEventListener('click',__icCompose,true);"
                + "document.addEventListener('focusin',__icCompose,true);"
                // v0.49：原生内联发布框宿主控制（激活时隐藏网页原框内容并按原生面板高度占位；取消/提交后恢复网页原框）
                + "window.__icityInlineHost=(function(){"
                + "function host(){return document.querySelector('.post-composer.dropdown:not(.reply)')||document.querySelector('.post-composer:not(.reply)');}"
                + "function rect(el){var r=el?el.getBoundingClientRect():{top:0,left:0,width:0,height:0};return {ok:!!el,top:r.top,left:r.left,width:r.width,height:r.height,scrollY:(window.scrollY||document.documentElement.scrollTop||0),vh:(window.innerHeight||0)};}"
                + "function ensure(){var el=host();if(!el)return JSON.stringify({ok:false});el.classList.add('icity-inline-host');if(!el.classList.contains('icity-inline-active'))el.style.height='';return JSON.stringify(rect(el));}"
                + "function setActive(on,hCss){var el=host();if(!el)return JSON.stringify({ok:false});el.classList.add('icity-inline-host');if(on){el.classList.remove('icity-inline-active');var cur=el.getBoundingClientRect().height;el.classList.add('icity-inline-active');if(!(hCss&&hCss>0))hCss=cur;if(hCss&&hCss>0){el.style.height=hCss+'px';}}else{el.classList.remove('icity-inline-active');el.style.height='';}return JSON.stringify(rect(el));}"
                // v0.49.10：关闭后迟到的 setHeight 不再把高度写回折叠态
                + "function setHeight(hCss){var el=host();if(!el)return JSON.stringify({ok:false});if(el.classList.contains('icity-inline-active')&&hCss&&hCss>0){el.style.height=hCss+'px';}return JSON.stringify(rect(el));}"
                + "return {ensure:ensure,setActive:setActive,setHeight:setHeight,rect:function(){var el=host();return JSON.stringify(el?rect(el):{ok:false});}};})();"
                // v0.49.10：顶部「日记 / 朋友 / 通知」缩略控制（上滑时缩成居中图标胶囊）
                + "window.__icityTopTabs=(function(){"
                + "var on=false,instantTimer=0,restoreTimer=0;"
                + "function tabs(){return document.querySelector('ul.nav-wm.nav-home');}"
                + "function paint(instant){var t=tabs();if(!t)return false;var home=!!document.querySelector('.post-composer.dropdown:not(.reply)');if(!home)on=false;var was=t.classList.contains('icity-tabs-compact');t.classList.add('icity-tabs-ready');if(instant||restoreTimer){t.classList.remove('icity-tabs-labels-in');}if(instant){t.classList.add('icity-tabs-instant');if(instantTimer)clearTimeout(instantTimer);instantTimer=setTimeout(function(){try{var x=tabs();if(x)x.classList.remove('icity-tabs-instant');}catch(e0){}},50);}if(on){t.classList.add('icity-tabs-compact');if(!was&&!instant){t.classList.remove('icity-tabs-labels-in');}}else{t.classList.remove('icity-tabs-compact');if(was&&!instant){t.classList.add('icity-tabs-labels-in');if(restoreTimer)clearTimeout(restoreTimer);restoreTimer=setTimeout(function(){try{var x=tabs();if(x)x.classList.remove('icity-tabs-labels-in');restoreTimer=0;}catch(e1){}},320);}}return true;}"
                + "function setCompact(v,instant){on=!!v;paint(!!instant);return on;}"
                + "function refresh(instant){on=false;paint(instant!==false);return on;}"
                + "function ensure(){var t=tabs();if(!t)return;var home=!!document.querySelector('.post-composer.dropdown:not(.reply)');if(!home)on=false;t.classList.toggle('icity-tabs-compact',!!on&&home);}"
                + "return {setCompact:setCompact,refresh:refresh,ensure:ensure};})();}"
                // WebTheme.apply 会被重复调用：每次都要补宿主类与顶部标签状态，不能只依赖一次性注入块
                + "try{if(window.__icityInlineHost)window.__icityInlineHost.ensure();}catch(eh){}"
                + "try{if(window.__icityTopTabs)window.__icityTopTabs.ensure();}catch(et){}"
                // v0.57：首页右上角头像改为先弹出 个人主页 / 设置 / 登出，而不是直接跳个人主页
                + "if(!window.__icityAvatarMenu){window.__icityAvatarMenu=true;"
                + "function __icAvatarCloseAll(except){try{var ls=document.querySelectorAll('.navbar-major ul.navbar-right li.dropdown.open');for(var i=0;i<ls.length;i++){if(ls[i]!==except)ls[i].classList.remove('open');}}catch(e){}}"
                + "function __icAvatarHit(t){try{if(!t||!t.closest)return null;var a=t.closest('.navbar-major ul.navbar-right li.dropdown>a.dropdown-toggle');if(!a)return null;if(a.querySelector&&a.querySelector('img.avatar'))return a;if(a.classList&&a.classList.contains('tiny'))return a;var h=a.getAttribute('href')||'';if(h.indexOf('/u/')===0)return a;return null;}catch(e){return null;}}"
                + "document.addEventListener('click',function(ev){try{var a=__icAvatarHit(ev.target);if(!a)return;var li=a.parentNode;if(!li||!li.querySelector)return;var menu=li.querySelector('ul.dropdown-menu');if(!menu)return;ev.preventDefault();ev.stopPropagation();if(ev.stopImmediatePropagation)ev.stopImmediatePropagation();var open=li.classList.contains('open');__icAvatarCloseAll(li);if(open)li.classList.remove('open');else li.classList.add('open');}catch(e){}},true);"
                + "document.addEventListener('click',function(ev){try{var t=ev.target;if(!t||!t.closest)return;if(t.closest('.navbar-major ul.navbar-right li.dropdown.open'))return;__icAvatarCloseAll(null);}catch(e){}},false);"
                + "window.addEventListener('scroll',function(){try{__icAvatarCloseAll(null);}catch(e){}},{passive:true});}"
                // v0.56：原站 icity.ly 登录页账号/密码输入拦截为原生输入面板（避免 WebView 网页输入发虚）
                + "if(!window.__icityWebLogin){window.__icityWebLogin=true;"
                + "var __icLoginBusy=false;"
                + "function __icLoginField(t){try{if(!t||!t.closest)return null;return t.closest('input[name=\"icty_user[login]\"],input[name=\"icty_user[password]\"],#icty_user_login,#icty_user_password')||null;}catch(e){return null;}}"
                + "function __icLogin(ev){try{var el=__icLoginField(ev.target);if(!el)return;ev.preventDefault();ev.stopPropagation();if(ev.stopImmediatePropagation)ev.stopImmediatePropagation();if(ev.type==='focusin'&&el.blur){try{el.blur();}catch(e1){}}if(__icLoginBusy)return;__icLoginBusy=true;setTimeout(function(){__icLoginBusy=false;},450);if(window.iCityNative&&window.iCityNative.openLogin)window.iCityNative.openLogin();}catch(e2){}}"
                + "document.addEventListener('mousedown',__icLogin,true);"
                + "document.addEventListener('click',__icLogin,true);"
                + "document.addEventListener('focusin',__icLogin,true);"
                + "window.__icityLogin=(function(){"
                + "function li(){return document.querySelector('input[name=\"icty_user[login]\"],#icty_user_login');}"
                + "function pw(){return document.querySelector('input[name=\"icty_user[password]\"],#icty_user_password');}"
                + "function setv(el,v){try{var d=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value');if(d&&d.set)d.set.call(el,v);else el.value=v;}catch(e0){el.value=v;}try{el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));}catch(e1){}}"
                + "function fill(u,p){var a=li(),b=pw();if(!a||!b)return false;setv(a,u);setv(b,p);var f=a.form||b.form;if(!f)return false;var sb=f.querySelector('input[type=\"submit\"][name=\"commit\"],button[type=\"submit\"][name=\"commit\"],input[type=\"submit\"],button[type=\"submit\"]');if(sb){try{sb.click();return true;}catch(e){}}try{f.submit();return true;}catch(e2){return false;}}"
                + "return {hasForm:function(){return !!(li()&&pw());},fill:fill};})();}"
                + buildLoginSkinJs()
                + "if(window.jQuery){try{window.jQuery(document).off('keyup.ic.post-composer-reply','.post-composer.reply .content');}catch(e0){}}"
                + "if(window.__icityReplyGrow){return 'ok';}window.__icityReplyGrow=true;"
                + "function grow(el){"
                + "if(!el||el.tagName!=='TEXTAREA'||!el.closest||!el.closest('.post-composer.reply'))return;"
                + "var maxH=160;el.style.height='auto';var h=el.scrollHeight;if(h<40)h=40;"
                + "el.style.height=(h>maxH?maxH:h)+'px';"
                + "el.style.overflowY=h>maxH?'auto':'hidden';"
                + "}"
                + "function onEv(e){var t=e.target;if(t&&t.tagName==='TEXTAREA')grow(t);}"
                + "document.addEventListener('input',onEv,true);"
                + "document.addEventListener('focusin',onEv,true);"
                + "document.addEventListener('keyup',onEv,true);"
                + "function directUser(line){var ch=line.children;for(var i=0;i<ch.length;i++){var c=ch[i];if(c&&c.tagName==='A'&&c.className&&(' '+c.className+' ').indexOf(' user ')>-1)return true;}return false;}"
                + "var lb=null;function openLb(src){if(!lb||!document.body||!document.body.contains(lb)){lb=document.createElement('div');lb.className='icity-img-lightbox';var im=document.createElement('img');lb.appendChild(im);lb.addEventListener('click',function(){lb.classList.remove('show');});(document.body||document.documentElement).appendChild(lb);}var pic=lb.querySelector('img');pic.src=src;setTimeout(function(){if(lb)lb.classList.add('show');},10);}"
                + "document.addEventListener('click',function(e){var t=e.target;if(!t||!t.closest)return;var a=t.closest('.photos .photo-one');if(!a)return;var line=a.closest('.line');var detail=!!(t.closest('.icity-detail')||(document.body&&document.body.classList.contains('icity-detail')));if(!detail&&(!line||directUser(line)))return;var img=a.querySelector('img');if(!img||!img.src)return;e.preventDefault();e.stopPropagation();openLb(img.src);},true);"
                + "function markDetail(){try{var b=document.body;if(!b)return;var d=document.querySelector('ul.posts-list.lg,.posts-meta.main-post');if(d){b.classList.add('icity-detail');}else{b.classList.remove('icity-detail');}}catch(e){}}"
                + "function ensureCollapse(){try{var exps=document.querySelectorAll('ul.posts-list>li .expand,ul.activities-list>li .expand');for(var i=0;i<exps.length;i++){var exp=exps[i];if(!exp||exp.children.length===0)continue;var visible=false;try{visible=exp.getClientRects().length>0;}catch(e1){}if(!visible)continue;if(exp.querySelector('.icity-collapse'))continue;var b=document.createElement('button');b.type='button';b.className='icity-collapse';b.appendChild(document.createTextNode('收起'));b.addEventListener('click',function(ev){ev.preventDefault();ev.stopPropagation();var cn=this.closest?this.closest('li'):null;if(!cn)return;var cl=cn.querySelector('.expand a[data-expand-close]')||cn.querySelector('a[data-expand-close]');if(cl){cl.click();return;}var ex=cn.querySelector('[data-expand-on=\"replies\"]');if(ex)ex.style.display='none';cn.classList.remove('expanded');});exp.insertBefore(b,exp.firstChild);}}catch(e){}}"
                + "function ensurePinMenu(){try{var lis=document.querySelectorAll('ul.posts-list>li.epd,ul.activities-list>li.epd');for(var i=0;i<lis.length;i++){var li=lis[i];if(!li)continue;var dm=li.querySelector('.meta .dropdown-more,.meta-top .dropdown-more,.meta-bottom .dropdown-more')||li.querySelector('.dropdown-more');if(!dm)continue;var menu=dm.querySelector('.dropdown-menu');if(!menu||menu.querySelector('.icity-pin-menu-item'))continue;var it=document.createElement('li');it.className='icity-pin-menu-item';var a=document.createElement('a');a.href='#';a.className='icity-pin-menu-link';a.appendChild(document.createTextNode('存到小部件'));a.addEventListener('click',function(ev){ev.preventDefault();ev.stopPropagation();if(ev.stopImmediatePropagation)ev.stopImmediatePropagation();var box=this.closest?this.closest('.dropdown-more'):null;var host=this.closest?this.closest('li.epd'):null;try{window.__icityPinPost=host||null;if(window.iCityNative&&window.iCityNative.saveToWidget)window.iCityNative.saveToWidget();}catch(e0){}if(box){box.classList.remove('open');var tg=box.querySelector('a.dropdown-toggle');if(tg)tg.setAttribute('aria-expanded','false');}var par=box&&box.parentNode;if(par&&par.classList)par.classList.remove('open');},true);it.appendChild(a);if(menu.firstChild)menu.insertBefore(it,menu.firstChild);else menu.appendChild(it);}}catch(e){}}"
                + "var __icityMo=null;function armCollapse(){try{if(!window.MutationObserver)return;if(__icityMo){try{__icityMo.disconnect();}catch(e1){}}__icityMo=new MutationObserver(function(){try{if(window.__icityInlineHost)window.__icityInlineHost.ensure();}catch(ea){}try{if(window.__icityTopTabs)window.__icityTopTabs.ensure();}catch(eb){}ensureCollapse();ensurePinMenu();});var t=document.documentElement||document.body;if(t)__icityMo.observe(t,{childList:true,subtree:true});}catch(e){}}"
                + "if(!window.__icityFeedScroll){window.__icityFeedScroll=true;var __scLast=0;window.addEventListener('scroll',function(){try{var y=Math.round(window.scrollY||document.documentElement.scrollTop||document.body.scrollTop||0);if(y!==__scLast){__scLast=y;if(window.iCityNative&&window.iCityNative.onWebScroll)window.iCityNative.onWebScroll(y);}}catch(es){}},{passive:true});}"
                + "function init(){try{if(window.__icityInlineHost)window.__icityInlineHost.ensure();}catch(eh){}try{if(window.__icityTopTabs)window.__icityTopTabs.refresh(false);}catch(et){}markDetail();var a=document.querySelectorAll('.post-composer.reply textarea.content');for(var i=0;i<a.length;i++)grow(a[i]);ensureCollapse();ensurePinMenu();armCollapse();}"
                + "document.addEventListener('turbolinks:load',function(){setTimeout(init,60);},true);"
                + "setTimeout(init,60);return 'ok';"
                + "}catch(e){return 'error:'+e;}})()";
    }

    /** v0.51：未登录欢迎页/登录页精简皮肤（不改变站点登录表单与探测特征，仅优化布局、配色与可见文案）。 */
    static String buildLoginSkinCss() {
        return ""
                + "/* ==== iCity login welcome skin (preview) ==== */\n"
                + "html.icity-login-skin{height:auto !important;min-height:100% !important;overflow-x:hidden !important;-webkit-text-size-adjust:100% !important;}\n"
                + "html.icity-login-skin body{margin:0 !important;padding:0 !important;min-height:100vh !important;}\n"
                + ".icty-welcome{background:transparent !important;min-height:100vh !important;margin:0 !important;padding:0 !important;}\n"
                + ".icty-welcome .head{background:transparent !important;background-image:none !important;background-color:transparent !important;height:auto !important;min-height:100vh !important;padding:0 !important;margin:0 !important;color:var(--ic-welcome-text,#2E2823) !important;text-align:center !important;}\n"
                + ".icty-welcome .head>.container{position:relative !important;top:auto !important;transform:none !important;-webkit-transform:none !important;width:100% !important;max-width:460px !important;margin:0 auto !important;padding:36px 22px calc(28px + env(safe-area-inset-bottom)) 22px !important;box-sizing:border-box !important;display:flex !important;flex-direction:column !important;align-items:center !important;justify-content:center !important;min-height:100vh !important;}\n"
                + ".icty-welcome .head>.container>.icty-sprt-w1-icity,\n"
                + ".icty-welcome .head h2,\n"
                + ".icty-welcome .head .pt40,\n"
                + ".icty-welcome .head .head-cells>.cell:first-child,\n"
                + ".icty-welcome .content,.icty-welcome .foot{display:none !important;}\n"
                + ".icty-welcome .head .head-cells{display:block !important;width:100% !important;margin:0 !important;padding:0 !important;float:none !important;border:0 !important;background:transparent !important;}\n"
                + ".icty-welcome .head .head-cells>.cell{display:block !important;float:none !important;width:100% !important;margin:0 !important;padding:0 !important;border:0 !important;background:transparent !important;text-align:left !important;}\n"
                + ".icty-welcome .head .head-cells>.cell>h4{display:none !important;}\n"
                + ".icity-login-hero{width:100% !important;text-align:center !important;margin:0 0 20px 0 !important;padding:0 !important;}\n"
                + ".icity-login-brand{display:inline-flex !important;align-items:center !important;gap:7px !important;color:var(--ic-welcome-text,#2E2823) !important;font-family:system-ui,-apple-system,MiSans,\"HarmonyOS Sans SC\",\"Noto Sans SC\",sans-serif !important;font-size:25px !important;font-weight:800 !important;line-height:1.15 !important;letter-spacing:.2px !important;}\n"
                + ".icity-login-dot{display:inline-block !important;width:8px !important;height:8px !important;border-radius:50% !important;background:var(--ic-brand-accent,#415F91) !important;box-shadow:0 0 0 3px var(--ic-welcome-soft,#D6E3FF) !important;flex:0 0 auto !important;}\n"
                + ".icity-login-bar{display:inline-block !important;width:14px !important;height:3px !important;border-radius:999px !important;background:var(--ic-brand-accent,#415F91) !important;opacity:.55 !important;transform:translateY(2px) !important;flex:0 0 auto !important;}\n"
                + ".icity-login-title{margin:18px 0 0 0 !important;padding:0 !important;font-family:system-ui,-apple-system,MiSans,\"HarmonyOS Sans SC\",\"Noto Sans SC\",sans-serif !important;font-size:23px !important;line-height:1.3 !important;font-weight:800 !important;letter-spacing:.1px !important;color:var(--ic-welcome-text,#2E2823) !important;}\n"
                + ".icity-login-sub{margin:8px 0 0 0 !important;padding:0 !important;font-size:14px !important;line-height:1.65 !important;font-weight:400 !important;color:var(--ic-welcome-sub,#756B60) !important;}\n"
                + ".icity-login-note{margin:16px 0 0 0 !important;padding:0 12px !important;width:100% !important;box-sizing:border-box !important;text-align:center !important;font-size:12px !important;line-height:1.7 !important;color:var(--ic-welcome-hint,#9A9084) !important;}\n"
                + ".icty-welcome .head .head-cells>.cell.icity-login-card,\n"
                + "body.icty.login .login-box{width:100% !important;max-width:420px !important;margin:0 auto !important;padding:22px 20px 18px 20px !important;box-sizing:border-box !important;background:var(--ic-welcome-card,#FFFFFF) !important;border:1px solid var(--ic-welcome-border,#E4E7EF) !important;border-radius:var(--ic-welcome-radius,24px) !important;box-shadow:0 10px 28px rgba(50,40,30,.08) !important;text-align:left !important;float:none !important;}\n"
                + ".icty-welcome .head .cell form,\n"
                + "body.icty.login .login-box form{width:100% !important;margin:0 !important;padding:0 !important;float:none !important;display:block !important;}\n"
                + "body.icty .icty-welcome .form-inputs,\n"
                + "body.icty.login .form-inputs{display:flex !important;flex-direction:column !important;gap:12px !important;margin:0 !important;padding:0 !important;}\n"
                + "body.icty .icty-welcome .form-group,\n"
                + "body.icty.login .form-group{margin:0 !important;padding:0 !important;display:block !important;}\n"
                + "body.icty .icty-welcome .form-control,\n"
                + "body.icty.login .form-control{display:block !important;width:100% !important;height:50px !important;min-height:50px !important;max-height:50px !important;line-height:48px !important;padding:0 14px !important;margin:0 !important;box-sizing:border-box !important;background:var(--ic-welcome-input,#F3F4F8) !important;border:1px solid var(--ic-welcome-border,#E4E7EF) !important;border-radius:var(--ic-welcome-ctrl,14px) !important;color:var(--ic-welcome-text,#2E2823) !important;font-family:inherit !important;font-size:16px !important;font-weight:400 !important;box-shadow:none !important;outline:none !important;-webkit-appearance:none !important;appearance:none !important;text-shadow:none !important;}\n"
                + "body.icty .icty-welcome .form-control:focus,\n"
                + "body.icty.login .form-control:focus{border-color:var(--ic-brand-accent,#415F91) !important;box-shadow:0 0 0 2px var(--ic-welcome-soft,#D6E3FF) !important;background:var(--ic-welcome-card,#FFFFFF) !important;}\n"
                + "body.icty .icty-welcome .form-control::placeholder,\n"
                + "body.icty.login .form-control::placeholder{color:var(--ic-welcome-hint,#9A9084) !important;opacity:1 !important;}\n"
                + "body.icty .icty-welcome .form-actions,\n"
                + "body.icty.login .form-actions{display:flex !important;flex-direction:column !important;align-items:stretch !important;gap:12px !important;margin:16px 0 0 0 !important;padding:0 !important;}\n"
                + "body.icty .icty-welcome input[type=\"submit\"],\n"
                + "body.icty.login input[type=\"submit\"]{display:block !important;width:100% !important;height:50px !important;line-height:50px !important;min-height:50px !important;padding:0 !important;margin:0 !important;border:0 !important;border-radius:var(--ic-welcome-ctrl,14px) !important;background:var(--ic-brand-accent,#415F91) !important;background-image:none !important;color:#FFFFFF !important;font-family:inherit !important;font-size:16px !important;font-weight:700 !important;letter-spacing:1px !important;text-align:center !important;text-shadow:none !important;box-shadow:0 6px 16px rgba(40,35,30,.16) !important;cursor:pointer !important;-webkit-appearance:none !important;appearance:none !important;}\n"
                + "body.icty .icty-welcome input[type=\"submit\"]:active,\n"
                + "body.icty.login input[type=\"submit\"]:active{opacity:.88 !important;transform:scale(.992) !important;}\n"
                + "body.icty .icty-welcome .form-group.boolean,\n"
                + "body.icty.login .form-group.boolean{margin-top:0 !important;}\n"
                + "body.icty .icty-welcome .checkbox,\n"
                + "body.icty.login .checkbox{display:flex !important;align-items:center !important;justify-content:center !important;gap:6px !important;padding:0 !important;margin:0 !important;min-height:22px !important;color:var(--ic-welcome-sub,#756B60) !important;}\n"
                + "body.icty .icty-welcome .checkbox input[type=\"checkbox\"],\n"
                + "body.icty.login .checkbox input[type=\"checkbox\"]{position:static !important;display:inline-block !important;-webkit-appearance:checkbox !important;appearance:auto !important;width:16px !important;height:16px !important;min-height:0 !important;max-height:none !important;line-height:normal !important;margin:0 !important;padding:0 !important;accent-color:var(--ic-brand-accent,#415F91) !important;vertical-align:middle !important;box-shadow:none !important;border:0 !important;background:transparent !important;flex:0 0 auto !important;}\n"
                + "body.icty .icty-welcome .checkbox label,\n"
                + "body.icty.login .checkbox label{margin:0 !important;padding:0 !important;font-size:13px !important;font-weight:400 !important;line-height:1.4 !important;color:var(--ic-welcome-sub,#756B60) !important;display:inline-flex !important;align-items:center !important;gap:6px !important;}\n"
                + "body.icty.login{min-height:100vh !important;}\n"
                + "body.icty.login>.container{width:100% !important;max-width:460px !important;margin:0 auto !important;padding:36px 22px calc(28px + env(safe-area-inset-bottom)) 22px !important;box-sizing:border-box !important;display:flex !important;flex-direction:column !important;align-items:center !important;justify-content:center !important;min-height:100vh !important;}\n"
                + "body.icty.login .icty-ani,body.icty.login .alt-links{display:none !important;}\n"
                + "body.icty .icty-welcome .alert,body.icty.login .alert{margin:0 0 14px 0 !important;padding:10px 12px !important;border-radius:var(--ic-welcome-ctrl,14px) !important;background:var(--ic-welcome-soft,#D6E3FF) !important;color:var(--ic-welcome-on-soft,#001B3E) !important;border:1px solid var(--ic-brand-accent,#415F91) !important;font-size:13px !important;line-height:1.5 !important;text-align:left !important;}\n"
                ;
    }

    /** v0.51：把站点登录页/欢迎页改写成干净友好的登录界面；重复注入幂等，不改动登录表单字段与提交地址。 */
    static String buildLoginSkinJs() {
        return ""
                + "(function(){\n"
                + "  try{\n"
                + "    var w=document.querySelector('.icty-welcome');\n"
                + "    var lp=document.body&&document.body.classList.contains('login');\n"
                + "    var root=document.documentElement;\n"
                + "    if(!w&&!lp){if(root)root.classList.remove('icity-login-skin');return;}\n"
                + "    if(root)root.classList.add('icity-login-skin');\n"
                + "    var li=document.querySelector('input[name=\"icty_user[login]\"]'); if(li){li.setAttribute('placeholder','用户名或邮箱');li.removeAttribute('autofocus');}\n"
                + "    var pw=document.querySelector('input[name=\"icty_user[password]\"]'); if(pw){pw.setAttribute('placeholder','密码');pw.removeAttribute('autofocus');}\n"
                + "    var sb=document.querySelector('input[type=\"submit\"][name=\"commit\"]'); if(sb)sb.setAttribute('value','登录');\n"
                + "    var cb=document.getElementById('icty_user_remember_me');\n"
                + "    if(cb&&cb.closest){var lab=cb.closest('label');if(lab){for(var ci=0;ci<lab.childNodes.length;ci++){var cn=lab.childNodes[ci];if(cn.nodeType===3&&cn.nodeValue&&cn.nodeValue.replace(/\\s/g,'')){cn.nodeValue='保持登录状态';break;}}}}\n"
                + "    var host=null,container=null,card=null;\n"
                + "    if(w){var cells=w.querySelectorAll('.head .head-cells>.cell');if(!cells||!cells.length)return;host=cells[cells.length-1];host.classList.add('icity-login-card');container=w.querySelector('.head>.container')||host.parentNode;card=w.querySelector('.head .head-cells')||host;}\n"
                + "    else{host=document.querySelector('.login-box');if(!host)return;container=host.parentNode;card=host;if(container&&container.classList)container.classList.add('icity-login-container');}\n"
                + "    if(container){\n"
                + "      if(!container.querySelector('.icity-login-hero')){\n"
                + "        var hero=document.createElement('div');hero.className='icity-login-hero';\n"
                + "        hero.innerHTML='<div class=\"icity-login-brand\"><span class=\"icity-login-dot\"></span><span class=\"icity-login-word\">iCity</span><span class=\"icity-login-bar\"></span></div><h1 class=\"icity-login-title\">欢迎来到 iCity</h1><p class=\"icity-login-sub\">登录后，记录此刻，同步你的往期日记</p>';\n"
                + "        container.insertBefore(hero,card);\n"
                + "      }\n"
                + "      if(!container.querySelector('.icity-login-note')){\n"
                + "        var note=document.createElement('p');note.className='icity-login-note';\n"
                + "        note.innerHTML='还没有账号？请先在 icity.ly 注册<br>登录后会自动同步你的往期日记';\n"
                + "        container.appendChild(note);\n"
                + "      }\n"
                + "    }\n"
                + "    try{var ae=document.activeElement;if(ae&&ae.tagName==='INPUT')ae.blur();}catch(eb){}\n"
                + "    try{window.scrollTo(0,0);}catch(es){}\n"
                + "    setTimeout(function(){try{var a=document.activeElement;if(a&&a.tagName==='INPUT')a.blur();window.scrollTo(0,0);}catch(e2){}},80);\n"
                + "  }catch(e){}\n"
                + "})();\n"
                ;
    }
}
