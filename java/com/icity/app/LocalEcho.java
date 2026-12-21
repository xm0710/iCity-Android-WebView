package com.icity.app;

import java.util.ArrayList;
import java.util.List;

/**
 * 本地发布回显（v1.18）：加号面板发布的文字先存本地，并渲染到首页信息流顶部。
 * 纯 Java，无 Android 依赖，便于 JVM 测试；页面注入只动一个自有节点 #icity-local-posts。
 */
public final class LocalEcho {
    public static final String PREF_KEY = "icity_local_posts";
    public static final int MAX_POSTS = 20;

    private LocalEcho() {
    }

    /** 清理空白并截断到最多 MAX_POSTS 条（保持原顺序）。 */
    public static List<String> normalize(List<String> raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) return out;
        for (String s : raw) {
            if (s == null) continue;
            String t = s.trim();
            if (t.isEmpty()) continue;
            out.add(t);
            if (out.size() >= MAX_POSTS) break;
        }
        return out;
    }

    /** 新发布一条：放在最前，保留最近 MAX_POSTS 条；空内容不加入。 */
    public static List<String> add(List<String> existing, String text) {
        List<String> out = new ArrayList<>();
        String t = text == null ? "" : text.trim();
        if (!t.isEmpty()) out.add(t);
        out.addAll(normalize(existing));
        if (out.size() > MAX_POSTS) out = new ArrayList<>(out.subList(0, MAX_POSTS));
        return out;
    }

    /** 转成 JS 字符串字面量（双引号包裹，转义反斜杠/引号/换行与 <）。 */
    public static String jsString(String s) {
        StringBuilder b = new StringBuilder("\"");
        if (s != null) {
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                switch (c) {
                    case '\\': b.append("\\\\"); break;
                    case '"': b.append("\\\""); break;
                    case '\n': b.append("\\n"); break;
                    case '\r': b.append("\\r"); break;
                    case '\t': b.append("\\t"); break;
                    case '<': b.append("\\u003c"); break;
                    case '\u2028': b.append("\\u2028"); break;
                    case '\u2029': b.append("\\u2029"); break;
                    default:
                        if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                        else b.append(c);
                }
            }
        }
        return b.append('"').toString();
    }

    /**
     * 生成把已发布文字回显到首页信息流顶部的注入脚本。
     * 只插入/替换自有节点 #icity-local-posts（位于 ul.posts-list 的第一个子项，没有列表时挂在正文容器顶部）；
     * 只新增自有节点并滚动到它，绝不修改其余网页 DOM。
     */
    public static String buildInjectScript(List<String> posts, boolean dark) {
        List<String> list = normalize(posts);
        String cardBg = dark ? "#1E2A36" : "#FFFFFF";
        String border = dark ? "#2F3B48" : "#E7E8EE";
        String text = dark ? "#E7E9EA" : "#191C20";
        String sub = dark ? "#8B98A5" : "#74777F";
        StringBuilder sb = new StringBuilder();
        sb.append("(function(){")
                .append("var old=document.getElementById('icity-local-posts');")
                .append("if(old&&old.parentNode)old.parentNode.removeChild(old);")
                .append("var texts=[");
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(jsString(list.get(i)));
        }
        sb.append("];")
                .append("if(!texts.length)return;")
                .append("var list=document.querySelector('ul.posts-list');")
                .append("var host=list||document.querySelector('.cntr')||document.querySelector('.mw-box')||document.body;")
                .append("if(!host)return;")
                .append("var wrap=document.createElement(list?'li':'div');wrap.id='icity-local-posts';")
                .append("wrap.style.cssText='list-style:none;display:block;margin:0;padding:0;background:transparent;border:0;';")
                .append("for(var i=0;i<texts.length;i++){")
                .append("var card=document.createElement('div');")
                .append("card.style.cssText='box-sizing:border-box;display:block;background:")
                .append(cardBg).append(";border:1px solid ").append(border)
                .append(";border-radius:20px;margin:4px 0 10px 0;padding:14px 16px;box-shadow:none;';")
                .append("var head=document.createElement('div');")
                .append("head.style.cssText='display:flex;align-items:center;margin-bottom:8px;';")
                .append("var av=document.createElement('span');av.textContent='我';")
                .append("av.style.cssText='display:inline-flex;width:32px;height:32px;border-radius:50%;align-items:center;justify-content:center;background:#141414;color:#FFFFFF;font-size:13px;font-weight:700;margin-right:8px;';")
                .append("var name=document.createElement('span');name.textContent='我';")
                .append("name.style.cssText='font-size:15px;font-weight:700;color:").append(text).append(";';")
                .append("var time=document.createElement('span');time.textContent='刚刚发布';")
                .append("time.style.cssText='margin-left:auto;font-size:12px;color:").append(sub).append(";';")
                .append("head.appendChild(av);head.appendChild(name);head.appendChild(time);")
                .append("var body=document.createElement('div');body.textContent=texts[i];")
                .append("body.style.cssText='font-size:15px;line-height:1.6;color:").append(text)
                .append(";white-space:pre-wrap;word-break:break-word;';")
                .append("card.appendChild(head);card.appendChild(body);wrap.appendChild(card);")
                .append("}")
                .append("host.insertBefore(wrap,host.firstChild);")
                .append("try{wrap.scrollIntoView({block:'center'});}catch(e){try{wrap.scrollIntoView(true);}catch(e2){}}")
                .append("})();");
        return sb.toString();
    }
}