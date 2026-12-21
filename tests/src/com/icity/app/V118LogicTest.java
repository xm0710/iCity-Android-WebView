package com.icity.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A 类测试（v1.18）：本地发布回显工具 LocalEcho（清理/去重上限/JS 转义/注入脚本）。
 */
final class V118LogicTest {

    private V118LogicTest() {
    }

    static void run() {
        System.out.println("[A] V118LogicTest");
        normalize();
        addAndLimit();
        jsEscape();
        injectScript();
    }

    private static void normalize() {
        Assert.ok("空入参返回空列表", LocalEcho.normalize(null).isEmpty());
        List<String> out = LocalEcho.normalize(Arrays.asList("  a  ", "", "   ", null, "b\n"));
        Assert.eq("清理空白并去掉空项", 2, out.size());
        Assert.eq("首项保持 trim 后内容", "a", out.get(0));
        Assert.eq("末项保留内部换行并去掉尾部空白", "b", out.get(1));

        List<String> many = new ArrayList<>();
        for (int i = 0; i < 30; i++) many.add("post" + i);
        List<String> clipped = LocalEcho.normalize(many);
        Assert.eq("normalize 截断到最多 20 条", LocalEcho.MAX_POSTS, clipped.size());
        Assert.eq("截断保留顺序", "post0", clipped.get(0));
    }

    private static void addAndLimit() {
        List<String> existing = Arrays.asList("old1", "old2");
        List<String> added = LocalEcho.add(existing, "  new post  ");
        Assert.eq("新发布置顶", "new post", added.get(0));
        Assert.eq("保留旧内容顺序", "old1", added.get(1));
        Assert.eq("旧内容顺延一位", "old2", added.get(2));

        List<String> empty = LocalEcho.add(existing, "   ");
        Assert.ok("空文本不加入", empty.size() == 2 && empty.get(0).equals("old1"));
        Assert.eq("null 文本不加入", 2, LocalEcho.add(existing, null).size());

        List<String> many = new ArrayList<>();
        for (int i = 0; i < 25; i++) many.add("p" + i);
        List<String> limited = LocalEcho.add(many, "head");
        Assert.eq("总条数上限 20", 20, limited.size());
        Assert.eq("最新在首位", "head", limited.get(0));
        Assert.ok("最旧条目被裁掉", !limited.contains("p24") && !limited.contains("p19"));
    }

    private static void jsEscape() {
        String s = LocalEcho.jsString("a\"b\\c\nd<e");
        Assert.ok("双引号被转义", s.contains("\\\""));
        Assert.ok("反斜杠被转义", s.contains("\\\\"));
        Assert.ok("换行被转义", s.contains("\\n") && !s.contains("\n"));
        Assert.ok("尖括号被转义防脚本注入", s.contains("\\u003ce") && !s.contains("<"));
        Assert.eq("空字符串输出空字面量", "\"\"", LocalEcho.jsString(null));
        Assert.ok("U+2028 被转义", LocalEcho.jsString("a\u2028b").contains("\\u2028"));
    }

    private static void injectScript() {
        String none = LocalEcho.buildInjectScript(new ArrayList<>(), false);
        Assert.ok("无帖子仍生成脚本用于清理旧节点", none.contains("getElementById('icity-local-posts')")
                && none.contains("if(!texts.length)return;"));

        String light = LocalEcho.buildInjectScript(Arrays.asList("hello", "world"), false);
        Assert.ok("脚本含两条文本字面量", light.contains("\"hello\"") && light.contains("\"world\"") && light.contains("[\"hello\",\"world\"]"));
        Assert.ok("脚本以 (#icity-local-posts) 为唯一自有节点并插到列表最前",
                light.contains("wrap.id='icity-local-posts'") && light.contains("host.insertBefore(wrap,host.firstChild)"));
        Assert.ok("脚本优先挂在 ul.posts-list 上并带兜底宿主",
                light.contains("document.querySelector('ul.posts-list')") && light.contains("document.body"));
        Assert.ok("浅色卡片为白底黑字，使用 textContent 防 XSS",
                light.contains("background:#FFFFFF") && light.contains("body.textContent=texts[i]"));
        String dark = LocalEcho.buildInjectScript(Arrays.asList("x"), true);
        Assert.ok("深色卡片切深色底", dark.contains("background:#1E2A36") && dark.contains("color:#E7E9EA"));
        Assert.ok("发布后把新卡片滚到可视区域", light.contains("wrap.scrollIntoView({block:'center'})"));
        Assert.ok("脚本无换行，可安全单行 evaluateJavascript", !light.contains("\n"));
    }
}