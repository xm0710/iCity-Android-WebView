package com.icity.app;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 登录态（v1.13）：在首页 WebView 加载完 icity.ly 页面后注入探测脚本，
 * 根据页面结构判断是否已登录（出现登录表单 / 落地页 = 未登录；出现信息流或退出入口 = 已登录），
 * 结果写入 SharedPreferences，供个人资料编辑入口判断是否允许进入。
 * 默认未登录（首次安装、退出登录后都回到未登录），未登录时不允许编辑个人资料。
 */
public final class LoginState {
    private static final String KEY_LOGGED_IN = "icity_logged_in";

    private LoginState() {
    }

    /**
     * 登录态探测脚本（返回 '1' 已登录 / '0' 未登录 / '-1' 无法判断）。
     * 未登录的 icity.ly 首页是登录落地页（含 /users/sign_in 表单与「开始使用网页版」「登入用的密码」文案）；
     * 已登录首页是信息流（ul.posts-list / div.comment / 发帖表单），顶栏/菜单里有退出入口。
     */
    public static final String PROBE_JS =
            "(function(){try{"
                    + "var d=document;"
                    + "if(d.querySelector('form[action*=\"/users/sign_in\"]')"
                    + "||d.querySelector('input[name=\"icty_user[login]\"],input[name=\"icty_user[password]\"]'))return '0';"
                    + "var t=(d.body&&d.body.innerText)||'';"
                    + "if(/开始使用网页版|登入用的密码/.test(t))return '0';"
                    + "if(location.pathname==='/users/sign_in'||location.pathname==='/welcome')return '0';"
                    + "if(d.querySelector('a[href*=\"sign_out\"],a[href*=\"/logout\"],a[href*=\"/users/sign_out\"]'))return '1';"
                    + "if(d.querySelector('ul.posts-list > li,ul.activities-list > li,.comment,form[action*=\"/posts\"]'))return '1';"
                    + "return '-1';"
                    + "}catch(e){return '-1';}})()";

    /**
     * v0.49.11：读取当前网页真实登录账号（不依赖任何写死的默认账号）。
     * 返回 JSON 字符串：{loggedIn, handle, avatar}；未登录时 handle 为空。
     */
    public static final String PROFILE_PROBE_JS =
            "(function(){try{var d=document;"
                    + "var p=(location&&location.pathname)||'';"
                    + "if(d.querySelector('form[action*=\"/users/sign_in\"]')"
                    + "||d.querySelector('input[name=\"icty_user[login]\"],input[name=\"icty_user[password]\"]')"
                    + "||p.indexOf('/users/sign_in')===0||p==='/welcome')"
                    + "return JSON.stringify({loggedIn:false,state:'out',handle:'',avatar:''});"
                    + "var h='',av='',i;"
                    + "var links=d.querySelectorAll('.navbar a[href^=\"/u/\"],.post-composer a.avatar[href^=\"/u/\"]');"
                    + "for(i=0;i<links.length;i++){var href=links[i].getAttribute('href')||'';"
                    + "var hh=href.indexOf('/u/')===0?href.substring(3):'';"
                    + "if(hh!==''){h=hh.split('/')[0].split('?')[0].split('#')[0];try{h=decodeURIComponent(h);}catch(e1){}break;}}"
                    + "var im=d.querySelector('.navbar img.avatar,.post-composer a.avatar img');"
                    + "if(im&&im.src)av=String(im.src);"
                    + "var so=d.querySelector('a[href*=\"sign_out\"],a[href*=\"/logout\"],a[href*=\"/users/sign_out\"]');"
                    + "var feed=d.querySelector('ul.posts-list>li,ul.activities-list>li,.comment,form[action*=\"/posts\"]');"
                    + "if(!h&&!so&&!feed)return JSON.stringify({loggedIn:false,state:'unknown',handle:'',avatar:''});"
                    + "return JSON.stringify({loggedIn:!!(h||so),state:(h||so)?'in':'unknown',handle:h,avatar:av});"
                    + "}catch(e){return JSON.stringify({loggedIn:false,state:'unknown',handle:'',avatar:''});}})()";

    public static boolean isLoggedIn(Context c) {
        if (c == null) return false;
        SharedPreferences sp = c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        // v0.49.13：账号缓存仍在时视为已登录，避免首页探测瞬时抖动把日记页打成「未登录」
        return sp.getBoolean(KEY_LOGGED_IN, false)
                || !sp.getString(WidgetProvider.KEY_ACCOUNT, "").trim().isEmpty();
    }

    public static void setLoggedIn(Context c, boolean loggedIn) {
        if (c == null) return;
        SharedPreferences sp = c.getSharedPreferences(WidgetProvider.PREFS, Context.MODE_PRIVATE);
        sp.edit().putBoolean(KEY_LOGGED_IN, loggedIn).apply();
    }

    /**
     * 处理 evaluateJavascript 的返回值：'1' 已登录 / '0' 未登录 / 其他（'-1'、空）保持原状态。
     */
    public static void onProbeResult(Context c, String jsValue) {
        String v = DiaryScraper.unquote(jsValue);
        if ("1".equals(v)) setLoggedIn(c, true);
        else if ("0".equals(v)) setLoggedIn(c, false);
    }
}
