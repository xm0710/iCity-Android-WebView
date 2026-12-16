package com.icity.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 抓取 icity.ly 个人日记时间线：注入隐藏 WebView 的抓取脚本 + 结果解析。
 * 纯 Java（只用 org.json），可在 JVM 测试里直接验证解析与去重逻辑。
 *
 * 站点结构：ul.posts-list > li（li.epd / .line / .comment / .meta），
 * 脚本对结构做了兜底选择器，登录失效（落到欢迎页）时返回 needLogin。
 */
public final class DiaryScraper {

    private DiaryScraper() {
    }

    /** 解析结果：needLogin / error / items。 */
    public static final class Result {
        public boolean needLogin;
        public String error = "";
        public final List<Diary> items = new ArrayList<Diary>();
    }

    /**
     * 页面内执行的抓取脚本：
     * - 账号名称：h4 / a[href*="/u/"] / .nickname 等；
     * - 正文：.comment 优先，否则克隆 li 去掉头像/元信息/展开层后取文本；
     * - 媒体：有 video/视频 iframe → video，否则有非头像/非表情的 img → image（不存头像）；
     * - 链接：a[data-expand-to] / a[href*="/a/"] 等；时间：time / .meta。
     */
    public static final String SCRAPE_JS =
            "(function(){"
            + "try{"
            + "var welcome=document.querySelector('.icty-welcome')||document.querySelector('form[action=\"/users/sign_in\"]');"
            + "if(welcome){return JSON.stringify({needLogin:true,items:[]});}"
            + "var nodes=[];"
            + "var sels=['ul.posts-list > li','ul.activities-list > li','.posts-list > li','li.epd','li.dmc'];"
            + "for(var s=0;s<sels.length;s++){"
            + "var f=document.querySelectorAll(sels[s]);"
            + "if(f&&f.length){nodes=f;break;}"
            + "}"
            + "function clean(t){return (t||'').split(String.fromCharCode(160)).join(' ').replace(/[ \\t]+/g,' ').replace(/\\n\\s*\\n\\s*\\n/g,'\\n\\n').trim();}"
            + "function txt(el){return el?clean(el.innerText||el.textContent||''):'';}"
            + "function firstText(root,list){"
            + "for(var i=0;i<list.length;i++){var el=root.querySelector(list[i]);var t=txt(el);if(t)return t;}"
            + "return '';"
            + "}"
            + "var items=[];"
            + "for(var i=0;i<nodes.length;i++){"
            + "var li=nodes[i];"
            + "var cls=' '+(li.className||'')+' ';"
            + "if(cls.indexOf('day-cut')>=0&&!li.querySelector('.comment')){continue;}"
            + "var comment=li.querySelector('.comment');"
            + "var content=comment?txt(comment):'';"
            + "if(!content){"
            + "var clone=li.cloneNode(true);"
            + "var kill=clone.querySelectorAll('.avatar,.meta,.meta-bottom,.expand,.folders,.location,.dropdown-menu,script,style,button');"
            + "for(var k=0;k<kill.length;k++){if(kill[k].parentNode){kill[k].parentNode.removeChild(kill[k]);}}"
            + "content=txt(clone);"
            + "}"
            + "if(!content){continue;}"
            + "var acc=firstText(li,['h4 a[href*=\"/u/\"]','a[href*=\"/u/\"]','.nickname','.user-name','.username','.name','h4']);"
            + "var handle='';"
            + "var ua=li.querySelector('a[href*=\"/u/\"],a[href*=\"/users/\"]');"
            + "if(ua){"
            + "var href=ua.getAttribute('href')||'';"
            + "var m=href.match(/\\/(?:u|users)\\/([^\\/?#]+)/);"
            + "if(m){try{handle='@'+decodeURIComponent(m[1]);}catch(e2){handle='@'+m[1];}}"
            + "}"
            + "var isVideo=!!li.querySelector('video,iframe[src*=\"video\"],iframe[src*=\"youku\"],iframe[src*=\"bilibili\"],iframe[src*=\"qq.com\"],a[href*=\".mp4\"],[class*=\"video-player\"],.video');"
            + "var isImage=false;"
            + "if(!isVideo){"
            + "var imgs=li.querySelectorAll('img');"
            + "for(var j=0;j<imgs.length;j++){"
            + "var im=imgs[j];"
            + "var parent=im.parentNode;"
            + "var pcl=(parent&&parent.className)||'';"
            + "var gpcl=(parent&&parent.parentNode&&parent.parentNode.className)||'';"
            + "var icls=((im.className||'')+' '+pcl+' '+gpcl);"
            + "var src=im.getAttribute('src')||im.getAttribute('data-src')||'';"
            + "if(/avatar|emoji|face|icon|badge|sprite|emoticon/i.test(icls)||/emoji|avatar|face/i.test(src)){continue;}"
            + "if(im.closest&&im.closest('.avatar')){continue;}"
            + "if(im.naturalWidth>=60||/comment|card|photo|image|pic|media|attach/i.test(icls)||/uploads|photo|image|pic/i.test(src)){isImage=true;break;}"
            + "}"
            + "}"
            + "var link='';"
            + "var cand=li.querySelector('a[data-expand-to],a[href*=\"/a/\"],a[href*=\"/posts/\"],.meta a[href]:not(.like):not(.comment)');"
            + "if(cand){link=cand.getAttribute('href')||'';}"
            + "if(link&&link.indexOf('http')!==0){link='https://icity.ly'+(link.charAt(0)==='/'?'':'/')+link;}"
            + "var time=firstText(li,['time','.time','.meta .date','.meta-bottom .time']);"
            + "if(!time){time=firstText(li,['.meta','.meta-bottom']);}"
            + "if(time.length>32){time=time.slice(0,32);}"
            + "var id=li.getAttribute('data-id')||li.getAttribute('data-post-id')||li.getAttribute('data-activity-id')||'';"
            + "if(!id&&link){var mm=link.match(/\\/(?:a|posts)\\/([^\\/?#]+)/);if(mm){try{id=decodeURIComponent(mm[1]);}catch(e3){id=mm[1];}}}"
            + "items.push({id:String(id),account:acc,handle:handle,content:content,media:isVideo?'video':(isImage?'image':''),time:time,url:link});"
            + "}"
            + "return JSON.stringify({needLogin:false,items:items});"
            + "}catch(e){return JSON.stringify({error:String((e&&e.message)||e),items:[]});}"
            + "})()";

    /** 解析注入脚本返回的 JSON 文本。 */
    public static Result parse(String json) {
        Result r = new Result();
        if (json == null || json.trim().isEmpty()) {
            r.error = "empty";
            return r;
        }
        try {
            JSONObject o = new JSONObject(json.trim());
            r.needLogin = o.optBoolean("needLogin", false);
            r.error = o.optString("error", "");
            JSONArray arr = o.optJSONArray("items");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject it = arr.optJSONObject(i);
                    if (it == null) continue;
                    Diary d = new Diary();
                    d.id = it.optString("id", "");
                    d.account = it.optString("account", "").trim();
                    d.handle = it.optString("handle", "").trim();
                    d.content = it.optString("content", "").trim();
                    String m = it.optString("media", "");
                    d.media = ("video".equals(m) || "image".equals(m)) ? m : "";
                    d.time = it.optString("time", "").trim();
                    d.url = it.optString("url", "").trim();
                    if (d.isUsable()) r.items.add(d);
                }
            }
        } catch (Exception e) {
            r.error = "parse failed";
        }
        return r;
    }

    /**
     * 处理 WebView.evaluateJavascript 的返回值：JS 返回的字符串在 Java 侧是带引号的 JSON 字符串，
     * 先剥掉外层 JSON 字符串编码，再解析内部 JSON。
     */
    public static Result decodeAndParse(String jsValue) {
        if (jsValue == null) {
            Result r = new Result();
            r.error = "empty";
            return r;
        }
        String raw = jsValue.trim();
        if (raw.startsWith("\"")) {
            try {
                raw = new JSONObject("{\"v\":" + raw + "}").optString("v", "");
            } catch (Exception e) {
                Result r = new Result();
                r.error = "bad js value";
                return r;
            }
        }
        return parse(raw);
    }
}
