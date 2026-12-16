package com.icity.app;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * B 类测试：读源码/资源做结构断言，守住「改了代码也不能违反」的项目约定。
 * 根目录从 -Dicity.root 取，默认当前目录。
 */
final class StaticGuardTest {

    private static final File ROOT = new File(System.getProperty("icity.root", "."));
    private static final String PKG = "java/com/icity/app/";

    private StaticGuardTest() {
    }

    static void run() {
        System.out.println("[B] StaticGuardTest");
        versionGuards();
        namingGuards();
        themeGuards();
        cardGuards();
        updateGuards();
        widgetGuards();
        releaseGuards();
    }

    // ---------- 版本 ----------
    private static void versionGuards() {
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String vName = attr(manifest, "android:versionName=\"([^\"]+)\"");
        String vCode = attr(manifest, "android:versionCode=\"([^\"]+)\"");
        Assert.ok("Manifest 有 versionName", vName != null);
        Assert.ok("versionName 格式合法", vName != null && vName.matches("\\d+\\.\\d+(\\.\\d+)?"));
        Assert.eq("build.sh 默认 VERSION_NAME 与 Manifest 一致",
                "VERSION_NAME:-" + vName, match(build, "VERSION_NAME:-[^}]*"));
        Assert.eq("build.sh 默认 VERSION_CODE 与 Manifest 一致",
                "VERSION_CODE:-" + vCode, match(build, "VERSION_CODE:-[^}]*"));
        Assert.ok("对应公告 v" + vName + "-changes.md 存在", new File(ROOT, "v" + vName + "-changes.md").isFile());
    }

    // ---------- 命名 ----------
    private static void namingGuards() {
        Assert.ok("strings.xml app_name = iCity安卓网页封装", read("res/values/strings.xml").contains(">iCity安卓网页封装<"));
        Assert.ok("Manifest 应用 label 引用 @string/app_name", read("AndroidManifest.xml").contains("android:label=\"@string/app_name\""));
        Assert.ok("设置页显示应用名", read("res/layout/activity_app_settings.xml").contains("iCity安卓网页封装"));
        Assert.ok("设置页页脚运行时带版本号", read(PKG + "AppSettingsActivity.java").contains("iCity安卓网页封装 "));
    }

    // ---------- 主题 / 去粉 / 原色 ----------
    private static void themeGuards() {
        Assert.ok("不存在 res/values-night", !new File(ROOT, "res/values-night").exists());
        String styles = read("res/values/styles.xml");
        Assert.ok("styles 两套主题都设 forceDarkAllowed=false",
                count(styles, "android:forceDarkAllowed\">false") >= 2 && !styles.contains("android:forceDarkAllowed\">true"));

        String main = read(PKG + "MainActivity.java");
        Assert.ok("MainActivity 关闭 WebView 算法暗化（FORCE_DARK_OFF）", main.contains("FORCE_DARK_OFF"));
        Assert.ok("MainActivity 关闭 algorithmic darkening", main.contains("setAlgorithmicDarkeningAllowed(false)"));
        Assert.ok("MainActivity 无 CSS 滤镜（hue-rotate）", !main.contains("hue-rotate"));
        Assert.ok("MainActivity 无 CSS 滤镜（sepia）", !main.contains("sepia("));
        Assert.ok("MainActivity 在 setContentView 前调用 ThemeManager.apply",
                before(main, "ThemeManager.apply(this)", "setContentView("));

        String settings = read(PKG + "AppSettingsActivity.java");
        Assert.ok("AppSettingsActivity 在 setContentView 前调用 ThemeManager.apply",
                before(settings, "ThemeManager.apply(this)", "setContentView("));

        String pink = "FDF3F6|FCE4EC|F48FB1|EC407A|F06292|E91E63|F8BBD0|FF80AB";
        Assert.ok("res/ 与 java/ 中无粉色遗留色值", !regexFound(pink, true, "res", "java"));
    }

    // ---------- 账号卡片 ----------
    private static void cardGuards() {
        String card = read(PKG + "AccountCardController.java");
        Assert.ok("展开后含「个人信息编辑」按钮", card.contains("\"个人信息编辑\""));
        Assert.ok("按钮走 extra open_profile_edit 通知首页跳转", card.contains("open_profile_edit"));
        Assert.ok("已移除旧底部文案「编辑个人主页」", !card.contains("编辑个人主页"));

        String main = read(PKG + "MainActivity.java");
        Assert.ok("首页收到 open_profile_edit 打开 users/edit", main.contains("https://icity.ly/users/edit"));
        Assert.ok("首页地址为 https://icity.ly", main.contains("https://icity.ly"));
    }

    // ---------- 软件更新 ----------
    private static void updateGuards() {
        String repo = UpdateChecker.REPO;
        Assert.ok("REPO 为 GitHub owner/name", repo.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+"));
        Assert.ok("REPO 不含中文（GitHub 仓库名不支持）", !repo.matches(".*[^\\x00-\\x7F].*"));
        Assert.ok("RELEASES_API 指向 api.github.com 且带 REPO", UpdateChecker.RELEASES_API
                .equals("https://api.github.com/repos/" + repo + "/releases?per_page=20"));
        String readme = read("README.md");
        Assert.ok("README 仓库地址与 REPO 一致", readme.contains("github.com/" + repo));
        Assert.ok("README 更新检查地址与 REPO 一致", readme.contains("api.github.com/repos/" + repo + "/releases"));

        String manifest = read("AndroidManifest.xml");
        Assert.ok("Manifest 声明 REQUEST_INSTALL_PACKAGES", manifest.contains("REQUEST_INSTALL_PACKAGES"));
        Assert.ok("Manifest 注册 UpdateFileProvider（updatefile / grantUriPermissions）",
                manifest.contains("UpdateFileProvider")
                        && manifest.contains("com.icity.app.updatefile")
                        && manifest.contains("grantUriPermissions=\"true\""));

        String provider = read(PKG + "UpdateFileProvider.java");
        Assert.ok("更新包文件名固定 icity.apk", provider.contains("\"icity.apk\""));

        String updater = read(PKG + "Updater.java");
        Assert.ok("下载前校验 SHA-256", before(updater, "sha256(", "install(activity"));
        Assert.ok("校验不等则中止安装（抛出/返回）",
                updater.contains("actual.equalsIgnoreCase(rel.sha)") || updater.contains("equalsIgnoreCase(rel.sha)"));
        Assert.ok("下载目录为 cacheDir/update，文件名为 icity.apk",
                provider.contains("getCacheDir(), \"update\"), APK_NAME") && provider.contains("APK_NAME = \"icity.apk\""));
        Assert.ok("启动静默检查限频 6 小时", updater.contains("6L * 60 * 60 * 1000"));
    }

    // ---------- 桌面小部件（RemoteViews 白名单） ----------
    private static final Set<String> RV_WHITELIST = new HashSet<String>(Arrays.asList(
            "FrameLayout", "LinearLayout", "RelativeLayout", "GridLayout", "ListView",
            "StackView", "ViewFlipper", "ImageView", "TextView", "TextClock", "Button",
            "ImageButton", "ProgressBar", "Chronometer", "AdapterViewFlipper", "GridView"));

    private static void widgetGuards() {
        String[] layouts = {
                "res/layout/widget_layout.xml", "res/layout/widget_layout_light.xml",
                "res/layout/widget_gxt_layout.xml", "res/layout/widget_gxt_layout_light.xml"};
        for (String path : layouts) {
            String xml = read(path);
            Set<String> tags = new HashSet<String>();
            Matcher m = Pattern.compile("<([A-Za-z][A-Za-z0-9_.]*)").matcher(xml);
            while (m.find()) tags.add(m.group(1));
            tags.remove("?xml");
            boolean allAllowed = true;
            String bad = "";
            for (String t : tags) {
                if (!RV_WHITELIST.contains(t)) {
                    allAllowed = false;
                    bad += t + " ";
                }
            }
            Assert.ok(path + " 只用 RemoteViews 白名单控件" + (bad.isEmpty() ? "" : "（越界：" + bad.trim() + "）"), allAllowed);
            Assert.ok(path + " 嵌套深度 ≤ 10", depth(xml) <= 10);
            Assert.ok(path + " 不含 include/merge", !xml.contains("<include") && !xml.contains("<merge"));
        }
        Assert.ok("widget_info.xml 不含 targetCell（Android 12+ 兼容坑）", !read("res/xml/widget_info.xml").contains("targetCell"));
    }

    // ---------- 发版流程 / 公告 ----------
    private static void releaseGuards() {
        String wf = read(".github/workflows/release-apk.yml");
        Assert.ok("workflow 由 v* tag 触发", wf.contains("tags:") && wf.contains("- 'v*'"));
        Assert.ok("workflow SHA 注释单行输出（不拆行）", wf.contains("printf '\\n<!-- APK SHA-256: %s -->\\n' \"$SHA\""));
        Assert.ok("workflow 上传 icity.apk", wf.contains("icity.apk"));
        Assert.ok("workflow 权限 contents: write", wf.contains("contents: write"));

        String changes = read("v1.1-changes.md");
        Assert.ok("公告无表格（不用 | 行）", !regexFound("^\\s*\\|", false, "v1.1-changes.md"));
        Assert.ok("公告无裸 SHA-256（64 位十六进制只在注释行）", !regexFound("(?<!SHA-256: )[0-9a-f]{64}", false, "v1.1-changes.md"));
        Assert.ok(".gitignore 不忽略 debug.keystore", !read(".gitignore").contains("*.keystore") && new File(ROOT, "debug.keystore").isFile());
    }

    // ---------- 工具 ----------
    private static String read(String rel) {
        try {
            return new String(Files.readAllBytes(new File(ROOT, rel).toPath()), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new RuntimeException("读不到文件: " + rel, e);
        }
    }

    private static String attr(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private static String match(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m.group() : "<not-found>";
    }

    private static int count(String text, String needle) {
        int n = 0;
        for (int i = text.indexOf(needle); i >= 0; i = text.indexOf(needle, i + 1)) n++;
        return n;
    }

    private static boolean before(String text, String a, String b) {
        int i = text.indexOf(a);
        int j = text.indexOf(b);
        return i >= 0 && j >= 0 && i < j;
    }

    /** 在若干相对路径（目录递归）里找正则。 */
    private static boolean regexFound(String regex, boolean ignoreCase, String... paths) {
        Pattern p = Pattern.compile(regex,
                Pattern.MULTILINE | (ignoreCase ? Pattern.CASE_INSENSITIVE : 0));
        for (String path : paths) {
            if (walk(new File(ROOT, path), p)) return true;
        }
        return false;
    }

    private static boolean walk(File f, Pattern p) {
        if (f.isDirectory()) {
            File[] cs = f.listFiles();
            if (cs != null) {
                for (File c : cs) if (walk(c, p)) return true;
            }
            return false;
        }
        if (!f.isFile()) return false;
        String name = f.getName().toLowerCase();
        if (!(name.endsWith(".java") || name.endsWith(".xml"))) return false;
        try {
            String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            return p.matcher(s).find();
        } catch (Exception e) {
            return false;
        }
    }

    /** XML 里控件的最大嵌套深度（看开/闭标签，自闭合不计）。 */
    private static int depth(String xml) {
        return scanDepth(xml);
    }

    private static int scanDepth(String xml) {
        int d = 0, max = 0;
        Matcher m = Pattern.compile("<(/?)([A-Za-z][A-Za-z0-9_.]*)([^>]*)>").matcher(xml);
        while (m.find()) {
            String tag = m.group(2);
            if (tag.equals("?xml")) continue;
            boolean closing = "/".equals(m.group(1));
            boolean selfClose = m.group(3).trim().endsWith("/");
            if (closing) {
                d = Math.max(0, d - 1);
            } else if (!selfClose) {
                d++;
                if (d > max) max = d;
            }
        }
        return max;
    }
}
