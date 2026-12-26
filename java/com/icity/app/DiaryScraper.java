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
        public String warning = "";
        public final List<Diary> items = new ArrayList<Diary>();
    }

    /**
     * 页面内通用的抓取辅助函数（ES5 写法，兼容旧 WebView）：
     * 文本清洗 / 递归取文本（保留 br 换行）/ 绝对链接 / 登录态判断 / 单条 li 解析 / 列表解析 / 翻页链接。
     */
    private static final String JS_HELPERS =
                    "function icClean(t){\n"
                    + "  t=(t||'').replace(/\\u00a0/g,' ').replace(/\\r/g,'');\n"
                    + "  var ls=t.split('\\n');\n"
                    + "  for(var i=0;i<ls.length;i++){ls[i]=ls[i].replace(/[ \\t]+/g,' ').replace(/^ +| +$/g,'');}\n"
                    + "  return ls.join('\\n').replace(/\\n{3,}/g,'\\n\\n').replace(/^\\n+|\\n+$/g,'');\n"
                    + "}\n"
                    + "function icText(el){\n"
                    + "  if(!el)return '';\n"
                    + "  var out='';\n"
                    + "  var kids=el.childNodes;\n"
                    + "  for(var i=0;i<kids.length;i++){\n"
                    + "    var n=kids[i];\n"
                    + "    if(n.nodeType===3){out+=n.nodeValue;}\n"
                    + "    else if(n.nodeType===1){\n"
                    + "      var tag=(n.tagName||'').toLowerCase();\n"
                    + "      if(tag==='br'){out+='\\n';}\n"
                    + "      else if(tag==='script'||tag==='style'){}\n"
                    + "      else{out+=icText(n);if(tag==='div'||tag==='p'){out+='\\n';}}\n"
                    + "    }\n"
                    + "  }\n"
                    + "  return out;\n"
                    + "}\n"
                    + "function icAbs(href){\n"
                    + "  if(!href)return '';\n"
                    + "  href=String(href).replace(/^\\s+|\\s+$/g,'');\n"
                    + "  if(!href||href==='#'||href.indexOf('javascript:')===0)return '';\n"
                    + "  try{return new URL(href,location.href).href;}catch(e){return href.charAt(0)==='/'?location.origin+href:href;}\n"
                    + "}\n"
                    + "function icPad2(n){return (n<10?'0':'')+n;}\n"
                    + "function icFmtMs(ms){\n"
                    + "  var d=new Date(ms);\n"
                    + "  return d.getFullYear()+'-'+icPad2(d.getMonth()+1)+'-'+icPad2(d.getDate())+' '+icPad2(d.getHours())+':'+icPad2(d.getMinutes());\n"
                    + "}\n"
                    + "function icFmtTime(dt){\n"
                    + "  try{var d=new Date(dt);if(isNaN(d.getTime()))return '';return icFmtMs(d.getTime());}catch(e){return '';}\n"
                    + "}\n"
                    + "function icDayStart(ms){var d=new Date(ms);d.setHours(0,0,0,0);return d.getTime();}\n"
                    + "function icValidYmd(y,m,d){\n"
                    + "  if(m<1||m>12||d<1)return false;\n"
                    + "  return d<=new Date(y,m,0).getDate();\n"
                    + "}\n"
                    + "function icParseAbsTime(s){\n"
                    + "  if(s===null||s===undefined)return 0;\n"
                    + "  s=String(s).replace(/^\\s+|\\s+$/g,'');\n"
                    + "  if(!s)return 0;\n"
                    + "  if(/^\\d{10}$/.test(s))return parseInt(s,10)*1000;\n"
                    + "  if(/^\\d{13}$/.test(s))return parseInt(s,10);\n"
                    + "  var m=s.match(/^(\\d{4})[-\\/.](\\d{1,2})[-\\/.](\\d{1,2})(?:[T\\s]+(\\d{1,2}):(\\d{2})(?::(\\d{2})(?:\\.\\d+)?)?)?\\s*(Z|[+-]\\d{2}:?\\d{2}|UTC|GMT)?$/i);\n"
                    + "  if(m){\n"
                    + "    var y=parseInt(m[1],10),mo=parseInt(m[2],10),d=parseInt(m[3],10);\n"
                    + "    var hh=m[4]?parseInt(m[4],10):0,mi=m[5]?parseInt(m[5],10):0,ss=m[6]?parseInt(m[6],10):0;\n"
                    + "    if(!icValidYmd(y,mo,d)||hh>23||mi>59||ss>59)return 0;\n"
                    + "    if(m[7]){\n"
                    + "      var tz=m[7].toUpperCase();\n"
                    + "      if(tz==='UTC'||tz==='GMT')tz='Z';\n"
                    + "      if(tz!=='Z'){tz=tz.length===5?tz.slice(0,3)+':'+tz.slice(3):tz;}\n"
                    + "      var iso=m[1]+'-'+icPad2(mo)+'-'+icPad2(d)+'T'+icPad2(hh)+':'+icPad2(mi)+':'+icPad2(ss)+tz;\n"
                    + "      var t=Date.parse(iso);\n"
                    + "      if(!isNaN(t))return t;\n"
                    + "    }\n"
                    + "    return new Date(y,mo-1,d,hh,mi,ss).getTime();\n"
                    + "  }\n"
                    + "  m=s.match(/(\\d{4})\\s*年\\s*(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*日(?:\\s*(\\d{1,2})[:时点](\\d{1,2})(?::(\\d{1,2}))?)?/);\n"
                    + "  if(m){\n"
                    + "    var y2=parseInt(m[1],10),mo2=parseInt(m[2],10),d2=parseInt(m[3],10);\n"
                    + "    var hh2=m[4]?parseInt(m[4],10):0,mi2=m[5]?parseInt(m[5],10):0,ss2=m[6]?parseInt(m[6],10):0;\n"
                    + "    if(!icValidYmd(y2,mo2,d2)||hh2>23||mi2>59||ss2>59)return 0;\n"
                    + "    return new Date(y2,mo2-1,d2,hh2,mi2,ss2).getTime();\n"
                    + "  }\n"
                    + "  if(/[A-Za-z]{3}/.test(s)&&/\\d/.test(s)){\n"
                    + "    var pt=Date.parse(s);\n"
                    + "    if(!isNaN(pt))return pt;\n"
                    + "  }\n"
                    + "  return 0;\n"
                    + "}\n"
                    + "function icParseCnNoYear(s,now){\n"
                    + "  if(!s)return 0;\n"
                    + "  var m=String(s).match(/(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*日(?:\\s*(\\d{1,2})[:时点](\\d{1,2})(?::(\\d{1,2}))?)?/);\n"
                    + "  if(!m)return 0;\n"
                    + "  var y=new Date(now).getFullYear(),mo=parseInt(m[1],10),d=parseInt(m[2],10);\n"
                    + "  var hh=m[3]?parseInt(m[3],10):0,mi=m[4]?parseInt(m[4],10):0,ss=m[5]?parseInt(m[5],10):0;\n"
                    + "  if(!icValidYmd(y,mo,d)||hh>23||mi>59||ss>59)return 0;\n"
                    + "  var t=new Date(y,mo-1,d,hh,mi,ss).getTime();\n"
                    + "  if(t>now+86400000&&icValidYmd(y-1,mo,d))t=new Date(y-1,mo-1,d,hh,mi,ss).getTime();\n"
                    + "  return t;\n"
                    + "}\n"
                    + "function icParseDay(s,now){\n"
                    + "  if(!s)return 0;\n"
                    + "  s=String(s).replace(/[\\uE000-\\uF8FF]/g,'').replace(/\\s+/g,' ').replace(/^\\s+|\\s+$/g,'');\n"
                    + "  if(!s)return 0;\n"
                    + "  var nowD=new Date(now);\n"
                    + "  if(/今天|今日/.test(s))return icDayStart(now);\n"
                    + "  if(/昨天|昨日/.test(s))return icDayStart(now)-86400000;\n"
                    + "  if(/前天/.test(s))return icDayStart(now)-2*86400000;\n"
                    + "  var m=s.match(/(\\d{4})\\s*年\\s*(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*日/);\n"
                    + "  if(m){\n"
                    + "    var y=parseInt(m[1],10),mo=parseInt(m[2],10),d=parseInt(m[3],10);\n"
                    + "    return icValidYmd(y,mo,d)?new Date(y,mo-1,d).getTime():0;\n"
                    + "  }\n"
                    + "  m=s.match(/(\\d{4})[-\\/.](\\d{1,2})[-\\/.](\\d{1,2})/);\n"
                    + "  if(m){\n"
                    + "    var y2=parseInt(m[1],10),mo2=parseInt(m[2],10),d2=parseInt(m[3],10);\n"
                    + "    return icValidYmd(y2,mo2,d2)?new Date(y2,mo2-1,d2).getTime():0;\n"
                    + "  }\n"
                    + "  m=s.match(/(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*日/);\n"
                    + "  if(m){\n"
                    + "    var y3=nowD.getFullYear(),mo3=parseInt(m[1],10),d3=parseInt(m[2],10);\n"
                    + "    if(!icValidYmd(y3,mo3,d3))return 0;\n"
                    + "    var t3=new Date(y3,mo3-1,d3).getTime();\n"
                    + "    if(t3>now+86400000&&icValidYmd(y3-1,mo3,d3))t3=new Date(y3-1,mo3-1,d3).getTime();\n"
                    + "    return t3;\n"
                    + "  }\n"
                    + "  return 0;\n"
                    + "}\n"
                    + "function icParseRelTime(s,now){\n"
                    + "  if(!s)return 0;\n"
                    + "  s=String(s).replace(/\\s+/g,'');\n"
                    + "  if(/刚刚|刚才|justnow|lessthanaminute/i.test(s))return now;\n"
                    + "  var m=s.match(/(\\d+)秒前/);\n"
                    + "  if(m)return now-parseInt(m[1],10)*1000;\n"
                    + "  m=s.match(/(\\d+)分钟前/);\n"
                    + "  if(m)return now-parseInt(m[1],10)*60000;\n"
                    + "  m=s.match(/(\\d+)个?小时前/);\n"
                    + "  if(m){var d1=new Date(now);d1.setHours(d1.getHours()-parseInt(m[1],10));return d1.getTime();}\n"
                    + "  m=s.match(/(\\d+)天前/);\n"
                    + "  if(m){var d2=new Date(now);d2.setDate(d2.getDate()-parseInt(m[1],10));return d2.getTime();}\n"
                    + "  m=s.match(/(\\d+)(?:周|星期)前/);\n"
                    + "  if(m){var d3=new Date(now);d3.setDate(d3.getDate()-parseInt(m[1],10)*7);return d3.getTime();}\n"
                    + "  m=s.match(/(\\d+)个?月前/);\n"
                    + "  if(m){var d4=new Date(now);d4.setMonth(d4.getMonth()-parseInt(m[1],10));return d4.getTime();}\n"
                    + "  m=s.match(/(\\d+)年前/);\n"
                    + "  if(m){var d5=new Date(now);d5.setFullYear(d5.getFullYear()-parseInt(m[1],10));return d5.getTime();}\n"
                    + "  return 0;\n"
                    + "}\n"
                    + "function icParseClock(s){\n"
                    + "  if(!s)return null;\n"
                    + "  s=String(s).replace(/\\s+/g,'');\n"
                    + "  var m=s.match(/(?:^|[^\\d])(\\d{1,2})[:：](\\d{2})(?::(\\d{2}))?(?!\\d)/);\n"
                    + "  if(!m)return null;\n"
                    + "  var h=parseInt(m[1],10),mi=parseInt(m[2],10),ss=m[3]?parseInt(m[3],10):0;\n"
                    + "  if(h>23||mi>59||ss>59)return null;\n"
                    + "  return {h:h,m:mi,s:ss};\n"
                    + "}\n"
                    + "function icIsWelcome(doc){\n"
                    + "  doc=doc||document;\n"
                    + "  return !!(doc.querySelector('.icty-welcome')||doc.querySelector('form[action=\"/users/sign_in\"]')||doc.querySelector('form[action$=\"/users/sign_in\"]'));\n"
                    + "}\n"
                    + "function icResolveTime(li,st){\n"
                    + "  var now=st.now;\n"
                    + "  var excl='.comment,.comments,.replies,.reply,a.comment,.avatar,.user,.via,.location';\n"
                    + "  var tes=li.querySelectorAll('time,[datetime],[data-time],[data-timestamp],[data-created-at],[data-created],a.timeago,.timeago,[title]');\n"
                    + "  var abs=0,cands=[];\n"
                    + "  for(var i=0;i<tes.length;i++){\n"
                    + "    var el=tes[i];\n"
                    + "    try{if(el.closest&&el.closest(excl))continue;}catch(e0){}\n"
                    + "    var tag=(el.tagName||'').toLowerCase();\n"
                    + "    var cls=' '+(el.className||'')+' ';\n"
                    + "    var isTimeEl=(tag==='time'||cls.indexOf('timeago')>=0);\n"
                    + "    var attrs=['datetime','data-datetime','data-time','data-timestamp','data-created-at','data-created','title'];\n"
                    + "    for(var a=0;a<attrs.length;a++){\n"
                    + "      var v=el.getAttribute?el.getAttribute(attrs[a]):'';\n"
                    + "      if(!v)continue;\n"
                    + "      var t=icParseAbsTime(v);\n"
                    + "      if(!t)t=icParseCnNoYear(v,now);\n"
                    + "      if(t>0){abs=t;break;}\n"
                    + "    }\n"
                    + "    if(abs>0)break;\n"
                    + "    if(isTimeEl){\n"
                    + "      var ctv=el.getAttribute?el.getAttribute('title'):'';\n"
                    + "      var ctx=icClean(icText(el)).replace(/\\n+/g,' ');\n"
                    + "      cands.push({title:ctv||'',text:ctx||'',isTime:tag==='time'});\n"
                    + "    }\n"
                    + "  }\n"
                    + "  var rel=0,clk=null,rawTitle='',rawText='';\n"
                    + "  var ordered=[];\n"
                    + "  for(var ci=0;ci<cands.length;ci++){if(cands[ci].isTime){ordered.push(cands[ci]);break;}}\n"
                    + "  for(var cj=0;cj<cands.length;cj++){if(ordered.indexOf(cands[cj])<0)ordered.push(cands[cj]);}\n"
                    + "  if(ordered.length){\n"
                    + "    rawTitle=ordered[0].title||'';\n"
                    + "    rawText=ordered[0].text||'';\n"
                    + "  }\n"
                    + "  var probes=[];\n"
                    + "  for(var ck=0;ck<ordered.length;ck++){\n"
                    + "    if(ordered[ck].title)probes.push(ordered[ck].title);\n"
                    + "    if(ordered[ck].text)probes.push(ordered[ck].text);\n"
                    + "  }\n"
                    + "  for(var q=0;q<probes.length;q++){\n"
                    + "    var s=probes[q];\n"
                    + "    if(!s)continue;\n"
                    + "    if(!rel){var rv=icParseRelTime(s,now);if(rv>0)rel=rv;}\n"
                    + "    if(!clk){var cv=icParseClock(s);if(cv)clk=cv;}\n"
                    + "  }\n"
                    + "  var ts=abs;\n"
                    + "  if(ts<=0&&clk){\n"
                    + "    if(st.dayMs>0){\n"
                    + "      ts=st.dayMs+clk.h*3600000+clk.m*60000+clk.s*1000;\n"
                    + "    }else{\n"
                    + "      var base=st.lastTs>0?icDayStart(st.lastTs):icDayStart(now);\n"
                    + "      var c=base+clk.h*3600000+clk.m*60000+clk.s*1000;\n"
                    + "      if(st.lastTs>0){var g=0;while(c>st.lastTs&&g<32){c-=86400000;g++;}}\n"
                    + "      else if(c>now+300000){c-=86400000;}\n"
                    + "      ts=c;\n"
                    + "    }\n"
                    + "  }\n"
                    + "  if(ts<=0&&rel>0)ts=rel;\n"
                    + "  if(ts>0){\n"
                    + "    st.lastTs=ts;\n"
                    + "    return {ts:ts,time:icFmtMs(ts)};\n"
                    + "  }\n"
                    + "  return {ts:0,time:(rawTitle||rawText||'')};\n"
                    + "}\n"
                    + "function icParseLi(li,st){\n"
                    + "  if(!li)return null;\n"
                    + "  var cls=' '+(li.className||'')+' ';\n"
                    + "  if(cls.indexOf('day-cut')>=0)return null;\n"
                    + "  st=st||{dayMs:0,lastTs:0,now:(new Date()).getTime()};\n"
                    + "  var cbox=li.querySelector('div.comment');\n"
                    + "  var content='';\n"
                    + "  if(cbox){content=icClean(icText(cbox));}\n"
                    + "  if(!content){\n"
                    + "    var line=li.querySelector('.line');\n"
                    + "    if(line){\n"
                    + "      var clone=line.cloneNode(true);\n"
                    + "      var kill=clone.querySelectorAll('.avatar,.user,.meta,.meta-top,.meta-bottom,.expand,.folders,.location,.photos,time,.timeago,.dropdown-more,.dropdown-menu,script,style,button,a.comment,img,iframe,video');\n"
                    + "      for(var k=0;k<kill.length;k++){if(kill[k].parentNode){kill[k].parentNode.removeChild(kill[k]);}}\n"
                    + "      content=icClean(icText(clone));\n"
                    + "    }\n"
                    + "  }\n"
                    + "  var ua=li.querySelector('a.user')||li.querySelector('.line a[href*=\"/u/\"]')||li.querySelector('a[href*=\"/u/\"]');\n"
                    + "  var acc=ua?icClean(icText(ua)).replace(/\\n+/g,' '):'';\n"
                    + "  var handle='';\n"
                    + "  if(ua){\n"
                    + "    var uh=ua.getAttribute('href')||'';\n"
                    + "    var um=uh.match(/\\/(?:u|users)\\/([^\\/?#]+)/);\n"
                    + "    if(um){try{handle='@'+decodeURIComponent(um[1]);}catch(e2){handle='@'+um[1];}}\n"
                    + "  }\n"
                    + "  var la=li.querySelector('a.timeago[href]')||li.querySelector('a[href^=\"/a/\"]')||li.querySelector('a[href*=\"/a/\"]');\n"
                    + "  var link=la?icAbs(la.getAttribute('href')):'';\n"
                    + "  var id=li.getAttribute('data-id')||li.getAttribute('data-post-id')||li.getAttribute('data-activity-id')||'';\n"
                    + "  if(!id&&link){var mm=link.match(/\\/a\\/([^\\/?#]+)/);if(mm){try{id=decodeURIComponent(mm[1]);}catch(e3){id=mm[1];}}}\n"
                    + "  var rt=icResolveTime(li,st);\n"
                    + "  var time=rt.time;\n"
                    + "  if(time.length>32)time=time.slice(0,32);\n"
                    + "  var ts=rt.ts;\n"
                    + "  var isVideo=!!(li.querySelector('video,iframe[src*=\"video\"],iframe[src*=\"youku\"],iframe[src*=\"bilibili\"],iframe[src*=\"qq.com\"],a[href*=\".mp4\"],[class*=\"video-player\"],.video'));\n"
                    + "  var imgs=[];var imgSeen={};\n"
                    + "  if(!isVideo){\n"
                    + "    var nodes=li.querySelectorAll('.photos img,.line img,img');\n"
                    + "    for(var j=0;j<nodes.length;j++){\n"
                    + "      var im=nodes[j];\n"
                    + "      if(im.closest&&(im.closest('.avatar')||im.closest('.meta')||im.closest('.meta-top')||im.closest('.meta-bottom')||im.closest('.user'))){continue;}\n"
                    + "      var icls=((im.className||'')+' '+(im.parentNode&&im.parentNode.className||'')+' '+(im.parentNode&&im.parentNode.parentNode&&im.parentNode.parentNode.className||''));\n"
                    + "      var src=im.getAttribute('data-original')||im.getAttribute('data-src')||im.getAttribute('src')||'';\n"
                    + "      if(!src||/^data:/i.test(src)){continue;}\n"
                    + "      if(/avatar|emoji|emoticon|icon|badge|sprite|face/i.test(icls)){continue;}\n"
                    + "      if(/avatar|icon|emoji|emoticon|assets|sprt/i.test(src)){continue;}\n"
                    + "      var abs=icAbs(src);\n"
                    + "      if(!abs||imgSeen[abs]){continue;}\n"
                    + "      imgSeen[abs]=1;imgs.push(abs);\n"
                    + "      if(imgs.length>=9){break;}\n"
                    + "    }\n"
                    + "  }\n"
                    + "  var isImage=imgs.length>0;\n"
                    + "  var item={id:String(id),account:acc,handle:handle,content:content,media:isVideo?'video':(isImage?'image':''),images:imgs,time:time,ts:ts,url:link};\n"
                    + "  return (item.content||item.media)?item:null;\n"
                    + "}\n"
                    + "function icCollect(doc,st){\n"
                    + "  doc=doc||document;\n"
                    + "  if(!st)st={dayMs:0,lastTs:0,now:(new Date()).getTime()};\n"
                    + "  if(!st.now)st.now=(new Date()).getTime();\n"
                    + "  var out=[];\n"
                    + "  var nodes=doc.querySelectorAll('ul.posts-list > li');\n"
                    + "  if(!nodes||!nodes.length){nodes=doc.querySelectorAll('ul.activities-list > li');}\n"
                    + "  if(!nodes||!nodes.length){nodes=doc.querySelectorAll('li.day-cut,li.epd,li.dmc');}\n"
                    + "  for(var i=0;i<nodes.length;i++){\n"
                    + "    var li=nodes[i];\n"
                    + "    var cls=' '+(li.className||'')+' ';\n"
                    + "    if(cls.indexOf('day-cut')>=0){\n"
                    + "      var dt=icParseDay(icClean(icText(li)),st.now);\n"
                    + "      if(dt>0)st.dayMs=dt;\n"
                    + "      continue;\n"
                    + "    }\n"
                    + "    var it=icParseLi(li,st);\n"
                    + "    if(it)out.push(it);\n"
                    + "  }\n"
                    + "  return out;\n"
                    + "}\n"
                    + "function icNextLink(doc,pageNo){\n"
                    + "  doc=doc||document;\n"
                    + "  var cands=doc.querySelectorAll('ul.ic-pagination a[href],.ic-pagination a[href],a[data-role=\"load-more-trigger\"][href],a[rel=\"next\"][href]');\n"
                    + "  var best=null,bestScore=0;\n"
                    + "  for(var i=0;i<cands.length;i++){\n"
                    + "    var a=cands[i];\n"
                    + "    var li=a.parentNode;\n"
                    + "    while(li&&li.tagName&&li.tagName.toLowerCase()!=='li'){li=li.parentNode;}\n"
                    + "    if(li&&li.className&&/(^|\\s)(active|disabled)(\\s|$)/.test(li.className)){continue;}\n"
                    + "    if(a.disabled){continue;}\n"
                    + "    var href=(a.getAttribute('href')||'').replace(/^\\s+|\\s+$/g,'');\n"
                    + "    if(!href||href==='#'||href.indexOf('javascript:')===0){continue;}\n"
                    + "    var role=a.getAttribute('data-role')||'';\n"
                    + "    var txt=(a.textContent||'').replace(/\\s+/g,'');\n"
                    + "    var score=0;\n"
                    + "    if(role==='load-more-trigger'){score+=5;}\n"
                    + "    if(a.getAttribute('rel')==='next'){score+=4;}\n"
                    + "    if(/更多|下一|下页|›|»|next/i.test(txt)){score+=3;}\n"
                    + "    var pm=href.match(/[?&]page=(\\d+)/);\n"
                    + "    if(pm){var pn=parseInt(pm[1],10);if(pn>pageNo){score+=3;}else{score-=6;}}\n"
                    + "    if(/^\\d+$/.test(txt)){if(parseInt(txt,10)===pageNo+1){score+=4;}else if(parseInt(txt,10)<=pageNo){score-=4;}}\n"
                    + "    if(a.hasAttribute('data-load-more-page')||a.hasAttribute('data-online-bottom-time')){score+=2;}\n"
                    + "    if(score>bestScore){bestScore=score;best=a;}\n"
                    + "  }\n"
                    + "  if(!best){return null;}\n"
                    + "  var url=icAbs(best.getAttribute('href'));\n"
                    + "  var ob=best.getAttribute('data-online-bottom-time');\n"
                    + "  if(ob&&url.indexOf('online_bottom_time=')<0){url+=(url.indexOf('?')>=0?'&':'?')+'online_bottom_time='+encodeURIComponent(ob);}\n"
                    + "  var lp=best.getAttribute('data-load-more-page');\n"
                    + "  if(lp&&url.indexOf('load_more_page=')<0){url+=(url.indexOf('?')>=0?'&':'?')+'load_more_page='+encodeURIComponent(lp);}\n"
                    + "  return {url:url};\n"
                    + "}\n";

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
                    + "var seen={};var all=[];var state={dayMs:0,lastTs:0,now:(new Date()).getTime()};"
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
                    + "addItems(icCollect(document,state));"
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
                    + "var added=addItems(icCollect(doc,state));"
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
                    // v0.50：优先抓取网页「…」菜单点了「存到小部件」的那一条帖子
                    + "var tnode=document.querySelector('li.icity-pin-target');"
                    + "var node=tnode||document.querySelector('li.epd.expanded')||document.querySelector('ul.posts-list > li.epd')||document.querySelector('li.epd');"
                    + "if(tnode){try{tnode.classList.remove('icity-pin-target');}catch(te){}}"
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
                    // v0.48：抓取当前日记的发布日期（供小部件底部显示「发布日记的日期」，不再显示当前时间）
                    + "var date='';"
                    + "if(item&&item.ts){date=icFmtMs(item.ts).substring(0,10);}"
                    + "else if(item&&item.time){var dm=String(item.time).match(/(\\d{4})[\\-\\/.年](\\d{1,2})[\\-\\/.月](\\d{1,2})/);if(dm){date=dm[1]+'-'+icPad2(parseInt(dm[2],10))+'-'+icPad2(parseInt(dm[3],10));}}"
                    + "if(!date){date=icFmtMs((new Date()).getTime()).substring(0,10);}"
                    + "return JSON.stringify({title:title,account:account,content:content,avatar:avatar,date:date});"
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
            r.warning = o.optString("warning", "");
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
                    JSONArray imgs = it.optJSONArray("images");
                    if (imgs != null) {
                        for (int j = 0; j < imgs.length() && d.images.size() < 9; j++) {
                            String u = imgs.optString(j, "").trim();
                            if (!u.isEmpty() && !d.images.contains(u)) d.images.add(u);
                        }
                    }
                    if (d.isUsable()) r.items.add(d);
                }
            }
            // 兜底：抓取脚本只拿到「HH:mm」或相对时间时，按列表顺序推断完整时间戳并回写 time
            Diary.fillMissingTimes(r.items, System.currentTimeMillis());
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
