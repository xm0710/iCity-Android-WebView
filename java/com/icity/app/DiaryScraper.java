package com.icity.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 抓取 icity.ly 个人日记时间线：注入 WebView 的抓取脚本 + 结果解析。
 * 纯 Java（只用 org.json），可在 JVM 测试里直接验证解析与去重逻辑。
 *
 * 站点结构（2026 年新版）：ul.posts-list > li.epd
 *   - 正文：div.comment（注意页面里另有 a.comment 的「回复」元信息，不能混用 .comment）
 *   - 作者：a.user（href="/u/<账号>"）
 *   - 时间：time / a.timeago（datetime / title 属性）
 *   - 原帖：a.timeago[href] / a[href^="/a/"]
 *   - 媒体：.photos 图片、video/iframe 视频
 *   - 翻页：ul.ic-pagination 的「载入更多」链接（站内 AJAX，需带 IC-Load-More: true 头，
 *     并把 data-online-bottom-time / data-load-more-page 追加到 href 上）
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
     * 页面内通用的抓取辅助函数（ES5 写法，兼容旧 WebView）：
     * 文本清洗 / 递归取文本（保留 br 换行）/ 绝对链接 / 登录态判断 / 单条 li 解析 / 列表解析 / 翻页链接。
     */
    private static final String JS_HELPERS =
            "function icClean(t){"
                    + "t=(t||'').replace(/\\u00a0/g,' ').replace(/\\r/g,'');"
                    + "var ls=t.split('\\n');"
                    + "for(var i=0;i<ls.length;i++){ls[i]=ls[i].replace(/[ \\t]+/g,' ').replace(/^ +| +$/g,'');}"
                    + "return ls.join('\\n').replace(/\\n{3,}/g,'\\n\\n').replace(/^\\n+|\\n+$/g,'');"
                    + "}"
                    + "function icText(el){"
                    + "if(!el)return '';"
                    + "var out='';"
                    + "var kids=el.childNodes;"
                    + "for(var i=0;i<kids.length;i++){"
                    + "var n=kids[i];"
                    + "if(n.nodeType===3){out+=n.nodeValue;}"
                    + "else if(n.nodeType===1){"
                    + "var tag=(n.tagName||'').toLowerCase();"
                    + "if(tag==='br'){out+='\\n';}"
                    + "else if(tag==='script'||tag==='style'){}"
                    + "else{out+=icText(n);if(tag==='div'||tag==='p'){out+='\\n';}}"
                    + "}"
                    + "}"
                    + "return out;"
                    + "}"
                    + "function icAbs(href){"
                    + "if(!href)return '';"
                    + "href=String(href).replace(/^\\s+|\\s+$/g,'');"
                    + "if(!href||href==='#'||href.indexOf('javascript:')===0)return '';"
                    + "try{return new URL(href,location.href).href;}catch(e){return href.charAt(0)==='/'?location.origin+href:href;}"
                    + "}"
                    + "function icFmtTime(dt){"
                    + "try{var d=new Date(dt);if(isNaN(d.getTime()))return '';"
                    + "function p(n){return (n<10?'0':'')+n;}"
                    + "return d.getFullYear()+'-'+p(d.getMonth()+1)+'-'+p(d.getDate())+' '+p(d.getHours())+':'+p(d.getMinutes());"
                    + "}catch(e){return '';}"
                    + "}"
                    + "function icIsWelcome(doc){"
                    + "doc=doc||document;"
                    + "return !!(doc.querySelector('.icty-welcome')||doc.querySelector('form[action=\"/users/sign_in\"]')||doc.querySelector('form[action$=\"/users/sign_in\"]'));"
                    + "}"
                    + "function icParseLi(li){"
                    + "if(!li)return null;"
                    + "var cls=' '+(li.className||'')+' ';"
                    + "if(cls.indexOf('day-cut')>=0)return null;"
                    + "var cbox=li.querySelector('div.comment');"
                    + "var content='';"
                    + "if(cbox){content=icClean(icText(cbox));}"
                    + "if(!content){"
                    + "var line=li.querySelector('.line');"
                    + "if(line){"
                    + "var clone=line.cloneNode(true);"
                    + "var kill=clone.querySelectorAll('.avatar,.user,.meta,.meta-top,.meta-bottom,.expand,.folders,.location,.photos,time,.timeago,.dropdown-more,.dropdown-menu,script,style,button,a.comment,img,iframe,video');"
                    + "for(var k=0;k<kill.length;k++){if(kill[k].parentNode){kill[k].parentNode.removeChild(kill[k]);}}"
                    + "content=icClean(icText(clone));"
                    + "}"
                    + "}"
                    + "var ua=li.querySelector('a.user')||li.querySelector('.line a[href*=\"/u/\"]')||li.querySelector('a[href*=\"/u/\"]');"
                    + "var acc=ua?icClean(icText(ua)).replace(/\\n+/g,' '):'';"
                    + "var handle='';"
                    + "if(ua){"
                    + "var uh=ua.getAttribute('href')||'';"
                    + "var um=uh.match(/\\/(?:u|users)\\/([^\\/?#]+)/);"
                    + "if(um){try{handle='@'+decodeURIComponent(um[1]);}catch(e2){handle='@'+um[1];}}"
                    + "}"
                    + "var la=li.querySelector('a.timeago[href]')||li.querySelector('a[href^=\"/a/\"]')||li.querySelector('a[href*=\"/a/\"]');"
                    + "var link=la?icAbs(la.getAttribute('href')):'';"
                    + "var id=li.getAttribute('data-id')||li.getAttribute('data-post-id')||li.getAttribute('data-activity-id')||'';"
                    + "if(!id&&link){var mm=link.match(/\\/a\\/([^\\/?#]+)/);if(mm){try{id=decodeURIComponent(mm[1]);}catch(e3){id=mm[1];}}}"
                    + "var time='';"
                    + "var tes=li.querySelectorAll('time.timeago,a.timeago,time,.timeago');"
                    + "var te=null;"
                    + "for(var q=0;q<tes.length;q++){"
                    + "var cand=tes[q];"
                    + "if(cand.closest&&cand.closest('.comment,.comments,.replies,.reply,a.comment,.avatar,.user')){continue;}"
                    + "te=cand;break;"
                    + "}"
                    + "if(!te){te=li.querySelector('time.timeago')||li.querySelector('time')||li.querySelector('a.timeago')||li.querySelector('.timeago');}"
                    + "if(te){"
                    + "var ttitle=(te.getAttribute('title')||'').replace(/^\\s+|\\s+$/g,'');"
                    + "var tdt=te.getAttribute('datetime')||'';"
                    + "var trel=/前$|刚刚|分钟前|小时前|天前|昨天|今天|周前|月前|年前/.test(ttitle);"
                    + "if(ttitle&&!trel){time=ttitle;}"
                    + "else if(tdt){time=icFmtTime(tdt);}"
                    + "else{time=icClean(icText(te)).replace(/\\n+/g,' ');}"
                    + "}"
                    + "if(time.length>32){time=time.slice(0,32);}"
                    + "var ts=0;"
                    + "if(te){"
                    + "var traw=tdt||'';"
                    + "if(!traw&&ttitle&&!trel){traw=ttitle;}"
                    + "if(!traw){traw=icClean(icText(te)).replace(/\\n+/g,' ');}"
                    + "if(traw){"
                    + "if(/^\\d{10}$/.test(traw)){ts=parseInt(traw,10)*1000;}"
                    + "else{try{var tdate=new Date(traw);if(!isNaN(tdate.getTime())){ts=tdate.getTime();}}catch(e4){}}"
                    + "}"
                    + "}"
                    + "var isVideo=!!(li.querySelector('video,iframe[src*=\"video\"],iframe[src*=\"youku\"],iframe[src*=\"bilibili\"],iframe[src*=\"qq.com\"],a[href*=\".mp4\"],[class*=\"video-player\"],.video'));"
                    + "var isImage=false;"
                    + "if(!isVideo){"
                    + "var imgs=li.querySelectorAll('.photos img,.line img,img');"
                    + "for(var j=0;j<imgs.length;j++){"
                    + "var im=imgs[j];"
                    + "if(im.closest&&(im.closest('.avatar')||im.closest('.meta')||im.closest('.meta-top')||im.closest('.meta-bottom')||im.closest('.user'))){continue;}"
                    + "var icls=((im.className||'')+' '+(im.parentNode&&im.parentNode.className||'')+' '+(im.parentNode&&im.parentNode.parentNode&&im.parentNode.parentNode.className||''));"
                    + "var src=im.getAttribute('data-original')||im.getAttribute('data-src')||im.getAttribute('src')||'';"
                    + "if(!src){continue;}"
                    + "if(/avatar|emoji|emoticon|icon|badge|sprite|face/i.test(icls)){continue;}"
                    + "if(/avatar|icon|emoji|emoticon|assets|sprt/i.test(src)){continue;}"
                    + "isImage=true;break;"
                    + "}"
                    + "}"
                    + "var item={id:String(id),account:acc,handle:handle,content:content,media:isVideo?'video':(isImage?'image':''),time:time,ts:ts,url:link};"
                    + "return (item.content||item.media)?item:null;"
                    + "}"
                    + "function icCollect(doc){"
                    + "doc=doc||document;"
                    + "var out=[];"
                    + "var nodes=doc.querySelectorAll('ul.posts-list > li');"
                    + "if(!nodes||!nodes.length){nodes=doc.querySelectorAll('ul.activities-list > li');}"
                    + "if(!nodes||!nodes.length){nodes=doc.querySelectorAll('li.epd,li.dmc');}"
                    + "for(var i=0;i<nodes.length;i++){var it=icParseLi(nodes[i]);if(it){out.push(it);}}"
                    + "return out;"
                    + "}"
                    + "function icNextLink(doc,pageNo){"
                    + "doc=doc||document;"
                    + "var cands=doc.querySelectorAll('ul.ic-pagination a[href],.ic-pagination a[href],a[data-role=\"load-more-trigger\"][href],a[rel=\"next\"][href]');"
                    + "var best=null,bestScore=0;"
                    + "for(var i=0;i<cands.length;i++){"
                    + "var a=cands[i];"
                    + "var li=a.parentNode;"
                    + "while(li&&li.tagName&&li.tagName.toLowerCase()!=='li'){li=li.parentNode;}"
                    + "if(li&&li.className&&/(^|\\s)(active|disabled)(\\s|$)/.test(li.className)){continue;}"
                    + "if(a.disabled){continue;}"
                    + "var href=(a.getAttribute('href')||'').replace(/^\\s+|\\s+$/g,'');"
                    + "if(!href||href==='#'||href.indexOf('javascript:')===0){continue;}"
                    + "var role=a.getAttribute('data-role')||'';"
                    + "var txt=(a.textContent||'').replace(/\\s+/g,'');"
                    + "var score=0;"
                    + "if(role==='load-more-trigger'){score+=5;}"
                    + "if(a.getAttribute('rel')==='next'){score+=4;}"
                    + "if(/更多|下一|下页|›|»|next/i.test(txt)){score+=3;}"
                    + "var pm=href.match(/[?&]page=(\\d+)/);"
                    + "if(pm){var pn=parseInt(pm[1],10);if(pn>pageNo){score+=3;}else{score-=6;}}"
                    + "if(/^\\d+$/.test(txt)){if(parseInt(txt,10)===pageNo+1){score+=4;}else if(parseInt(txt,10)<=pageNo){score-=4;}}"
                    + "if(a.hasAttribute('data-load-more-page')||a.hasAttribute('data-online-bottom-time')){score+=2;}"
                    + "if(score>bestScore){bestScore=score;best=a;}"
                    + "}"
                    + "if(!best){return null;}"
                    + "var url=icAbs(best.getAttribute('href'));"
                    + "var ob=best.getAttribute('data-online-bottom-time');"
                    + "if(ob&&url.indexOf('online_bottom_time=')<0){url+=(url.indexOf('?')>=0?'&':'?')+'online_bottom_time='+encodeURIComponent(ob);}"
                    + "var lp=best.getAttribute('data-load-more-page');"
                    + "if(lp&&url.indexOf('load_more_page=')<0){url+=(url.indexOf('?')>=0?'&':'?')+'load_more_page='+encodeURIComponent(lp);}"
                    + "return {url:url};"
                    + "}";

    /**
     * 单页抓取脚本（同步返回 JSON 字符串），保留用于单页/调试。
     */
    public static final String SCRAPE_JS =
            "(function(){"
                    + "try{"
                    + JS_HELPERS
                    + "if(icIsWelcome(document)){return JSON.stringify({needLogin:true,items:[]});}"
                    + "var items=icCollect(document);"
                    + "return JSON.stringify({needLogin:false,items:items});"
                    + "}catch(e){return JSON.stringify({error:String((e&&e.message)||e),items:[]});}"
                    + "})()";

    /**
     * 全量抓取脚本（v1.4）：
     * 在当前已登录页面内用 fetch 按站点自己的「载入更多」分页（带 IC-Load-More 请求头与游标参数）
     * 逐页取回全部往期日记；无分页链接时兜底尝试 posts?page=N 直到无新条目。
     * 结果写入 window.__icityDiaryResult（JSON 字符串），进度写入 window.__icityDiaryStatus。
     */
    public static final String SCRAPE_ALL_JS =
            "(function(){"
                    + "if(window.__icitySyncing){return;}"
                    + "window.__icitySyncing=true;"
                    + "window.__icityDiaryResult='';"
                    + "window.__icityDiaryStatus='正在读取往期日记（第 1 页）…';"
                    + "function finish(obj){window.__icityDiaryResult=JSON.stringify(obj);window.__icitySyncing=false;}"
                    + "try{"
                    + JS_HELPERS
                    + "if(icIsWelcome(document)){finish({needLogin:true,items:[]});return;}"
                    + "var seen={};var all=[];"
                    + "function addItems(items){"
                    + "var n=0;"
                    + "for(var i=0;i<items.length;i++){"
                    + "var it=items[i];"
                    + "var key=it.url?('u:'+it.url):(it.id?('i:'+it.id):('c:'+it.content.length+':'+it.content.slice(0,60)));"
                    + "if(seen[key]){continue;}"
                    + "seen[key]=1;all.push(it);n++;"
                    + "}"
                    + "return n;"
                    + "}"
                    + "addItems(icCollect(document));"
                    + "var currentDoc=document;"
                    + "var pageNo=1;"
                    + "var maxPages=200;"
                    + "var visited={};"
                    + "function step(){"
                    + "if(pageNo>=maxPages){finish({needLogin:false,items:all});return;}"
                    + "var nx=icNextLink(currentDoc,pageNo);"
                    + "if(!nx){"
                    + "var base=location.origin+location.pathname;"
                    + "nx={url:base+'?page='+(pageNo+1)};"
                    + "}"
                    + "if(visited[nx.url]){finish({needLogin:false,items:all});return;}"
                    + "visited[nx.url]=1;"
                    + "pageNo++;"
                    + "window.__icityDiaryStatus='正在同步第 '+pageNo+' 页…（已读取 '+all.length+' 篇）';"
                    + "fetch(nx.url,{credentials:'same-origin',headers:{'IC-Load-More':'true','X-Requested-With':'XMLHttpRequest','Accept':'text/html, */*; q=0.01'}})"
                    + ".then(function(resp){return resp.text();})"
                    + ".then(function(html){"
                    + "if(!html){finish({needLogin:false,items:all});return;}"
                    + "var doc=new DOMParser().parseFromString(html,'text/html');"
                    + "if(icIsWelcome(doc)){finish({needLogin:false,items:all});return;}"
                    + "var added=addItems(icCollect(doc));"
                    + "if(!added){finish({needLogin:false,items:all});return;}"
                    + "currentDoc=doc;"
                    + "window.__icityDiaryStatus='正在同步第 '+pageNo+' 页…（已读取 '+all.length+' 篇）';"
                    + "step();"
                    + "})"
                    + ".catch(function(err){finish({needLogin:false,items:all,warning:String((err&&err.message)||err)});});"
                    + "}"
                    + "step();"
                    + "}catch(e){finish({error:String((e&&e.message)||e),items:[]});}"
                    + "})()";

    /**
     * 首页「存到小部件」：从当前页抓一条日记（优先帖子列表首条/展开项，其次正文 div.comment），
     * 返回 {title(昵称), account(@账号), content, avatar}；找不到时返回 {error}。
     */
    public static final String CAPTURE_JS =
            "(function(){"
                    + "try{"
                    + JS_HELPERS
                    + "var node=document.querySelector('li.epd.expanded')||document.querySelector('ul.posts-list > li.epd')||document.querySelector('li.epd');"
                    + "var item=node?icParseLi(node):null;"
                    + "var title='',account='',content='',avatar='';"
                    + "if(item){"
                    + "title=item.account||'';"
                    + "account=item.handle||'';"
                    + "content=item.content||'';"
                    + "var pi=node.querySelector('.photos img,.line img,img');"
                    + "if(pi){var src=pi.getAttribute('data-original')||pi.getAttribute('data-src')||pi.getAttribute('src')||'';if(/^\\/\\//.test(src)){src='https:'+src;}avatar=src;}"
                    + "if(item.media){content=(content?content+' ':'')+'\\u3010IMG\\u3011';}"
                    + "}"
                    + "if(!content){"
                    + "var c=document.querySelector('div.comment');"
                    + "if(c){content=icClean(icText(c));}"
                    + "}"
                    + "if(!title){title=icClean(document.title||'').replace(/\\s*[-·|].*$/,'');}"
                    + "if(content.length>1000){content=content.slice(0,1000);}"
                    + "if(!content){return JSON.stringify({error:'empty'});}"
                    + "return JSON.stringify({title:title,account:account,content:content,avatar:avatar});"
                    + "}catch(e){return JSON.stringify({error:String((e&&e.message)||e)});}"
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
                    d.timeMs = it.optLong("ts", 0L);
                    if (d.timeMs > 0L && d.timeMs < 100000000000L) d.timeMs *= 1000L; // 兼容秒级时间戳
                    d.url = it.optString("url", "").trim();
                    if (d.isUsable()) r.items.add(d);
                }
            }
        } catch (Exception e) {
            r.error = "parse failed";
        }
        return r;
    }

    /** 剥掉 evaluateJavascript 对 JS 字符串返回值加的外层 JSON 引号与转义。 */
    public static String unquote(String jsValue) {
        if (jsValue == null) return "";
        String raw = jsValue.trim();
        if (raw.startsWith("\"")) {
            try {
                return new JSONObject("{\"v\":" + raw + "}").optString("v", "");
            } catch (Exception e) {
                return "";
            }
        }
        if ("null".equals(raw) || "undefined".equals(raw)) return "";
        return raw;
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
        String raw = unquote(jsValue);
        if (raw.isEmpty()) {
            Result r = new Result();
            r.error = "empty";
            return r;
        }
        return parse(raw);
    }
}
