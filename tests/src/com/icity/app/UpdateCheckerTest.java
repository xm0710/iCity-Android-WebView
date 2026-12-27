package com.icity.app;

/** A 类测试：UpdateChecker 纯逻辑（版本解析 / 公告清洗 / Releases 挑选），直接调函数。 */
final class UpdateCheckerTest {

    private UpdateCheckerTest() {
    }

    static void run() {
        System.out.println("[A] UpdateCheckerTest");

        // ---- parseVersion ----
        Assert.eq("parseVersion v1.1 = 10100", 10100, UpdateChecker.parseVersion("v1.1"));
        Assert.eq("parseVersion 1.1 = 10100", 10100, UpdateChecker.parseVersion("1.1"));
        Assert.eq("parseVersion V1.2 = 10200", 10200, UpdateChecker.parseVersion("V1.2"));
        Assert.eq("parseVersion v2.0.3 = 20003", 20003, UpdateChecker.parseVersion("v2.0.3"));
        Assert.eq("parseVersion v1.10 > v1.9", true,
                UpdateChecker.parseVersion("v1.10") > UpdateChecker.parseVersion("v1.9"));
        Assert.eq("parseVersion 空串 = -1", -1, UpdateChecker.parseVersion(""));
        Assert.eq("parseVersion null = -1", -1, UpdateChecker.parseVersion(null));
        Assert.eq("parseVersion 非数字 = -1", -1, UpdateChecker.parseVersion("vabc"));
        Assert.eq("parseVersion 全零 = -1", -1, UpdateChecker.parseVersion("v0.0"));
        Assert.eq("parseVersion v0.31 接续在历史 v1.30 之后", true,
                UpdateChecker.parseVersion("v0.31") > UpdateChecker.parseVersion("v1.30"));
        Assert.eq("parseVersion v0.32 > v0.31", true,
                UpdateChecker.parseVersion("v0.32") > UpdateChecker.parseVersion("v0.31"));
        Assert.eq("parseVersion v0.32 也高于旧版桥接 v1.31", true,
                UpdateChecker.parseVersion("v0.32") > UpdateChecker.parseVersion("v1.31"));
        Assert.eq("parseVersion v0.33 > v0.32", true,
                UpdateChecker.parseVersion("v0.33") > UpdateChecker.parseVersion("v0.32"));
        Assert.eq("parseVersion v0.49-beta2 = 1004902", 1004902, UpdateChecker.parseVersion("v0.49-beta2"));
        Assert.eq("parseVersion v0.6.0 = 1006000（里程碑 0.x.0 按 0.x0 处理）", 1006000, UpdateChecker.parseVersion("v0.6.0"));
        Assert.eq("parseVersion v0.6.0 > v0.58", true,
                UpdateChecker.parseVersion("v0.6.0") > UpdateChecker.parseVersion("v0.58"));
        Assert.eq("parseVersion v0.6.0 > v0.55", true,
                UpdateChecker.parseVersion("v0.6.0") > UpdateChecker.parseVersion("v0.55"));

        Assert.eq("parseVersion v0.49.2-beta2 = 1004902", 1004902, UpdateChecker.parseVersion("v0.49.2-beta2"));
        Assert.eq("parseVersion v0.49.3-beta3 = 1004903", 1004903, UpdateChecker.parseVersion("v0.49.3-beta3"));
        Assert.eq("parseVersion v0.49.4-beta4 = 1004904", 1004904, UpdateChecker.parseVersion("v0.49.4-beta4"));
        Assert.eq("parseVersion v0.49.5-beta5 = 1004905", 1004905, UpdateChecker.parseVersion("v0.49.5-beta5"));
        Assert.eq("parseVersion v0.49.9-beta6 = 1004909", 1004909, UpdateChecker.parseVersion("v0.49.9-beta6"));
        Assert.eq("parseVersion v0.50-beta7 = 1005007", 1005007, UpdateChecker.parseVersion("v0.50-beta7"));
        Assert.eq("parseVersion v0.49.4-beta4 与 0.49.4 同值", UpdateChecker.parseVersion("v0.49.4-beta4"),
                UpdateChecker.parseVersion("v0.49.4"));
        Assert.eq("parseVersion v0.49.3-beta3 > v0.49.2", true,
                UpdateChecker.parseVersion("v0.49.3-beta3") > UpdateChecker.parseVersion("v0.49.2"));
        Assert.eq("parseVersion v0.49.3 与 beta3 标签同值", UpdateChecker.parseVersion("v0.49.3-beta3"),
                UpdateChecker.parseVersion("v0.49.3"));

        // ---- cleanNotes ----
        String body = "# iCity v1.2\n\n- 更新一\n- 更新二\n\n<!-- APK SHA-256: " + hex64('a') + " -->\n";
        String notes = UpdateChecker.cleanNotes(body);
        Assert.eq("cleanNotes 去掉 HTML 注释行", false, notes.contains("<!--"));
        Assert.eq("cleanNotes 去掉 SHA 行", false, notes.contains("SHA-256"));
        Assert.ok("cleanNotes 保留正文", notes.contains("更新一") && notes.contains("更新二"));
        Assert.eq("cleanNotes null = 空串", "", UpdateChecker.cleanNotes(null));

        // ---- pickBest ----
        String rel1 = release("v1.1", false, false, "icity.apk", hex64('1'));
        String rel2 = release("v1.2", false, false, "icity.apk", hex64('2'));
        UpdateChecker.Release best = UpdateChecker.pickBest("[" + rel1 + "," + rel2 + "]");
        Assert.ok("pickBest 取最高版本 v1.2", best != null && "v1.2".equals(best.tag));
        Assert.eq("pickBest 版本号 = 10200", 10200, best == null ? -1 : best.version);
        Assert.eq("pickBest 解析出 SHA-256", hex64('2'), best == null ? "" : best.sha);
        Assert.ok("pickBest 解析出 apk 地址", best != null && best.apkUrl.endsWith("icity.apk"));

        Assert.eq("pickBest 空数组 = null", null, UpdateChecker.pickBest("[]"));
        Assert.eq("pickBest 非法 JSON = null", null, UpdateChecker.pickBest("not json"));
        Assert.eq("pickBest 跳过 draft", "v1.1",
                UpdateChecker.pickBest("[" + rel1 + "," + release("v1.2", true, false, "icity.apk", hex64('2')) + "]").tag);
        Assert.eq("pickBest 包含 prerelease（beta 可直接推送更新）", "v1.2",
                UpdateChecker.pickBest("[" + rel1 + "," + release("v1.2", false, true, "icity.apk", hex64('2')) + "]").tag);
        Assert.eq("pickBest 跳过无 apk 附件的版本", "v1.1",
                UpdateChecker.pickBest("[" + rel1 + "," + release("v1.2", false, false, "notes.zip", hex64('2')) + "]").tag);
        UpdateChecker.Release noSha = UpdateChecker.pickBest("[" + release("v1.3", false, false, "icity.apk", null) + "]");
        Assert.eq("pickBest 公告无 SHA 时 sha 为空（允许安装而不校验）", "", noSha == null ? "x" : noSha.sha);

        // ---- 镜像优先 ----
        String api = UpdateChecker.RELEASES_API;
        String[] cands = UpdateChecker.mirrorCandidates(api);
        Assert.eq("mirrorCandidates 数量 = 镜像数 + 直连兜底", UpdateChecker.MIRROR_PREFIXES.length + 1, cands.length);
        Assert.eq("mirrorCandidates 第一条走镜像", true, cands[0].startsWith(UpdateChecker.MIRROR_PREFIXES[0]) && cands[0].endsWith(api));
        Assert.eq("mirrorCandidates 末条为原始直连地址", api, cands[cands.length - 1]);
        Assert.ok("默认镜像包含 gh-proxy.com", UpdateChecker.MIRROR_PREFIXES[0].contains("gh-proxy.com"));
        Assert.eq("镜像候选全部是 https", true, cands[0].startsWith("https://"));
    }

    /** 拼一个 GitHub Releases 数组元素。sha 为 null 时公告不带 SHA 行。 */
    private static String release(String tag, boolean draft, boolean pre, String assetName, String sha) {
        String body = "# iCity " + tag + "\\n- 更新说明";
        if (sha != null) body += "\\n\\n<!-- APK SHA-256: " + sha + " -->";
        return "{\"tag_name\":\"" + tag + "\",\"draft\":" + draft + ",\"prerelease\":" + pre
                + ",\"body\":\"" + body + "\",\"assets\":[{\"name\":\"" + assetName
                + "\",\"browser_download_url\":\"https://github.com/xm0710/iCity-Android-WebView/releases/download/"
                + tag + "/" + assetName + "\"}]}";
    }

    private static String hex64(char c) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 64; i++) sb.append(c);
        return sb.toString();
    }
}
