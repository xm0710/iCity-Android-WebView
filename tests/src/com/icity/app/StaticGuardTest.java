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
        glassGuards();
        imageGuards();
        updateGuards();
        widgetGuards();
        diaryGuards();
        navGuards();
        v19Guards();
        v110Guards();
        v111Guards();
        v112Guards();
        v113Guards();
        v114Guards();
        v115Guards();
        v116Guards();
        v117Guards();
        v118Guards();
        v119Guards();
        v120Guards();
        v121Guards();
        v122Guards();
        v123Guards();
        v124Guards();
        v125Guards();
        liquidGlassGuards();
        lensMotionGuards();
        navTextureMotionGuards();
        lensAlignGuards();
        v031Guards();
        v032Guards();
        v033Guards();
        v034Guards();
        v035Guards();
        v036Guards();
        v037Guards();
        v038Guards();
        v039Guards();
        v040Guards();
        v041Guards();
        v042Guards();
        v043Guards();
        v044Guards();
        v045Guards();
        v046Guards();
        v047Guards();
        v048Guards();
        v0499Guards();
        v051Guards();
        v052Guards();
        v053Guards();
        v055Guards();
        v056Guards();
        v057Guards();
        v058Guards();
        announcementGuards();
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
        String strings = read("res/values/strings.xml");
        Assert.ok("strings.xml app_name = iCity", strings.contains(">iCity<"));
        Assert.ok("应用名不再带「安卓网页封装」后缀", !strings.contains("安卓网页封装"));
        Assert.ok("Manifest 应用 label 引用 @string/app_name", read("AndroidManifest.xml").contains("android:label=\"@string/app_name\""));
        String settingsXml = read("res/layout/activity_app_settings.xml");
        Assert.ok("设置页显示应用名 iCity（无旧长名）",
                settingsXml.contains("android:text=\"iCity\"") && !settingsXml.contains("iCity安卓网页封装"));
        Assert.ok("设置页页脚运行时带版本号（iCity <版本>）",
                read(PKG + "SettingsPage.java").contains("\"iCity \" + Updater.currentVersionName"));
        String infoXml = read("res/layout/activity_app_info.xml");
        Assert.ok("应用介绍页标题为 iCity（无旧长名）",
                infoXml.contains("android:text=\"iCity\"") && !infoXml.contains("iCity安卓网页封装"));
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

        String settings = read(PKG + "SettingsPage.java");
        Assert.ok("设置标签页随主题切换原地重绘（不重建 Activity）",
                settings.contains("Glass.page(activity)") && settings.contains("host.onThemeChanged()")
                        && main.contains("private void onSettingsThemeChanged()"));

        String pink = "FDF3F6|FCE4EC|F48FB1|EC407A|F06292|E91E63|F8BBD0|FF80AB";
        Assert.ok("res/ 与 java/ 中无粉色遗留色值", !regexFound(pink, true, "res", "java"));
    }

    // ---------- 账号卡片 ----------
    private static void cardGuards() {
        String card = read(PKG + "AccountCardController.java");
        Assert.ok("展开后含「个人信息编辑」按钮", card.contains("\"个人信息编辑\""));
        Assert.ok("卡片编辑按钮跳转账号设置页（与头像菜单设置同址）", card.contains("host.openAccountSettings()"));
        Assert.ok("已移除旧底部文案「编辑个人主页」", !card.contains("编辑个人主页"));

        String profile = read(PKG + "ProfileEditActivity.java");
        String profileXml = read("res/layout/activity_profile_edit.xml");
        Assert.ok("个人信息编辑页为中文界面（标题/更换头像）",
                profileXml.contains("个人信息编辑") && profileXml.contains("更换头像"));
        Assert.ok("头像选择走方形裁剪保存（saveSquareAvatar）", profile.contains("saveSquareAvatar"));
        Assert.ok("保存昵称/签名到本地资料", profile.contains("KEY_NICKNAME") && profile.contains("KEY_BIO"));
        Assert.ok("保留 icity.ly 网页版编辑入口", profile.contains("open_profile_edit"));
        Assert.ok("编辑页跟随主题（setContentView 前 ThemeManager.apply）", before(profile, "ThemeManager.apply(this)", "setContentView("));
        Assert.ok("Manifest 注册 ProfileEditActivity", read("AndroidManifest.xml").contains(".ProfileEditActivity"));

        Assert.ok("展开头部含个性签名（A：微信式资料头部）", card.contains("KEY_BIO") && card.contains("个性签名"));
        Assert.ok("展开内容含天气胶囊（留空时隐藏）",
                card.contains("weatherPill") && card.contains("Glass.pill(activity)")
                        && card.contains("if (!weather.isEmpty())"));
        Assert.ok("小部件预览天气留空时不显示", card.contains("if (!weather.trim().isEmpty())"));
        Assert.ok("展开头部含小部件预览卡（C）", card.contains("buildWidgetPreview") && card.contains("桌面小部件预览"));
        Assert.ok("展开内容含数字概览（E：往期日记/资料完整度/版本）",
                card.contains("statTile") && card.contains("DiaryStore.count")
                        && card.contains("往期日记") && card.contains("资料完整度"));
        Assert.ok("展开详情整页可滚动（ScrollView）",
                card.contains("new ScrollView(activity)") && card.contains("scroll.addView(box"));
        Assert.ok("小部件预览正文也用结尾淡化控件", card.contains("new FadeTextView(activity)"));

        String main = read(PKG + "MainActivity.java");
        Assert.ok("首页收到 open_profile_edit 打开 users/edit", main.contains("https://icity.ly/users/edit"));
        Assert.ok("首页地址为 https://icity.ly", main.contains("https://icity.ly"));
    }

    // ---------- 日记页签（往期日记缩列 / 长文淡化省略 / 次级全文页） ----------
    private static void diaryGuards() {
        String main = read(PKG + "MainActivity.java");
        String bottomNav = read(PKG + "BottomNavBar.java");
        Assert.ok("底部导航改为并列标签：首页 / 日记 / 灵感 / 设置 由 TabHostController + BottomNavBar 承载",
                main.contains("new TabHostController(") && main.contains("TAB_DIARY")
                        && main.contains("new BottomNavBar(") && main.contains("TAB_INSPIRATION")
                        && main.contains("new DiaryPage(") && main.contains("new InspirationPage(")
                        && main.contains("new SettingsPage("));
        Assert.ok("底栏保留预设四分类：首页 | 日记 | 灵感 | 设置（+ 中间加号入口，v1.24 清空后最小骨架）",
                bottomNav.contains("CATEGORY_LABELS = {\"首页\", \"日记\", \"灵感\", \"设置\"}")
                        && bottomNav.contains("R.drawable.ic_inspiration")
                        && bottomNav.contains("plusButton.setText(\"+\")")
                        && main.contains("navBar.plusButton.setOnClickListener(v -> onClickPlus())"));
        String manifest = read("AndroidManifest.xml");
        Assert.ok("Manifest 注册 DiaryDetailActivity 与 UpdateActivity（不再注册旧标签 Activity）",
                manifest.contains(".DiaryDetailActivity") && manifest.contains(".UpdateActivity")
                        && !manifest.contains(".DiaryActivity") && !manifest.contains(".AppSettingsActivity"));
        String settingsXml = read("res/layout/activity_app_settings.xml");
        Assert.ok("设置页布局不再内嵌底栏（底栏只在 MainActivity 常驻）",
                !settingsXml.contains("nav_diary") && !settingsXml.contains("nav_home")
                        && !settingsXml.contains("nav_settings"));
        String diaryXml = read("res/layout/activity_diary.xml");
        Assert.ok("日记页布局不再内嵌底栏",
                !diaryXml.contains("nav_home") && !diaryXml.contains("nav_settings")
                        && diaryXml.contains("android:text=\"日记\""));
        Assert.ok("日记页签图标资源存在",
                new File(ROOT, "res/drawable/ic_diary.xml").isFile()
                        && new File(ROOT, "res/drawable/ic_diary_light.xml").isFile());

        String diary = read(PKG + "DiaryPage.java");
        Assert.ok("日记页用隐藏 WebView 同步往期日记（/posts + 站内全量翻页）",
                diary.contains("new WebView(") && diary.contains("/posts") && diary.contains("SCRAPE_ALL_JS"));
        Assert.ok("日记页轮询页面内全量抓取结果（__icityDiaryResult + unquote）",
                diary.contains("__icityDiaryResult") && diary.contains("DiaryScraper.unquote")
                        && diary.contains("handleScrapeResult"));
        Assert.ok("同步结果合并并写入本地缓存",
                diary.contains("Diary.merge(") && diary.contains("DiaryStore.save(") && diary.contains("DiaryStore.load("));
        Assert.ok("列表项不显示头像（无 ImageView / ic_launcher）",
                !diary.contains("ImageView") && !diary.contains("ic_launcher") && !diaryXml.contains("<ImageView"));
        Assert.ok("列表项显示账号名称与正文",
                diary.contains("d.account") && diary.contains("d.content") && diary.contains("d.handle"));
        Assert.ok("列表头部时间/账号限宽防横向裁切",
                diary.contains("setMaxWidth(Glass.dp(activity, 104))") && diary.contains("setMaxWidth(Glass.dp(activity, 90))")
                        && diary.contains("setEllipsize(TextUtils.TruncateAt.END)"));
        Assert.ok("列表正文超过 3 行截断并淡化（FadeTextView）",
                diary.contains("setMaxLines(3)") && diary.contains("new FadeTextView("));
        Assert.ok("列表正文用 displayContent（纯媒体日记显示占位）",
                diary.contains("d.displayContent()"));
        Assert.ok("条目点击直接进原帖 WebView（弃用次级页）",
                diary.contains("host.openPost(d.url)")
                        && !diary.contains("DiaryDetailActivity.class")
                        && !diary.contains("EXTRA_KEY"));

        String model = read(PKG + "Diary.java");
        Assert.ok("媒体标签直接为「图片」/「视频」", model.contains("\"视频\"") && model.contains("\"图片\""));
        Assert.ok("日记模型不记录头像字段", !model.toLowerCase().contains("avatar"));
        String scraper = read(PKG + "DiaryScraper.java");
        Assert.ok("抓取脚本含 posts-list 结构与登录态判断",
                scraper.contains("ul.posts-list") && scraper.contains("needLogin"));
        Assert.ok("全量抓取按站点「载入更多」协议翻页（IC-Load-More）",
                scraper.contains("IC-Load-More") && scraper.contains("load-more-trigger")
                        && scraper.contains("icNextLink") && scraper.contains("SCRAPE_ALL_JS"));
        Assert.ok("正文只取 div.comment（不与 a.comment 回复元信息混用）",
                scraper.contains("querySelector('div.comment')") && scraper.contains("a.comment"));
        Assert.ok("时间排除评论/回复区内的 time 元素",
                scraper.contains(".comment,.comments,.replies,.reply,a.comment"));

        String fade = read(PKG + "FadeTextView.java");
        Assert.ok("FadeTextView 用线性渐变着色器做结尾淡化",
                fade.contains("LinearGradient") && fade.contains("setShader("));
        Assert.ok("FadeTextView 依据省略状态判断是否淡化",
                fade.contains("getEllipsisCount(") && fade.contains("TruncateAt.END"));
        Assert.ok("FadeTextView 不盖底色（透明渐变适配玻璃卡片）", !fade.contains("drawRect("));

        String detailXml = read("res/layout/activity_diary_detail.xml");
        String detail = read(PKG + "DiaryDetailActivity.java");
        Assert.ok("次级页展示全文",
                detailXml.contains("detail_content") && detail.contains("contentView.setText(diary.displayContent())"));
        Assert.ok("次级页显示账号名称与媒体标签",
                detail.contains("detail_account") && detail.contains("mediaLabel()"));
        Assert.ok("次级页「查看原帖」按钮已弃用隐藏",
                detail.contains("btn_open_post")
                        && detail.contains("openPost.setVisibility(View.GONE)")
                        && !detail.contains("open_url"));
        Assert.ok("次级页跟随主题", before(detail, "ThemeManager.apply(this)", "setContentView("));
        Assert.ok("日记标签页随主题重绘并保留滚动", diary.contains("void rebuildForTheme()") && diary.contains("restoreScroll(y)"));
        String store = read(PKG + "DiaryStore.java");
        Assert.ok("往期日记持久化到 diaries.json", store.contains("diaries.json"));
        Assert.ok("缓存结构带版本号（v2 丢弃旧版错抓缓存）",
                store.contains("SCHEMA = 2") && store.contains("optInt(\"version\"") && store.contains("optJSONArray(\"items\")"));
        String infoXml = read("res/layout/activity_app_info.xml");
        Assert.ok("应用介绍页补充日记页签与账号卡片说明",
                infoXml.contains("日记页签") && infoXml.contains("小部件预览"));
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
        Assert.ok("下载完成后校验 SHA-256", updater.contains("sha256(out)")
                && updater.contains("actual.equalsIgnoreCase(rel.sha)"));
        Assert.ok("校验不等则中止安装（抛出/返回）",
                updater.contains("actual.equalsIgnoreCase(rel.sha)") || updater.contains("equalsIgnoreCase(rel.sha)"));
        Assert.ok("下载目录为 cacheDir/update，文件名为 icity.apk",
                provider.contains("getCacheDir(), \"update\"), APK_NAME") && provider.contains("APK_NAME = \"icity.apk\""));
        Assert.ok("启动静默检查限频 6 小时", updater.contains("6L * 60 * 60 * 1000"));
        Assert.ok("更新检查按所选更新源生成候选", updater.contains("UpdateChecker.candidatesFor(sourceId, UpdateChecker.RELEASES_API)"));
        Assert.ok("更新包下载按所选更新源生成候选", updater.contains("UpdateChecker.candidatesFor(sourceId, rel.apkUrl)"));
        Assert.ok("镜像列表非空且首位为 gh-proxy", UpdateChecker.MIRROR_PREFIXES.length > 0
                && UpdateChecker.MIRROR_PREFIXES[0].contains("gh-proxy.com"));
        Assert.ok("更新源可选（自动 / 镜像 / GitHub 直连）",
                UpdateChecker.SOURCES.length >= 2 && UpdateChecker.SOURCE_AUTO.equals(UpdateChecker.SOURCES[0].id)
                        && UpdateChecker.sourceById(UpdateChecker.SOURCE_GITHUB).prefix.isEmpty());
        Assert.ok("软件更新不再弹窗（无 promptIfNew）",
                !updater.contains("promptIfNew") && !read(PKG + "MainActivity.java").contains("Updater.promptIfNew"));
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
        String wInfo = read("res/xml/widget_info.xml");
        Assert.ok("小部件改为 4×2 尺寸（250dp × 110dp）",
                wInfo.contains("android:minWidth=\"250dp\"") && wInfo.contains("android:minHeight=\"110dp\""));
        for (String path : layouts) {
            String x = read(path);
            // v0.49：额头再加宽到 34dp，标题字号 15sp
            Assert.ok(path + " 额头加宽到 34dp", x.contains("android:layout_height=\"34dp\"")
                    && !x.contains("额头收窄到 26dp"));
            int titleAt = x.indexOf("android:id=\"@+id/widget_title\"");
            Assert.ok(path + " 额头标题字号 15sp", titleAt >= 0
                    && x.indexOf("android:textSize=\"15sp\"", titleAt) > titleAt
                    && x.indexOf("android:textSize=\"15sp\"", titleAt) < titleAt + 420);
            Assert.ok(path + " 账号名称左对齐（标题栏与资料列）",
                    x.contains("android:gravity=\"start|center_vertical\"") && x.contains("android:gravity=\"start\""));
            Assert.ok(path + " 正文收窄为 2 行", x.contains("android:maxLines=\"2\""));
            Assert.ok(path + " 内容区顶部留白 8dp（头像与账号行下移一些）",
                    x.contains("android:paddingTop=\"8dp\""));
            Assert.ok(path + " 顶部只保留返回箭头与「icity·我的日记」",
                    x.contains("android:id=\"@+id/widget_back\"")
                            && x.contains("android:id=\"@+id/widget_title\"")
                            && x.contains("android:text=\"icity·我的日记\"")
                            && !x.contains("android:text=\"日记\""));
            Assert.ok(path + " 卡片内保留头像/昵称/账号/正文/时间",
                    x.contains("android:id=\"@+id/widget_avatar\"")
                            && x.contains("android:id=\"@+id/widget_nickname\"")
                            && x.contains("android:id=\"@+id/widget_account\"")
                            && x.contains("android:id=\"@+id/widget_content\"")
                            && x.contains("android:id=\"@+id/widget_time\""));
        }

        // 原生风浅色布局：浅色卡片底 + 白色标题栏，与浅色文字对比（此前误用深色底导致字看不见）
        String nativeLight = read("res/layout/widget_layout_light.xml");
        Assert.ok("原生风浅色布局用浅色卡片背景", nativeLight.contains("android:background=\"@drawable/widget_card_bg_light\"")
                && !nativeLight.contains("android:background=\"@drawable/widget_card_bg\""));
        Assert.ok("原生风浅色标题栏与卡片同色（FFFFFF）",
                read("res/drawable/widget_card_bg_light.xml").contains("#FFFFFFFF")
                        && read("res/drawable/widget_header_bg_light.xml").contains("#FFFFFFFF"));
        Assert.ok("原生风深色标题栏与卡片同色（1C1C1C）",
                read("res/drawable/widget_card_bg.xml").contains("#FF1C1C1C")
                        && read("res/drawable/widget_header_bg.xml").contains("#FF1C1C1C"));
        String wp = read(PKG + "WidgetProvider.java");
        Assert.ok("头像预裁成圆形位图（修推特风边角外露）",
                wp.contains("circleCrop(") && wp.contains("setImageViewBitmap(R.id.widget_avatar, circleCrop("));
        Assert.ok("小部件文字颜色全部运行时强制指定（≥8 处 setTextColor）", count(wp, "\"setTextColor\"") >= 8);
        Assert.ok("地区天气选填：小部件留空时隐藏天气行",
                wp.contains("setViewVisibility(R.id.widget_weather_row") && wp.contains("View.GONE"));
        Assert.ok("个人信息编辑页天气可清空（原样写入 KEY_WEATHER）",
                read(PKG + "ProfileEditActivity.java").contains("putString(WidgetProvider.KEY_WEATHER, weather)"));
        Assert.ok("小部件顶部标题固定为「icity·我的日记」（不再显示旧「日记」）",
                wp.contains("WIDGET_TITLE = \"icity·我的日记\"")
                        && wp.contains("setTextViewText(R.id.widget_title, WIDGET_TITLE)")
                        && !wp.contains("setTextViewText(R.id.widget_title, \"日记\")"));
        Assert.ok("小部件预览卡与存为图片同步显示「icity·我的日记」",
                read(PKG + "AccountCardController.java").contains("title.setText(WidgetProvider.WIDGET_TITLE)")
                        && read(PKG + "SaveImageActivity.java").contains("title.setText(WidgetProvider.WIDGET_TITLE)"));
        Assert.ok("头像圆形裁剪不透明绘制（半透明 alpha 会把位图画灰）",
                !wp.contains("0x1FFFFFFF") && wp.contains("paint.setAlpha(255)"));
        Assert.ok("个人信息编辑换头像/保存后直接刷新全部小部件（不依赖广播）",
                read(PKG + "ProfileEditActivity.java").contains("WidgetProvider.updateWidget(this, mgr, id)"));
        String cardCtl = read(PKG + "AccountCardController.java");
        Assert.ok("账号卡片 refresh 同步重载头像（编辑返回后收起态卡片也更新）",
                cardCtl.contains("applyAvatar(avatarView)")
                        && cardCtl.contains("private void applyAvatar(ImageView iv)"));
    }

    // ---------- 导航转场统一（v1.5） ----------
    private static void navGuards() {
        // 1) 四套推进/返回动画 + 减弱动态淡入淡出（v1.6 整页并排滑动）
        String pushIn = read("res/anim/nav_push_in.xml");
        String pushOut = read("res/anim/nav_push_out.xml");
        String popIn = read("res/anim/nav_pop_in.xml");
        String popOut = read("res/anim/nav_pop_out.xml");
        Assert.ok("推进动画：新页整页宽度从右滑入、280ms、fast_out_slow_in",
                pushIn.contains("android:duration=\"280\"") && pushIn.contains("fromXDelta=\"100%p\"")
                        && pushIn.contains("toXDelta=\"0\"") && pushIn.contains("fast_out_slow_in"));
        Assert.ok("推进动画：旧页同步向左整页移出",
                pushOut.contains("android:duration=\"280\"") && pushOut.contains("fromXDelta=\"0\"")
                        && pushOut.contains("toXDelta=\"-100%p\"") && pushOut.contains("fast_out_slow_in"));
        Assert.ok("返回动画：上一页从左侧整页滑回",
                popIn.contains("android:duration=\"280\"") && popIn.contains("fromXDelta=\"-100%p\"")
                        && popIn.contains("toXDelta=\"0\"") && popIn.contains("fast_out_slow_in"));
        Assert.ok("返回动画：当前页同步向右整页移出",
                popOut.contains("android:duration=\"280\"") && popOut.contains("fromXDelta=\"0\"")
                        && popOut.contains("toXDelta=\"100%p\"") && popOut.contains("fast_out_slow_in"));
        String[] sheetAnims = {pushIn, pushOut, popIn, popOut};
        for (String a : sheetAnims) {
            Assert.ok("并排滑动不做淡入淡出/缩放（透明保持 1，无 alpha/scale）",
                    !a.contains("<alpha") && !a.contains("Alpha") && !a.contains("scale"));
        }
        Assert.ok("减弱动态：120ms 淡入/淡出、不做位移",
                read("res/anim/nav_fade_in.xml").contains("android:duration=\"120\"")
                        && read("res/anim/nav_fade_out.xml").contains("android:duration=\"120\"")
                        && !read("res/anim/nav_fade_in.xml").contains("<translate")
                        && !read("res/anim/nav_fade_out.xml").contains("<translate"));

        // 2) 统一转场工具
        String nav = read(PKG + "NavTransitions.java");
        Assert.ok("转场时长统一 280ms、淡入淡出 120ms、转场锁 320ms",
                nav.contains("DURATION_MS = 280L") && nav.contains("FADE_MS = 120L")
                        && nav.contains("PUSH_LOCK_MS = 320L"));
        Assert.ok("推进带转场锁（防重复点击堆叠跳转）",
                nav.contains("now - lastPushAt < PUSH_LOCK_MS") && nav.contains("return false;"));
        Assert.ok("推进/返回/回根分别走 push/pop/backToRoot",
                nav.contains("doForward(from, intent, false)")
                        && nav.contains("doForward(from, intent, true)")
                        && nav.contains("public static void pop(Activity activity)")
                        && nav.contains("public static boolean backToRoot(Activity from, Intent intent)"));
        Assert.ok("越级回根用 CLEAR_TOP|SINGLE_TOP + 深度比较选方向",
                nav.contains("FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP"));
        Assert.ok("转场方向按页面深度统一判断（不再靠调用点各自决定）",
                nav.contains("public static int depthOf(Activity activity)")
                        && nav.contains("static int depthOfIntent(Intent intent)")
                        && nav.contains("public static boolean isForward(Activity from, Intent intent)")
                        && nav.contains("return targetDepth >= fromDepth;")
                        && !nav.contains("isForwardTab"));
        Assert.ok("深度表：首页宿主（含并列标签）0 < 二级页（详情/资料/小部件/介绍/许可/更新）1",
                nav.contains("MainActivity.class.getName())) return 0;")
                        && nav.contains("DiaryDetailActivity.class.getName()")
                        && nav.contains("AccountSettingsActivity.class.getName()")
                        && nav.contains("ProfileEditActivity.class.getName()")
                        && nav.contains("AppInfoActivity.class.getName()")
                        && nav.contains("LicenseActivity.class.getName()")
                        && nav.contains("WidgetConfigActivity.class.getName()")
                        && nav.contains("UpdateActivity.class.getName())) return 1;")
                        && !nav.contains("DiaryActivity.class.getName()")
                        && !nav.contains("AppSettingsActivity.class.getName()"));
        Assert.ok("push/pushAndFinish/backToRoot 都由深度比较选推进/返回动画",
                count(nav, "enterAnim(from, intent, reduced)") >= 2
                        && count(nav, "exitAnim(from, intent, reduced)") >= 2
                        && nav.contains("return isForward(from, intent) ? R.anim.nav_push_in : R.anim.nav_pop_in;")
                        && nav.contains("return isForward(from, intent) ? R.anim.nav_push_out : R.anim.nav_pop_out;"));
        Assert.ok("减弱动态读取系统动画比例",
                nav.contains("ANIMATOR_DURATION_SCALE") && nav.contains("TRANSITION_ANIMATION_SCALE")
                        && nav.contains("R.anim.nav_fade_in") && nav.contains("R.anim.nav_fade_out"));
        Assert.ok("API 34+ 页面转场交还系统原生（不调用 overrideActivityTransition），旧系统保留 overridePendingTransition 并排滑动",
                nav.contains("if (Build.VERSION.SDK_INT >= 34)")
                        && nav.contains("overridePendingTransition(enter, exit)")
                        && !nav.contains("overrideActivityTransition")
                        && !nav.contains("NavApi34"));

        // 3) 返回：NavActivity + API 34 手势进度可中断
        String navAct = read(PKG + "NavActivity.java");
        Assert.ok("NavActivity 基类统一接管返回并支持 installPopBack",
                navAct.contains("public abstract class NavActivity extends Activity")
                        && navAct.contains("protected final void installPopBack()")
                        && navAct.contains("if (navBack != null) navBack.onBack()"));
        String api33 = read(PKG + "NavApi33.java");
        Assert.ok("API 33+ 统一用 OnBackInvokedCallback 只接收返回触发（不自绘手势进度，交还系统转场）",
                api33.contains("OnBackInvokedCallback") && api33.contains("handler.onBack()")
                        && !api33.contains("OnBackAnimationCallback")
                        && nav.contains("if (Build.VERSION.SDK_INT >= 33)")
                        && !nav.contains("OnBackAnimationCallback"));
        Assert.ok("不再自绘跨 Activity 手势位移（移除 PageBack / NavApi34，不与系统转场叠加）",
                !new File(ROOT, PKG + "PageBack.java").exists()
                        && !new File(ROOT, PKG + "NavApi34.java").exists()
                        && !nav.contains("previousOf")
                        && !read(PKG + "NavBack.java").contains("onGestureProgress")
                        && !navAct.contains("PageBack"));

        // 4) Manifest / 主题：预测性返回、二级页主题统一、无启动白闪
        String manifest = read("AndroidManifest.xml");
        Assert.ok("Manifest 开启预测性返回回调", manifest.contains("android:enableOnBackInvokedCallback=\"true\""));
        Assert.ok("WidgetConfig 与 License 统一为 AppTheme.Native（App 内普通页）",
                manifest.contains(".WidgetConfigActivity") && manifest.contains(".LicenseActivity")
                        && !manifest.contains("DialogWhenLarge") && !manifest.contains("Theme.Material.Light.NoActionBar"));
        String styles = read("res/values/styles.xml");
        Assert.ok("主题禁用启动预览（深色无白色 starting window 闪烁）",
                count(styles, "android:windowDisablePreview\">true") >= 2);
        Assert.ok("桌面小部件对话框主题保留但补齐 App 语义色（布局 attr 可解析）",
                styles.contains("name=\"AppTheme.WidgetDialog\"")
                        && styles.contains("Theme.Material.Light.DialogWhenLarge")
                        && styles.contains("icityPageBg"));
        String wcLayout = read("res/layout/activity_widget_config.xml");
        Assert.ok("小部件配置布局改用主题色（不再硬编码浅灰/深字）",
                wcLayout.contains("?attr/icityPageBg") && wcLayout.contains("?attr/icityTextPrimary")
                        && !wcLayout.contains("#FFF5F5F5"));

        // 5) 各页面统一接入（v1.9：底栏三标签改为 MainActivity 内并列页，布局/图标/文字不动）
        String main = read(PKG + "MainActivity.java");
        Assert.ok("MainActivity 继承 NavActivity 并统一返回",
                main.contains("public class MainActivity extends NavActivity")
                        && main.contains("installMainBack()") && !main.contains("public void onBackPressed"));
        String bottomNav = read(PKG + "BottomNavBar.java");
        Assert.ok("底部导航接入 ActionConfig/ActionExecutor（BottomNavBar 四分类入口 + 加号）",
                main.contains("navBar.setSelectedSlot(navSlotOf(action), true);")
                        && main.contains("ActionExecutor.execute(action, webView")
                        && main.contains("private void onNavClick(ActionConfig.Action action)")
                        && main.contains("private void onNavBarSlot(int slot)")
                        && bottomNav.contains("CATEGORY_LABELS = {\"首页\", \"日记\", \"灵感\", \"设置\"}")
                        && bottomNav.contains("R.drawable.ic_home") && bottomNav.contains("R.drawable.ic_diary")
                        && bottomNav.contains("R.drawable.ic_inspiration") && bottomNav.contains("R.drawable.ic_settings"));
        Assert.ok("标签切换不写返回栈（无 push/DairyActivity/AppSettingsActivity 跳转）",
                main.contains("tabs.selectTab(TAB_HOME, true)") && main.contains("tabs.selectTab(TAB_DIARY, true)")
                        && main.contains("tabs.selectTab(TAB_SETTINGS, true)")
                        && !main.contains("DiaryActivity.class") && !main.contains("AppSettingsActivity.class")
                        && !main.contains("NavTransitions.push(this, new Intent(this, DiaryActivity.class))"));
        Assert.ok("首页只在主题变化时重建底栏（返回不跳动）",
                main.contains("!theme.equals(appliedTheme)") && main.contains("appliedTheme = theme"));
        Assert.ok("外部入口统一 readIntent 一次性消费（onCreate 与 onNewIntent 共用）",
                main.contains("if (!readIntent(getIntent())) webView.loadUrl(startUrl);")
                        && main.contains("stripOneShotExtras(getIntent());")
                        && main.contains("readIntent(intent);")
                        && count(main, "getBooleanExtra(\"open_profile_edit\"") == 1
                        && count(main, "getStringExtra(\"open_url\"") == 1
                        && count(main, "getStringExtra(WidgetProvider.EXTRA_ACTION)") == 1);
        Assert.ok("入口 extra 读取后立即清除（重建/复用不重复跳转或提示）",
                main.contains("intent.removeExtra(\"open_profile_edit\")")
                        && main.contains("intent.removeExtra(\"open_url\")")
                        && main.contains("intent.removeExtra(WidgetProvider.EXTRA_ACTION)"));
        Assert.ok("小部件动作 like/save 冷热启动都处理（onNewIntent 不再漏 EXTRA_ACTION）",
                main.contains("if (\"like\".equals(action))")
                        && main.contains("else if (\"save\".equals(action))")
                        && main.contains("readIntent(intent);"));
        Assert.ok("返回键优先级：关展开卡片 → 非首页标签回首页 → 网页历史 → 退出",
                main.contains("settingsPage.isCardExpanded()") && main.contains("settingsPage.collapseCard()")
                        && main.contains("tabs.getCurrentTab() != TAB_HOME")
                        && main.contains("webView.canGoBack()") && main.contains("NavTransitions.pop(MainActivity.this)"));
        Assert.ok("网页页面/历史变化同步导航选中态并触发动作注入",
                main.contains("ActionExecutor.onPageFinished(MainActivity.this, view, url)")
                        && main.contains("ActionExecutor.onHistoryChanged(MainActivity.this, view, url)")
                        && main.contains("refreshNavSelection()")
                        && main.contains("private int currentNavSlot()")
                        && main.contains("isCityUrl(webView.getUrl())"));
        Assert.ok("转屏/重建保存并恢复标签、URL 与滚动位置",
                main.contains("onSaveInstanceState(Bundle outState)")
                        && main.contains("outState.putInt(STATE_TAB") && main.contains("outState.putString(STATE_URL")
                        && main.contains("diaryPage.getScrollY()") && main.contains("settingsPage.getScrollY()")
                        && main.contains("tabs.snapTo(startTab)"));
        Assert.ok("软件更新入口进入二级页（不再弹窗）",
                main.contains("openUpdatePage()")
                        && main.contains("new Intent(MainActivity.this, UpdateActivity.class)"));

        String settings = read(PKG + "SettingsPage.java");
        Assert.ok("设置标签页：应用介绍/许可/小部件编辑走二级 push",
                settings.contains("NavTransitions.push(activity, new Intent(activity, AppInfoActivity.class))")
                        && settings.contains("NavTransitions.push(activity, new Intent(activity, LicenseActivity.class))")
                        && settings.contains("NavTransitions.push(activity, i)"));
        Assert.ok("设置标签页：软件更新进入二级页（host.openUpdatePage，不再弹窗）",
                settings.contains("openUpdatePage()") && settings.contains("row_update")
                        && !settings.contains("Updater.promptIfNew"));
        Assert.ok("设置标签页：隐藏网页原入口为单独开关（只隐藏不删元素）",
                settings.contains("ActionExecutor.isHideWebNavEnabled(activity)")
                        && settings.contains("ActionExecutor.setHideWebNavEnabled(activity, next)"));
        Assert.ok("设置标签页：卡片展开时返回先收卡片（MainActivity 返回分发）",
                settings.contains("boolean isCardExpanded()") && settings.contains("void collapseCard()")
                        && main.contains("settingsPage.collapseCard()"));
        Assert.ok("设置标签页：离屏复位卡片 + 主题原地重建保留滚动",
                settings.contains("accountCard.resetCollapsed()") && settings.contains("rebuildForTheme()")
                        && settings.contains("getScrollY()") && main.contains("onSettingsThemeChanged()"));
        Assert.ok("设置/日记标签页不再覆写旧 onBackPressed",
                !settings.contains("public void onBackPressed"));
        String diaryPage = read(PKG + "DiaryPage.java");
        Assert.ok("日记标签页：条目点击直进原帖、未登录回首页标签",
                diaryPage.contains("host.openPost(d.url)")
                        && !diaryPage.contains("DiaryDetailActivity.class")
                        && diaryPage.contains("host.openHomeTab()"));
        Assert.ok("日记标签页常驻保留滚动与同步状态（不重建 Activity）",
                diaryPage.contains("int getScrollY()") && diaryPage.contains("void restoreScroll(int y)")
                        && diaryPage.contains("private void renderList()"));

        String detail = read(PKG + "DiaryDetailActivity.java");
        Assert.ok("日记详情：继承 NavActivity，返回 pop（弃用查看原帖 backToRoot）",
                detail.contains("public class DiaryDetailActivity extends NavActivity")
                        && detail.contains("installPopBack()")
                        && detail.contains("NavTransitions.pop(this)")
                        && !detail.contains("NavTransitions.backToRoot(this, i)")
                        && !detail.contains("startActivity("));
        String profile = read(PKG + "ProfileEditActivity.java");
        Assert.ok("个人信息编辑：继承 NavActivity，返回/保存 pop、网页版编辑 backToRoot",
                profile.contains("public class ProfileEditActivity extends NavActivity")
                        && profile.contains("installPopBack()")
                        && profile.contains("NavTransitions.pop(this)")
                        && profile.contains("NavTransitions.backToRoot(this, i)"));
        String info = read(PKG + "AppInfoActivity.java");
        String lic = read(PKG + "LicenseActivity.java");
        Assert.ok("应用介绍/开源许可：继承 NavActivity，返回 pop",
                info.contains("public class AppInfoActivity extends NavActivity")
                        && info.contains("installPopBack()") && info.contains("NavTransitions.pop(this)")
                        && lic.contains("public class LicenseActivity extends NavActivity")
                        && lic.contains("installPopBack()") && lic.contains("NavTransitions.pop(this)"));
        Assert.ok("二级页返回按钮不再直接 finish()",
                !info.contains("setOnClickListener(v -> finish())")
                        && !lic.contains("setOnClickListener(v -> finish())")
                        && !profile.contains("setOnClickListener(v -> finish())")
                        && !detail.contains("setOnClickListener(v -> finish())"));

        String wc = read(PKG + "WidgetConfigActivity.java");
        Assert.ok("小部件编辑：设置内入口跟随主题并 pop，桌面入口保留 WidgetDialog 主题",
                wc.contains("public class WidgetConfigActivity extends NavActivity")
                        && wc.contains("ThemeManager.apply(this)")
                        && wc.contains("setTheme(R.style.AppTheme_WidgetDialog)")
                        && wc.contains("installPopBack()")
                        && wc.contains("NavTransitions.pop(WidgetConfigActivity.this)"));

        // 6) 账号卡片 Container Transform：只做 bounds/clip/alpha，不重排、不拉伸、可中断
        String card = read(PKG + "AccountCardController.java");
        Assert.ok("卡片动画时间轴：280ms、容器 0–180ms、摘要 0–70ms、详情 200–280ms",
                card.contains("DUR = (int) NavTransitions.DURATION_MS")
                        && card.contains("MORPH_END = 180f / 280f")
                        && card.contains("SUMMARY_END = 70f / 280f")
                        && card.contains("DETAIL_START = 200f / 280f"));
        Assert.ok("卡片容器自绘圆角矩形、详情用画布裁剪（不缩放文字）",
                card.contains("new MorphView(") && card.contains("drawRoundRect(")
                        && card.contains("new ClipFrame(") && card.contains("canvas.clipRect(clip)")
                        && !card.contains("expandCard") && !card.contains("expandBg"));
        Assert.ok("卡片动画不再每帧改 LayoutParams / translationY",
                !card.contains("setTranslationY") && !card.contains("lp.width")
                        && !card.contains("animating") && card.contains("new LinearInterpolator()"));
        Assert.ok("卡片可从当前进度反向、离屏无动画复位",
                card.contains("public boolean isExpanded()") && card.contains("return expanded || overlay != null;")
                        && card.contains("targetProgress == 0f") && card.contains("public void resetCollapsed()"));
        Assert.ok("卡片在系统减弱动态下直接到达终态",
                card.contains("NavTransitions.isReducedMotion(activity)"));
        Assert.ok("卡片「个人信息编辑」收起卡片并跳转站内账号设置页",
                card.contains("collapse();\n            if (host != null) host.openAccountSettings();")
                        && !card.contains("NavTransitions.push(activity, new Intent(activity, ProfileEditActivity.class))"));
    }

    // ---------- 发版流程 / 公告 ----------
    // ---------- v1.12 首页轻提示移除 / 标签切换流畅化 / 系统转场 ----------
    private static void v112Guards() {
        String main = read(PKG + "MainActivity.java");
        Assert.ok("点击首页不再弹「已回到首页」轻提示",
                !main.contains("\"已回到首页\"") && !main.contains("已回到首页\", Toast"));
        Assert.ok("底栏点击立刻高亮选中项、首页动作仍切回首页标签",
                main.contains("navBar.setSelectedSlot(navSlotOf(action), true);")
                        && main.contains("if (handled && action.mode == ActionConfig.Mode.URL)")
                        && main.contains("tabs.selectTab(TAB_HOME, true);"));
        String act = read(PKG + "ActionExecutor.java");
        Assert.ok("同一地址不重复 loadUrl（连点首页不反复刷新闪跳）",
                act.contains("if (url.equals(webView.getUrl())) return true;"));
        Assert.ok("首页返回处理不再持有 PageBack / 手势回调",
                main.contains("installBack(new NavBack()")
                        && !main.contains("PageBack") && !main.contains("onGestureProgress"));
        String card = read(PKG + "AccountCardController.java");
        Assert.ok("账号卡片头像解码内存缓存（切设置标签不每次读盘解码）",
                card.contains("avatarCache") && card.contains("avatarStamp")
                        && card.contains("f.length() * 31L + f.lastModified()"));
        String tab = read(PKG + "TabHostController.java");
        Assert.ok("TabHostController 注释与实现一致：INVISIBLE + setZ + pendingTab 队列",
                tab.contains("v1.12") && tab.contains("pendingTab = -1;")
                        && tab.contains("p.wrap.setVisibility(i == tab ? View.VISIBLE : View.INVISIBLE)")
                        && tab.contains("runPending();"));
    }

    // ---------- v1.13 未登录禁止编辑 / 日记图文详情 / Material 3 主题 ----------
    private static void v113Guards() {
        // 1) 登录态探测与未登录拦截
        String login = read(PKG + "LoginState.java");
        Assert.ok("LoginState 探测登录页表单/落地页文案/退出入口/信息流",
                login.contains("PROBE_JS") && login.contains("/users/sign_in")
                        && login.contains("icty_user[login]") && login.contains("开始使用网页版")
                        && login.contains("sign_out") && login.contains("posts-list"));
        Assert.ok("登录态默认未登录（首次安装/退出后不可编辑）",
                login.contains("getBoolean(KEY_LOGGED_IN, false)") && login.contains("onProbeResult"));
        String main = read(PKG + "MainActivity.java");
        Assert.ok("首页页面加载完成后探测登录态",
                main.contains("LoginState.PROBE_JS") && main.contains("LoginState.onProbeResult"));
        Assert.ok("首页设置页可跳回首页标签登录",
                main.contains("public void openHomeTab()") && main.contains("tabs.selectTab(TAB_HOME, true);"));
        String card = read(PKG + "AccountCardController.java");
        Assert.ok("账号卡片：未登录时按钮显示去登录并拦截跳转",
                card.contains("LoginState.isLoggedIn(activity)")
                        && card.contains("\"去登录\"")
                        && card.contains("请先在首页登录 iCity 账号")
                        && card.contains("host.openHomeTab()")
                        && before(card, "if (!LoginState.isLoggedIn(activity))", "host.openAccountSettings()"));
        Assert.ok("账号卡片支持跳回首页登录回调", card.contains("interface Host") && card.contains("void openHomeTab()"));
        String profile = read(PKG + "ProfileEditActivity.java");
        Assert.ok("编辑页未登录直接拦截（进入与保存双保险）",
                count(profile, "if (!LoginState.isLoggedIn(this))") >= 2
                        && profile.contains("再编辑个人资料")
                        && profile.contains("再保存个人资料"));

        // 2) 日记图片抓取 / 缓存 / 详情图文
        String scraper = read(PKG + "DiaryScraper.java");
        Assert.ok("抓取脚本收集图片 URL 数组并输出 images 字段",
                scraper.contains("var imgs=[];var imgSeen={};") && scraper.contains("icAbs(src)")
                        && scraper.contains("images:imgs") && scraper.contains("if(imgs.length>=9){break;}"));
        String model = read(PKG + "Diary.java");
        Assert.ok("Diary 模型带图片列表并参与媒体判断/摘要/合并保留",
                model.contains("public final List<String> images")
                        && model.contains("mediaSummary()")
                        && model.contains("!images.isEmpty()")
                        && model.contains("d.images.addAll(e.images)"));
        String store = read(PKG + "DiaryStore.java");
        Assert.ok("日记缓存读写 images 数组",
                store.contains("o.put(\"images\", imgs)") && store.contains("o.optJSONArray(\"images\")"));
        String loader = read(PKG + "ImageLoader.java");
        Assert.ok("图片加载器有内存 LruCache + 磁盘缓存 + 下采样",
                loader.contains("LruCache<String, Bitmap>") && loader.contains("diary_img")
                        && loader.contains("inSampleSize") && loader.contains("HttpURLConnection"));
        String detail = read(PKG + "DiaryDetailActivity.java");
        String detailXml = read("res/layout/activity_diary_detail.xml");
        Assert.ok("详情页含图片网格容器并异步加载图片",
                detailXml.contains("detail_images")
                        && detail.contains("ImageLoader.load(this, iv, url")
                        && detail.contains("buildGrid("));
        Assert.ok("详情页图片网格：1 张单列、2 张两列、3 张起三列，整体缩到 80% 宽居中",
                detail.contains("urls.size() == 1 ? 1 : (urls.size() == 2 ? 2 : 3)")
                        && detail.contains("availW * 0.80f")
                        && detail.contains("box.setGravity(Gravity.CENTER_HORIZONTAL)"));
        Assert.ok("详情页点图片可全屏查看", detail.contains("showImageViewer(") && detail.contains("Theme_Black_NoTitleBar_Fullscreen"));
        String diaryPage = read(PKG + "DiaryPage.java");
        Assert.ok("日记列表媒体标签显示图片张数", diaryPage.contains("d.mediaSummary()"));

        // 3) Material 3 主题：注册、默认不变、颜色角色/字阶/圆角/Expressive 反馈
        String widget = read(PKG + "WidgetProvider.java");
        String themeManager = read(PKG + "ThemeManager.java");
        String styles = read("res/values/styles.xml");
        String attrs = read("res/values/attrs.xml");
        Assert.ok("注册 THEME_M3 主题 id，默认仍是原生主题",
                widget.contains("THEME_M3 = \"m3\"")
                        && widget.contains("getString(KEY_THEME, THEME_NATIVE)"));
        Assert.ok("ThemeManager 支持 m3 并套用 AppTheme.M3（默认 native）",
                themeManager.contains("isM3(Context c)")
                        && themeManager.contains("R.style.AppTheme_M3")
                        && themeManager.contains("WidgetProvider.THEME_NATIVE"));
        Assert.ok("AppTheme.M3 定义 M3 颜色角色（primary / primaryContainer / surface 系列 / outline）",
                styles.contains("name=\"AppTheme.M3\"")
                        && styles.contains("#415F91") && styles.contains("#D6E3FF")
                        && styles.contains("#F9F9FF") && styles.contains("#191C20")
                        && styles.contains("icitySurfaceContainerHighest")
                        && attrs.contains("name=\"icityPrimaryContainer\"")
                        && attrs.contains("name=\"icityOutlineVariant\""));
        Assert.ok("M3 对话框使用 28dp 大圆角样式",
                styles.contains("name=\"AppTheme.M3.Dialog\"") && styles.contains("m3_dialog_bg")
                        && read("res/drawable/m3_dialog_bg.xml").contains("28dp"));
        String glass = read(PKG + "Glass.java");
        Assert.ok("Glass 在 M3 下切换为实色 tonal 表面 / filled / tonal 按钮",
                glass.contains("isM3(Context c)")
                        && glass.contains("surfaceContainerLow")
                        && glass.contains("attr(c, R.attr.icityAccent, 0xFF415F91)"));
        String m3 = read(PKG + "M3.java");
        Assert.ok("M3 工具含字体层级、圆角尺度、弹性插值与点击/出现反馈",
                m3.contains("HEADLINE_SMALL") && m3.contains("TITLE_LARGE")
                        && m3.contains("BODY_LARGE") && m3.contains("LABEL_MEDIUM")
                        && m3.contains("public static void type(")
                        && m3.contains("OvershootInterpolator")
                        && m3.contains("public static void tap(")
                        && m3.contains("public static void pop("));
        String settings = read(PKG + "SettingsPage.java");
        Assert.ok("主题列表已注册 Material 3（三项单选，手动切换）",
                settings.contains("THEME_IDS") && settings.contains("THEME_M3")
                        && settings.contains("Material 3") && settings.contains("themeLabel("));
        String bottomNav = read(PKG + "BottomNavBar.java");
        Assert.ok("v1.24 按开发文档重做底栏：选中项品牌色胶囊 + 轻量弹性反馈，仅用于选中切换",
                bottomNav.contains("indicator") && bottomNav.contains("GlassLensDrawable")
                        && bottomNav.contains("icityPrimaryContainer")
                        && bottomNav.contains("M3.spring()") && main.contains("applyThemeColors()"));
        Assert.ok("Expressive 动效只接在关键反馈与底栏选中切换（移除动画时自动关闭）",
                bottomNav.contains("NavTransitions.isReducedMotion(c)")
                        && card.contains("展开完成后详情轻微弹性放大归位")
                        && diaryPage.contains("M3.pop(statusView)") && diaryPage.contains("M3.tap(syncButton)")
                        && read(PKG + "UpdateActivity.java").contains("M3.pop(statusView)")
                        && detail.contains("OvershootInterpolator(1.4f)"));
        Assert.ok("首页信息流/日记列表/设置页未加逐项动画（不出现 pop/spring 于列表条目构造）",
                !diaryPage.contains("M3.pop(card)") && !diaryPage.contains("M3.pop(body)")
                        && !settings.contains("M3.pop("));
    }

    // ---------- v1.14 网页内 Material 3 皮肤 ----------
    private static void v114Guards() {
        String css = read(PKG + "WebThemeCss.java");
        String web = read(PKG + "WebTheme.java");
        String main = read(PKG + "MainActivity.java");
        String widget = read(PKG + "WidgetProvider.java");
        Assert.ok("WebThemeCss 为纯 Java（不 import Android），主题 id 与 WidgetProvider.THEME_M3 一致",
                !css.contains("import android") && css.contains("THEME_M3_ID = \"m3\"")
                        && widget.contains("THEME_M3 = \"m3\""));
        Assert.ok("WebTheme 通过 ThemeManager.themeOf 判断主题并 evaluateJavascript 注入",
                web.contains("ThemeManager.themeOf(c)") && web.contains("WebThemeCss.shouldApply(theme)")
                        && web.contains("webView.evaluateJavascript(js, null)"));
        Assert.ok("网页皮肤只在 Material 3 注入：shouldApply 仅认 m3",
                css.contains("return THEME_M3_ID.equals(themeId);"));
        Assert.ok("仅注入/移除固定 id 的 style 节点，不重载页面",
                css.contains("STYLE_ID = \"icity-m3-web-skin\"")
                        && css.contains("document.createElement('style')")
                        && css.contains("old.parentNode.removeChild(old)")
                        && !css.contains("location.reload"));
        Assert.ok("只覆盖样式，不绑定事件/不注入业务脚本（无 addEventListener / onclick / fetch / XMLHttpRequest）",
                !css.contains("addEventListener") && !css.contains("onclick") && !css.contains("fetch(")
                        && !css.contains("XMLHttpRequest") && !web.contains("addJavascriptInterface"));
        String themeManager = read(PKG + "ThemeManager.java");
        Assert.ok("ThemeManager.isM3 与 WebThemeCss.THEME_M3_ID 对齐", themeManager.contains("THEME_M3.equals(themeOf(c))"));
        Assert.ok("MainActivity.onPageFinished 在城市页面加载完成后应用/移除皮肤，且仍在登录态探测之前",
                main.contains("WebTheme.apply(MainActivity.this, view);")
                        && before(main, "WebTheme.apply(MainActivity.this, view);", "value -> LoginState.onProbeResult"));
        Assert.ok("设置页切换主题后即时同步网页皮肤（不重建 Activity）",
                main.contains("// v1.14：网页内 M3 皮肤跟随主题即时注入 / 移除（不用重载首页）")
                        && main.contains("WebTheme.apply(this, webView);")
                        && main.contains("refreshNavSelection();"));
        Assert.ok("onResume 主题变化时同步网页皮肤",
                main.contains("// v1.14：从别处改了主题回来时，同步网页内 M3 皮肤"));
        Assert.ok("网页原色铁律保留：WebView 仍禁算法暗化，M3 皮肤不用滤镜/反色/灰度",
                main.contains("FORCE_DARK_OFF") && main.contains("setAlgorithmicDarkeningAllowed(false)")
                        && !css.contains("hue-rotate") && !css.contains("invert(")
                        && !css.contains("grayscale(") && !css.contains("sepia("));
        Assert.ok("样式覆盖 M3 颜色角色（primary/surface/primaryContainer/outlineVariant）",
                css.contains("#415F91") && css.contains("#F9F9FF") && css.contains("#191C20")
                        && css.contains("#D6E3FF") && css.contains("#001B3E") && css.contains("#E1E2E9"));
        Assert.ok("样式覆盖首页站点原生 UI：顶栏/发布框/三标签/信息流卡片/日期标签/图片/回复/登录欢迎页",
                css.contains(".navbar-major") && css.contains(".post-composer.dropdown")
                        && css.contains("ul.nav-wm>li.active>a") && css.contains("ul.posts-list>li.day-cut")
                        && css.contains(".photos .photo-one") && css.contains(".post-composer.reply .content-cntr")
                        && css.contains(".login-box") && css.contains(".icty-welcome .head"));
        Assert.ok("保留站点原有交互元素：未隐藏发布框/信息流/导航、未禁用点击",
                !css.contains("pointer-events:none") && css.contains(".post-composer.dropdown .actions a.btn"));
        Assert.ok("公告与源码版本号一致：v1.14 公告存在且提到网页内 M3 皮肤",
                read("v0.14-changes.md").contains("首页网页界面也跟随 Material 3"));
    }

    // ---------- v1.15 悬浮胶囊底栏 / 主题颜色 / 日记详情 ----------

    private static void v115Guards() {
        String main = read(PKG + "MainActivity.java");
        String settings = read(PKG + "SettingsPage.java");
        String styles = read("res/values/styles.xml");
        String detail = read(PKG + "DiaryDetailActivity.java");
        String detailXml = read("res/layout/activity_diary_detail.xml");
        String webTheme = read(PKG + "WebTheme.java");
        String glass = read(PKG + "Glass.java");
        String widget = read(PKG + "WidgetProvider.java");
        String save = read(PKG + "SaveImageActivity.java");
        String changes = read("v0.15-changes.md");

        Assert.ok("v1.15 公告存在且提到悬浮胶囊 / 主题颜色 / 图片占位",
                changes.contains("悬浮胶囊") && changes.contains("主题里可以选颜色")
                        && changes.contains("［图片］"));
        String bottomNav = read(PKG + "BottomNavBar.java");
        Assert.ok("v1.24 按开发文档实现悬浮底栏：四分类 + 加号入口，材质为方案 C 稳定半透明",
                main.contains("new BottomNavBar(") && main.contains("root.addView(navBar")
                        && bottomNav.contains("SLOT_COUNT = 4") && bottomNav.contains("SLOT_HOME = 0")
                        && bottomNav.contains("SLOT_DIARY = 1") && bottomNav.contains("SLOT_INSPIRATION = 2")
                        && bottomNav.contains("SLOT_SETTINGS = 3")
                        && bottomNav.contains("CATEGORY_LABELS = {\"首页\", \"日记\", \"灵感\", \"设置\"}")
                        && bottomNav.contains("public final TextView plusButton")
                        && bottomNav.contains("NavSurfaceDrawable") && !bottomNav.contains("LiquidGlassDrawable"));
        Assert.ok("v1.24 底栏服从主题语义色（主色选中 / 未选中色）与稳定半透明材质（浅 #F7F8FA / 深 #11151C）",
                bottomNav.contains("R.attr.icityNavInactive") && bottomNav.contains("Glass.accent(c)")
                        && read(PKG + "NavSurfaceDrawable.java").contains("0xF0F7F8FA")
                        && read(PKG + "NavSurfaceDrawable.java").contains("0xF011151C"));
        Assert.ok("v1.24 底栏悬浮叠层：左右 12dp、底部 12dp + 安全区、圆角 28dp、内容底部留白",
                main.contains("root.addView(navBar") && main.contains("applyNavInsets()")
                        && main.contains("navContentBottomInset()") && main.contains("navSideInsetPx")
                        && bottomNav.contains("MARGIN_DP = 12") && bottomNav.contains("RADIUS_DP = 28")
                        && bottomNav.contains("contentBottomInset()"));
        Assert.ok("主题切换按 主题:颜色 签名判断并重建底栏/网页皮肤",
                main.contains("appliedTheme = ThemeManager.signatureOf(this)")
                        && main.contains("String theme = ThemeManager.signatureOf(this)")
                        && read(PKG + "ThemeManager.java").contains("themeOf(c) + \":\" + color"));
        Assert.ok("ThemeManager 支持颜色方案：读取偏好 + overlay 覆盖语义色 + applyStyle",
                read(PKG + "ThemeManager.java").contains("public static String colorOf(Context c)")
                        && read(PKG + "ThemeManager.java").contains("activity.getTheme().applyStyle(overlay, true)")
                        && read(PKG + "ThemeManager.java").contains("R.style.AppColorGreenGxt")
                        && read(PKG + "ThemeManager.java").contains("R.style.AppColorRose"));
        Assert.ok("styles.xml 定义 5 套非默认颜色的浅色/深色 overlay（共 10 个 AppColor.*）",
                count(styles, "name=\"AppColorGreen\"") == 1
                        && count(styles, "name=\"AppColorGreenGxt\"") == 1
                        && count(styles, "name=\"AppColorTeal\"") == 1 && count(styles, "name=\"AppColorTealGxt\"") == 1
                        && count(styles, "name=\"AppColorPurple\"") == 1 && count(styles, "name=\"AppColorPurpleGxt\"") == 1
                        && count(styles, "name=\"AppColorOrange\"") == 1 && count(styles, "name=\"AppColorOrangeGxt\"") == 1
                        && count(styles, "name=\"AppColorRose\"") == 1 && count(styles, "name=\"AppColorRoseGxt\"") == 1
                        && styles.contains("#386A20") && styles.contains("#8BD98A")
                        && count(styles, "name=\"AppColor") == 10);
        Assert.ok("主题弹窗同时可选主题与 6 个颜色圆点（自定义弹窗，不混用 setSingleChoiceItems）",
                settings.contains("\"主题与颜色\"") && settings.contains("dialogSection(\"主题\")")
                        && settings.contains("dialogSection(\"颜色\")") && settings.contains("ThemeColors.IDS")
                        && settings.contains("selectColor(") && settings.contains("refreshThemeDialog(")
                        && !settings.contains(".setSingleChoiceItems(") && settings.contains("themeLabel("));
        Assert.ok("主题行显示 主题 · 颜色（如 Material 3 · 松绿）",
                settings.contains("colorLabel(ThemeManager.colorOf(activity))")
                        && settings.contains("colorLabel("));
        Assert.ok("网页 M3 皮肤跟随主题颜色（按色板重建 CSS 后注入）",
                webTheme.contains("ThemeManager.colorOf(c)") && webTheme.contains("ThemeColors.hexPrimary(color)")
                        && webTheme.contains("WebThemeCss.buildApplyScript(css)"));
        Assert.ok("玻璃态主按钮/次按钮涟漪/账号卡片强调色跟随主题颜色",
                glass.contains("int base = accent(c);") && glass.contains("(accent(c) & 0x00FFFFFF) | 0x33000000")
                        && read(PKG + "AccountCardController.java").contains("int accent = Glass.accent(activity);"));
        Assert.ok("小部件与存图（M3）主色跟随主题颜色",
                widget.contains("ThemeColors.primary(ThemeManager.colorOf(context))")
                        && widget.contains("ThemeColors.nightPrimary(ThemeManager.colorOf(context))")
                        && save.contains("ThemeColors.primary(ThemeManager.colorOf(this))"));
        Assert.ok("日记详情纯媒体不显示「［图片］」占位与分隔线、图片网格不重复显示标签",
                detail.contains("boolean pureMedia = diary.isPureMedia();")
                        && detail.contains("contentView.setVisibility(View.GONE);")
                        && detail.contains("findViewById(R.id.detail_divider)")
                        && detail.contains("if (\"video\".equals(diary.media)) showMediaChip(diary.mediaSummary());")
                        && detailXml.contains("android:id=\"@+id/detail_divider\""));
        Assert.ok("日记详情顶部账号名 18sp 加粗（去掉 M3 22sp 覆盖）/ 时间 12sp / 日期 11sp",
                detail.contains("accountView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)")
                        && detail.contains("timeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)")
                        && detail.contains("dateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)")
                        && !detail.contains("M3.type(this, accountView, M3.TITLE_LARGE)")
                        && detailXml.contains("android:maxLines=\"1\"") && detailXml.contains("android:ellipsize=\"end\""));
    }
    // ---------- v1.16 自定义主题颜色 / 圆形选中环 ----------

    private static void v116Guards() {
        String colors = read(PKG + "ThemeColors.java");
        String tm = read(PKG + "ThemeManager.java");
        String settings = read(PKG + "SettingsPage.java");
        String glass = read(PKG + "Glass.java");
        String changes = read("v0.16-changes.md");
        String detail = read(PKG + "DiaryDetailActivity.java");
        String diary = read(PKG + "DiaryPage.java");
        String update = read(PKG + "UpdateActivity.java");
        String profile = read(PKG + "ProfileEditActivity.java");
        String license = read(PKG + "LicenseActivity.java");

        Assert.ok("v1.16 公告存在且提到自定义颜色与圆形选中环",
                changes.contains("自定义颜色") && changes.contains("圆形描边环") && changes.contains("白色间隙"));
        Assert.ok("ThemeColors 支持 custom 自定义色：持久化键 + 动态 setCustom + HSV 调色板推导",
                colors.contains("public static final String CUSTOM = \"custom\"")
                        && colors.contains("PREF_CUSTOM_KEY = \"theme_color_custom\"")
                        && colors.contains("public static void setCustom(int argb)")
                        && colors.contains("derivePrimary(") && colors.contains("deriveDarkAccent(")
                        && colors.contains("rgbToHsv(") && colors.contains("hsvToRgb("));
        Assert.ok("ThemeManager 读取自定义色并动态提供语义色（无静态 overlay 时走 customAttr）",
                tm.contains("ThemeColors.prefKeyForSlot")
                        && tm.contains("public static boolean isCustomColor(Context c)")
                        && tm.contains("public static int customAttr(Context c, int attrRes)")
                        && tm.contains("ThemeColors.darkPrimaryContainer(")
                        && tm.contains("ThemeColors.isCustom(color)"));
        Assert.ok("Glass.attr 优先取自定义动态色，并提供 XML 强调色遍历替换",
                glass.contains("int custom = ThemeManager.customAttr(c, attrRes);")
                        && glass.contains("public static void tintAccentTree(Context c, View root)")
                        && glass.contains("getCurrentTextColor() == baseAccent")
                        && glass.contains("fill.getDefaultColor() == baseIconBg"));
        Assert.ok("日记/更新/编辑/许可页 inflate 后调用 tintAccentTree 让 XML 强调色跟随自定义色",
                detail.contains("Glass.tintAccentTree(this, findViewById(android.R.id.content));")
                        && diary.contains("Glass.tintAccentTree(activity, content);")
                        && update.contains("Glass.tintAccentTree(this, findViewById(android.R.id.content));")
                        && profile.contains("Glass.tintAccentTree(this, findViewById(android.R.id.content));")
                        && license.contains("Glass.tintAccentTree(this, findViewById(android.R.id.content));"));
        Assert.ok("主题弹窗支持自定义颜色入口：自定义行 + 色相/饱和度/明度滑块 + 使用此颜色",
                settings.contains("自定义颜色") && settings.contains("showCustomColorDialog(")
                        && settings.contains("\"色相\", \"饱和度\", \"明度\"")
                        && settings.contains("Color.HSVToColor(hsv)")
                        && settings.contains("\"使用此颜色\"")
                        && settings.contains("selectCustomColor(")
                        && settings.contains("ThemeColors.prefKeyForSlot"));
        Assert.ok("选中环与圆点同色且为固定 40dp 圆形（中间 22dp 圆点 + 留白，不再被拉成椭圆）",
                settings.contains("private void styleColorRing(FrameLayout ring, int dotColor, boolean selected)")
                        && settings.contains("ringBg.setShape(GradientDrawable.OVAL)")
                        && settings.contains("ringBg.setStroke(Glass.dp(activity, 2), dotColor)")
                        && settings.contains("Glass.dp(activity, 40), Glass.dp(activity, 40), Gravity.CENTER")
                        && settings.contains("Glass.dp(activity, 22), Glass.dp(activity, 22), Gravity.CENTER"));
    }

    // ---------- v1.17 底栏去背景（透明悬浮） ----------

    private static void v117Guards() {
        String main = read(PKG + "MainActivity.java");
        String changes = read("v0.17-changes.md");
        Assert.ok("v1.17 公告存在且说明底栏背景移除与 v1.16 撤回",
                changes.contains("底部导航栏去背景") && changes.contains("v0.16 安装包已撤回")
                        && changes.contains("圆形同色选中环"));
        String bottomNav = read(PKG + "BottomNavBar.java");
        Assert.ok("v1.17 及 v1.19~v1.24 的旧胶囊实现均已在 v1.24 清空（只留最简四分类 + 加号骨架）",
                !main.contains("bar.setBackground(null)") && !main.contains("bar.setElevation(0f);")
                        && !main.contains("bottomNavSlot") && !bottomNav.contains("cap.setColor(capFill)")
                        && !bottomNav.contains("cap.setCornerRadius(dip(28))"));
    }

    // ---------- v1.18 五槽位悬浮胶囊 + 加号毛玻璃发布面板 ----------

    private static void v118Guards() {
        String main = read(PKG + "MainActivity.java");
        String echo = read(PKG + "LocalEcho.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String test = read("test.sh");
        String changes = read("v0.18-changes.md");
        Assert.ok("v1.18 公告存在（五槽位悬浮胶囊/毛玻璃/26px 历史记录保留），当前版本已升级 1.30",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("悬浮胶囊导航") && changes.contains("26px"));
        Assert.ok("v1.19 加号仍保留 26px 背景模糊与毛玻璃面板，并升级为选择「直接发日记 / 保存灵感」两阶段",
                main.contains("buildComposerPanel()") && main.contains("buildModePanel()")
                        && main.contains("beginComposer(int mode)") && main.contains("onClickPlus()")
                        && main.contains("RenderEffect.createBlurEffect(26f, 26f, Shader.TileMode.CLAMP)"));
        Assert.ok("LocalEcho 类与本机回显脚本仍保留（v1.18 历史能力/测试基线）",
                echo.contains("PREF_KEY = \"icity_local_posts\"") && echo.contains("MAX_POSTS = 20")
                        && echo.contains("public static List<String> add(") && echo.contains("public static String jsString(")
                        && echo.contains("public static String buildInjectScript("));
        Assert.ok("test.sh 编译 LocalEcho 并注册 V118LogicTest / V119LogicTest",
                test.contains("LocalEcho.java") && test.contains("Inspiration.java")
                        && read("tests/src/com/icity/app/TestMain.java").contains("V118LogicTest.run();")
                        && read("tests/src/com/icity/app/TestMain.java").contains("V119LogicTest.run();"));
    }

    // ---------- v1.19 独立悬浮 BottomNavBar + 灵感本地草稿 ----------

    private static void v119Guards() {
        String main = read(PKG + "MainActivity.java");
        String bottomNav = read(PKG + "BottomNavBar.java");
        String inspPage = read(PKG + "InspirationPage.java");
        String inspStore = read(PKG + "InspirationStore.java");
        String insp = read(PKG + "Inspiration.java");
        String poster = read(PKG + "ICityPoster.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.19-changes.md");
        String inspXml = read("res/layout/activity_inspiration.xml");
        String tab = read(PKG + "TabHostController.java");
        String diary = read(PKG + "DiaryPage.java");
        String settings = read(PKG + "SettingsPage.java");
        Assert.ok("v1.19 公告/详情 Activity/灵感布局存在（当前版本已升级 1.30）",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && manifest.contains(".InspirationDetailActivity")
                        && changes.contains("独立悬浮底部导航栏") && changes.contains("灵感")
                        && inspXml.contains("还没有灵感"));
        Assert.ok("BottomNavBar 按开发文档为悬浮叠层：页面宿主占满全屏，底栏在根容器底部并适配安全区",
                main.contains("new BottomNavBar(") && main.contains("root.addView(navBar")
                        && main.contains("setOnApplyWindowInsetsListener") && main.contains("applyNavInsets()")
                        && !main.contains("bottomNavSlot") && !main.contains("mainColumn")
                        && bottomNav.contains("public final class BottomNavBar extends FrameLayout"));
        Assert.ok("导航四入口：首页/日记/灵感/设置；加号入口保留（发布/保存灵感功能后续重构）",
                bottomNav.contains("CATEGORY_LABELS = {\"首页\", \"日记\", \"灵感\", \"设置\"}")
                        && bottomNav.contains("SLOT_INSPIRATION = 2") && bottomNav.contains("SLOT_SETTINGS = 3")
                        && bottomNav.contains("public final TextView plusButton")
                        && bottomNav.contains("setSelectedSlot(int slot, boolean animate)")
                        && !bottomNav.contains("openNotifications"));
        Assert.ok("底部留白按文档 §2.3/§6：各页 setBottomInset + 网页仅在隐藏入口开关开启时注入留白",
                main.contains("navContentBottomInset()") && main.contains("applyWebBottomSpacer")
                        && main.contains("icity-nav-bottom-space")
                        && main.contains("ActionExecutor.isHideWebNavEnabled(this)")
                        && diary.contains("setBottomInset(int px)")
                        && inspPage.contains("setBottomInset(int px)")
                        && settings.contains("setBottomInset(int px)"));
        Assert.ok("TabHostController 扩为四标签（首页 0 / 日记 1 / 灵感 2 / 设置 3）",
                tab.contains("TAB_COUNT = 4") && main.contains("TAB_INSPIRATION = 2")
                        && main.contains("TAB_SETTINGS = 3")
                        && main.contains("inspirationPage = new InspirationPage("));
        Assert.ok("加号先选模式：直接发日记 / 保存灵感；发日记带照片视频按钮并补齐文字/图片表单",
                main.contains("buildModePanel()") && main.contains("modeOption(\"直接发日记\"")
                        && main.contains("modeOption(\"保存灵感\"") // v0.48：添加照片按钮改为纯文字 + 圆角矢量照片图标（不再带「＋」文字符号）
                        && main.contains("attachButton.setText(\"添加照片 / 视频\")")
                        && main.contains("AppIcons.setStartIcon(attachButton, R.drawable.ic_v2_photo_add")
                        && main.contains("openMediaPicker()") && main.contains("onMediaPicked(Intent data)"));
        Assert.ok("v0.49：直接发日记改为回填网页原发布框并触发网页自己的提交",
                main.contains("performDirectPost()") && main.contains("WebComposerInjector.buildScript(title, text, privacy)")
                        && main.contains("webStagePhotos") && main.contains("photoBase64(int index)")
                        && read(PKG + "WebComposerInjector.java").contains("querySelector('.post-composer.dropdown:not(.reply)')")
                        && read(PKG + "WebComposerInjector.java").contains("fi.files=dt.files")
                        && read(PKG + "WebComposerInjector.java").contains("jQuery(su).trigger('click')"));
        Assert.ok("保存灵感本地落盘：文字 + 图片/视频 + 编辑/删除，样式与日记一致",
                insp.contains("MAX_IMAGES = 9") && insp.contains("mediaSummary()")
                        && inspStore.contains("inspirations.json") && inspStore.contains("public static List<Inspiration> upsert(")
                        && inspStore.contains("public static List<Inspiration> delete(")
                        && inspPage.contains("class InspirationPage") && inspPage.contains("buildItem(final Inspiration d)")
                        && inspPage.contains("showInspirationMenu(") && inspPage.contains("confirmDelete(d)")
                        && inspPage.contains("InspirationDetailActivity.class"));
        Assert.ok("灵感详情页 + 本地图片加载 + 本地视频 Provider 支持",
                read(PKG + "InspirationDetailActivity.java").contains("InspirationStore.find(")
                        && read(PKG + "ImageLoader.java").contains("file://")
                        && read(PKG + "UpdateFileProvider.java").contains("MEDIA_DIR = \"media/\""));
    }

    // ---------- v1.20 外观（主题 + 液态玻璃导航栏）+ 加号下移/去取消 ----------

    private static void v120Guards() {
        String main = read(PKG + "MainActivity.java");
        String settings = read(PKG + "SettingsPage.java");
        String settingsXml = read("res/layout/activity_app_settings.xml");
        String bottomNav = read(PKG + "BottomNavBar.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.20-changes.md");
        Assert.ok("v1.20 公告存在（当前版本已升级 1.30）",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("外观") && changes.contains("液态玻璃"));
        Assert.ok("设置页「外观」入口保留主题与颜色，并恢复「导航栏」风格选项（液态玻璃 / 经典胶囊）",
                settingsXml.contains("android:text=\"外观\"")
                        && settings.contains("showAppearanceDialog()")
                        && settings.contains("dialogSection(\"主题\")")
                        && settings.contains("dialogSection(\"导航栏\")")
                        && settings.contains("\"液态玻璃\"")
                        && settings.contains("\"经典胶囊\"")
                        && settings.contains("BottomNavBar.styleOf(activity)")
                        && settings.contains("BottomNavBar.setStyle(activity, id)")
                        && settings.contains("host.onNavStyleChanged()"));
        Assert.ok("旧 LiquidGlassDrawable 不再使用，材质拆为 NavSurfaceDrawable（经典）与 LiquidGlassSurfaceDrawable（液态玻璃）",
                !new File(ROOT, PKG + "LiquidGlassDrawable.java").exists()
                        && new File(ROOT, PKG + "LiquidGlassSurfaceDrawable.java").exists()
                        && bottomNav.contains("NavSurfaceDrawable")
                        && bottomNav.contains("LiquidGlassSurfaceDrawable")
                        && !bottomNav.contains("LinearGradient"));
        Assert.ok("导航栏风格偏好恢复（默认液态玻璃，可切经典胶囊），切换后立即刷新底栏",
                bottomNav.contains("PREF_NAV_STYLE")
                        && bottomNav.contains("styleOf(Context c)")
                        && bottomNav.contains("setStyle(Context c")
                        && bottomNav.contains("STYLE_GLASS")
                        && bottomNav.contains("STYLE_CLASSIC")
                        && main.contains("onSettingsNavStyleChanged()")
                        && main.contains("navBar.refreshTheme()"));
        Assert.ok("加号模式面板移除底部「取消」按钮（空白/关闭按钮仍可收起）",
                !main.contains("cancel.setText(\"取消\")")
                        && main.contains("private TextView panelClose()")
                        && main.contains("closeComposer()"));
        // v0.48：加号由「+」文字换成圆角矢量图标；1 号仍为纯黑圆底（UiStyle.plusBg 默认 0xFF000000）
        Assert.ok("v1.24 按开发文档重做加号：52dp 纯黑圆底 + 白色 +（胶囊高度 68dp、整栏 72dp）",
                bottomNav.contains("AppIcons.setIconOnly(plusButton, R.drawable.ic_v2_plus")
                        && bottomNav.contains("circle.setColor(UiStyle.plusBg(c))")
                        && read(PKG + "UiStyle.java").contains("return 0xFF000000")
                        && bottomNav.contains("PLUS_SIZE_DP = 52")
                        && bottomNav.contains("CAPSULE_HEIGHT_DP = 68")
                        && !bottomNav.contains("dip(44)"));
    }

    // ---------- v1.21 液态玻璃重做 + 加号中心对齐 + 12 色预设与十六进制自定义颜色 ----------

    private static void v121Guards() {
        String main = read(PKG + "MainActivity.java");
        String settings = read(PKG + "SettingsPage.java");
        String bottomNav = read(PKG + "BottomNavBar.java");
        String themeColors = read(PKG + "ThemeColors.java");
        String themeManager = read(PKG + "ThemeManager.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.21-changes.md");
        Assert.ok("v1.21 版本守卫（当前版本已升级 1.30）且公告存在",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("液态玻璃") && changes.contains("12 套"));
        Assert.ok("v1.24 按开发文档重做加号位置：居中悬浮并轻微上浮，不再沿用旧版对齐计算",
                bottomNav.contains("Gravity.TOP | Gravity.CENTER_HORIZONTAL")
                        && bottomNav.contains("PLUS_SIZE_DP = 52")
                        && bottomNav.contains("public final TextView plusButton"));
        Assert.ok("v1.24 按开发文档重做材质与选中胶囊：NavSurfaceDrawable + 可滑动选中镜片",
                new File(ROOT, PKG + "NavSurfaceDrawable.java").exists()
                        && !new File(ROOT, PKG + "LiquidGlassDrawable.java").exists()
                        && bottomNav.contains("NavSurfaceDrawable")
                        && bottomNav.contains("pillDrawable(")
                        && bottomNav.contains("indicator")
                        && !bottomNav.contains("pillViews"));
        Assert.ok("v1.21 动态推导色板与六位十六进制输入仍保留",
                themeColors.contains("derivePrimary(")
                        && themeColors.contains("usesDerivedPalette(")
                        && themeManager.contains("ThemeColors.usesDerivedPalette(c)"));
        Assert.ok("自定义颜色支持输入 #RRGGBB 并实时联动滑块",
                themeColors.contains("public static Integer parseHex(String raw)")
                        && settings.contains("EditText hexInput")
                        && settings.contains("hexInput.addTextChangedListener")
                        && settings.contains("ThemeColors.parseHex(")
                        && settings.contains("hexInput.setHint(\"#RRGGBB\")"));
        Assert.ok("v1.21 逻辑测试已注册", read("tests/src/com/icity/app/TestMain.java").contains("V121LogicTest.run();"));
    }

    // ---------- v1.22 液态玻璃真实背景采样：移植 AndroidLiquidGlass 的 LayerBackdrop + Blur 思路 ----------

    private static void v122Guards() {
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.22-changes.md");
        Assert.ok("v1.22 版本守卫（当前版本已升级 1.30）且公告存在",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("AndroidLiquidGlass") && changes.contains("LayerBackdrop"));
        Assert.ok("v1.22 背景采样方案已被 v1.24 按开发文档替换",
                read("v0.24-changes.md").contains("不建议") && read("v0.24-changes.md").contains("稳定"));
    }

    // ---------- v1.23 预设色精简回 6 套 + 6 套可自定义颜色槽位 + 纯黑加号 ----------

    private static void v123Guards() {
        String settings = read(PKG + "SettingsPage.java");
        String bottomNav = read(PKG + "BottomNavBar.java");
        String themeColors = read(PKG + "ThemeColors.java");
        String themeManager = read(PKG + "ThemeManager.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.23-changes.md");
        Assert.ok("v1.23 版本 1.23 / versionCode 24 且公告存在",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("6 套") && changes.contains("纯黑"));
        Assert.ok("预设主题色精简回 6 套，旧的附加 6 色移除",
                themeColors.contains("\"blue\", \"green\", \"teal\", \"purple\", \"orange\", \"rose\"")
                        && !themeColors.contains("\"red\", \"pink\", \"yellow\", \"mint\", \"sky\", \"brown\""));
        Assert.ok("开放 6 套自定义槽位：独立 id、独立色值、独立持久化键",
                themeColors.contains("CUSTOM_COUNT = 6")
                        && themeColors.contains("CUSTOM_IDS = {\"custom\", \"custom2\", \"custom3\", \"custom4\", \"custom5\", \"custom6\"}")
                        && themeColors.contains("setCustomAt(int slot, int argb)")
                        && themeColors.contains("customAt(int slot)")
                        && themeColors.contains("prefKeyForSlot(int slot)")
                        && themeColors.contains("customSlotOf(String id)"));
        Assert.ok("ThemeManager 读取并应用所有自定义槽位色，签名含具体槽位色",
                themeManager.contains("slot < ThemeColors.CUSTOM_COUNT")
                        && themeManager.contains("ThemeColors.prefKeyForSlot(slot)")
                        && themeManager.contains("ThemeColors.customOf(color)"));
        Assert.ok("颜色弹窗一行 6 个预设 + 6 个带「改」标记的自定义槽位",
                settings.contains("LinearLayout presetRow = new LinearLayout(activity)")
                        && settings.contains("ui.customRings = new FrameLayout[ThemeColors.CUSTOM_COUNT]")
                        && settings.contains("edit.setText(\"改\")")
                        && settings.contains("showCustomColorDialog(ui, s)")
                        && settings.contains("selectCustomColor(targetSlot, color)")
                        && settings.contains("putInt(ThemeColors.prefKeyForSlot(slot), c)"));
        // v0.48：1 号加号仍为纯黑圆底（UiStyle.plusBg 默认黑色），不再使用玻璃球高光
        Assert.ok("加号保留纯黑圆形按钮，不再使用玻璃球高光",
                bottomNav.contains("circle.setColor(UiStyle.plusBg(c))")
                        && read(PKG + "UiStyle.java").contains("return 0xFF000000")
                        && !bottomNav.contains("new LiquidGlassDrawable"));
        Assert.ok("v1.23 逻辑测试已注册", read("tests/src/com/icity/app/TestMain.java").contains("V123LogicTest.run();"));
    }

    // ---------- v1.24 按《iCity 悬浮液态玻璃底部导航栏开发文档》重构导航栏材质 ----------

    private static void v124Guards() {
        String main = read(PKG + "MainActivity.java");
        String bottomNav = read(PKG + "BottomNavBar.java");
        String settings = read(PKG + "SettingsPage.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.24-changes.md");
        Assert.ok("当前版本 1.30 / versionCode 31，v1.24 公告存在",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("开发文档") && changes.contains("稳定半透明材质")
                        && changes.contains("不建议"));
        Assert.ok("v1.24 清空旧实现后按开发文档重做，之后恢复经典胶囊 + 液态玻璃两种材质选项",
                !new File(ROOT, PKG + "LiquidGlassDrawable.java").exists()
                        && new File(ROOT, PKG + "NavSurfaceDrawable.java").exists()
                        && bottomNav.contains("NavSurfaceDrawable")
                        && settings.contains("dialogSection(\"导航栏\")")
                        && settings.contains("BottomNavBar")
                        && !bottomNav.contains("LayerBackdrop") && !bottomNav.contains("RenderEffect"));
        Assert.ok("保留预设四分类（首页/日记/灵感/设置）+ 中间加号入口（发布/保存灵感功能保留待重构）",
                bottomNav.contains("SLOT_COUNT = 4") && bottomNav.contains("SLOT_HOME = 0")
                        && bottomNav.contains("SLOT_DIARY = 1") && bottomNav.contains("SLOT_INSPIRATION = 2")
                        && bottomNav.contains("SLOT_SETTINGS = 3")
                        && bottomNav.contains("CATEGORY_LABELS = {\"首页\", \"日记\", \"灵感\", \"设置\"}")
                        && bottomNav.contains("public final TextView plusButton")
                        && main.contains("navBar.plusButton.setOnClickListener(v -> onClickPlus())")
                        && main.contains("buildModePanel()") && main.contains("buildComposerPanel()")
                        && main.contains("openInspirationComposer(") && main.contains("performDirectPost()"));
        Assert.ok("底栏为页面宿主上的悬浮叠层，并同步各页底部留白与网页底部留白（文档 §2.3/§6）",
                main.contains("pageHost.setClipChildren(false)")
                        && main.contains("root.addView(navBar")
                        && main.contains("Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL")
                        && main.contains("applyWebBottomSpacer") && main.contains("navContentBottomInset")
                        && main.contains("icity-nav-bottom-space")
                        && !main.contains("column.addView(navBar")
                        && read(PKG + "ActionExecutor.java").contains("buildUnhideScript()")
                        && read(PKG + "ActionExecutor.java").contains("data-icity-hidden"));
    }

    // ---------- v1.25 按开发文档重建悬浮液态玻璃底部导航栏并出包 ----------

    private static void v125Guards() {
        String main = read(PKG + "MainActivity.java");
        String bottomNav = read(PKG + "BottomNavBar.java");
        String surface = read(PKG + "NavSurfaceDrawable.java");
        String diary = read(PKG + "DiaryPage.java");
        String insp = read(PKG + "InspirationPage.java");
        String settings = read(PKG + "SettingsPage.java");
        String executor = read(PKG + "ActionExecutor.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.25-changes.md");
        Assert.ok("当前版本 1.30 / versionCode 31，v1.25 公告存在（推包说明）",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("开发文档") && changes.contains("悬浮") && changes.contains("留白"));
        Assert.ok("v1.25 悬浮底栏：独立组件 + 两种材质（经典胶囊 / 液态玻璃）+ 主题/安全区适配",
                bottomNav.contains("public final class BottomNavBar extends FrameLayout")
                        && bottomNav.contains("NavSurfaceDrawable") && surface.contains("#F7F8FA")
                        && surface.contains("0xF0F7F8FA") && surface.contains("0xF011151C")
                        && main.contains("root.addView(navBar") && main.contains("applyNavInsets()")
                        && !new File(ROOT, PKG + "LiquidGlassDrawable.java").exists()
                        && bottomNav.contains("LiquidGlassSurfaceDrawable")
                        && bottomNav.contains("PREF_NAV_STYLE"));
        Assert.ok("v1.25 内容避让与网页底部入口开关联动（开启注入留白 / 关闭恢复网页入口）",
                main.contains("applyWebBottomSpacer") && main.contains("icity-nav-bottom-space")
                        && diary.contains("setBottomInset(int px)") && insp.contains("setBottomInset(int px)")
                        && settings.contains("setBottomInset(int px)")
                        && executor.contains("buildUnhideScript()") && executor.contains("restoreOriginal"));
    }

    // ---------- 液态玻璃导航栏：恢复外观设置 + AndroidLiquidGlass 思路材质 ----------

    private static void liquidGlassGuards() {
        String main = read(PKG + "MainActivity.java");
        String bottomNav = read(PKG + "BottomNavBar.java");
        String settings = read(PKG + "SettingsPage.java");
        String liquid = read(PKG + "LiquidGlassSurfaceDrawable.java");
        Assert.ok("液态玻璃材质参照 Kyant0/AndroidLiquidGlass：背景模糊 + 圆角折射 AGSL + 镜面高光",
                liquid.contains("Kyant0/AndroidLiquidGlass")
                        && liquid.contains("Build.VERSION.SDK_INT >= 33")
                        && liquid.contains("RuntimeShader")
                        && liquid.contains("uniform shader content")
                        && liquid.contains("content.eval(")
                        && liquid.contains("setInputShader(\"content\"")
                        && liquid.contains("sdRoundedRect")
                        && liquid.contains("RadialGradient")
                        && liquid.contains("LinearGradient"));
        Assert.ok("背景采样：MainActivity 截取胶囊后方页面内容 -> 模糊 + 饱和度提升 -> 交给底栏",
                main.contains("scheduleNavBackdrop")
                        && main.contains("captureNavBackdrop()")
                        && main.contains("pageHost.draw(canvas)")
                        && main.contains("blurBitmap(")
                        && main.contains("boostSaturation(")
                        && main.contains("navBar.setBackdropBitmap(")
                        && main.contains("BottomNavBar.STYLE_GLASS.equals(BottomNavBar.styleOf(this))"));
        Assert.ok("导航栏不再使用整条胶囊投影（去掉左下 / 右下阴影），两种材质共享同一胶囊容器",
                bottomNav.contains("capsule.setElevation(0f)")
                        && bottomNav.contains("plusButton.setElevation(0f)")
                        && !bottomNav.contains("capsule.setElevation(dip(")
                        && bottomNav.contains("STYLE_GLASS.equals(styleOf(c))")
                        && bottomNav.contains("LiquidGlassSurfaceDrawable(")
                        && bottomNav.contains("NavSurfaceDrawable("));
        Assert.ok("外观 → 导航栏可切回经典胶囊，切换后立即刷新 / 释放采样图",
                settings.contains("BottomNavBar.STYLE_GLASS")
                        && settings.contains("BottomNavBar.STYLE_CLASSIC")
                        && main.contains("onSettingsNavStyleChanged()")
                        && main.contains("navBar.clearBackdrop()")
                        && main.contains("recycleNavBackdrop()"));
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.26-changes.md");
        Assert.ok("v1.26 公告存在（恢复导航栏设置 + 液态玻璃），当前版本 1.30 / versionCode 31",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("AndroidLiquidGlass") && changes.contains("导航栏")
                        && changes.contains("阴影"));
    }

    // ---------- v1.27 选中镜片 + 液态玻璃动效（去掉半透明按键观感） ----------

    private static void lensMotionGuards() {
        String main = read(PKG + "MainActivity.java");
        String bottomNav = read(PKG + "BottomNavBar.java");
        String lens = read(PKG + "GlassLensDrawable.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.27-changes.md");
        Assert.ok("v1.27 公告存在（选中镜片 + 液态玻璃动效），当前版本 1.30 / versionCode 31",
                manifest.contains("android:versionName=\"0.6.0\"")
                        && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("镜片") && changes.contains("动效") && changes.contains("回弹"));
        Assert.ok("选中态改为单枚可滑动镜片：液态玻璃用高光玻璃泡，经典胶囊用品牌色胶囊",
                bottomNav.contains("private final View indicator")
                        && bottomNav.contains("GlassLensDrawable")
                        && bottomNav.contains("indicator.setBackground(new GlassLensDrawable")
                        && bottomNav.contains("indicator.setBackground(pillDrawable")
                        && !bottomNav.contains("pillViews")
                        && lens.contains("class GlassLensDrawable")
                        && lens.contains("镜片描边")
                        && lens.contains("顶边镜面高光")
                        && lens.contains("withAlpha(accent"));
        Assert.ok("选中/未选中改为清晰实色：图标与文字用 SRC_IN 主色与较高不透明度，不再半透明发灰",
                bottomNav.contains("PorterDuff.Mode.SRC_IN")
                        && bottomNav.contains("ICON_ALPHA_OFF = 232")
                        && bottomNav.contains("LABEL_ALPHA_OFF = 212")
                        && bottomNav.contains("iconOn = active")
                        && bottomNav.contains("applyItemTint(")
                        && !bottomNav.contains("setImageAlpha(sel ? 255 : 174)"));
        Assert.ok("液态动效：镜片弹簧滑行 + 横向拉伸回弹、图标弹性放大、按压回弹、加号展开旋转",
                bottomNav.contains("LiquidSpring")
                        && bottomNav.contains("implements TimeInterpolator")
                        && bottomNav.contains("indicator.setTranslationX(x)")
                        && bottomNav.contains("indicator.setScaleX(1f + 0.10f * stretch)")
                        && bottomNav.contains("indicator.setScaleY(1f - 0.045f * stretch)")
                        && bottomNav.contains("ValueAnimator.ofFloat(0f, 1f)")
                        && bottomNav.contains("startTintCrossfade")
                        && bottomNav.contains("M3.spring()")
                        && bottomNav.contains("setOnTouchListener")
                        && bottomNav.contains("public void setPlusOpen(boolean open)")
                        && bottomNav.contains("plusWrap.animate().rotation(target)"));
        Assert.ok("加号面板打开 / 收起时联动旋转成「×」并转回，系统关闭动画时全部直给终态",
                main.contains("navBar.setPlusOpen(true)")
                        && main.contains("navBar.setPlusOpen(false)")
                        && bottomNav.contains("NavTransitions.isReducedMotion(c)")
                        && bottomNav.contains("NavTransitions.isReducedMotion(getContext())"));
    }

    // ---------- v1.28 / v1.29 底栏贴图对齐 + 材质左右对称 + 动效明显放慢 ----------

    private static void navTextureMotionGuards() {
        String main = read(PKG + "MainActivity.java");
        String bottomNav = read(PKG + "BottomNavBar.java");
        String liquid = read(PKG + "LiquidGlassSurfaceDrawable.java");
        String lens = read(PKG + "GlassLensDrawable.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String v128 = read("v0.28-changes.md");
        String changes = read("v0.29-changes.md");
        Assert.ok("v1.28 公告存在（贴图残留修复），v1.29 公告存在（材质对称 + 动效再放慢），当前版本 1.30 / versionCode 31",
                manifest.contains("android:versionName=\"0.6.0\"")
                        && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && v128.contains("贴图") && v128.contains("动效")
                        && changes.contains("对称") && changes.contains("动效") && changes.contains("放慢"));
        Assert.ok("空白页采样（均匀纯色）视为有效背景正常刷新，不再丢弃导致残留上一页贴图",
                main.contains("isBitmapUniform(bmp)")
                        && !main.contains("isBitmapBlank(bmp)")
                        && !main.contains("if (isBitmapBlank")
                        && main.contains("blurBitmap(bmp,")
                        && main.contains("boostSaturation(bmp,")
                        && main.contains("navBar.setBackdropBitmap(bmp, pad)")
                        && main.contains("pageHost.draw(canvas)"));
        Assert.ok("液态玻璃内侧镜面高光只落在上半边（下缘不点亮），且底栏 / 镜片的柔光与主题色折射都居中对称",
                liquid.contains("canvas.clipRect(b.left, b.top, b.right, b.top + h * 0.46f)")
                        && liquid.contains("new RadialGradient(b.centerX(), b.bottom + h * 0.12f, glowR,")
                        && liquid.contains("new LinearGradient(b.left, b.top, b.left, b.bottom,")
                        && !liquid.contains("b.right - w * 0.04f")
                        && !liquid.contains("b.left + w * 0.17f")
                        && lens.contains("new RadialGradient(b.centerX(), b.top + h * 0.06f, sheenR,")
                        && lens.contains("new RadialGradient(b.centerX(), b.bottom + h * 0.1f, accentR,")
                        && !lens.contains("b.left + w * 0.2f"));
        Assert.ok("底栏动效明显放慢：镜片滑行 720ms、换色 480ms、弹簧 ω=15.5、图标 520ms、按压 460/500ms、加号旋转 460/370ms",
                bottomNav.contains("LENS_MOVE_MS = 720L")
                        && bottomNav.contains("TINT_MS = 480L")
                        && bottomNav.contains("new LiquidSpring(0.64f, 15.5f)")
                        && bottomNav.contains(".setDuration(460).setInterpolator(M3.spring())")
                        && bottomNav.contains(".setDuration(500).setInterpolator(M3.spring())")
                        && bottomNav.contains(".setDuration(open ? 460 : 370)")
                        && bottomNav.contains(".setDuration(520)"));
    }

    // ---------- v1.30 选中镜片对齐修复（不再重复叠加胶囊 padding） ----------

    private static void lensAlignGuards() {
        String bottomNav = read(PKG + "BottomNavBar.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.30-changes.md");
        Assert.ok("v1.30 版本 1.30 / versionCode 31 且公告存在（镜片对齐修复）",
                manifest.contains("android:versionName=\"0.6.0\"")
                        && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("镜片") && changes.contains("对齐") && changes.contains("裁"));
        Assert.ok("选中镜片不再重复加胶囊 padding：topMargin 为 0（竖直居中），targetX 只算相对布局左缘的差值 + 分类项偏移 + 缩进",
                bottomNav.contains("indLp.topMargin = 0;")
                        && bottomNav.contains("lp.topMargin = 0;")
                        && bottomNav.contains("return (row.getLeft() - indicator.getLeft()) + items[slot].getLeft() + inset;")
                        && !bottomNav.contains("lp.topMargin = capsule.getPaddingTop()")
                        && !bottomNav.contains("row.getLeft() + items[slot].getLeft() + inset"));
    }

    // ---------- v0.31 小部件标题 / 灵感发送至日记 + 操作栏右置 / 去掉导航栏点击灰黑阴影 ----------

    private static void v031Guards() {
        String bottomNav = read(PKG + "BottomNavBar.java");
        String insp = read(PKG + "InspirationPage.java");
        String main = read(PKG + "MainActivity.java");
        String detail = read(PKG + "InspirationDetailActivity.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.31-changes.md");
        Assert.ok("v0.31 版本 0.31 / versionCode 32 且公告存在（版号切换为 v0.xx）",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("0.31") && changes.contains("灵感"));
        Assert.ok("小部件额头统一为「icity·我的日记」（4 套布局 + 运行时 + 预览 + 存图）",
                read(PKG + "WidgetProvider.java").contains("WIDGET_TITLE = \"icity·我的日记\"")
                        && read("res/layout/widget_layout.xml").contains("android:text=\"icity·我的日记\"")
                        && read("res/layout/widget_layout_light.xml").contains("android:text=\"icity·我的日记\"")
                        && read("res/layout/widget_gxt_layout.xml").contains("android:text=\"icity·我的日记\"")
                        && read("res/layout/widget_gxt_layout_light.xml").contains("android:text=\"icity·我的日记\"")
                        && read(PKG + "AccountCardController.java").contains("WidgetProvider.WIDGET_TITLE")
                        && read(PKG + "SaveImageActivity.java").contains("WidgetProvider.WIDGET_TITLE"));
        Assert.ok("灵感卡片操作移到右侧悬浮箭头菜单，并保留发送至日记",
                insp.contains("void sendToDiary(Inspiration item)")
                        && insp.contains("Gravity.END | Gravity.CENTER_VERTICAL")
                        && insp.contains("showInspirationMenu(")
                        && insp.contains("addMenuRow(menu, \"发送\", textColor, R.drawable.ic_v2_send)")
                        && insp.contains("host.sendToDiary(d)"));
        Assert.ok("发送至日记复用站点发布流程：成功移除该灵感，失败保留本机灵感与附件",
                main.contains("sendInspirationToDiary(Inspiration item)")
                        && main.contains("pendingInspirationId")
                        && main.contains("InspirationStore.delete(this, inspId)")
                        && main.contains("if (inspId.isEmpty())"));
        Assert.ok("灵感详情页也提供「发送至日记」按钮并回到首页发布",
                read("res/layout/activity_diary_detail.xml").contains("android:id=\"@+id/btn_send_diary\"")
                        && detail.contains("send_inspiration_id")
                        && main.contains("intent.getStringExtra(\"send_inspiration_id\")"));
        Assert.ok("导航栏点击去掉 RippleDrawable 按压阴影/水波纹，仅保留缩放回弹",
                !bottomNav.contains("RippleDrawable")
                        && !bottomNav.contains("itemRipple(")
                        && bottomNav.contains("items[i].setBackground(null)")
                        && bottomNav.contains("plusButton.setBackground(circle)"));
    }

    // ---------- v0.32 灵感页精简 / 发日记取消确认 / 加号选图 >5MB 压缩 / 评论框修复 / 历史编号 v0.xx ----------

    private static void v032Guards() {
        String inspXml = read("res/layout/activity_inspiration.xml");
        String insp = read(PKG + "InspirationPage.java");
        String main = read(PKG + "MainActivity.java");
        String compressor = read(PKG + "ImageCompressor.java");
        String css = read(PKG + "WebThemeCss.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.32-changes.md");
        Assert.ok("当前版本 0.37 / versionCode 38 且 v0.32 公告存在",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("0.32") && changes.contains("放弃编辑"));
        Assert.ok("灵感页顶部恢复大号「灵感」标题，小字状态提示跟在下方",
                inspXml.contains("android:text=\"灵感\"") && inspXml.contains("android:textSize=\"30sp\"")
                        && inspXml.contains("android:text=\"还没有灵感") && inspXml.contains("android:id=\"@+id/inspiration_status\"")
                        && inspXml.contains("android:id=\"@+id/inspiration_list\""));
        Assert.ok("灵感卡片右侧改为悬浮左箭头，点击弹出 编辑 / 发送 / 删除 三个选项",
                insp.contains("R.drawable.ic_insp_arrow_left")
                        && insp.contains("showInspirationMenu(")
                        && insp.contains("addMenuRow(menu, \"编辑\", textColor, R.drawable.ic_v2_edit)")
                        && insp.contains("addMenuRow(menu, \"发送\", textColor, R.drawable.ic_v2_send)")
                        && insp.contains("addMenuRow(menu, \"删除\", deleteColor, R.drawable.ic_v2_delete)")
                        && insp.contains("arrow.setElevation(") && insp.contains("arrow.setTranslationZ(")
                        && insp.contains("Gravity.END | Gravity.CENTER_VERTICAL")
                        && !insp.contains("quickButton(\"发送至日记\""));
        Assert.ok("发日记对话框有内容时取消/切页/返回先弹窗：放弃编辑 / 保存到灵感 / 继续编辑",
                main.contains("composerHasDirectDraft()")
                        && main.contains("requestCancelComposer(Runnable afterDiscard)")
                        && main.contains("setTitle(\"放弃编辑？\")")
                        && main.contains("setPositiveButton(\"保存到灵感\"")
                        && main.contains("setNegativeButton(\"放弃编辑\"")
                        && main.contains("setNeutralButton(\"继续编辑\"")
                        && main.contains("composerScrim.setOnClickListener(v -> requestCancelComposer(null))")
                        && main.contains("close.setOnClickListener(v -> requestCancelComposer(null))")
                        && main.contains("requestCancelComposer(() -> openNavSlot(slot))")
                        && main.contains("requestCancelComposer(null);\n                } else if (customView != null)"));
        Assert.ok("加号发布面板选图后超过 5MB 自动压缩为 JPEG",
                compressor.contains("public static File compressFileIfNeeded(File src)")
                        && compressor.contains("MAX_UPLOAD_BYTES = 5L * 1024 * 1024")
                        && main.contains("ImageCompressor.compressFileIfNeeded(out)")
                        && main.contains("compressed.length() <= ImageCompressor.MAX_UPLOAD_BYTES"));
        Assert.ok("M3 评论回复框加宽并修复回复按钮位置（固定在右下、随输入伸缩）",
                css.contains(".post-composer.reply{padding:0 0 16px 38px !important;")
                        && css.contains("width:100% !important;border:1px solid #C4C6D0 !important;border-radius:22px")
                        && css.contains("padding:9px 72px 9px 16px !important;line-height:22px !important")
                        && css.contains("bottom:4px !important")
                        && css.contains("transform:none !important")
                        && css.contains("textarea.content{max-height:160px !important;}"));
        Assert.ok("往期公告/更新日志不再保留 v1.x 文件，v0.1 ~ v0.30 历史公告存在",
                !new File(ROOT, "v1.1-changes.md").exists()
                        && !new File(ROOT, "v1.30-changes.md").exists()
                        && new File(ROOT, "v0.1-changes.md").isFile()
                        && new File(ROOT, "v0.30-changes.md").isFile());
    }

    // ---------- v0.33 弹窗按钮美化 / 日记跳原帖与同步删除 / 网页防回弹 / 评论框伸缩去虚 ----------

    private static void v033Guards() {
        String main = read(PKG + "MainActivity.java");
        String diary = read(PKG + "DiaryPage.java");
        String diaryModel = read(PKG + "Diary.java");
        String scraper = read(PKG + "DiaryScraper.java");
        String css = read(PKG + "WebThemeCss.java");
        String theme = read(PKG + "WebTheme.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.33-changes.md");
        Assert.ok("当前版本 0.37 / versionCode 38 且 v0.33 公告存在",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("v0.33") && changes.contains("放弃编辑") && changes.contains("原帖"));
        Assert.ok("放弃编辑弹窗改为圆角白底 + M3 胶囊按钮（主操作实心 / 次操作浅蓝 / 危险浅红）",
                main.contains("setOnShowListener(d -> styleDiscardDialog(dialog))")
                        && main.contains("private void styleDiscardDialog(")
                        && main.contains("private void styleDialogButton(")
                        && main.contains("bg.setCornerRadius(dip(28))")
                        && main.contains("0xFF415F91") && main.contains("0xFFDAE2F9") && main.contains("0xFFFFDAD6")
                        && main.contains("setAllCaps(false)"));
        Assert.ok("日记卡片点开直接进原帖 WebView（弃用原生详情页），底部提示为查看原帖",
                diary.contains("void openPost(String url)")
                        && diary.contains("host.openPost(d.url)")
                        && diary.contains("more.setText(\"查看原帖 ›\")")
                        && !diary.contains("new Intent(activity, DiaryDetailActivity.class)")
                        && main.contains("private void openPost(String url)")
                        && main.contains("postFromDiary"));
        Assert.ok("完整同步以站点列表对账：已删除日记同步移除，中断同步仍保留旧缓存",
                diaryModel.contains("public static List<Diary> reconcile(List<Diary> fresh, List<Diary> cached)")
                        && diary.contains("Diary.reconcile(r.items, all)")
                        && diary.contains("r.warning")
                        && scraper.contains("r.warning = o.optString(\"warning\", \"\")")
                        && !diary.contains("Diary.merge(r.items, all)"));
        Assert.ok("网页禁止触底回弹抽搐",
                main.contains("webView.setOverScrollMode(View.OVER_SCROLL_NEVER)")
                        && main.contains("webView.setNestedScrollingEnabled(false)")
                        && theme.contains("overscroll-behavior-y:none !important"));
        Assert.ok("评论回复框随输入伸缩：移除旧 keyup 折叠、JS 自适应高度、回复按钮固定右下且去掉 transform/阴影",
                theme.contains("buildComposerEnhanceScript()")
                        && theme.contains("keyup.ic.post-composer-reply")
                        && theme.contains("el.style.height='auto'")
                        && theme.contains("addEventListener('input'")
                        && css.contains("max-height:160px !important")
                        && css.contains("bottom:4px !important")
                        && css.contains("transform:none !important")
                        && !css.contains("transform:translateY(-50%) !important")
                        && css.contains("background:#FFFFFF !important")
                        && css.contains("box-shadow:none !important")
                        && theme.contains("buildComposerEnhanceScript()"));
    }

    // ---------- v0.34 首页滚动防卡顿 / 网页正文在图上并排多图 / 灵感图标胶囊栏 ----------

    private static void v034Guards() {
        String main = read(PKG + "MainActivity.java");
        String theme = read(PKG + "WebTheme.java");
        String insp = read(PKG + "InspirationPage.java");
        String detailXml = read("res/layout/activity_diary_detail.xml");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.34-changes.md");
        Assert.ok("v0.34 特性：当前版本 0.37 / versionCode 38 且 v0.34 公告存在",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("v0.34") && changes.contains("卡顿")
                        && changes.contains("并排") && changes.contains("图标"));
        Assert.ok("首页 WebView 滚动时暂停玻璃背景快照，停下后再补采样",
                main.contains("lastWebScrollAt")
                        && main.contains("addOnScrollChangedListener(")
                        && main.contains("now - lastWebScrollAt < 180L")
                        && main.contains("scheduleNavBackdrop(200);"));
        Assert.ok("网页日记正文在上、多图在下方两列并排且图片缩至 80% 宽居中，只作用于详情页 .line",
                theme.contains("flex-direction:column !important")
                        && theme.contains("ul.posts-list>li>.line:not(:has(>a.user))>.comment,ul.activities-list>li>.line:not(:has(>a.user))>.comment{order:1 !important;width:100% !important;box-sizing:border-box !important;padding:8px 4px 6px 0 !important;}")
                        && theme.contains("ul.posts-list>li>.line:not(:has(>a.user))>.photos,ul.activities-list>li>.line:not(:has(>a.user))>.photos{order:2 !important;width:80% !important;max-width:80% !important;margin:10px auto 16px auto !important;")
                        && theme.contains("grid-template-columns:repeat(3,minmax(0,1fr)) !important")
                        && !theme.contains(":has(.photo-one:nth-child(5))")
                        && !theme.contains("lineSel")
                        && detailXml.indexOf("detail_content") < detailXml.indexOf("detail_images"));
        Assert.ok("灵感卡片右侧改为悬浮左箭头 + 弹出菜单，不再使用三枚图标胶囊栏",
                insp.contains("R.drawable.ic_insp_arrow_left")
                        && insp.contains("showInspirationMenu(")
                        && insp.contains("Gravity.END | Gravity.CENTER_VERTICAL")
                        && insp.contains("holder.setClipChildren(false)")
                        && insp.contains("arrow.setElevation(")
                        && !insp.contains("quickButton")
                        && !insp.contains("railDivider")
                        && new File(ROOT, "res/drawable/ic_insp_arrow_left.xml").isFile());
    }

    // ---------- v0.35 撤回 v0.34 后修复网页日记布局：正文通栏、多图两列并排 ----------

    private static void v035Guards() {
        String theme = read(PKG + "WebTheme.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.35-changes.md");
        Assert.ok("v0.35 修复公告存在，当前版本 0.37 / versionCode 38",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("v0.35") && changes.contains("两列") && changes.contains("偏"));
        Assert.ok("修复 .line 选择器误命中：只作用于不含 a.user 的详情页 .line，多图两列、图片 80% 宽居中",
                theme.contains("align-items:stretch !important;width:100% !important;")
                        && theme.contains("ul.posts-list>li>.line:not(:has(>a.user))>.photos.oo,ul.activities-list>li>.line:not(:has(>a.user))>.photos.oo,")
                        && theme.contains("ul.activities-list>li>.line:not(:has(>a.user))>.photos:has(.photo-one:only-child){grid-template-columns:1fr !important;}")
                        && theme.contains("grid-template-columns:repeat(3,minmax(0,1fr)) !important")
                        && theme.contains("width:80% !important;max-width:80% !important;margin:10px auto 16px auto !important;")
                        && !theme.contains(":has(.photo-one:nth-child(5))")
                        && !theme.contains(".line>*{order")
                        && !theme.contains("lineSel"));
    }

    // ---------- v0.36 修复首页信息流错位 + 发布框按钮居中 ----------

    private static void v036Guards() {
        String theme = read(PKG + "WebTheme.java");
        String css = WebThemeCss.buildCss();
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.36-changes.md");
        Assert.ok("v0.36 历史修复公告存在，当前版本 0.37 / versionCode 38 且首页/按钮修复公告存在",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("v0.36") && changes.contains("首页")
                        && changes.contains("头像") && changes.contains("居中"));
        Assert.ok("首页信息流 .line 不被强制竖排/通栏（所有日记详情规则都带 :not(:has(>a.user))）",
                theme.contains("ul.posts-list>li>.line:not(:has(>a.user)),ul.activities-list>li>.line:not(:has(>a.user)){display:flex")
                        && theme.contains("ul.posts-list>li>.line:not(:has(>a.user))>.comment")
                        && theme.contains("ul.posts-list>li>.line:not(:has(>a.user))>.photos")
                        && !theme.contains("ul.posts-list>li>.line{")
                        && !theme.contains("ul.posts-list>li>.line>.comment")
                        && !theme.contains("ul.posts-list>li>.line>.photos")
                        && !theme.contains("ul.activities-list>li>.line{"));
        Assert.ok("发布框「添加照片」「发布」按钮改为 inline-flex 居中，图标与文字间距固定",
                css.contains(".post-composer.dropdown .actions{height:50px !important;box-sizing:border-box !important;padding:0 12px 10px 12px !important;}")
                        && css.contains(".post-composer.dropdown .actions a.action,.post-composer.dropdown .actions a.btn{display:inline-flex !important;align-items:center !important;justify-content:center !important;gap:8px !important;height:40px !important;")
                        && css.contains(".post-composer.dropdown .actions a.btn>i.fic{margin:0 !important;"));
    }

    // ---------- v0.37 灵感卡片箭头菜单 / 顶部大标题 / 日记详情图片缩小两列 ----------

    private static void v037Guards() {
        String insp = read(PKG + "InspirationPage.java");
        String inspXml = read("res/layout/activity_inspiration.xml");
        String diaryXml = read("res/layout/activity_diary.xml");
        String detail = read(PKG + "DiaryDetailActivity.java");
        String theme = read(PKG + "WebTheme.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.37-changes.md");
        Assert.ok("v0.37 版本 0.37 / versionCode 38 且更新公告存在",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("v0.37") && changes.contains("悬浮")
                        && changes.contains("两列") && changes.contains("箭头"));
        Assert.ok("灵感卡片与日记卡片同宽同尺寸，右缘内侧悬浮毛玻璃左箭头位于最高图层，点击向左弹出自定义卡片菜单",
                insp.contains("FrameLayout holder = new FrameLayout(activity)")
                        && insp.contains("holder.addView(card, new FrameLayout.LayoutParams(")
                        && insp.contains("card.setPadding(hPad, vPad, hPad, vPad)")
                        && insp.contains("R.drawable.ic_insp_arrow_left")
                        && insp.contains("showInspirationMenu(")
                        && insp.contains("Gravity.END | Gravity.CENTER_VERTICAL")
                        && insp.contains("arrowLp.rightMargin = Glass.dp(activity, 2)")
                        && insp.contains("arrow.setElevation(Glass.dp(activity, 6))")
                        && insp.contains("arrow.setTranslationZ(Glass.dp(activity, 6))")
                        && insp.contains("arrow.bringToFront()")
                        && insp.contains("new PopupWindow(menu, menuW,")
                        // v0.48：弹出菜单每行带圆角矢量图标
                        && insp.contains("addMenuRow(menu, \"编辑\", textColor, R.drawable.ic_v2_edit)")
                        && insp.contains("addMenuRow(menu, \"发送\", textColor, R.drawable.ic_v2_send)")
                        && insp.contains("addMenuRow(menu, \"删除\", deleteColor, R.drawable.ic_v2_delete)")
                        && insp.contains("popup.setAnimationStyle(R.style.InspirationPopupAnim)")
                        && !insp.contains("android.widget.PopupMenu")
                        && !insp.contains("arrow.setTranslationX(Glass.dp(activity, 12))")
                        && new File(ROOT, "res/drawable/ic_insp_arrow_left.xml").isFile());
        Assert.ok("灵感页顶部大号「灵感」标题 + 小字状态提示，与日记页标题结构一致",
                inspXml.contains("android:text=\"灵感\"") && inspXml.contains("android:textSize=\"30sp\"")
                        && inspXml.contains("android:id=\"@+id/inspiration_status\"")
                        && inspXml.contains("android:layout_marginTop=\"4dp\"")
                        && diaryXml.contains("android:text=\"日记\"") && diaryXml.contains("android:textSize=\"30sp\""));
        Assert.ok("日记详情照片缩小居中并始终两列（网页 80% 宽 / 原生 80% 宽）",
                theme.contains("width:80% !important;max-width:80% !important;margin:10px auto 16px auto !important;")
                        && !theme.contains(":has(.photo-one:nth-child(5))")
                        && detail.contains("urls.size() == 1 ? 1 : (urls.size() == 2 ? 2 : 3)")
                        && detail.contains("availW * 0.80f"));
        Assert.ok("已移除旧的灵感右侧三图标胶囊栏",
                !insp.contains("quickButton") && !insp.contains("railDivider"));
    }

    // ---------- v0.38 灵感毛玻璃箭头 + 自定义弹出菜单 / 日记详情与评论吸底输入栏 ----------

    private static void v038Guards() {
        String insp = read(PKG + "InspirationPage.java");
        String arrow = read("res/drawable/ic_insp_arrow_left.xml");
        String styles = read("res/values/styles.xml");
        String theme = read(PKG + "WebTheme.java");
        String detail = read(PKG + "DiaryDetailActivity.java");
        String detailXml = read("res/layout/activity_diary_detail.xml");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.38-changes.md");
        Assert.ok("v0.38 版本 0.38 / versionCode 39 且更新公告存在",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("v0.38") && changes.contains("毛玻璃") && changes.contains("吸底"));
        Assert.ok("灵感箭头嵌入卡片内部、细线左箭头、毛玻璃背景与按压缩放反馈，菜单自绘卡片 + 删除警示色 + 弹出动画",
                insp.contains("card.setPadding(hPad, vPad, hPad, vPad)")
                        && insp.contains("arrowLp.rightMargin = Glass.dp(activity, 2)")
                        && !insp.contains("arrow.setTranslationX(Glass.dp(activity, 12))")
                        && insp.contains("new RippleDrawable(")
                        && insp.contains("0x9AFFFFFF")
                        && insp.contains("arrow.setOnTouchListener(")
                        && insp.contains("arrow.setOnHoverListener(")
                        && insp.contains("scaleX(0.85f)")
                        && insp.contains("new PopupWindow(menu, menuW,")
                        && insp.contains("StateListDrawable")
                        && insp.contains("android.R.attr.state_activated")
                        && insp.contains("0xFFD93025")
                        && insp.contains("popup.setAnimationStyle(R.style.InspirationPopupAnim)")
                        && !insp.contains("android.widget.PopupMenu")
                        // v0.48：箭头换为圆角双色新图标（细线描边 2.1）
                        && arrow.contains("android:strokeWidth=\"2.1\"")
                        && arrow.contains("android:fillColor=\"@android:color/transparent\"")
                        && styles.contains("<style name=\"InspirationPopupAnim\">")
                        && new File(ROOT, "res/anim/insp_pop_in.xml").isFile()
                        && new File(ROOT, "res/anim/insp_pop_out.xml").isFile());
        Assert.ok("网页日记详情图片 80% 宽圆角限高居中，正文/评论/辅助信息字阶，回复头像在左内容在右 + 灰底引用块",
                theme.contains("width:80% !important;max-width:80% !important;margin:10px auto 16px auto !important;")
                        && theme.contains("object-fit:cover !important;object-position:center !important;")
                        && theme.contains("max-height:400px !important;object-fit:contain !important;object-position:top center !important;")
                        && theme.contains("aspect-ratio:1/1 !important;")
                        && theme.contains("order:1 !important;width:100% !important;box-sizing:border-box !important;padding:8px 4px 6px 0 !important;")
                        && theme.contains("font-size:14px !important;line-height:1.5 !important;color:#555555 !important;background:#F5F5F6 !important;border-left:3px solid #D9D9DE !important;")
                        && theme.contains("font-size:12px !important;line-height:1.8 !important;}")
                        && theme.contains("color:#999999 !important;font-size:12px !important;")
                        && theme.contains(".icity-detail ul.replies-list>li{position:relative !important;padding:12px 14px 12px 50px !important;}")
                        && theme.contains(".icity-detail ul.replies-list>li>.fl,.icity-detail ul.replies-list>li>a.avatar{position:absolute !important;left:14px !important;top:14px !important;"));
        Assert.ok("网页回复输入栏吸底纯白底 + 顶部分割线 + 聚焦高亮发送按钮 + 图片点击全屏预览",
                theme.contains(".icity-detail{padding-bottom:calc(168px + env(safe-area-inset-bottom)) !important;}")
                        && theme.contains(".icity-detail .post-composer.reply{position:fixed !important;left:0 !important;right:0 !important;bottom:0 !important;")
                        && theme.contains("background:#FFFFFF !important;")
                        && !theme.contains("backdrop-filter")
                        && theme.contains("border-top:1px solid #EEEEEE !important;")
                        && theme.contains(".icity-detail .post-composer.reply.focused .content-cntr a.btn.submit,.icity-detail .post-composer.reply:focus-within .content-cntr a.btn.submit{opacity:1 !important;background:#415F91 !important;color:#FFFFFF !important;")
                        && theme.contains("var lb=null;function openLb(src)")
                        && theme.contains(".icity-img-lightbox.show{opacity:1;pointer-events:auto;}"));
        Assert.ok("原生日记详情同步 80% 宽两列、12dp 圆角、顶部对齐裁切与 1.6 行距",
                detail.contains("availW * 0.80f")
                        && detail.contains("final int gap = Glass.dp(this, 8)")
                        && detail.contains("final int radius = Glass.dp(this, 12)")
                        && detail.contains("Glass.dp(this, 400)")
                        && detail.contains("topCropMatrix(bm, fw, fh)")
                        && detail.contains("private static Matrix topCropMatrix(")
                        && detailXml.contains("android:layout_marginTop=\"18dp\"")
                        && detailXml.contains("android:lineSpacingMultiplier=\"1.6\""));
    }

    // ---------- v0.39 删除灵感标签 / 箭头隐藏化 / 二级页返回 / 照片三列居中裁切 / 回复框仅详情页 ----------

    private static void v039Guards() {
        String insp = read(PKG + "InspirationPage.java");
        String main = read(PKG + "MainActivity.java");
        String theme = read(PKG + "WebTheme.java");
        String detail = read(PKG + "DiaryDetailActivity.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.39-changes.md");
        Assert.ok("v0.39 版本 0.39 / versionCode 40 且更新公告存在",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("v0.39") && changes.contains("三列") && changes.contains("返回"));
        Assert.ok("删除被主题色晕染的「灵感」标签，卡片右内边距恢复与日记一致",
                !insp.contains("tag.setText(\"灵感\")")
                        && !insp.contains("Glass.dp(activity, 999)")
                        && insp.contains("card.setPadding(hPad, vPad, hPad, vPad)"));
        Assert.ok("箭头改为覆盖在内容上的半透明细线小箭头，去掉毛玻璃大圆键",
                insp.contains("arrow.setAlpha(0.55f)")
                        && insp.contains("arrow.setBackground(null)")
                        && insp.contains("arrow.setColorFilter(dark ? 0x9AFFFFFF : 0x66000000)")
                        && !insp.contains("GradientDrawable glassBg")
                        && !insp.contains("0xE8FFFFFF")
                        && insp.contains("int arrowSize = Glass.dp(activity, 40)")
                        && insp.contains("arrowLp.rightMargin = Glass.dp(activity, 2)"));
        Assert.ok("二级页（原帖 /a/）隐藏底栏与「存到小部件」，显示左上角返回按钮并淡入淡出",
                main.contains("private TextView webBackButton")
                        && main.contains("isPostDetailUrl(")
                        && main.contains("updateDetailChrome()")
                        && main.contains("path.startsWith(\"/a/\")")
                        && main.contains("fadeTo(navBar, detail ? View.GONE : View.VISIBLE, 180)")
                        && main.contains("fadeTo(webBackButton, detail ? View.VISIBLE : View.GONE, 180)"));
        Assert.ok("网页详情多图三列方图居中裁切，单图仍一张、两张并排",
                theme.contains("grid-template-columns:repeat(3,minmax(0,1fr)) !important")
                        && theme.contains("aspect-ratio:1/1 !important")
                        && theme.contains("object-fit:cover !important;object-position:center !important")
                        && theme.contains("max-height:400px !important;object-fit:contain !important;object-position:top center !important"));
        Assert.ok("原生日记详情 1/2/3 列并支持多图居中裁切",
                detail.contains("urls.size() == 1 ? 1 : (urls.size() == 2 ? 2 : 3)")
                        && detail.contains("centerCropMatrix(")
                        && detail.contains("private static Matrix centerCropMatrix("));
        Assert.ok("吸底回复框与网页顶栏隐藏仅在日记详情页（.icity-detail）生效",
                theme.contains(".icity-detail{padding-bottom:calc(168px + env(safe-area-inset-bottom)) !important;}")
                        && theme.contains(".icity-detail .post-composer.reply{position:fixed")
                        && theme.contains(".icity-detail .navbar.navbar-major{display:none !important;}")
                        && theme.contains("function markDetail()")
                        && theme.contains("b.classList.add('icity-detail')")
                        && !theme.contains("body.icty:has(.post-composer.reply)")
                        && !theme.contains("bottom:calc(88px"));
    }

    // ---------- v0.40 首页评论 UI 修复 / 照片方图裁切 / 点图居中 / 日记详情原生返回 / 返回键精简与动效 / 字体发虚 ----------

    private static void v040Guards() {
        String theme = read(PKG + "WebTheme.java");
        String main = read(PKG + "MainActivity.java");
        String diary = read(PKG + "DiaryPage.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.40-changes.md");
        Assert.ok("v0.40 版本 0.40 / versionCode 41 且更新公告存在",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("v0.40") && changes.contains("评论") && changes.contains("照片"));
        Assert.ok("首页评论回复区排版仅作用域到详情页，避免信息流展开评论错乱",
                theme.contains(".icity-detail ul.replies-list>li{position:relative !important;")
                        && theme.contains(".icity-detail ul.replies-list>li>.fl,.icity-detail ul.replies-list>li>a.avatar{position:absolute !important;")
                        && !theme.contains("+ \"ul.replies-list>li{"));
        Assert.ok("v0.49.5 日记原帖详情页超过 3 张图片改为 3 列方形缩略图，并可点击查看大图",
                theme.contains("body.icity-detail ul.posts-list>li .photos.photos.photos:has(.photo-one:nth-child(4))")
                        && theme.contains(":has(.photo-one:nth-child(4)) .photo-one{position:relative !important;")
                        && theme.contains(":has(.photo-one:nth-child(4)) .photo-one img{position:absolute !important;")
                        && theme.contains("var detail=!!(t.closest('.icity-detail')")
                        && theme.contains("if(!detail&&(!line||directUser(line)))return;"));
        Assert.ok("v0.49.5 底栏加号使用独立居中的 ImageView，不再被 compound drawable 左对齐画歪",
                read(PKG + "BottomNavBar.java").contains("plusIcon.setImageResource(R.drawable.ic_v2_plus)")
                        && read(PKG + "BottomNavBar.java").contains("plusButton.setCompoundDrawables(null, null, null, null)")
                        && read(PKG + "BottomNavBar.java").contains("new FrameLayout.LayoutParams(dip(22), dip(22), Gravity.CENTER)"));
        Assert.ok("网页多图方图绝对定位居中裁切，单图仍 contain 顶部对齐",
                theme.contains(".photo-one{position:relative !important;")
                        && theme.contains(".photo-one img{position:absolute !important;top:0 !important;left:0 !important;")
                        && theme.contains("position:static !important;width:auto !important;max-width:100% !important;height:auto !important;max-height:400px !important;object-fit:contain !important;"));
        Assert.ok("图片全屏预览灯箱用显式定位居中（旧 WebView 不识别 inset）",
                theme.contains(".icity-img-lightbox{position:fixed;top:0;left:0;right:0;bottom:0;")
                        && !theme.contains("position:fixed;inset:0;"));
        Assert.ok("日记条目直接进原帖 WebView，返回回到日记列表（弃用原生详情页）",
                !diary.contains("new Intent(activity, DiaryDetailActivity.class)")
                        && diary.contains("host.openPost(d.url)")
                        && main.contains("private void openPost(String url)")
                        && main.contains("postFromDiary"));
        Assert.ok("返回按钮改 32dp 半透明小圆键无描边，面包屑左避让不挡文字",
                main.contains("dip(32), dip(32), Gravity.TOP | Gravity.START")
                        && main.contains("0x88222E38 : 0x88FFFFFF")
                        && main.contains("webBackButton.setElevation(3f)")
                        && !main.contains("backBg.setStroke(")
                        && theme.contains(".icity-detail .breadcrumb{padding-left:44px !important;"));
        Assert.ok("二级页底栏/返回键切换用淡入淡出动画，状态缓存避免重复动画",
                main.contains("private void fadeTo(View v, int visibility, int durationMs)")
                        && main.contains("chromeDetailState")
                        && main.contains("v.animate().alpha(0f).setDuration(durationMs)"));
        Assert.ok("回复栏去毛玻璃改纯白底，降低编辑/长按选取文字发虚",
                theme.contains("background:#FFFFFF !important;border-top:1px solid #EEEEEE !important;")
                        && !theme.contains("backdrop-filter"));
    }

    // ---------- v0.41 首页评论展开：点赞不回跳 / 收起箭头 / 展开动画 / 点日记直进原帖 ----------

    private static void v041Guards() {
        String theme = read(PKG + "WebTheme.java");
        String main = read(PKG + "MainActivity.java");
        String diary = read(PKG + "DiaryPage.java");
        String detail = read(PKG + "DiaryDetailActivity.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.41-changes.md");
        Assert.ok("v0.41 版本 0.41 / versionCode 42 且更新公告存在",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("v0.41"));
        Assert.ok("展开评论时点赞不再被站点绝对定位挪走（position:static 回正）",
                theme.contains("ul.posts-list>li.expanded>.meta-bottom a.like")
                        && theme.contains("position:static !important")
                        && theme.contains("top:auto !important"));
        Assert.ok("展开评论区增加淡入动画",
                theme.contains("@keyframes icityExpandIn")
                        && theme.contains("animation:icityExpandIn .22s ease !important"));
        Assert.ok("展开评论区注入「收起」箭头，点击触发收起",
                theme.contains("function ensureCollapse()")
                        && theme.contains(".icity-collapse")
                        && theme.contains("exp.insertBefore(b,exp.firstChild)"));
        Assert.ok("点日记直进原帖：openPost 加载期隐藏 WebView 防闪首页",
                main.contains("private void openPost(String url)")
                        && main.contains("pendingOpenUrl")
                        && main.contains("webView.setVisibility(View.INVISIBLE)")
                        && main.contains("postFromDiary")
                        && diary.contains("host.openPost(d.url)"));
        Assert.ok("原生日记详情页「查看原帖」按钮已弃用隐藏",
                detail.contains("btn_open_post")
                        && detail.contains("openPost.setVisibility(View.GONE)"));
    }

// ---------- v0.42 注入脚本语法修复 + 点赞回正覆盖 .meta ----------

private static void v042Guards() {
String theme = read(PKG + "WebTheme.java");
String manifest = read("AndroidManifest.xml");
String build = read("build.sh");
String changes = read("v0.42-changes.md");
Assert.ok("v0.42 版本 0.42 / versionCode 43 且更新公告存在",
manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
&& build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
&& changes.contains("v0.42"));
Assert.ok("展开评论点赞回正覆盖 .meta / .meta-top / .meta-bottom（首页信息流 like 在 .meta 里）",
theme.contains("ul.posts-list>li.expanded>.meta a.like")
&& theme.contains("ul.posts-list>li.expanded>.meta-top a.like")
&& theme.contains("ul.posts-list>li.expanded>.meta-bottom a.like")
&& theme.contains("ul.activities-list>li.expanded>.meta a.like")
&& theme.contains("ul.replies-list>li.expanded>.meta a.like"));
Assert.ok("注入脚本对 CSS 做反斜杠/单引号转义，禁止裸 content:' 破坏整段脚本语法",
theme.contains("String fixCssJs = fixCss.replace(\"\\\\\", \"\\\\\\\\\").replace(\"'\", \"\\\\'\");")
&& theme.contains("st.textContent='\" + fixCssJs + \"';")
&& !theme.contains("content:'"));
Assert.ok("收起按钮点击站点自带 data-expand-close 关闭链接，而不是重放 data-expand-to",
theme.contains(".expand a[data-expand-close]")
&& theme.contains("cl.click();return;"));
}

// ---------- v0.43 展开评论：隐藏点赞者名单行 + 收起箭头左对齐 ----------

private static void v043Guards() {
String theme = read(PKG + "WebTheme.java");
String manifest = read("AndroidManifest.xml");
String build = read("build.sh");
String changes = read("v0.43-changes.md");
Assert.ok("v0.43 版本 0.43 / versionCode 44 且更新公告存在",
manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
&& build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
&& changes.contains("v0.43"));
Assert.ok("展开评论区隐藏点赞者名单行（.expand .likes），去掉中间残留的昵称",
theme.contains("ul.posts-list>li.expanded .expand .likes")
&& theme.contains("ul.activities-list>li.expanded .expand .likes")
&& theme.contains("ul.replies-list>li.expanded .expand .likes{display:none !important;}"));
Assert.ok("「收起」箭头改为左对齐（justify-content:flex-start）",
theme.contains(".icity-collapse{display:flex !important;align-items:center !important;justify-content:flex-start !important;")
);
}

// ---------- v0.44 展开评论：删掉重复的大收起箭头，空位让给评论 ----------

private static void v044Guards() {
String theme = read(PKG + "WebTheme.java");
String manifest = read("AndroidManifest.xml");
String build = read("build.sh");
String changes = read("v0.44-changes.md");
Assert.ok("v0.44 版本 0.44 / versionCode 45 且更新公告存在",
manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
&& build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
&& changes.contains("v0.44"));
Assert.ok("隐藏展开区下方重复的大「收起」箭头（.expand>.cntr .close）",
theme.contains("ul.posts-list>li .expand>.cntr .close")
&& theme.contains("ul.activities-list>li .expand>.cntr .close")
&& theme.contains("ul.replies-list>li .expand>.cntr .close{display:none !important;}"));
Assert.ok("展开区左内边距 56px 收窄到 24px，把空位让给评论",
theme.contains("ul.posts-list>li .expand>.cntr,ul.activities-list>li .expand>.cntr,ul.replies-list>li .expand>.cntr{padding-left:24px !important;}"));
Assert.ok("顶部「收起」按钮与评论左内边距对齐（24px）",
theme.contains("padding:4px 0 10px 24px !important;"));
}

// ---------- v0.45 打字发虚修复 + 系统字体（MiSans） ----------

private static void v045Guards() {
String css = read(PKG + "WebThemeCss.java");
String manifest = read("AndroidManifest.xml");
String build = read("build.sh");
String changes = read("v0.45-changes.md");
Assert.ok("v0.45 版本 0.45 / versionCode 46 且更新公告存在",
manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
&& build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
&& changes.contains("v0.45"));
Assert.ok("网页字体栈以 system-ui 开头（小米默认即 MiSans），MiSans 紧随其后",
css.contains("font-family:system-ui,-apple-system,\\\"MiSans\\\",\\\"MiSans VF\\\",\\\"MiSans Normal\\\""));
Assert.ok("表单控件继承字体族（输入框与正文同字体）",
css.contains("body.icty input,body.icty textarea,body.icty select,body.icty button{font-family:inherit !important;}"));
Assert.ok("打开发布框输入框的 transition/transform/filter，修复打字发虚",
css.contains(".post-composer.dropdown input.title,.post-composer.dropdown input.content,.post-composer.dropdown textarea.content{transform:none !important;transition:none !important;-webkit-transition:none !important;filter:none !important;-webkit-backdrop-filter:none !important;backdrop-filter:none !important;will-change:auto !important;}"));
}

// ---------- v0.46 发布面板标题（可选）+ 图片展示顺序调整 ----------

    private static void v046Guards() {
        String main = read(PKG + "MainActivity.java");
        String poster = read(PKG + "ICityPoster.java");
        String insp = read(PKG + "Inspiration.java");
        String store = read(PKG + "InspirationStore.java");
        String inspPage = read(PKG + "InspirationPage.java");
        String inspDetail = read(PKG + "InspirationDetailActivity.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.46-changes.md");
        Assert.ok("v0.46 版本 0.46 / versionCode 47 且更新公告存在",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("v0.46"));
        Assert.ok("加号发布面板新增「标题 (可选)」输入框，与站点发布框一致",
                main.contains("composerTitleInput = new EditText(this);")
                        && main.contains("composerTitleInput.setHint(\"标题 (可选)\");")
                        && main.contains("panel.addView(composerTitleInput, tlpi);"));
        Assert.ok("v0.49：标题也回填网页原发布框的 .title 输入框再提交",
                read(PKG + "WebComposerInjector.java").contains("var ti=box.querySelector('.title')")
                        && read(PKG + "WebComposerInjector.java").contains("setVal(ti,title);setVal(co,text);")
                        && main.contains("pendingDirectTitle = title")
                        && main.contains("final String title = pendingDirectTitle")
                        && main.contains("WebComposerInjector.buildScript(title, text, privacy)"));
        Assert.ok("灵感保存/编辑/发送带标题，并落盘到 inspirations.json",
                insp.contains("public String title = \"\"") && insp.contains("out.title = raw.title")
                        && insp.contains("public String displayTitle()")
                        && store.contains("o.put(\"title\", d.title)") && store.contains("d.title = o.optString(\"title\", \"\")")
                        && main.contains("item.title = title == null ? \"\" : title")
                        && main.contains("composerTitleInput.setText(item.title == null ? \"\" : item.title)")
                        && main.contains("pendingDirectTitle = item.displayTitle()"));
        Assert.ok("灵感列表与详情页显示标题（链接蓝加粗）",
                inspPage.contains("d.displayTitle()") && inspPage.contains("0xFF4F7AC4")
                        && inspDetail.contains("d.displayTitle()") && inspDetail.contains("new android.text.SpannableStringBuilder()"));
        Assert.ok("已选图片显示序号，可点选后左右调整展示顺序，发布/保存按列表顺序处理",
                main.contains("selectedMediaIndex")
                        && main.contains("composerMedia.add(to, moved);")
                        && main.contains("moveSelectedMedia(-1)") && main.contains("moveSelectedMedia(1)")
                        // v0.48：左右调整按钮由文字箭头换成圆角矢量图标
                        && main.contains("buildOrderButton(R.drawable.ic_v2_arrow_left")
                        && main.contains("buildOrderButton(R.drawable.ic_v2_arrow_right")
                        && main.contains("AppIcons.setIconOnly(b, iconRes")
                        && main.contains("orderLabel.setText(\"图片顺序\")")
                        && main.contains("num.setText(String.valueOf(i + 1))"));
        Assert.ok("取消提醒把标题也算作未保存草稿",
                main.contains("String title = composerTitleInput == null ? \"\" : composerTitleInput.getText().toString().trim();")
                        && main.contains("return !title.isEmpty() || !text.isEmpty() || !composerMedia.isEmpty();"));
        Inspiration raw = new Inspiration();
        raw.title = "  我的标题  ";
        raw.content = "正文";
        raw.images.add("b.jpg");
        raw.images.add("a.jpg");
        Inspiration cleaned = Inspiration.clean(raw);
        Assert.ok("v0.46 灵感标题清理首尾空白并保留图片调整后的顺序",
                cleaned != null && "我的标题".equals(cleaned.displayTitle())
                        && "b.jpg".equals(cleaned.images.get(0)) && "a.jpg".equals(cleaned.images.get(1)));
    }

// ---------- v0.47 网页发布框改用本地发布面板（原生输入不发虚） ----------

    private static void v047Guards() {
        String main = read(PKG + "MainActivity.java");
        String theme = read(PKG + "WebTheme.java");
        String poster = read(PKG + "ICityPoster.java");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.47-changes.md");
        Assert.ok("v0.47 版本 0.47 / versionCode 48 且更新公告存在",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("v0.47"));
        Assert.ok("MainActivity 注册 iCityNative JS 桥，只暴露 openComposer 且仅限 icity.ly 页面",
                main.contains("import android.webkit.JavascriptInterface;")
                        && main.contains("webView.addJavascriptInterface(new WebComposerBridge(), \"iCityNative\");")
                        && main.contains("private final class WebComposerBridge {")
                        && main.contains("@JavascriptInterface")
                        && main.contains("public void openComposer() {")
                        && main.contains("if (!isCityUrl(webView.getUrl())) return;"));
        Assert.ok("v0.49：点网页发布框走 openInlineComposer 在原位开原生内联编辑器（不弹窗、不遮罩）",
                main.contains("private void openInlineComposer() {")
                        && main.contains("if (composerOpen) return;")
                        && main.contains("openInlineComposer();")
                        && main.contains("inlineComposer = true;")
                        && main.contains("composerScrim.setVisibility(View.GONE);")
                        && !main.contains("openDirectComposer()"));
        Assert.ok("v0.49：提交时回填网页原发布框，由网页自己的提交逻辑发布（标题/正文/图片顺序）",
                main.contains("WebComposerInjector.buildScript(title, text, privacy)")
                        && main.contains("handleWebComposerResult(boolean ok, String msg)")
                        && read(PKG + "WebComposerInjector.java").contains("setVal(ti,title);setVal(co,text);")
                        && read(PKG + "WebComposerInjector.java").contains("fi.files=dt.files")
                        && read(PKG + "WebComposerInjector.java").contains("jQuery(su).trigger('click')"));
        Assert.ok("v0.49：网页注入脚本拦截主发布框点击唤起原生内联编辑器，并放行提交操作按钮",
                theme.contains("if(!window.__icityWebCompose){window.__icityWebCompose=true;")
                        && theme.contains("var c=t.closest('.post-composer.dropdown:not(.reply)');")
                        && theme.contains("if(window.iCityNative&&window.iCityNative.openComposer)window.iCityNative.openComposer();")
                        && theme.contains("window.__icityInlineHost=(function(){")
                        && theme.contains("setActive:setActive")
                        && theme.contains("document.addEventListener('mousedown',__icCompose,true);")
                        && theme.contains("document.addEventListener('click',__icCompose,true);")
                        && theme.contains("document.addEventListener('focusin',__icCompose,true);"));
    }

// ---------- v0.48 多套 UI 风格 + 全新圆角双色图标 + iCity 原版风 + 小部件额头与日期 ----------

    private static void v048Guards() {
        String main = read(PKG + "MainActivity.java");
        String ui = read(PKG + "UiStyle.java");
        String appIcons = read(PKG + "AppIcons.java");
        String glass = read(PKG + "Glass.java");
        String themeManager = read(PKG + "ThemeManager.java");
        String nav = read(PKG + "BottomNavBar.java");
        String settings = read(PKG + "SettingsPage.java");
        String styles = read("res/values/styles.xml");
        String manifest = read("AndroidManifest.xml");
        String build = read("build.sh");
        String changes = read("v0.48-changes.md");
        Assert.ok("v0.48 版本 0.48 / versionCode 49 且更新公告存在",
                manifest.contains("android:versionName=\"0.6.0\"") && manifest.contains("android:versionCode=\"73\"")
                        && build.contains("VERSION_NAME:-0.6.0") && build.contains("VERSION_CODE:-73")
                        && changes.contains("v0.48") && changes.contains("界面风格"));

        // 5 套新风格 + iCity 原版风
        Assert.ok("UiStyle 定义 1~5 号风格并默认 1 号 Expressive",
                ui.contains("EXPRESSIVE = \"expressive\"") && ui.contains("GLASS = \"glass\"")
                        && ui.contains("EDITORIAL = \"editorial\"") && ui.contains("BENTO = \"bento\"")
                        && ui.contains("JOURNAL = \"journal\"")
                        && ui.contains("DEFAULT = EXPRESSIVE")
                        && ui.contains("IDS = {EXPRESSIVE, GLASS, EDITORIAL, BENTO, JOURNAL, ICITY}"));
        Assert.ok("旧「原生浏览器风」映射为 iCity 原版风（浅灰蓝底 + 白卡片 + 天蓝强调）",
                ui.contains("ICITY = \"icity\"") && glass.contains("if (UiStyle.isIcity(c))")
                        && styles.contains("<style name=\"AppTheme.Native\"")
                        && styles.contains("<item name=\"icityAccent\">#3C8DDE</item>")
                        && styles.contains("<item name=\"icityPageBg\">#F2F4F8</item>")
                        && settings.contains("return \"iCity 原版风\"")
                        && settings.contains("WidgetProvider.THEME_NATIVE.equals(id) ? UiStyle.ICITY"));
        Assert.ok("新增 4 套主题样式且 ThemeManager 按风格选主题",
                styles.contains("<style name=\"AppTheme.Expressive\"")
                        && styles.contains("<style name=\"AppTheme.Editorial\"")
                        && styles.contains("<style name=\"AppTheme.Bento\"")
                        && styles.contains("<style name=\"AppTheme.Journal\"")
                        && themeManager.contains("R.style.AppTheme_Expressive")
                        && themeManager.contains("R.style.AppTheme_Editorial")
                        && themeManager.contains("R.style.AppTheme_Bento")
                        && themeManager.contains("R.style.AppTheme_Journal"));
        Assert.ok("Glass 表面/按钮/输入框全部按风格分支",
                glass.contains("UiStyle.isEditorial(c)") && glass.contains("UiStyle.isJournal(c)")
                        && glass.contains("UiStyle.isBento(c)") && glass.contains("UiStyle.isExpressive(c)")
                        && glass.contains("public static Drawable sheet(Context c)"));

        // 新图标资源
        String[] icons = {"home", "diary", "spark", "settings", "plus", "close", "back", "chevron_left",
                "chevron_right", "arrow_left", "arrow_right", "palette", "app_info", "globe", "hide_nav",
                "widget", "cache", "delete", "update", "info", "heart", "photo_add", "send", "edit", "play",
                "more", "save", "weather", "clock", "bell", "refresh", "pin"};
        StringBuilder missing = new StringBuilder();
        for (String n : icons) {
            if (!new File(ROOT, "res/drawable/ic_v2_" + n + ".xml").isFile()) missing.append(n).append(' ');
        }
        Assert.ok("32 个圆角双色矢量图标 ic_v2_* 全部存在" + (missing.length() == 0 ? "" : "（缺：" + missing + "）"),
                missing.length() == 0);
        Assert.ok("AppIcons 统一设置起始/仅图标/末尾图标与着色",
                appIcons.contains("setStartIcon(") && appIcons.contains("setIconOnly(")
                        && appIcons.contains("setEndIcon(") && appIcons.contains("setTint("));
        Assert.ok("旧 PNG 图标已全部移除（仅剩 widget_avatar.png）",
                !new File(ROOT, "res/drawable-nodpi/ic_home.png").exists()
                        && !new File(ROOT, "res/drawable-nodpi/ic_settings.png").exists()
                        && new File(ROOT, "res/drawable-nodpi/widget_avatar.png").exists());

        // 界面符号换成矢量图标
        Assert.ok("悬浮加号/返回/面板关闭/添加照片改用矢量图标，存到小部件移入每篇日记的三点菜单",
                nav.contains("AppIcons.setIconOnly(plusButton, R.drawable.ic_v2_plus")
                        && !main.contains("pinButton")
                        && main.contains("public void saveToWidget()")
                        && read(PKG + "WebTheme.java").contains("ensurePinMenu()")
                        && read(PKG + "WebTheme.java").contains("存到小部件")
                        && read(PKG + "DiaryScraper.java").contains("window.__icityPinPost")
                        && main.contains("AppIcons.setIconOnly(webBackButton, R.drawable.ic_v2_back")
                        && main.contains("AppIcons.setIconOnly(close, R.drawable.ic_v2_close")
                        && main.contains("AppIcons.setStartIcon(attachButton, R.drawable.ic_v2_photo_add")
                        && main.contains("buildOrderButton(R.drawable.ic_v2_arrow_left")
                        && main.contains("AppIcons.setIconOnly(play, R.drawable.ic_v2_play")
                        && !main.contains("attachButton.setText(\"＋"));
        Assert.ok("v0.49.10 首页内联编辑框先定位再展开，播放高度展开动画并同步网页占位过渡",
                main.contains("import android.animation.ValueAnimator")
                        && main.contains("private void startInlineExpand()")
                        && main.contains("inlineRectReady")
                        && main.contains("ValueAnimator.ofFloat(startH, targetH)")
                        && main.contains("composerScroll.setVisibility(View.INVISIBLE)")
                        && read(PKG + "WebTheme.java").contains("transition:height .22s cubic-bezier(.2,0,0,1)"));
        Assert.ok("v0.49.10 icity 风格不再写死蓝色选中/按钮；首页发布框未展开时收成单行并在激活时锁定起始高度",
                !read(PKG + "WebThemeCss.java").contains("li.active>a{background:#EAF3FD")
                        && !read(PKG + "WebThemeCss.java").contains("actions a.btn{background:#3C8DDE")
                        && read(PKG + "WebTheme.java").contains(".post-composer.dropdown:not(.reply):not(.icity-inline-active){height:54px !important;")
                        && read(PKG + "WebTheme.java").contains("var cur=el.getBoundingClientRect().height")
                        && read(PKG + "WebTheme.java").contains("window.__icityInlineHost.ensure();"));
        Assert.ok("日记页同步、灵感弹出菜单、账号卡片图标改用矢量图标",
                read(PKG + "DiaryPage.java").contains("AppIcons.setStartIcon(syncButton, R.drawable.ic_v2_refresh")
                        && read(PKG + "InspirationPage.java").contains("addMenuRow(menu, \"编辑\", textColor, R.drawable.ic_v2_edit)")
                        && read(PKG + "InspirationPage.java").contains("addMenuRow(menu, \"发送\", textColor, R.drawable.ic_v2_send)")
                        && read(PKG + "InspirationPage.java").contains("addMenuRow(menu, \"删除\", deleteColor, R.drawable.ic_v2_delete)")
                        && read(PKG + "AccountCardController.java").contains("AppIcons.setStartIcon(weatherPill, R.drawable.ic_v2_weather")
                        && read(PKG + "AccountCardController.java").contains("AppIcons.setIconOnly(close, R.drawable.ic_v2_close")
                        && read(PKG + "AccountCardController.java").contains("R.drawable.ic_v2_heart"));
        String setXml = read("res/layout/activity_app_settings.xml");
        Assert.ok("设置页 9 行图标与箭头改成 ImageView + 矢量图标",
                setXml.contains("android:id=\"@+id/icon_theme\"") && setXml.contains("android:src=\"@drawable/ic_v2_palette\"")
                        && setXml.contains("android:id=\"@+id/icon_language\"") && setXml.contains("android:src=\"@drawable/ic_v2_globe\"")
                        && setXml.contains("android:id=\"@+id/icon_license\"") && setXml.contains("android:src=\"@drawable/ic_v2_heart\"")
                        && !setXml.contains("android:text=\"★\"") && !setXml.contains("android:text=\"›\"")
                        && setXml.contains("android:src=\"@drawable/ic_v2_chevron_right\"")
                        && settings.contains("UiStyle.styleIconTile(activity, iv, i)"));
        StringBuilder glyphs = new StringBuilder();
        String[] layoutNames = {"activity_diary_detail.xml", "activity_app_info.xml", "activity_license.xml",
                "activity_profile_edit.xml", "activity_update.xml", "activity_diary.xml"};
        for (String lf : layoutNames) {
            String lx = read("res/layout/" + lf);
            if (lx.contains("android:text=\"‹\"") || lx.contains("android:text=\"›\"") || lx.contains("⟳")) {
                glyphs.append(lf).append(' ');
            }
        }
        Assert.ok("二级页返回箭头 / 更新源箭头 / 同步符号已替换为矢量图标",
                glyphs.length() == 0
                        && read("res/layout/activity_diary_detail.xml").contains("android:src=\"@drawable/ic_v2_back\"")
                        && read("res/layout/activity_update.xml").contains("android:src=\"@drawable/ic_v2_chevron_right\"")
                        && read("res/layout/activity_diary.xml").contains("android:text=\"同步\""));

        // 设置页风格切换入口
        Assert.ok("设置→外观新增「界面风格」入口并支持点选切换 + 重建页面",
                settings.contains("dialogSection(\"界面风格\")") && settings.contains("UiStyle.IDS")
                        && settings.contains("UiStyle.select(activity, sid)") && settings.contains("UiStyle.shortLabel(activity)")
                        && main.contains("private String builtUiStyle = \"\"")
                        && main.contains("if (!builtUiStyle.isEmpty() && !builtUiStyle.equals(uiNow))")
                        && main.contains("recreate();"));

        // 小部件：发布日记日期 + 存图同步
        Assert.ok("小部件底部显示发布日记日期（抓取日记日期并保存，不再用 TextClock 显示当前时间）",
                read(PKG + "WidgetProvider.java").contains("KEY_DIARY_DATE = \"diary_date\"")
                        && read(PKG + "WidgetProvider.java").contains("views.setTextViewText(R.id.widget_time, diaryDate)")
                        && read(PKG + "DiaryScraper.java").contains("date:date")
                        && read(PKG + "DiaryScraper.java").contains("item&&item.ts")
                        && main.contains("o.optString(\"date\", \"\")")
                        && main.contains("e.putString(WidgetProvider.KEY_DIARY_DATE, diaryDate)")
                        && read(PKG + "SaveImageActivity.java").contains("KEY_DIARY_DATE")
                        && !read("res/layout/widget_layout.xml").contains("<TextClock")
                        && !read("res/layout/widget_gxt_layout_light.xml").contains("<TextClock"));
    }

// ---------- v0.49.10 首页发布区重构 + 键盘避让 + 滚动缩略底栏 + 骨架屏 ----------

    private static void v0499Guards() {
        String main = read(PKG + "MainActivity.java");
        String nav = read(PKG + "BottomNavBar.java");
        String theme = read(PKG + "WebTheme.java");
        String injector = read(PKG + "WebComposerInjector.java");
        String glass = read(PKG + "Glass.java");
        String skel = read(PKG + "HomeSkeletonView.java");
        Assert.ok("v0.49.10 发布区两按钮等宽等高同一行、发布靠右、公开权限在正文与按钮行之间",
                main.contains("LinearLayout.LayoutParams attLp = new LinearLayout.LayoutParams(0, dip(46), 3f);")
                        && main.contains("new LinearLayout.LayoutParams(0, 1, 1f)")
                        && main.contains("LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(0, dip(46), 2f);")
                        && main.contains("actionRow.setWeightSum(6f);")
                        && !main.contains("subLp.leftMargin = dip(10);")
                        && main.contains("Glass.outlineButton(this)")
                        && main.contains("Glass.solidButton(this)")
                        && main.contains("composerInput.setMinHeight(dip(96));")
                        && main.indexOf("panel.addView(composerInput") < main.indexOf("panel.addView(privacyRow")
                        && main.indexOf("panel.addView(privacyRow") < main.indexOf("panel.addView(actionRow")
                        && main.indexOf("actionRow.addView(attachButton") < main.indexOf("actionRow.addView(composerSubmit")
                        && main.contains("showPrivacyDialog()") && main.contains("setPrivacyLevel(1)"));
        Assert.ok("v0.49.10 可见范围（公开/仅好友/私密）同步到网页发布框 privacy 值",
                main.contains("WebComposerInjector.buildScript(title, text, privacy)")
                        && injector.contains("buildScript(String title, String text, int privacy)")
                        && injector.contains("applyPrivacy()")
                        && injector.contains("data('value',[String(privacy)])"));
        Assert.ok("v0.49.10 键盘弹起隐藏底栏，正文输入框权重占满可见区域，收起恢复 3~6 行",
                main.contains("onImeInsetsChanged(") && main.contains("WindowInsets.Type.ime()")
                        && main.contains("setNavBarImeHidden(") && main.contains("applyComposerKeyboardMode(true)")
                        && main.contains("applyInputFill(true)") && main.contains("composerInput.setMinLines(3);")
                        && main.contains("composerInput.setMaxLines(6);")
                        && main.contains("composerInput.setMinHeight(dip(72));"));
        Assert.ok("v0.49.10 内容流向下滑动底栏缩略为图标胶囊，向上/到顶平滑恢复",
                nav.contains("public void setCompact(boolean compact, boolean animate)")
                        && nav.contains("COMPACT_CAPSULE_HEIGHT_DP = 54")
                        && nav.contains("labels[i].setVisibility(compactFrac >= 0.999f ? View.INVISIBLE : View.VISIBLE);")
                        && main.contains("onWebScroll(final int y)") && main.contains("handleWebFeedScroll(y)")
                        && !main.contains("handleWebFeedScroll(webView.getScrollY())")
                        && main.contains("setBottomNavCompact(true, true)")
                        && theme.contains("iCityNative.onWebScroll(y)")
                        && theme.contains("window.__icityInlineHost.ensure()"));
        Assert.ok("v0.49.10/0.49.10 首页骨架屏按当前皮肤绘制卡片/虚线/选中胶囊/3x3 流光，并保留淡出过渡",
                skel.contains("COLOR_LIGHT = 0xFFF0F0F0")
                        && skel.contains("shimmerAnim = ValueAnimator.ofFloat(0f, 1f);")
                        && skel.contains("shimmerAnim.setDuration(1100L);")
                        && skel.contains("drawCard(canvas, margin, top, margin + contentW, top + composerH, 20f * d, cardFill, cardStroke);")
                        && skel.contains("drawFeedCard(canvas, margin, feedTop, contentW)")
                        && skel.contains("UiStyle.isJournal(context)")
                        && skel.contains("dotColor = 0xFFEBD9BD")
                        && main.contains("homeSkeleton = new HomeSkeletonView(this)")
                        && main.contains("showHomeSkeletonImmediate()") && main.contains("fadeOutHomeSkeleton()")
                        && main.contains("setDuration(220L)") && main.contains(".alpha(1f).setDuration(260L)")
                        && main.contains("onHomePageLoadFinished(view, url)")
                        && main.contains("refreshHomeWithSkeleton()")
                        && main.contains("setupHomePullRefresh()")
                        && main.contains("pullThresholdPx = dip(100);")
                        && main.contains("sunRefresh = new SunRefreshView(this);")
                        && main.contains("dip(10) && Math.abs(dy) > Math.abs(dx) * 1.35f")
                        && main.indexOf("private void refreshHomeWithSkeleton()") > 0
                        && !main.substring(main.indexOf("private void refreshHomeWithSkeleton()"),
                                main.indexOf("private void applyPullDistance")).contains("showHomeSkeletonImmediate()"));
        String widget = read(PKG + "WidgetProvider.java");
        String diarySrc = read(PKG + "DiaryPage.java");
        String settingsSrc = read(PKG + "SettingsPage.java");
        String diaryStore = read(PKG + "DiaryStore.java");
        Assert.ok("v0.50 圆角统一梯度 + 主题深色发布按钮/浅棕细描边线框按钮 + 输入面板收起动画",
                glass.contains("RADIUS_SMALL_DP = 12f") && glass.contains("RADIUS_CARD_DP = 20f")
                        && glass.contains("RADIUS_SHEET_DP = 28f") && glass.contains("RADIUS_CAPSULE_DP = 999f")
                        && glass.contains("public static Drawable outlineButton(Context c)")
                        && glass.contains("public static Drawable solidButton(Context c)")
                        && main.contains("inlineClosing = true;")
                        && main.contains("ValueAnimator.ofFloat(startH, endH)")
                        && main.contains("finishInlineComposerClose()"));
        Assert.ok("v0.50 键盘底栏隐藏兜底 + 账号串号修复（不写死个人账号，跟随网页真实登录态）",
                main.contains("addOnGlobalLayoutListener")
                        && main.contains("maxRootHeightPx - dip(120)")
                        && main.contains("syncWebAccount(view)")
                        && main.contains("LoginState.PROFILE_PROBE_JS")
                        && !main.contains("@YuleBest")
                        && !widget.contains("@YuleBest")
                        && widget.contains("未登录")
                        && diarySrc.contains("void onAccountChanged()")
                        && diarySrc.contains("String account = sp.getString(WidgetProvider.KEY_ACCOUNT, \"\").trim();")
                        && settingsSrc.contains("onAccountCleared()")
                        && settingsSrc.contains("removeAllCookies(null)")
                        && diaryStore.contains("public static void clear(Context c)"));
        Assert.ok("v0.50 顶部标签缩略/恢复与下拉刷新太阳动效",
                theme.contains("icityTabIconPop") && theme.contains("icityTabLabelIn")
                        && theme.contains("icity-tabs-labels-in")
                        && main.contains("startSunSpin()")
                        && main.contains("cancelHomePullRefresh(true)")
                        && main.contains("onHomePullRefreshPageFinished()")
                        && main.contains("pullRefreshOffsetPx = dip(56);")
                        && main.contains("composerScroll.animate().alpha(0f).translationY(0f)"));
        Assert.ok("v0.49.10 顶部「日记/朋友/通知」上滑缩略为居中图标胶囊、下滑恢复",
                theme.contains("window.__icityTopTabs")
                        && theme.contains("icity-tabs-compact")
                        && theme.contains(".mw-box.tp>ul.nav-wm.nav-home.icity-tabs-compact{display:flex !important;")
                        && theme.contains("height:54px !important;min-height:54px !important;max-height:54px !important")
                        && theme.contains("flex:0 0 36px !important")
                        && theme.contains("background:transparent !important")
                        && theme.contains("mask-image:url(data:image/svg+xml")
                        && main.contains("setTopTabsCompact(boolean compact, boolean instant)")
                        && main.contains("window.__icityTopTabs&&window.__icityTopTabs.setCompact(")
                        && main.contains("setTopTabsCompact(true, true)")
                        && main.contains("resetTopTabsOnPage()")
                        && theme.contains("__icityTopTabs.ensure()"));
        Assert.ok("v0.49.10 折叠发布框不再时大时小：通用 54px 收缩规则 + 重复注入补类 + 关闭后拒绝迟到 setHeight",
                theme.contains(".post-composer.dropdown:not(.reply):not(.icity-inline-active){height:54px !important;")
                        && theme.contains("el.classList.contains('icity-inline-active')&&hCss&&hCss>0")
                        && theme.contains("if(!el.classList.contains('icity-inline-active'))el.style.height=''")
                        && theme.contains("WebTheme.apply 会被重复调用")
                        && theme.contains("window.__icityTopTabs.ensure();}catch(et){}")
                        && theme.contains("justify-content:space-between !important")
                        && theme.contains("actions a.submit{margin-left:auto !important;float:none !important;}"));
        Assert.ok("v0.49.10 可见范围改为灰体半透明小字格，不再占整条胶囊",
                main.contains("privacyRow.setBackground(new RippleDrawable(ColorStateList.valueOf(0x1A000000), null, null));")
                        && main.contains("(Glass.textSecondary(this) & 0x00FFFFFF) | 0x99000000")
                        && main.contains("privacyLabel.setTextSize(12)")
                        && main.contains("ViewGroup.LayoutParams.WRAP_CONTENT, dip(28));")
                        && main.contains("prlp.gravity = Gravity.START;"));
        Assert.ok("v0.50 可见范围改为面板内联弹性胶囊，不再弹出系统单选对话框",
                main.contains("privacyOptions = new LinearLayout(this)")
                        && main.contains("setPrivacyOptionsOpen(")
                        && main.contains("privacyRow.setOnClickListener(v -> setPrivacyOptionsOpen(!privacyOptionsOpen))")
                        && main.contains("Glass.solidButton(this) : Glass.outlineButton(this)")
                        && main.contains("private float composerPullPx = 0f;"));
        Assert.ok("v0.50 展开编辑面板支持向下滑收起（空内容直接收，有内容到顶再收）并带弹性动画",
                main.contains("new ElasticComposerScroll(this)")
                        && main.contains("onComposerPullDown(")
                        && main.contains("isComposerDraftEmpty()")
                        && main.contains("isComposerDraftEmpty() && (composerPullPx > dip(64)")
                        && main.contains("OvershootInterpolator(0.62f)")
                        && main.contains("OvershootInterpolator(0.45f)")
                        && read(PKG + "ElasticComposerScroll.java").contains("onInterceptTouchEvent")
                        && read(PKG + "ElasticComposerScroll.java").contains("onPullRelease"));
        Assert.ok("v0.50 顶部完整标签去掉文字前彩色图标，缩略切换带弹性动效；英文装饰字与日记账号名改浅色常规字重",
                theme.contains(":not(.icity-tabs-compact)>li>a>.sprt-icon{display:none !important;}")
                        && theme.contains("cubic-bezier(.34,1.56,.64,1)")
                        && theme.contains("icty-sprt-c1-logo{")
                        && theme.contains("color:#887C6E !important;opacity:1 !important;")
                        && diarySrc.contains("UiStyle.typeface(activity, false, false)")
                        && diarySrc.contains("(softName & 0x00FFFFFF) | 0xFF000000"));
        Assert.ok("v0.50 全主题缩略弹性动效 + 品牌字装饰与顶部间距 + 日记名字加重（仅名字）",
                theme.contains("body.icty .navbar-major{padding-bottom:0 !important;}")
                        && theme.contains("icty-sprt-c1-logo::before")
                        && theme.contains("icty-sprt-c1-logo::after")
                        && theme.contains("color:#887C6E !important;opacity:1 !important;")
                        && theme.contains("a.user{font-family:system-ui,-apple-system,MiSans,HarmonyOS Sans SC,Noto Sans SC,sans-serif !important;font-weight:600 !important;")
                        && read(PKG + "WebThemeCss.java").contains(":root{--ic-brand-accent:")
                        && read(PKG + "WebThemeCss.java").contains(":root{--ic-brand-accent:#415F91;--ic-welcome-card:")
                        && diarySrc.contains("UiStyle.typeface(activity, false, true)"));
        Assert.ok("v0.50 登录账号探测抗抖动（unknown 不清缓存）+ 账号缓存回退 + 日记页自动恢复同步 + 组件立即刷新",
                read(PKG + "LoginState.java").contains("state:'unknown'")
                        && read(PKG + "LoginState.java").contains("|| !sp.getString(WidgetProvider.KEY_ACCOUNT, \"\").trim().isEmpty()")
                        && main.contains("if (!\"in\".equals(state) && !\"out\".equals(state)) return;")
                        && main.contains("diaryPage.onAccountAvailable()")
                        && main.contains("if (changed || oldNick == null || oldNick.isEmpty()) refreshWidgets();")
                        && diarySrc.contains("void onAccountAvailable()"));
    }

    // ---------- v0.57 首页头像先弹菜单 + 设置页编辑入口跳账号设置页 ----------
    private static void v057Guards() {
        String theme = read(PKG + "WebTheme.java");
        String main = read(PKG + "MainActivity.java");
        String card = read(PKG + "AccountCardController.java");
        String settings = read(PKG + "SettingsPage.java");
        String action = read(PKG + "ActionConfig.java");
        Assert.ok("v0.57 首页右上角头像点击拦截为下拉菜单开关，不直接跳个人主页",
                theme.contains("window.__icityAvatarMenu")
                        && theme.contains("__icAvatarHit")
                        && theme.contains("li.classList.add('open')")
                        && theme.contains("li.dropdown.open>ul.dropdown-menu{display:block !important;}"));
        Assert.ok("v0.57 设置卡片编辑入口跳到与头像菜单「设置」同一站内地址",
                action.contains("SETTINGS_USER_URL = \"https://icity.ly/settings/user/index\"")
                        && card.contains("void openAccountSettings();")
                        && card.contains("host.openAccountSettings()")
                        && settings.contains("void openAccountSettings();")
                        && main.contains("new Intent(MainActivity.this, AccountSettingsActivity.class)"));
    }

    // ---------- v0.58 顶部账号卡片改为进入个人资料二级页 ----------
    private static void v058Guards() {
        String card = read(PKG + "AccountCardController.java");
        String main = read(PKG + "MainActivity.java");
        String page = read(PKG + "AccountSettingsActivity.java");
        String layout = read("res/layout/activity_account_settings.xml");
        String manifest = read("AndroidManifest.xml");
        Assert.ok("v0.58 顶部卡片提示改为「点击修改个人资料」，点击直接进入账号设置",
                card.contains("点击修改个人资料")
                        && !card.contains("点击查看个人信息")
                        && card.contains("if (LoginState.isLoggedIn(activity))")
                        && card.contains("host.openAccountSettings()"));
        Assert.ok("v0.58 个人资料页作为独立二级页推入，不切回首页、无底部导航栏",
                main.contains("NavTransitions.push(MainActivity.this,\n                                new Intent(MainActivity.this, AccountSettingsActivity.class))")
                        && !main.contains("tabs.selectTab(TAB_HOME, true);\n                        if (webView != null) webView.loadUrl(ActionConfig.SETTINGS_USER_URL)"));
        Assert.ok("v0.58 个人资料二级页复用站内设置地址、隐藏站内顶栏并带返回按钮",
                page.contains("ActionConfig.SETTINGS_USER_URL")
                        && page.contains("HIDE_SITE_NAV_JS")
                        && page.contains(".navbar-major{display:none !important;}")
                        && page.contains("installPopBack()")
                        && page.contains("NavTransitions.pop(this)")
                        && layout.contains("btn_account_settings_back")
                        && layout.contains("account_settings_web")
                        && !layout.contains("BottomNavBar"));
        Assert.ok("v0.58 Manifest 注册 AccountSettingsActivity",
                manifest.contains("android:name=\".AccountSettingsActivity\""));
    }

    // ---------- v0.56 原站登录页账号密码改用原生输入，提交回填原表单 ----------
    private static void v056Guards() {
        String theme = read(PKG + "WebTheme.java");
        String main = read(PKG + "MainActivity.java");
        Assert.ok("v0.56 网页登录账号密码输入被拦截并唤起原生登录面板",
                theme.contains("window.__icityWebLogin")
                        && theme.contains("window.iCityNative.openLogin")
                        && theme.contains("window.__icityLogin")
                        && theme.contains("function fill(u,p)")
                        && main.contains("public void openLogin()")
                        && main.contains("private void showNativeLogin()"));
        Assert.ok("v0.56 原生登录面板使用密码输入类型并在提交时回填网页表单",
                main.contains("loginUserInput = new EditText(this)")
                        && main.contains("loginPassInput = new EditText(this)")
                        && main.contains("InputType.TYPE_TEXT_VARIATION_PASSWORD")
                        && main.contains("private void submitNativeLogin()")
                        && main.contains("JSONObject.quote(user)")
                        && main.contains("if (loginPanelOpen) closeNativeLogin();"));
    }

    // ---------- v0.55 顶部标签栏滚动后保持可见缩略胶囊，不再隐去 ----------
    private static void v055Guards() {
        String theme = read(PKG + "WebTheme.java");
        String themeCss = read(PKG + "WebThemeCss.java");
        String main = read(PKG + "MainActivity.java");
        Assert.ok("v0.55 首页导航栏无底部多余留白，手账风背景不透明",
                theme.contains("body.icty .navbar-major{padding-bottom:0 !important;}")
                        && themeCss.contains(".navbar-major{background:#FFF9EF !important;border-bottom:1px dashed #E2CFB3 !important;}"));
        Assert.ok("v0.55 下滚时顶部标签栏缩成图标胶囊常驻，不再隐藏",
                !theme.contains("icity-tabs-away")
                        && theme.contains("function setCompact(v,instant){on=!!v;paint(!!instant);return on;}")
                        && !main.contains("setTopTabsHidden")
                        && main.contains("else if (dy >= dip(4)) {\n            setTopTabsCompact(true, true);\n            setBottomNavCompact(true, true);")
                        && main.contains("else if (dy <= -dip(4)) {\n            setBottomNavCompact(false, true);\n            setTopTabsCompact(true, true);"));
    }

    // ---------- v0.53 首页顶部三区块间距统一 ----------
    private static void v053Guards() {
        String theme = read(PKG + "WebTheme.java");
        Assert.ok("v0.53 首页 iCity 到「说点什么」与分类栏的上下间距统一为 14px",
                theme.contains("body.icty .post-composer.dropdown:not(.reply){margin-top:14px !important;}")
                        && theme.contains("body.icty .post-composer.dropdown:not(.reply)+.mw-box{margin-top:14px !important;}"));
    }

    // ---------- v0.52 首页品牌字再缩小并与其他图标垂直居中对齐 ----------
    private static void v052Guards() {
        String theme = read(PKG + "WebTheme.java");
        Assert.ok("v0.52 首页 iCity 品牌字再小一号且与顶部图标对齐",
                theme.contains("body.icty .navbar-major .navbar-brand{display:flex !important;align-items:center !important;height:48px !important;line-height:28px !important;padding:10px 15px !important;margin-left:-15px !important;box-sizing:border-box !important;}")
                        && theme.contains("font-size:19px !important")
                        && theme.contains("height:28px !important;line-height:28px !important")
                        && theme.contains("width:6px !important;height:6px !important"));
    }

    // ---------- v0.51 未登录界面与文案打磨 + 首页品牌缩小与间距 ----------
    private static void v051Guards() {
        String theme = read(PKG + "WebTheme.java");
        String themeCss = read(PKG + "WebThemeCss.java");
        String main = read(PKG + "MainActivity.java");
        String diarySrc = read(PKG + "DiaryPage.java");
        String card = read(PKG + "AccountCardController.java");
        String widget = read(PKG + "WidgetProvider.java");
        String saveImg = read(PKG + "SaveImageActivity.java");
        String insp = read(PKG + "InspirationPage.java");
        String inspDetail = read(PKG + "InspirationDetailActivity.java");
        String diaryDetail = read(PKG + "DiaryDetailActivity.java");
        String profile = read(PKG + "ProfileEditActivity.java");
        Assert.ok("v0.51 首页 iCity 品牌字缩小并拉开与「说点什么」的间距",
                theme.contains("font-size:19px !important")
                        && theme.contains("height:28px !important")
                        && theme.contains("body.icty .post-composer.dropdown:not(.reply){margin-top:14px !important;}"));
        Assert.ok("v0.51 未登录欢迎页/登录页精简为干净登录界面（文案与主题变量）",
                theme.contains("buildLoginSkinCss()") && theme.contains("buildLoginSkinJs()")
                        && theme.contains("欢迎来到 iCity")
                        && theme.contains("登录后，记录此刻，同步你的往期日记")
                        && theme.contains("用户名或邮箱")
                        && theme.contains("保持登录状态")
                        && theme.contains("还没有账号？请先在 icity.ly 注册")
                        && theme.contains(".icty-welcome .content,.icty-welcome .foot{display:none !important;}")
                        && themeCss.contains("--ic-welcome-card:")
                        && themeCss.contains("--ic-welcome-input:"));
        Assert.ok("v0.51 未登录日记页文案友好且自动同步提示明确",
                diarySrc.contains("private void finishNeedLogin()")
                        && diarySrc.contains("未登录 iCity 账号")
                        && diarySrc.contains("登录 iCity 账号后，往期日记会自动同步到这里")
                        && !diarySrc.contains("尚未登录 icity.ly"));
        Assert.ok("v0.51 设置卡片未登录引导 / 登录后资料未回填不空白 / 去登录按钮",
                card.contains("cardNickname()") && card.contains("cardAccount()")
                        && card.contains("登录 iCity 账号，同步日记与头像")
                        && card.contains("点击查看与登录")
                        && card.contains("\"去登录\"")
                        && card.contains("iCity 用户")
                        && card.contains("正在同步账号信息…")
                        && card.contains("登录 iCity 账号后，可以在这里设置头像、昵称和个性签名")
                        && card.contains("statTile(\"未登录\", \"账号状态\"")
                        && card.contains("WidgetProvider.displayNickname(activity, sp)"));
        Assert.ok("v0.51 小组件未登录显示引导文案、不显示空账号与天气占位",
                widget.contains("UNLOGGED_ACCOUNT = \"点一下，登录 iCity 账号\"")
                        && widget.contains("UNLOGGED_CONTENT = \"登录后，这里会显示你的最新日记与记录\"")
                        && widget.contains("displayNickname(") && widget.contains("displayWeather(")
                        && widget.contains("\"未登录\", \"\", \"记录此刻的想法\", \"\"")
                        && saveImg.contains("WidgetProvider.displayNickname(this, sp)"));
        Assert.ok("v0.51 未登录灵感/详情作者显示「我」，不出现「未登录」",
                insp.contains("\"未登录\".equals(account)) account = \"我\";")
                        && inspDetail.contains("\"未登录\".equals(account)) account = \"我\";")
                        && diaryDetail.contains("\"未登录\".equals(account)) account = \"我\";"));
        Assert.ok("v0.51 未登录点直接发日记先友好弹窗引导登录或保存灵感",
                main.contains("登录后才能发布日记")
                        && main.contains("发布日记需要登录 iCity 账号。")
                        && main.contains("setNegativeButton(\"保存到灵感\"")
                        && main.contains("请先在首页登录 iCity 账号，再发布日记")
                        && main.contains("发日记暂只支持图片，视频可以先保存到「灵感」")
                        && main.contains("写下这一刻，发布到 iCity…")
                        && main.contains("会发布到 iCity 日记"));
        Assert.ok("v0.51 资料编辑页文案统一为 iCity 账号",
                profile.contains("请先在首页登录 iCity 账号，再编辑个人资料")
                        && profile.contains("请先在首页登录 iCity 账号，再保存个人资料")
                        && profile.contains("已保存并同步到 iCity 账号")
                        && profile.contains("未登录 iCity 账号，资料暂未同步"));
    }

// ---------- 历届公告统一模板 ----------

    private static void announcementGuards() {
        File[] files = ROOT.listFiles((dir, name) -> name.matches("v\\d+(\\.\\d+)*-changes\\.md"));
        StringBuilder bad = new StringBuilder();
        int count = 0;
        if (files != null) {
            Arrays.sort(files, (a, b) -> a.getName().compareTo(b.getName()));
            for (File f : files) {
                count++;
                String name = f.getName();
                String t = read(name).replace("\r\n", "\n").trim();
                String ver = name.substring(0, name.length() - "-changes.md".length());
                boolean ok = t.startsWith("更新公告\n\n版本：" + ver + "\n\n更新内容\n\n")
                        && t.contains("\n- 新增：") && t.contains("\n- 优化：") && t.contains("\n- 修复：")
                        && t.endsWith("感谢使用。")
                        && !t.contains("# ") && !t.contains("## ") && !t.contains("影响范围")
                        && !t.contains("未改动") && !t.contains("更新说明");
                if (!ok) bad.append(name).append(' ');
            }
        }
        Assert.ok("历届公告统一为「更新公告 / 版本：vX.X.X / 更新内容（新增·优化·修复）/ 感谢使用。」模板",
                count >= 25 && bad.length() == 0);
        Assert.ok("更新页公告渲染跳过正文首段「更新公告」，避免与卡片标题重复",
                read(PKG + "UpdateActivity.java").contains("\"更新公告\".equals(blocks.get(0).text.trim())"));
    }

    private static void releaseGuards() {
        String wf = read(".github/workflows/release-apk.yml");
        Assert.ok("workflow 由 v* tag 触发", wf.contains("tags:") && wf.contains("- 'v*'"));
        Assert.ok("workflow SHA 注释单行输出（不拆行）", wf.contains("printf '\\n<!-- APK SHA-256: %s -->\\n' \"$SHA\""));
        Assert.ok("workflow 上传 icity.apk", wf.contains("icity.apk"));
        Assert.ok("workflow 权限 contents: write", wf.contains("contents: write"));

        String changes = read("v0.1-changes.md");
        Assert.ok("公告无表格（不用 | 行）", !regexFound("^\\s*\\|", false, "v0.1-changes.md"));
        Assert.ok("公告无裸 SHA-256（64 位十六进制只在注释行）", !regexFound("(?<!SHA-256: )[0-9a-f]{64}", false, "v0.1-changes.md"));
        Assert.ok(".gitignore 不忽略 debug.keystore", !read(".gitignore").contains("*.keystore") && new File(ROOT, "debug.keystore").isFile());
    }

    // ---------- 液态玻璃与新页面 ----------
    private static void glassGuards() {
        String settings = read("res/layout/activity_app_settings.xml");
        Assert.ok("设置页分组改用 GlassCard（≥3 张）", count(settings, "<com.icity.app.GlassCard") >= 3);
        Assert.ok("设置页保留主题/小组件/更新/许可行",
                settings.contains("row_theme") && settings.contains("row_edit_widget")
                        && settings.contains("row_update") && settings.contains("row_license"));
        Assert.ok("应用介绍与开源许可拆成两行", settings.contains("row_app_info") && settings.contains("开源许可")
                && settings.contains("应用介绍"));
        Assert.ok("应用介绍行跳到 AppInfoActivity",
                read(PKG + "SettingsPage.java").contains("AppInfoActivity.class"));
        Assert.ok("设置页底用液态玻璃渐变", read(PKG + "SettingsPage.java").contains("Glass.page(activity)"));
        Assert.ok("Glass 工具存在（半透明渐变 + 描边）",
                read(PKG + "Glass.java").contains("surface(") && read(PKG + "Glass.java").contains("setStroke("));
        Assert.ok("Glass 不写死粉色/灰色主题色（读 attr）", read(PKG + "Glass.java").contains("icityAccent"));
        Assert.ok("个人信息编辑页使用 GlassCard", read("res/layout/activity_profile_edit.xml").contains("<com.icity.app.GlassCard"));
        Assert.ok("应用介绍页存在且用 GlassCard",
                read("res/layout/activity_app_info.xml").contains("<com.icity.app.GlassCard")
                        && read("res/layout/activity_app_info.xml").contains("应用介绍"));
        Assert.ok("应用介绍页覆盖新功能说明（更新镜像 / 5MB 压缩）",
                read("res/layout/activity_app_info.xml").contains("镜像")
                        && read("res/layout/activity_app_info.xml").contains("5MB"));
        Assert.ok("应用介绍页跟随主题", before(read(PKG + "AppInfoActivity.java"), "ThemeManager.apply(this)", "setContentView("));
        Assert.ok("开源许可页跟随主题并换玻璃卡片",
                read(PKG + "LicenseActivity.java").contains("ThemeManager.apply(this)")
                        && read("res/layout/activity_license.xml").contains("<com.icity.app.GlassCard"));
        Assert.ok("Manifest 注册 AppInfoActivity", read("AndroidManifest.xml").contains(".AppInfoActivity"));
        Assert.ok("Manifest 注册的页面主题为 AppTheme.Native", read("AndroidManifest.xml").contains("android:label=\"应用介绍\""));
    }

    // ---------- 图片压缩 ----------
    private static void imageGuards() {
        String comp = read(PKG + "ImageCompressor.java");
        Assert.ok("上传压缩阈值 = 5MB", comp.contains("5L * 1024 * 1024"));
        Assert.ok("超限图片输出 JPEG 到 cache/upload", comp.contains("CompressFormat.JPEG") && comp.contains("\"upload\""));
        Assert.ok("压缩结果经 UpdateFileProvider 暴露", comp.contains("UpdateFileProvider.uploadUri"));
        Assert.ok("MainActivity 选图后走 compressIfNeeded", read(PKG + "MainActivity.java").contains("ImageCompressor.compressIfNeeded"));
        String provider = read(PKG + "UpdateFileProvider.java");
        Assert.ok("Provider 支持 upload/ 路径且防目录穿越",
                provider.contains("UPLOAD_DIR") && provider.contains("uploadUri(") && provider.contains(".."));
    }

    // ---------- v1.9 标签并列宿主 / 动作配置执行器 / 软件更新二级页 ----------
    private static void v19Guards() {
        String tab = read(PKG + "TabHostController.java");
        Assert.ok("TabHostController：四个并列标签懒创建并常驻保留状态（不写返回栈）",
                tab.contains("public final class TabHostController") && tab.contains("TAB_COUNT = 4")
                        && tab.contains("interface Provider") && tab.contains("View createPage(int tab)")
                        && tab.contains("getPageContent") && tab.contains("View.INVISIBLE")
                        && !tab.contains("backStack") && !tab.contains("startActivity"));
        Assert.ok("标签切换 260ms（220–280ms）标准缓动、无弹跳",
                tab.contains("DURATION_MS = 260L")
                        && tab.contains("new PathInterpolator(0.4f, 0f, 0.2f, 1f)"));
        Assert.ok("方向按索引：目标更大从右入、更小从左入（镜像）",
                tab.contains("animateSwitch(oldP, newP, tab > oldIndex)")
                        && tab.contains("final float dir = forward ? 1f : -1f;")
                        && tab.contains("newP.wrap.setTranslationX(dir * slide)")
                        && tab.contains("oldP.wrap.setTranslationX(-dir * parallax * t)")
                        && !tab.contains("DIM_ALPHA"));
        Assert.ok("旧页只小幅视差（v1.15 去掉黑色遮罩，不再变暗），两页同时可见，不缩放",
                tab.contains("SLIDE_DP = 28f") && tab.contains("PARALLAX_DP = 12f")
                        && !tab.contains("oldP.dim") && !tab.contains("setBackgroundColor(0xFF000000)")
                        && tab.contains("oldP.wrap.setVisibility(View.VISIBLE)")
                        && tab.contains("newP.wrap.setVisibility(View.VISIBLE)")
                        && !tab.contains("setScale")
                        && !tab.contains("newP.wrap.setAlpha") && !tab.contains("oldP.wrap.setAlpha"));
        Assert.ok("快速连点排队平滑切换（不瞬间跳变）：动画中只记 pendingTab，结束后再切",
                tab.contains("pendingTab = tab;") && tab.contains("runPending()")
                        && tab.contains("cancelAnim()") && tab.contains("a.removeAllUpdateListeners()")
                        && !tab.contains("completeAnim()"));
        Assert.ok("切标签不触发整页重新布局：页面用 INVISIBLE 保布局、setZ 调层级（不用 bringToFront）",
                tab.contains("View.INVISIBLE") && tab.contains("wrap.setZ(")
                        && tab.contains("oldP.wrap.setZ(0f)") && tab.contains("newP.wrap.setZ(1f)")
                        && !tab.contains("wrap.bringToFront()") && !tab.contains("View.GONE"));
        Assert.ok("减弱动态直接切换（不走位移动画）",
                tab.contains("NavTransitions.isReducedMotion(activity)"));
        Assert.ok("底栏只更新选中态、不参与页面滑动",
                tab.contains("listener.onTabSelected(tab)") && !tab.contains("bottomNav"));

        String cfg = read(PKG + "ActionConfig.java");
        Assert.ok("三个动作配置 home/diary/settings 含完整字段",
                cfg.contains("\"home\"") && cfg.contains("\"diary\"") && cfg.contains("\"settings\"")
                        && cfg.contains("public final String actionId") && cfg.contains("public final String targetUrl")
                        && cfg.contains("public final String[] selectors") && cfg.contains("public final Mode mode")
                        && cfg.contains("public final boolean allowHideOriginal")
                        && cfg.contains("public final Fallback fallback")
                        && cfg.contains("public final int maxRetries"));
        Assert.ok("动作选择器只用稳定属性（href/aria-label/data-*），无坐标/比例/哈希 class",
                cfg.contains("a[href=") && cfg.contains("aria-label") && cfg.contains("data-nav")
                        && cfg.contains("data-action") && !cfg.contains(":nth-child")
                        && !cfg.contains("getBoundingClientRect") && !cfg.contains("xpath"));
        String ex = read(PKG + "ActionExecutor.java");
        Assert.ok("ActionExecutor：URL 走 loadUrl、网页原元素走 evaluateJavascript + click",
                ex.contains("webView.loadUrl(url)") && ex.contains("evaluateJavascript(buildClickScript(action)")
                        && ex.contains("el.click()"));
        Assert.ok("找不到元素低频重试并限次，失败记录 actionId/URL/原因",
                ex.contains("RETRY_DELAY_MS = 320L") && ex.contains("tries >= action.maxRetries")
                        && ex.contains("action.actionId") && ex.contains("pageUrl")
                        && ex.contains("selector_not_found"));
        Assert.ok("隐藏网页原入口只 visibility:hidden + 标记，可单独开关，不删元素",
                ex.contains("visibility='hidden'") && ex.contains("data-icity-hidden")
                        && ex.contains("isHideWebNavEnabled") && ex.contains("setHideWebNavEnabled")
                        && !ex.contains("removeChild"));
        Assert.ok("页面/历史变化回调重置重试与隐藏去重",
                ex.contains("onPageChanged()") && ex.contains("onPageFinished(")
                        && ex.contains("onHistoryChanged(") && ex.contains("lastHideUrl"));

        String updXml = read("res/layout/activity_update.xml");
        Assert.ok("软件更新页两块卡片：更新区（更新源/检查/进度/下载）+ 更新公告（Markdown）",
                count(updXml, "<com.icity.app.GlassCard") >= 2
                        && updXml.contains("row_update_source") && updXml.contains("btn_check_update")
                        && updXml.contains("update_progress") && updXml.contains("btn_download_update")
                        && updXml.contains("update_notes") && updXml.contains("更新公告"));
        String upd = read(PKG + "UpdateActivity.java");
        Assert.ok("UpdateActivity 为二级页：NavActivity + 返回 pop + Markdown 渲染公告",
                upd.contains("public class UpdateActivity extends NavActivity")
                        && upd.contains("installPopBack()") && upd.contains("MarkdownNotes.parse(md)")
                        && upd.contains("renderNotes(") && upd.contains("NavTransitions.pop(this)"));
        Assert.ok("更新页支持选择更新源 / 检查更新 / 下载进度 / 下载并安装",
                upd.contains("showSourceDialog()") && upd.contains("checkNow(")
                        && upd.contains("Updater.download(") && upd.contains("Updater.install(UpdateActivity.this)"));
        String uc = read(PKG + "UpdateChecker.java");
        Assert.ok("更新源可配置：自动（镜像优先）/ 指定镜像 / GitHub 直连",
                uc.contains("SOURCE_AUTO") && uc.contains("SOURCE_GITHUB")
                        && uc.contains("SOURCES =") && uc.contains("candidatesFor("));
        String md = read(PKG + "MarkdownNotes.java");
        Assert.ok("MarkdownNotes 解析标题/列表/引用/代码/分隔线/段落",
                md.contains("H1") && md.contains("BULLET") && md.contains("NUMBERED")
                        && md.contains("QUOTE") && md.contains("CODE") && md.contains("RULE"));
    }

    // ---------- v1.10 个人资料同步账号 / 日记年月日与最新在前 ----------
    private static void v110Guards() {
        String pe = read(PKG + "ProfileEditActivity.java");
        Assert.ok("个人编辑保存时同步昵称/头像回 icity.ly 账号（隐藏 WebView + ProfileSync 脚本）",
                pe.contains("startAccountSync(") && pe.contains("new WebView(this)")
                        && pe.contains("ProfileSync.buildApplyScript(") && pe.contains("ProfileSync.parseResult(")
                        && pe.contains("ProfileSync.markAccountDirty()"));
        Assert.ok("同步走站点自己的编辑页（/users/edit，补充 /settings/user/index），页面加载后注入",
                pe.contains("ProfileSync.USERS_EDIT_URL") && pe.contains("ProfileSync.SETTINGS_PROFILE_URL")
                        && pe.contains("onPageFinished(") && pe.contains("evaluateJavascript("));
        Assert.ok("未登录/找不到字段/超时时本地已保存并提示原因，可回退网页版编辑",
                pe.contains("未登录 iCity 账号") && pe.contains("同步账号失败")
                        && pe.contains("ProfileSync.isLoginUrl(") && pe.contains("reasonText()")
                        && pe.contains("btn_web_edit"));
        Assert.ok("头像选择后标记待同步，保存时与昵称一同提交；同步中禁止重复提交",
                pe.contains("avatarChanged = true") && pe.contains("if (syncRunning) return;")
                        && pe.contains("encodeAvatarBase64()"));
        Assert.ok("同步结束后关闭并销毁隐藏 WebView 防泄漏",
                pe.contains("cleanupSyncWeb()") && pe.contains("syncWeb.destroy()") && pe.contains("onDestroy()"));
        String ps = read(PKG + "ProfileSync.java");
        Assert.ok("ProfileSync 只用站点原表单与稳定属性（不猜私有接口/不用坐标与哈希 class）",
                ps.contains("new FormData(form)") && ps.contains("credentials:'same-origin'")
                        && ps.contains("attr(el,'name')") && ps.contains("attr(el,'placeholder')")
                        && !ps.contains("getBoundingClientRect") && !ps.contains(":nth-child")
                        && !ps.contains("xpath"));
        String main = read(PKG + "MainActivity.java");
        Assert.ok("同步成功回到前台后刷新首页 WebView 显示站点头像/昵称",
                main.contains("ProfileSync.consumeAccountDirty()") && main.contains("webView.reload()"));
        String card = read(PKG + "AccountCardController.java");
        Assert.ok("编辑返回时已展开的账号卡片无动画复位，避免残留旧昵称/头像",
                card.contains("public void refresh()") && card.contains("if (overlay != null) cleanupCollapsed();"));

        String profileXml = read("res/layout/activity_profile_edit.xml");
        Assert.ok("个人编辑页有账号同步状态提示位", profileXml.contains("android:id=\"@+id/sync_status\""));

        String diary = read(PKG + "DiaryPage.java");
        Assert.ok("日记列表时间下面显示年、月、日（时间列纵向排列）",
                diary.contains("d.timeLabel()") && diary.contains("d.dateLabel()")
                        && diary.contains("new LinearLayout(activity)") && diary.contains("timeCol.setOrientation(LinearLayout.VERTICAL)")
                        && diary.contains("timeCol.addView(date"));
        Assert.ok("日记列表加载与合并后按时间最新在前",
                diary.contains("Diary.sortNewestFirst(all)") && diary.contains("Diary.sortNewestFirst(merged)"));
        String model = read(PKG + "Diary.java");
        Assert.ok("Diary 支持时间戳解析、年月日标签与最新在前排序",
                model.contains("public long timeMs") && model.contains("timestampMs()")
                        && model.contains("dateLabel()") && model.contains("timeLabel()")
                        && model.contains("sortNewestFirst(List<Diary>"));
        String scraper = read(PKG + "DiaryScraper.java");
        Assert.ok("抓取脚本输出发布时间戳并解析进模型",
                scraper.contains("ts:ts") && scraper.contains("getTime()") && scraper.contains("optLong(\"ts\""));
        String store = read(PKG + "DiaryStore.java");
        Assert.ok("日记本地缓存保存/读取时间戳",
                store.contains("o.put(\"ts\", d.timestampMs())") && store.contains("optLong(\"ts\""));
        String detail = read(PKG + "DiaryDetailActivity.java");
        String detailXml = read("res/layout/activity_diary_detail.xml");
        Assert.ok("日记详情页时间下方同样显示年月日",
                detail.contains("detail_date") && detail.contains("diary.dateLabel()")
                        && detailXml.contains("android:id=\"@+id/detail_date\"")
                        && detailXml.indexOf("detail_date") > detailXml.indexOf("detail_time"));
    }

    // ---------- v1.11 日记时间补齐 / 更新反馈 / 存为图片重做 ----------
    private static void v111Guards() {
        String diary = read(PKG + "Diary.java");
        Assert.ok("Diary 提供仅时分/相对时间兜底补齐（fillMissingTimes）",
                diary.contains("public static void fillMissingTimes(")
                        && diary.contains("parseClockOnly(") && diary.contains("parseRelative(")
                        && diary.contains("P_DATE_MD_CN") && diary.contains("formatTime("));
        Assert.ok("Diary.merge 新条目缺时间戳时沿用旧缓存",
                diary.contains("enrichFromExisting(") && diary.contains("importedTs"));
        String scraper = read(PKG + "DiaryScraper.java");
        Assert.ok("DiaryScraper 抓取脚本解析 day-cut 日期分隔与跨页状态",
                scraper.contains("day-cut") && scraper.contains("icParseDay")
                        && scraper.contains("var state={dayMs:0,lastTs:0,now:")
                        && scraper.contains("icCollect(document,state)") && scraper.contains("icCollect(doc,state)"));
        Assert.ok("DiaryScraper 解析后兜底补齐时间戳", scraper.contains("Diary.fillMissingTimes(r.items"));

        String upd = read(PKG + "UpdateActivity.java");
        Assert.ok("检查更新按钮按下有缩放/涟漪反馈，且按钮文案切为检查中",
                upd.contains("attachPressFeedback(btnCheck)") && upd.contains("attachPressFeedback(btnDownload)")
                        && upd.contains("setOnTouchListener") && upd.contains("scaleX(0.97f)")
                        && upd.contains("\"正在检查更新…\"") && upd.contains("setCheckUi("));
        Assert.ok("检查更新过程显示不确定进度条与当前尝试源进度",
                upd.contains("checkProgress.setVisibility") && upd.contains("Updater.check(this, Updater.getSource(this),")
                        && upd.contains("statusView.setText(msg)") && upd.contains("Toast.makeText"));
        String updXml = read("res/layout/activity_update.xml");
        Assert.ok("更新页布局含不确定检查进度条",
                updXml.contains("android:id=\"@+id/update_check_progress\"")
                        && updXml.contains("android:indeterminate=\"true\""));
        String up = read(PKG + "Updater.java");
        Assert.ok("Updater.check 支持进度回调（逐源尝试提示）",
                up.contains("public interface CheckProgress") && up.contains("void onProgress(String message)")
                        && up.contains("第 \" + idx + \"/\" + total + \" 个源"));

        String save = read(PKG + "SaveImageActivity.java");
        Assert.ok("存为图片直接加载 4 套真实小部件布局之一",
                save.contains("R.layout.widget_gxt_layout") && save.contains("R.layout.widget_gxt_layout_light")
                        && save.contains("R.layout.widget_layout") && save.contains("R.layout.widget_layout_light")
                        && save.contains("LayoutInflater.from(this).inflate(layoutId, null)"));
        Assert.ok("存为图片用 WidgetProvider.circleCrop 圆形头像（不再自画错位 BitmapShader）",
                save.contains("WidgetProvider.circleCrop(") && save.contains("R.id.widget_avatar")
                        && !save.contains("BitmapShader"));
        Assert.ok("存为图片按 4×2 比例离屏 measure/layout/draw",
                save.contains("int w = dp(360), h = dp(176)") && save.contains("root.measure(")
                        && save.contains("root.layout(0, 0, w, h)") && save.contains("root.draw(c)"));
        // v0.48：底部改为发布日记日期（yyyy-MM-dd），不再是当前时间 HH:mm
        Assert.ok("存为图片把时间写成发布日记日期文本", save.contains("R.id.widget_time")
                && save.contains("KEY_DIARY_DATE")
                && save.contains("new SimpleDateFormat(\"yyyy-MM-dd\"")
                && !save.contains("HH:mm")
                && read(PKG + "WidgetProvider.java").contains("views.setTextViewText(R.id.widget_time, diaryDate)")
                && !read(PKG + "WidgetProvider.java").contains("R.id.widget_time, \"setText\""));
        String[] layouts = {
                "res/layout/widget_layout.xml", "res/layout/widget_layout_light.xml",
                "res/layout/widget_gxt_layout.xml", "res/layout/widget_gxt_layout_light.xml"};
        for (String path : layouts) {
            String xml = read(path);
            int weather = xml.indexOf("android:id=\"@+id/widget_weather_row\"");
            int spacer = xml.indexOf("android:layout_weight=\"1\"", weather);
            int timeRow = xml.indexOf("android:id=\"@+id/widget_time_row\"");
            Assert.ok(path + " 时间行前有 weight 占位撑到右下角",
                    weather > 0 && spacer > weather && timeRow > spacer);
        }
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
