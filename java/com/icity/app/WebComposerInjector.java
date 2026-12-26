package com.icity.app;

/**
 * v0.49：首页发布框由原生内联编辑器接管输入；点「发布」时把标题/正文/图片写回网页原本的
 * 发布框（title/content/photo-file/.submit），再触发网页自己的提交逻辑（原 AJAX 发布 + 原接口上传图片），
 * 不再另走私有 API。纯 Java 生成脚本，便于 JVM 单测直接断言。
 */
public final class WebComposerInjector {

    private WebComposerInjector() {
    }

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

    /** 生成在首页 WebView 内执行的「回填并提交网页原发布框」脚本（默认公开）。 */
    public static String buildScript(String title, String text) {
        return buildScript(title, text, 1);
    }

    /** v0.49.9：支持把原生「公开 / 仅好友 / 私密」权限写回网页发布框 user_privacy 字段。 */
    public static String buildScript(String title, String text, int privacy) {
        if (privacy < 1 || privacy > 3) privacy = 1;
        String t = title == null ? "" : title;
        String c = text == null ? "" : text;
        StringBuilder b = new StringBuilder(6144);
        b.append("(function(){try{");
        b.append("var title=").append(jsQuote(t)).append(",text=").append(jsQuote(c)).append(",privacy=").append(privacy).append(";");
        b.append("function done(ok,msg){try{window.__icityPostDone=true;window.__icityPostTimer&&clearTimeout(window.__icityPostTimer);");
        b.append("if(window.iCityNative&&window.iCityNative.composerResult){window.iCityNative.composerResult(ok?1:0,String(msg||''));}}catch(e){}}");
        b.append("var box=document.querySelector('.post-composer.dropdown:not(.reply)')||document.querySelector('.post-composer:not(.reply)');");
        b.append("if(!box){done(false,'找不到网页发布框，请确认已登录并停留在首页');return 'no-composer';}");
        b.append("var ti=box.querySelector('.title'),co=box.querySelector('.content'),fi=box.querySelector('input.photo-file'),qu=box.querySelector('.photos-queue'),su=box.querySelector('.submit');");
        b.append("if(!co||!su){done(false,'网页发布框不完整');return 'bad-composer';}");
        b.append("function setVal(el,v){if(!el)return;try{el.value=v;}catch(e){}try{el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));}catch(e){}try{if(window.jQuery){window.jQuery(el).trigger('input').trigger('keyup');}}catch(e){}}");
        b.append("function applyPrivacy(){try{var pr=box.querySelector('.privacy.dropdown');if(!pr)return;var links=pr.querySelectorAll('ul.dropdown-menu li a'),names={1:'公开',2:'仅好友',3:'私密'};for(var i=0;i<links.length;i++){var on=String(links[i].getAttribute('data-target'))===String(privacy);links[i].classList.toggle('selected',on);}var cur=pr.querySelector('a .cur');if(cur)cur.textContent=names[privacy]||'公开';if(window.jQuery){window.jQuery(pr).data('value',[String(privacy)]);}}catch(e){}}");
        b.append("setVal(ti,title);setVal(co,text);applyPrivacy();");
        b.append("if(qu){qu.innerHTML='';}try{box.classList.remove('with-photos');}catch(e){}");
        b.append("var total=0;try{if(window.iCityNative&&window.iCityNative.photoCount){total=window.iCityNative.photoCount()||0;}}catch(e){}");
        b.append("window.__icityPostDone=false;");
        b.append("function fail(msg){if(!window.__icityPostDone){done(false,msg);}}");
        b.append("try{if(window.jQuery){");
        b.append("window.jQuery(document).off('ajaxError.icitypost').on('ajaxError.icitypost',function(ev,xhr,st){fail('发布失败：'+(st||('HTTP '+(xhr&&xhr.status||'?'))));});");
        b.append("}}catch(e){}");
        b.append("function hookSuccess(){try{if(window.jQuery){window.jQuery(box).off('ic-composer-success.icitypost').on('ic-composer-success.icitypost','.submit',function(){if(!window.__icityPostDone){done(true,'已发布');}});}}catch(e){}}");
        b.append("function mimeOf(n){n=String(n||'').toLowerCase();if(/\\.png$/.test(n))return 'image/png';if(/\\.webp$/.test(n))return 'image/webp';if(/\\.gif$/.test(n))return 'image/gif';return 'image/jpeg';}");
        b.append("function addOne(i,next){var b64='',name='';try{b64=window.iCityNative.photoBase64(i)||'';name=window.iCityNative.photoName(i)||('photo_'+i+'.jpg');}catch(e){}");
        b.append("if(!b64){fail('读取图片失败');return;}");
        b.append("try{var bin=atob(b64),arr=new Uint8Array(bin.length);for(var j=0;j<bin.length;j++){arr[j]=bin.charCodeAt(j);}");
        b.append("var file=new File([arr],name,{type:mimeOf(name)}),dt=new DataTransfer();dt.items.add(file);");
        b.append("if(!fi){fail('网页图片输入框缺失');return;}");
        b.append("var before=qu?qu.querySelectorAll('.photo-one').length:0;");
        b.append("try{fi.files=dt.files;}catch(e2){fail('浏览器不支持写入图片');return;}");
        b.append("fi.dispatchEvent(new Event('change',{bubbles:true}));");
        b.append("var tries=0;(function wait(){tries++;var now=qu?qu.querySelectorAll('.photo-one').length:0;if(now>before||tries>80){try{fi.value='';}catch(e3){}next();}else{setTimeout(wait,50);}})();");
        b.append("}catch(e4){fail('写入图片失败：'+((e4&&e4.message)||e4));}}");
        b.append("function clickSubmit(){try{if(window.jQuery){window.jQuery(su).trigger('click');}else{su.click();}}catch(e){fail('无法触发网页发布');}}");
        b.append("hookSuccess();");
        b.append("var idx=0;function step(){if(idx>=total){setTimeout(clickSubmit,140);return;}addOne(idx++,step);}");
        b.append("window.__icityPostTimer=setTimeout(function(){if(!window.__icityPostDone){fail('发布超时，请检查网络后重试');}},18000);");
        b.append("if(total>0){step();}else{setTimeout(clickSubmit,100);}");
        b.append("return 'posting:'+total;");
        b.append("}catch(e){try{if(window.iCityNative&&window.iCityNative.composerResult){window.iCityNative.composerResult(0,String((e&&e.message)||e));}}catch(e2){}return 'error:'+e;}})()");
        return b.toString();
    }
}
