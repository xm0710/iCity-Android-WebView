package com.icity.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 线上更新纯逻辑：解析 GitHub Releases 列表，挑出可用的最新版本。
 * 发布仓库固定为 xm0710/iCity-Android-WebView（iCity安卓网页封装；GitHub 仓库名不支持中文，故用英文名）
 * 发版时打 v* tag，由 GitHub Actions 自动把 icity.apk 挂到 Release。
 */
public final class UpdateChecker {

    public static final String REPO = "xm0710/iCity-Android-WebView";
    public static final String RELEASES_API =
            "https://api.github.com/repos/" + REPO + "/releases?per_page=20";

    /**
     * 更新镜像（默认镜像优先，直连兜底）：GitHub 在国内经常直连超时。
     * 顺序即优先级；任何一条失败都会自动换下一条。
     */
    public static final String[] MIRROR_PREFIXES = {
            "https://gh-proxy.com/",
            "https://ghproxy.net/",
            "https://ghfast.top/"
    };

    /** 把同一地址展开成「镜像×N + 直连」的候选列表。 */
    public static String[] mirrorCandidates(String url) {
        String[] out = new String[MIRROR_PREFIXES.length + 1];
        for (int i = 0; i < MIRROR_PREFIXES.length; i++) out[i] = MIRROR_PREFIXES[i] + url;
        out[MIRROR_PREFIXES.length] = url;
        return out;
    }

    /** 更新源（软件更新页可选）：自动=镜像优先，指定镜像=该镜像+直连兜底，GitHub 直连=仅直连。 */
    public static final class Source {
        public final String id;
        public final String label;
        public final String prefix; // null = 自动；"" = 直连；其他 = 指定镜像前缀

        Source(String id, String label, String prefix) {
            this.id = id;
            this.label = label;
            this.prefix = prefix;
        }
    }

    public static final String SOURCE_AUTO = "auto";
    public static final String SOURCE_GITHUB = "github";
    /** 设置里保存所选更新源的键（icity_widget_prefs）。 */
    public static final String SOURCE_ID_KEY = "update_source";

    public static final Source[] SOURCES = {
            new Source(SOURCE_AUTO, "自动（镜像优先）", null),
            new Source("gh_proxy", "gh-proxy.com 镜像", "https://gh-proxy.com/"),
            new Source("ghproxy_net", "ghproxy.net 镜像", "https://ghproxy.net/"),
            new Source("ghfast_top", "ghfast.top 镜像", "https://ghfast.top/"),
            new Source(SOURCE_GITHUB, "GitHub 直连", "")
    };

    public static Source sourceById(String id) {
        if (id != null) {
            for (Source s : SOURCES) if (s.id.equals(id)) return s;
        }
        return SOURCES[0];
    }

    /** 按所选更新源生成地址候选：自动/未知源走全部镜像+直连；指定镜像走该镜像+直连；直连仅原地址。 */
    public static String[] candidatesFor(String sourceId, String url) {
        Source s = sourceById(sourceId);
        if (s.prefix == null) return mirrorCandidates(url);
        if (s.prefix.isEmpty()) return new String[]{url};
        return new String[]{s.prefix + url, url};
    }

    private UpdateChecker() {
    }

    public static class Release {
        public String tag = "";
        public int version = 0;
        public String apkUrl = "";
        public String notes = "";
        public String sha = "";
    }

    /** 版本串归一化为可比较整数：1.1 → 10100，1.2 → 10200；0.x 排在旧 v1.x 之后；-betaN 作为同版本的递增序号；解析失败 -1。 */
    public static int parseVersion(String tag) {
        if (tag == null) return -1;
        String clean = tag.trim();
        if (clean.startsWith("v") || clean.startsWith("V")) clean = clean.substring(1);
        Matcher m = Pattern.compile("(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?").matcher(clean);
        if (!m.find()) return -1;
        try {
            int major = Integer.parseInt(m.group(1));
            int minor = m.group(2) != null ? Integer.parseInt(m.group(2)) : 0;
            int patch = m.group(3) != null ? Integer.parseInt(m.group(3)) : 0;
            if (major == 0 && minor == 0 && patch == 0) return -1;
            // 0.x.0 这类里程碑版本（如 0.6.0）沿项目 0.5x→0.6x 的版号序列按 0.60 处理，
            // 避免被旧版解析成 0.06 而低于 0.55/0.58 导致在线更新检测不到。
            if (major == 0 && patch == 0 && minor > 0 && minor < 10) minor = minor * 10;
            int base = major == 0 ? 1000000 + minor * 100 + patch : major * 10000 + minor * 100 + patch;
            // v0.49-beta2 → 与 0.49.2 同值（高于 0.49，低于 0.50），让 beta 能被在线更新正常识别；
            // v0.49.2-beta2 这种三段式版本已用补丁号区分，不再叠加 betaN，避免装完仍提示有更新
            if (patch == 0) {
                Matcher bm = Pattern.compile("(?i)beta\\s*(\\d*)").matcher(clean.substring(m.end()));
                if (bm.find()) {
                    String n = bm.group(1);
                    base += n.isEmpty() ? 1 : Math.min(99, Integer.parseInt(n));
                }
            }
            return base;
        } catch (Exception e) {
            return -1;
        }
    }

    /**
     * 从 /releases 返回的 JSON 数组里挑出版本号最高、带 .apk 附件的 Release。
     * 只跳过 draft；prerelease（beta）也参与挑选，保证测试版能直接推送到手机。
     */
    public static Release pickBest(String json) {
        try {
            JSONArray arr = new JSONArray(json);
            Release best = null;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null || o.optBoolean("draft", false)) continue;
                String tag = o.optString("tag_name", "");
                int ver = parseVersion(tag);
                if (ver < 0) continue;
                String apkUrl = apkUrlOf(o);
                if (apkUrl.isEmpty()) continue;
                String body = o.optString("body", "");
                Release r = new Release();
                r.tag = tag;
                r.version = ver;
                r.apkUrl = apkUrl;
                r.sha = shaOf(body);
                r.notes = cleanNotes(body);
                if (best == null || r.version > best.version) best = r;
            }
            return best;
        } catch (Exception e) {
            return null;
        }
    }

    private static String apkUrlOf(JSONObject release) {
        JSONArray assets = release.optJSONArray("assets");
        if (assets == null) return "";
        for (int i = 0; i < assets.length(); i++) {
            JSONObject a = assets.optJSONObject(i);
            if (a == null) continue;
            String u = a.optString("browser_download_url", "");
            if (u.toLowerCase().endsWith(".apk")) return u;
        }
        return "";
    }

    private static String shaOf(String body) {
        Matcher m = Pattern.compile("SHA-256[:\\s]+([0-9a-fA-F]{64})").matcher(body);
        return m.find() ? m.group(1).toLowerCase() : "";
    }

    /** 更新公告清洗：去掉隐藏 SHA 校验行与 HTML 注释行。 */
    public static String cleanNotes(String body) {
        if (body == null) return "";
        StringBuilder sb = new StringBuilder();
        for (String line : body.split("\n")) {
            String t = line.trim();
            if (t.startsWith("<!--")) continue;
            if (t.contains("SHA-256")) continue;
            sb.append(line).append('\n');
        }
        return sb.toString().trim();
    }
}
