package com.icity.app;

import java.util.List;

/** A 类测试（v1.9）：动作配置/URL 匹配、更新源候选、Markdown 公告解析（纯逻辑，无 Android 依赖）。 */
final class V19LogicTest {

    private V19LogicTest() {
    }

    static void run() {
        System.out.println("[A] V19LogicTest");
        actionConfig();
        updateSources();
        markdown();
    }

    private static void actionConfig() {
        Assert.eq("动作配置共 3 个（首页/日记/设置）", 3, ActionConfig.ALL.length);
        Assert.eq("home 动作 ID", "home", ActionConfig.HOME.actionId);
        Assert.eq("diary 动作 ID", "diary", ActionConfig.DIARY.actionId);
        Assert.eq("settings 动作 ID", "settings", ActionConfig.SETTINGS.actionId);
        Assert.eq("底栏索引 首页 0 / 日记 1 / 设置 2", 0, ActionConfig.HOME.navIndex);
        Assert.eq("底栏索引 日记 1", 1, ActionConfig.DIARY.navIndex);
        Assert.eq("底栏索引 设置 2", 2, ActionConfig.SETTINGS.navIndex);
        Assert.eq("home 用稳定 URL", ActionConfig.HOME_URL, ActionConfig.HOME.targetUrl);
        Assert.eq("home 执行方式 = URL", ActionConfig.Mode.URL, ActionConfig.HOME.mode);
        Assert.eq("diary 执行方式 = 原生页", ActionConfig.Mode.NATIVE, ActionConfig.DIARY.mode);
        Assert.eq("settings 执行方式 = 原生页", ActionConfig.Mode.NATIVE, ActionConfig.SETTINGS.mode);
        Assert.ok("三个动作都配置了失败回退与限次重试",
                ActionConfig.HOME.fallback == ActionConfig.Fallback.LOAD_URL
                        && ActionConfig.HOME.fallbackUrl.equals(ActionConfig.HOME_URL)
                        && ActionConfig.DIARY.fallback == ActionConfig.Fallback.NATIVE
                        && ActionConfig.SETTINGS.fallback == ActionConfig.Fallback.NATIVE
                        && ActionConfig.HOME.maxRetries >= 1 && ActionConfig.DIARY.maxRetries >= 1
                        && ActionConfig.SETTINGS.maxRetries >= 1);
        boolean stable = true;
        for (ActionConfig.Action a : ActionConfig.ALL) {
            if (!a.allowHideOriginal || a.hideSelectors.length == 0) stable = false;
            for (String sel : a.selectors) {
                if (sel.contains(":nth-") || sel.contains("xpath") || sel.contains(">")) stable = false;
            }
        }
        Assert.ok("选择器只用稳定属性且都允许隐藏原入口（可单独开关）", stable);
        Assert.eq("byId 查得到 settings", ActionConfig.SETTINGS, ActionConfig.byId("settings"));
        Assert.eq("byId 未知返回 null", null, ActionConfig.byId("nope"));

        Assert.eq("根路径匹配 home", ActionConfig.HOME, ActionConfig.actionForUrl("https://icity.ly/"));
        Assert.eq("带查询串根路径仍匹配 home", ActionConfig.HOME,
                ActionConfig.actionForUrl("https://icity.ly/?tab=1"));
        Assert.eq("往期日记路径 /posts 匹配 diary", ActionConfig.DIARY,
                ActionConfig.actionForUrl("https://icity.ly/u/bob/posts"));
        Assert.eq("设置路径匹配 settings", ActionConfig.SETTINGS,
                ActionConfig.actionForUrl("https://icity.ly/settings"));
        Assert.eq("资料编辑路径匹配 settings", ActionConfig.SETTINGS,
                ActionConfig.actionForUrl("https://icity.ly/users/edit"));
        Assert.eq("未知路径不匹配", null, ActionConfig.actionForUrl("https://icity.ly/about"));
        Assert.eq("空地址不匹配", null, ActionConfig.actionForUrl(null));
    }

    private static void updateSources() {
        String api = UpdateChecker.RELEASES_API;
        String[] auto = UpdateChecker.candidatesFor(UpdateChecker.SOURCE_AUTO, api);
        Assert.eq("自动源候选数 = 镜像数 + 直连", UpdateChecker.MIRROR_PREFIXES.length + 1, auto.length);
        Assert.ok("自动源首条为镜像、末条为直连",
                auto[0].equals(UpdateChecker.MIRROR_PREFIXES[0] + api)
                        && auto[auto.length - 1].equals(api));
        String[] direct = UpdateChecker.candidatesFor(UpdateChecker.SOURCE_GITHUB, api);
        Assert.eq("GitHub 直连源只有原地址", 1, direct.length);
        Assert.eq("GitHub 直连源地址不变", api, direct[0]);
        String[] mirror = UpdateChecker.candidatesFor("gh_proxy", api);
        Assert.eq("指定镜像源 = 该镜像 + 直连兜底", 2, mirror.length);
        Assert.ok("指定镜像源首条为对应前缀", mirror[0].startsWith("https://gh-proxy.com/"));
        String[] unknown = UpdateChecker.candidatesFor("unknown", api);
        Assert.eq("未知源回退自动（镜像优先）", auto.length, unknown.length);
        Assert.ok("源 id 查找", UpdateChecker.sourceById("ghfast_top").label.contains("ghfast.top"));
        Assert.eq("更新公告清洗掉注释与 SHA 行", "更新说明",
                UpdateChecker.cleanNotes("更新说明\n<!-- APK SHA-256: abc -->\n<!-- hidden -->\n"));
    }

    private static void markdown() {
        Assert.eq("空公告解析为空", 0, MarkdownNotes.parse("").size());
        Assert.eq("null 公告解析为空", 0, MarkdownNotes.parse(null).size());

        String md = "# 标题\n"
                + "## 二级标题\n"
                + "- 项一\n"
                + "- 项二\n"
                + "1. 第一步\n"
                + "2. 第二步\n"
                + "> 引用\n"
                + "```\n"
                + "code line\n"
                + "```\n"
                + "---\n"
                + "普通段落\n"
                + "第二行\n";
        List<MarkdownNotes.Block> bs = MarkdownNotes.parse(md);
        Assert.eq("公告块数量", 10, bs.size());
        Assert.eq("H1 标题", MarkdownNotes.Type.H1, bs.get(0).type);
        Assert.eq("H1 文本", "标题", bs.get(0).text);
        Assert.eq("H2 标题", MarkdownNotes.Type.H2, bs.get(1).type);
        Assert.eq("无序列表", MarkdownNotes.Type.BULLET, bs.get(2).type);
        Assert.eq("无序列表文本", "项一", bs.get(2).text);
        Assert.eq("有序列表", MarkdownNotes.Type.NUMBERED, bs.get(4).type);
        Assert.eq("引用", MarkdownNotes.Type.QUOTE, bs.get(6).type);
        Assert.eq("代码块", MarkdownNotes.Type.CODE, bs.get(7).type);
        Assert.eq("代码块内容", "code line", bs.get(7).text);
        Assert.eq("分隔线", MarkdownNotes.Type.RULE, bs.get(8).type);
        Assert.eq("段落合并连续行", MarkdownNotes.Type.PARAGRAPH, bs.get(9).type);
        Assert.eq("段落文本", "普通段落 第二行", bs.get(9).text);

        List<MarkdownNotes.Block> nested = MarkdownNotes.parse("- 一层\n  - 二层\n    - 三层\n");
        Assert.eq("嵌套列表块数", 3, nested.size());
        Assert.eq("二级缩进层级 1", 1, nested.get(1).level);
        Assert.eq("三级缩进层级 2", 2, nested.get(2).level);
    }
}
