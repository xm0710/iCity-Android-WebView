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

    private UpdateChecker() {
    }

    public static class Release {
        public String tag = "";
        public int version = 0;
        public String apkUrl = "";
        public String notes = "";
        public String sha = "";
    }

    /** 版本串归一化为可比较整数：1.1 → 10100，1.2 → 10200，2.0 → 20000；解析失败 -1。 */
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
            return major * 10000 + minor * 100 + patch;
        } catch (Exception e) {
            return -1;
        }
    }

    /**
     * 从 /releases 返回的 JSON 数组里挑出版本号最高、带 .apk 附件的正式 Release。
     * 跳过 draft 与 prerelease。
     */
    public static Release pickBest(String json) {
        try {
            JSONArray arr = new JSONArray(json);
            Release best = null;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                if (o.optBoolean("draft", false)) continue;
                if (o.optBoolean("prerelease", false)) continue;
                String tag = o.optString("tag_name", "");
                int ver = parseVersion(tag);
                if (ver < 0) continue;

                JSONArray assets = o.optJSONArray("assets");
                String apkUrl = "";
                if (assets != null) {
                    for (int j = 0; j < assets.length(); j++) {
                        JSONObject a = assets.optJSONObject(j);
                        if (a == null) continue;
                        String u = a.optString("browser_download_url", "");
                        if (u.toLowerCase().endsWith(".apk")) {
                            apkUrl = u;
                            break;
                        }
                    }
                }
                if (apkUrl.isEmpty()) continue;

                String body = o.optString("body", "");
                String sha = "";
                Matcher sm = Pattern.compile("SHA-256[:\\s]+([0-9a-fA-F]{64})").matcher(body);
                if (sm.find()) sha = sm.group(1).toLowerCase();

                Release r = new Release();
                r.tag = tag;
                r.version = ver;
                r.apkUrl = apkUrl;
                r.sha = sha;
                r.notes = cleanNotes(body);
                if (best == null || r.version > best.version) best = r;
            }
            return best;
        } catch (Exception e) {
            return null;
        }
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
