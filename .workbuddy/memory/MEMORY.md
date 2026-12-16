# iCity 项目长期约定（应用名：iCity安卓网页封装）

- 命名：应用显示名（strings.xml `app_name`、设置页应用名/页脚）为「iCity安卓网页封装」；GitHub 仓库名只允许 ASCII，用 `iCity-Android-WebView`（`UpdateChecker.REPO` 与之保持一致，改仓库名必须同步改它并重发版）。
- 工作目录：`E:\Projects\icity-app`（纯 Android 框架 Java，无 Gradle；`build.sh` + aapt2/javac/d8/apksigner）。
- 仓库：`https://github.com/xm0710/iCity-Android-WebView`，分支 `main`；发版 = 打 tag `v<versionName>` 推上去，GitHub Actions（`.github/workflows/release-apk.yml`）自动把根目录 `icity.apk` 发到 Release，正文取 `v<tag>-changes.md` + 隐藏 `<!-- APK SHA-256: ... -->`。
- 版本：`AndroidManifest.xml` 的 versionName/versionCode 与 `build.sh`（`VERSION_NAME`/`VERSION_CODE` 默认值）一致；设置页页脚与 `update_value` 运行时读取 versionName。
- 签名：debug.keystore 入库（证书 SHA-256 `7c904c52…3a6f329c`），务必不要换，否则无法覆盖安装。
- 主题：`ThemeManager.apply()` 必须在 `setContentView` 前调用；设置页颜色全靠 `res/values/attrs.xml` 的 icity* 语义色 + `AppTheme.Native` / `AppTheme.Gxt`；不要写死粉色。
- 首页 WebView 必须保持网页原色：禁止 setForceDark / algorithmic darkening，也不要加 CSS 滤镜。
- 更新：`UpdateChecker` 锁定 `xm0710/iCity-Android-WebView` Releases；只认非 draft / 非 prerelease 且有 .apk 附件的最高版本；下载到 `cache/update/icity.apk`，校验 body 中 SHA-256 后经 `UpdateFileProvider`(authority `com.icity.app.updatefile`) 调系统安装。
- 网络：github.com 直连经常不通，api.github.com 可用；推送可用 GitHub REST API（Contents 初始化 → Git Data API 批量）或待网络恢复后用 git。
- 日志：每日 `.workbuddy/memory/YYYY-MM-DD.md`。
- 测试与文档：`bash test.sh` 必须全绿（JVM 78 项 = A 逻辑 23 + B 结构 55；APK 核对 3 项），改新功能要补断言并同步 `测试流程说明.md` 第 2 节数量与项目手册「当前状态」。流程文档：`页面结构与交互设计.md`、`项目手册-环境与工作流程.md`、`测试流程说明.md`、`iCity开发计划.md`；出包流程照项目手册第 5 节，改版本要同步 Manifest + build.sh 默认值 + `v<ver>-changes.md` + README。
- 更新默认镜像：`UpdateChecker.MIRROR_PREFIXES`（gh-proxy.com 首位）→ `mirrorCandidates` 末尾直连；检查接口与 APK 下载都必须走候选循环。
- 上传压缩：`ImageCompressor` 阈值 5MB，输出经 `UpdateFileProvider.uploadUri`（`updatefile/upload/<name>`）；只读权限、文件名禁 `/` 与 `..`。
- 液态玻璃：`Glass` + `GlassCard`，颜色全走 `?attr/icity*`；新页面/设置页必须用 Glass 卡片与 `Glass.page` 底，不要写死颜色。
- 个人资料键：`nickname/account/weather/content/bio` + `filesDir/widget_avatar_local.png`（512 方形 PNG）；保存后广播 `com.icity.app.UPDATE_WIDGET`。
- 小部件头像必须 `WidgetProvider.circleCrop` 预裁圆（≤200px）；浅色布局只用 `*_light` 背景，卡片/标题栏同色。

