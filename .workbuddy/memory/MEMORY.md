# iCity 项目长期约定（应用名：iCity）

- 命名：应用显示名（strings.xml `app_name`、设置页应用名/页脚、应用介绍页）为「iCity」；GitHub 仓库名只允许 ASCII，仍为 `iCity-Android-WebView`（`UpdateChecker.REPO` 与之保持一致，改仓库名必须同步改它并重发版）。v1.3 曾误把仓库名同步到应用名，已恢复。
- 工作目录：`E:\Projects\icity-app`（纯 Android 框架 Java，无 Gradle；`build.sh` + aapt2/javac/d8/apksigner）。
- 仓库：`https://github.com/xm0710/iCity-Android-WebView`，分支 `main`；发版 = 打 tag `v<versionName>` 推上去，GitHub Actions（`.github/workflows/release-apk.yml`）自动把根目录 `icity.apk` 发到 Release，正文取 `v<tag>-changes.md` + 隐藏 `<!-- APK SHA-256: ... -->`。
- 版本：`AndroidManifest.xml` 的 versionName/versionCode 与 `build.sh`（`VERSION_NAME`/`VERSION_CODE` 默认值）一致；设置页页脚与 `update_value` 运行时读取 versionName。
- 签名：debug.keystore 入库（证书 SHA-256 `7c904c52…3a6f329c`），务必不要换，否则无法覆盖安装。
- 主题：`ThemeManager.apply()` 必须在 `setContentView` 前调用；设置页颜色全靠 `res/values/attrs.xml` 的 icity* 语义色 + `AppTheme.Native` / `AppTheme.Gxt`；不要写死粉色。
- 首页 WebView 必须保持网页原色：禁止 setForceDark / algorithmic darkening，也不要加 CSS 滤镜。
- 更新：`UpdateChecker` 锁定 `xm0710/iCity-Android-WebView` Releases；只认非 draft / 非 prerelease 且有 .apk 附件的最高版本；下载到 `cache/update/icity.apk`，校验 body 中 SHA-256 后经 `UpdateFileProvider`(authority `com.icity.app.updatefile`) 调系统安装。
- 网络：github.com 直连经常不通，api.github.com 可用；推送可用 GitHub REST API（Contents 初始化 → Git Data API 批量）或待网络恢复后用 git。
- 日志：每日 `.workbuddy/memory/YYYY-MM-DD.md`。
- 测试与文档：`bash test.sh` 必须全绿（v1.7：JVM 300 项 = A 逻辑 93 + B 结构 207；APK 核对 3 项，共 303），改新功能要补断言并同步 `测试流程说明.md` 第 2 节数量与项目手册「当前状态」。流程文档：`页面结构与交互设计.md`、`项目手册-环境与工作流程.md`、`测试流程说明.md`、`iCity开发计划.md`；出包流程照项目手册第 5 节，改版本要同步 Manifest + build.sh 默认值 + `v<ver>-changes.md` + README。
- 更新默认镜像：`UpdateChecker.MIRROR_PREFIXES`（gh-proxy.com 首位）→ `mirrorCandidates` 末尾直连；检查接口与 APK 下载都必须走候选循环。
- 上传压缩：`ImageCompressor` 阈值 5MB，输出经 `UpdateFileProvider.uploadUri`（`updatefile/upload/<name>`）；只读权限、文件名禁 `/` 与 `..`。
- 液态玻璃：`Glass` + `GlassCard`，颜色全走 `?attr/icity*`；新页面/设置页必须用 Glass 卡片与 `Glass.page` 底，不要写死颜色。
- 个人资料键：`nickname/account/weather/content/bio` + `filesDir/widget_avatar_local.png`（512 方形 PNG）；保存后广播 `com.icity.app.UPDATE_WIDGET`。
- 小部件头像必须 `WidgetProvider.circleCrop` 预裁圆（≤200px）；浅色布局只用 `*_light` 背景，卡片/标题栏同色。

- 日记页签（v1.3）：底部导航 首页 | 日记 | 设置；`DiaryActivity` 用 1px 隐藏 WebView（共享登录 Cookie）翻页 `/u/<账号>/posts?page=N`，注入 `DiaryScraper.SCRAPE_JS`，`Diary.merge` 去重（url > id > 正文哈希，新抓取在前）后写 `filesDir/diaries.json`（`DiaryStore`）。
- 日记页签（v1.4 已改）：不再 `?page=N` 硬翻/SCRAPE_JS；用 `SCRAPE_ALL_JS` 在页面内按站点「载入更多」协议（`IC-Load-More: true` + `data-online-bottom-time` / `data-load-more-page` 游标）fetch 全量翻页，轮询 `window.__icityDiaryResult`；正文只取 `div.comment`（避开 `a.comment` 回复元信息），时间取 `time.timeago` 并排除 `.comment/.comments/.replies/.reply/a.comment`；`DiaryStore` 为 `{"version":2,"items":[...]}`；`Diary.displayContent()` 纯媒体占位。
- 小部件（v1.4）：4×2（250dp×110dp），标题栏 26dp，标题/昵称/账号左对齐，正文 2 行，天气与时间同一行；天气留空时 `widget_weather_row` 设为 GONE（ProfileEdit/WidgetConfig 可清空，AccountCard 同步隐藏）。
- 日记条目不记头像（`Diary` 无头像字段，列表不得加 ImageView）；只记账号名称/完整正文/媒体标签（`image`→「图片」、`video`→「视频」）/时间/链接。
- 长文截断用 `FadeTextView`（`LinearGradient` 着色器淡出 + `ellipsize=END`，按 `getEllipsisCount` 判断，不盖底色），日记列表 3 行、小部件预览 2 行；点条目进 `DiaryDetailActivity` 展示全文，「查看原帖」经 `MainActivity(open_url)` 只允许 icity.ly 链接。
- 账号卡片展开内容 = A+C+E（A 微信式资料头部：大头像/昵称/编辑按钮/账号/签名/天气胶囊；C 小部件预览卡 `buildWidgetPreview`；E 数字概览 `statTile`：往期日记篇数 / 资料完整度 x/5 / 当前版本），整页 ScrollView。
- 应用介绍页需同步新功能文案（日记页签、账号卡片 A+C+E）。
- 转场统一（v1.6 整页并排）：所有导航 Activity 继承 `NavActivity`，统一走 `NavTransitions.push/pushAndFinish/backToRoot/pop`（280ms fast_out_slow_in；push 新页 100%p→0、旧页 0→-100%p；pop 镜像；两页横向并排、透明保持 1、无 alpha/scale；回根用 pop；320ms 锁）；`NavTransitions` 弱引用活跃栈 `previousOf()`，`PageBack` 当前页 `width*p` + 上一页 `-width*(1-p)` 同步跟手，取消/提交复位不重播；减弱动态改 120ms 淡入淡出；Manifest enableOnBackInvokedCallback=true，windowDisablePreview；WidgetConfig 设置内入口走 App 主题 push、桌面入口 AppTheme.WidgetDialog，License 用 AppTheme.Native。
- 转场方向与入口（v1.7）：方向按页面深度统一（`NavTransitions.depthOf/depthOfIntent/depthOfName/isForward`：首页0<日记1<设置/日记详情2<设置子页3；目标深度>=当前深度=前进，同深度按前进），`enterAnim/exitAnim` 由深度选 push/pop，`push/pushAndFinish/backToRoot` 共用（移除 isForwardTab）；`MainActivity.readIntent` 供 onCreate/onNewIntent 共用，消费 open_profile_edit/open_url/widget_action 后 `stripOneShotExtras` 清 extra（小部件 like/save 冷热启动都处理，重建不重复）。
- 小部件顶部（v1.6）：4 套 widget 布局 `widget_title` 默认「日记」，`WidgetProvider` 固定「日记」，预览卡与存为图片同步；卡片内头像/昵称/账号/正文/时间位置不变。
- 账号卡片（v1.5 重写）：`AccountCardController` 用 `MorphView` 自绘圆角矩形 + `ClipFrame` canvas.clipRect + alpha 分段（280ms：容器 0–180 / 摘要 0–70 / 详情 200–280），禁止 setLayoutParams/translationY；可中断从当前进度反向；`resetCollapsed()` 在设置页 onStop 调用；点「个人信息编辑」直接 push，返回看到普通卡片。
