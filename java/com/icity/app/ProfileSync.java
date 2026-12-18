package com.icity.app;

import org.json.JSONObject;

/**
 * 把应用内「个人信息编辑」改动的昵称 / 头像同步回 icity.ly 账号（仅个人账号、走站点自己的编辑表单）。
 *
 * 纯 Java 类（不依赖 Android，便于 JVM 单测）：
 * - 生成在 icity.ly 编辑页内执行的脚本：按稳定属性（name / id / placeholder / label 文案）找昵称输入框
 *   与头像文件输入框，用 FormData 提交站点原表单（带登录 Cookie、CSRF 隐藏域），不猜私有接口；
 * - 解析脚本写回 window.__icityProfileSync 的结果 JSON；
 * - 识别登录页 URL（未登录时站点会重定向到 /users/sign_in 或 /welcome）；
 * - 同步成功后打「账号资料已更新」标记，MainActivity 回到前台时刷新首页 WebView 显示新头像/昵称。
 */
public final class ProfileSync {

    private ProfileSync() {
    }

    /** 当前版本的「编辑个人资料」页（应用内「网页版编辑」同一地址）。 */
    public static final String USERS_EDIT_URL = "https://icity.ly/users/edit";
    /** 资料设置页（老版站点昵称/签名表单所在路径，作为补充页尝试）。 */
    public static final String SETTINGS_PROFILE_URL = "https://icity.ly/settings/user/index";
    public static final String RESULT_VAR = "__icityProfileSync";
    public static final String BUSY_VAR = "__icityProfileSyncBusy";

    private static boolean accountDirty = false;

    /** 同步成功后标记：账号资料（头像/昵称）已在站点更新，首页 WebView 需要刷新。 */
    public static void markAccountDirty() {
        accountDirty = true;
    }

    /** 供 MainActivity.onResume 消费：只返回一次 true。 */
    public static boolean consumeAccountDirty() {
        boolean d = accountDirty;
        accountDirty = false;
        return d;
    }

    public static final class Result {
        public boolean needLogin;
        public boolean ok;
        public boolean changed;
        public boolean nickFound;
        public boolean avatarFound;
        public boolean nickTried;
        public boolean avatarTried;
        public boolean nickDone;
        public boolean avatarDone;
        public String nickField = "";
        public String avatarField = "";
        public String errors = "";
        public String raw = "";

        public boolean anyFound() {
            return nickFound || avatarFound;
        }
    }

    /** 简单的 JS 字符串字面量转义（含中文安全）。 */
    public static String jsQuote(String s) {
        if (s == null) s = "";
        StringBuilder b = new StringBuilder(s.length() + 16);
        b.append('\'');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\') b.append("\\\\");
            else if (c == '\'') b.append("\\'");
            else if (c == '\n') b.append("\\n");
            else if (c == '\r') b.append("\\r");
            else if (c == '\t') b.append("\\t");
            else if (c == '<') b.append("\\u003c");
            else if (c == '>') b.append("\\u003e");
            else if (c == '&') b.append("\\u0026");
            else if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        b.append('\'');
        return b.toString();
    }

    /**
     * 生成在 icity.ly 编辑页执行的同步脚本。
     *
     * @param nickname        要写入的昵称；空串表示不改昵称
     * @param avatarBase64    头像 JPEG 的 Base64；空串表示不改头像
     */
    public static String buildApplyScript(String nickname, String avatarBase64) {
        String nick = nickname == null ? "" : nickname.trim();
        String b64 = avatarBase64 == null ? "" : avatarBase64.trim();
        StringBuilder js = new StringBuilder(4096);
        js.append("(function(){");
        js.append("if(window.").append(BUSY_VAR).append("){return;}");
        js.append("window.").append(BUSY_VAR).append("=true;");
        js.append("window.").append(RESULT_VAR).append("='';");
        js.append("function done(o){try{window.").append(RESULT_VAR)
                .append("=JSON.stringify(o);}catch(e){}window.").append(BUSY_VAR).append("=false;}");
        js.append("try{");
        js.append("var wantNick=").append(jsQuote(nick)).append(";");
        js.append("var b64=").append(jsQuote(b64)).append(";");
        js.append("var href=String(location.href||'');");
        // 登录/注册/欢迎页判断
        js.append("if(/\\/users\\/sign_in|\\/users\\/sign_up|\\/welcome/i.test(href)"
                + "||document.querySelector('form[action=\"/users/sign_in\"],form[action$=\"/users/sign_in\"],form.new_icty_user input[type=password]')){"
                + "done({needLogin:true,ok:false,changed:false});return;}");
        // 读取控件稳定属性（name/id/placeholder/aria-label/label 文案），不依赖坐标/哈希 class
        js.append("function attr(el,n){return (el&&el.getAttribute)?String(el.getAttribute(n)||''):'';}");
        js.append("function keyOf(el){");
        js.append("var s=attr(el,'name')+' '+attr(el,'id')+' '+attr(el,'placeholder')+' '+attr(el,'aria-label')+' '+attr(el,'autocomplete')+' ';");
        js.append("try{if(el.labels&&el.labels.length){s+=(el.labels[0].innerText||el.labels[0].textContent||'');}else if(el.parentNode){s+=(el.parentNode.innerText||el.parentNode.textContent||'').slice(0,120);}}catch(e){}");
        js.append("return s.toLowerCase();}");
        js.append("var inputs=document.querySelectorAll('input[type=text],input[type=email],input[type=tel],input:not([type]),textarea');");
        js.append("var nickEl=null,i,el,k;");
        js.append("for(i=0;i<inputs.length;i++){el=inputs[i];if(el.disabled||el.readOnly)continue;k=keyOf(el);");
        js.append("if(/nick|昵称|display.?name|pen.?name/.test(k)&&!/user.?name|login|email|password|search|搜索/.test(k)){nickEl=el;break;}}");
        js.append("if(!nickEl){for(i=0;i<inputs.length;i++){el=inputs[i];if(el.disabled||el.readOnly)continue;k=keyOf(el);");
        js.append("if(/name/.test(k)&&!/user.?name|login|email|password|first|last|real|search|搜索|title/.test(k)){nickEl=el;break;}}}");
        js.append("var files=document.querySelectorAll('input[type=file]');");
        js.append("var avatarEl=null;");
        js.append("for(i=0;i<files.length;i++){el=files[i];if(el.disabled)continue;k=keyOf(el);");
        js.append("if(/avatar|头像|photo|portrait|icon|face|image/.test(k)){avatarEl=el;break;}}");
        js.append("if(!avatarEl&&files.length){avatarEl=files[0];}");
        js.append("var out={needLogin:false,ok:true,changed:false,errors:[],"
                + "nickFound:!!nickEl,avatarFound:!!avatarEl,nickTried:false,avatarTried:false,"
                + "nickDone:false,avatarDone:false,"
                + "nickField:nickEl?String(nickEl.name||nickEl.id||''):'',"
                + "avatarField:avatarEl?String(avatarEl.name||avatarEl.id||''):''};");
        js.append("function toBlob(src){var bin=atob(src),n=bin.length,arr=new Uint8Array(n);"
                + "for(var j=0;j<n;j++){arr[j]=bin.charCodeAt(j);}return new Blob([arr],{type:'image/jpeg'});}");
        js.append("var blob=b64?toBlob(b64):null;");
        js.append("function submit(form,setNick,setAvatar){");
        js.append("var fd=new FormData(form);");
        js.append("if(setNick&&nickEl&&nickEl.name){fd.set(nickEl.name,wantNick);}");
        js.append("if(setAvatar&&avatarEl&&avatarEl.name&&blob){fd.set(avatarEl.name,blob,'avatar.jpg');}");
        js.append("var act=attr(form,'action')||href;");
        js.append("var mth=(attr(form,'method')||'get').toLowerCase();");
        js.append("if(mth==='post'&&!fd.get('_method')&&/\\/users(\\/|$|\\?)/.test(act)){fd.set('_method','patch');}");
        js.append("return fetch(act,{method:'POST',body:fd,credentials:'same-origin',"
                + "headers:{'X-Requested-With':'XMLHttpRequest','Accept':'text/html,application/json;q=0.9,*/*;q=0.8'}})"
                + ".then(function(resp){return resp.text().then(function(t){");
        js.append("var login=/users\\/sign_in|继续操作前请注册或者登录|请先登录/.test(t||'');");
        js.append("var bad=!!(t&&/<(div|p)[^>]*class=\"[^\"]*(alert-danger|error_notification|has-error)[^\"]*\"/i.test(t));");
        js.append("return {status:resp.status,ok:resp.ok&&!login&&!bad,login:login,finalUrl:String(resp.url||'')};");
        js.append("});},function(e){return {status:0,ok:false,login:false,err:String((e&&e.message)||e)};});}");
        js.append("var chain=Promise.resolve();");
        js.append("function run(fn,isNick,isAvatar){chain=chain.then(fn).then(function(r){");
        js.append("if(r){if(r.login){out.needLogin=true;}if(r.ok){out.changed=true;if(isNick){out.nickDone=true;}if(isAvatar){out.avatarDone=true;}}"
                + "else{out.ok=false;out.errors.push(r.err||('http_'+r.status));}}");
        js.append("});}");
        js.append("var nickForm=nickEl?nickEl.form:null;");
        js.append("var avatarForm=avatarEl?avatarEl.form:null;");
        js.append("var needNick=!!(wantNick&&nickEl&&nickForm);");
        js.append("var needAvatar=!!(blob&&avatarEl&&avatarForm);");
        js.append("out.nickTried=needNick;out.avatarTried=needAvatar;");
        js.append("if(needNick&&needAvatar&&avatarForm===nickForm){run(function(){return submit(nickForm,true,true);},true,true);}");
        js.append("else if(needNick){run(function(){return submit(nickForm,true,false);},true,false);"
                + "if(needAvatar){run(function(){return submit(avatarForm,false,true);},false,true);}}");
        js.append("else if(needAvatar){run(function(){return submit(avatarForm,false,true);},false,true);}");
        js.append("else{out.ok=false;out.errors.push('no_form_fields');}");
        js.append("chain.then(function(){");
        js.append("if(wantNick&&!nickEl){out.ok=false;out.errors.push('nickname_not_found');}");
        js.append("if(b64&&!avatarEl){out.ok=false;out.errors.push('avatar_not_found');}");
        js.append("out.errors=out.errors.join(',');done(out);");
        js.append("});");
        js.append("}catch(e){done({needLogin:false,ok:false,changed:false,errors:String((e&&e.message)||e)});}");
        js.append("})();");
        return js.toString();
    }

    /** 剥掉 evaluateJavascript 对字符串返回值加的外层 JSON 引号。 */
    public static String unquote(String jsValue) {
        if (jsValue == null) return "";
        String raw = jsValue.trim();
        if ("null".equals(raw) || "undefined".equals(raw)) return "";
        if (raw.startsWith("\"")) {
            try {
                return new JSONObject("{\"v\":" + raw + "}").optString("v", "");
            } catch (Exception e) {
                return "";
            }
        }
        return raw;
    }

    /** 解析脚本写入 window.__icityProfileSync 的结果。 */
    public static Result parseResult(String json) {
        Result r = new Result();
        if (json == null) return r;
        String raw = json.trim();
        if (raw.isEmpty()) return r;
        if (raw.startsWith("\"")) raw = unquote(raw);
        r.raw = raw;
        if (raw.isEmpty()) return r;
        try {
            JSONObject o = new JSONObject(raw);
            r.needLogin = o.optBoolean("needLogin", false);
            r.ok = o.optBoolean("ok", false);
            r.changed = o.optBoolean("changed", false);
            r.nickFound = o.optBoolean("nickFound", false);
            r.avatarFound = o.optBoolean("avatarFound", false);
            r.nickTried = o.optBoolean("nickTried", false);
            r.avatarTried = o.optBoolean("avatarTried", false);
            r.nickDone = o.optBoolean("nickDone", false);
            r.avatarDone = o.optBoolean("avatarDone", false);
            r.nickField = o.optString("nickField", "");
            r.avatarField = o.optString("avatarField", "");
            r.errors = o.optString("errors", "");
        } catch (Exception ignored) {
        }
        return r;
    }

    /** 未登录时站点重定向目标。 */
    public static boolean isLoginUrl(String url) {
        if (url == null) return true;
        String u = url.toLowerCase();
        return u.contains("/users/sign_in") || u.contains("/users/sign_up")
                || u.contains("/welcome") || u.contains("/login");
    }

    /** 是否是 icity.ly 页面（防止同步 WebView 被带到无关站点）。 */
    public static boolean isCityUrl(String url) {
        return url != null && (url.startsWith("https://icity.ly/") || url.startsWith("http://icity.ly/"));
    }
}
