# iCity安卓网页封装 · 开发计划

| 项 | 内容 |
|---|---|
| 文档版本 | v1.17 |
| 日期 | 2026-12-21 |
| 依据 | `README.md`、`页面结构与交互设计.md`、`项目手册-环境与工作流程.md`、`测试流程说明.md` |
| 工程路径 | `E:/Projects/icity-app` |
| 技术栈 | 纯 Android 框架 Java 8（无 Gradle / 无 AndroidX / 无第三方库）；`build.sh` = aapt2 + javac + d8 + zipalign + apksigner |
| 工具链 | JDK 17 `E:/DevTools/jdk-17`、Android SDK `E:/DevTools/android-sdk`（platform android-35、build-tools 34.0.0） |
| 工作准则 | 每阶段结束必须 `bash build.sh` 通过 + `bash test.sh` 全绿 + 更新本计划与项目手册「当前状态」；不引新依赖 |

---

## 0. 基线核对（2026-12-16，v1.1 发布后）

| 类别 | 现状 |
|---|---|
| 源码 | `java/com/icity/app/` 38 个文件（v1.3 新增 `Diary` `DiaryScraper` `DiaryStore` `DiaryDetailActivity` `FadeTextView`；v1.4 重写抓取/同步与 4×2 小部件排版；v1.5 新增 `NavTransitions` `NavActivity` `NavBack` `PageBack` `NavApi33` `NavApi34` `AccountCardController`；v1.7 改 `NavTransitions` 深度方向与 `MainActivity.readIntent`；v1.9 新增 `ActionConfig` `ActionExecutor` `TabHostController` `DiaryPage` `SettingsPage` `UpdateActivity` `MarkdownNotes`，删除 `DiaryActivity`/`AppSettingsActivity`；v1.10 新增 `ProfileSync` 并改日记时间展示/排序；v1.11 改 `Diary`/`DiaryScraper`/`Updater`/`UpdateActivity`/`SaveImageActivity`/`WidgetProvider` 与 4 套小部件布局；v1.12 改 `TabHostController`/`NavTransitions`/`NavActivity`/`NavBack`/`NavApi33`/`MainActivity`/`ActionExecutor`/`AccountCardController` 并删除 `PageBack`/`NavApi34`，共 32 个；v1.13 新增 `LoginState` `ImageLoader` `M3`，共 35 个；v1.14 新增纯 Java `WebThemeCss` 与 Android 入口 `WebTheme`，共 37 个；v1.15 新增纯 Java `ThemeColors`，共 38 个；v1.16 无新增源码文件，重写 `ThemeColors`/`ThemeManager`/`Glass`/`SettingsPage` 并接入各页 `tintAccentTree`） |
| 资源 | 12 个布局（v1.9 新增 `activity_update`；`activity_diary` / `activity_diary_detail` / `activity_app_info` / `activity_app_settings` / `activity_license` / `activity_profile_edit` / `activity_widget_config` / 4 个 `widget_*` 布局）、`values/attrs.xml`+`styles.xml`+`strings.xml`、`drawable/ic_diary.xml`+`ic_diary_light.xml`+`m3_dialog_bg.xml`（v1.13，对话框 28dp 圆角底）、`raw/apache_license.txt`、`xml/widget_info.xml` |
| 构建 | `build.sh`，产物根目录 `icity.apk`（v1.17 本地构建，355,325 字节，SHA-256 `73751c97208591483800df3e3b6aba1360394b7e8b9295fa445ee36c61bced1e`），versionName 1.17 / versionCode 18 |
| 测试 | `test.sh`：JVM 657 项（UpdateChecker 28 + Diary 65 + V19LogicTest 49 + V110LogicTest 48 + V111LogicTest 23 + V113LogicTest 19 + V114LogicTest 38 + V115LogicTest 31 + V116LogicTest 26 + 结构守卫 330）+ APK 核对 3 项 = 660 项全绿 |
| CI / 发布 | `.github/workflows/release-apk.yml`（tag `v*` → Release 附 `icity.apk`）；`xm0710/iCity-Android-WebView` 已发 `v1.17`（2026-12-21，Release `v1.17`；v1.16 已撤包；历史 `v1.1` ~ `v1.15`） |
| 文档 | README + 页面设计 + 项目手册 + 测试说明 + 本计划 |

---

## 1. 总体路线图

```
v1.0（历史首版：WebView 壳 + 小部件 + 设置页，未上 GitHub）

v1.1  ✅ 已完成并发布（2026-12-16）
 ├─ 阶段 1  设置页去粉 + 主题体系统一（ThemeManager / attrs 语义色）
 ├─ 阶段 2  修主题切换（弹窗 + 立即生效）
 ├─ 阶段 3  修首页反转色（禁算法暗化 / 去 values-night / 去滤镜）
 ├─ 阶段 4  账号卡片展开态改造（昵称 + 「个人信息编辑」按钮）
 ├─ 阶段 5  软件更新（UpdateChecker / Updater / UpdateFileProvider / workflow）
 └─ 阶段 6  改名 iCity安卓网页封装 + 仓库改名重发 + 流程文档 + 测试体系

v1.2  ✅ 已完成并发布（2026-12-16 20:05）
 ├─ 阶段 7  上传图片 >5MB 自动压缩（ImageCompressor + provider upload 通道）
 ├─ 阶段 8  软件更新默认镜像（gh-proxy 等 + 直连兜底）
 ├─ 阶段 9  液态玻璃接入（Glass / GlassCard：设置页、个人编辑页、应用介绍页、许可页）
 ├─ 阶段 10 应用介绍页 + 与开源许可拆成两行
 ├─ 阶段 11 原生个人信息编辑页（中文 / 换头像 / 昵称·账号·天气·签名）
 └─ 阶段 12 小部件修复（原生浅色配色统一 + 推特风圆形头像）

v1.3  ✅ 已完成并发布（2026-12-16 21:20）
 ├─ 阶段 13 应用显示名恢复 iCity（仓库名 iCity-Android-WebView 不动）
 ├─ 阶段 14 底部导航新增「日记」+ DiaryActivity（往期日记缩列 / 不记头像 / 图片·视频标签）
 ├─ 阶段 15 FadeTextView 结尾淡化省略 + DiaryDetailActivity 次级全文页 + 查看原帖
 └─ 阶段 16 账号卡片展开 A+C+E（个人资料头部 / 小部件预览卡 / 数字概览）

v1.4  ✅ 已完成并发布（2026-12-16）
 ├─ 阶段 17 日记全量同步（IC-Load-More 站内翻页 + 缓存 v2 重置 + 正文/时间修正 + 头部限宽）
 ├─ 阶段 18 小部件 4×2（额头 26dp、紧凑排版）+ 账号名称左对齐 + 地区天气选填
 └─ 阶段 19 纯媒体日记占位 / 测试与文档同步

v1.5  ✅ 已完成并发布（2026-12-16）
 ├─ 阶段 20 统一页面转场（NavTransitions/NavActivity/NavBack/PageBack；push/pop 280ms；回根反向；320ms 转场锁）
 ├─ 阶段 21 账号卡片 Container Transform 重写（MorphView + ClipFrame + alpha 分段；可中断；编辑页直接 push；离屏复位）
 ├─ 阶段 22 预测性返回 / 减弱动态 / 二级页主题统一（API34 进度回调；120ms 淡入淡出；WindowDisablePreview）
 └─ 阶段 23 测试与文档收尾（新增 40 项守卫；JVM 277 + APK 3 = 280 项；公告/计划/手册同步）

v1.6  ✅ 已完成并发布（2026-12-16）
 ├─ 阶段 24 小部件顶部去昵称（4 套布局 + WidgetProvider 标题固定「日记」；卡片内容位置不变；预览/存图同步）
 └─ 阶段 25 整页并排滑动转场（±100%p、透明保持 1、280ms；PageBack 驱动当前页 + 上一页；活跃页面弱引用栈；返回反向/可打断）

v1.7  ✅ 已完成并发布（2026-12-17）
 ├─ 阶段 27 转场方向按深度统一（NavTransitions.depthOf/isForward/enterAnim/exitAnim；同深度按前进；底栏顺序保持）
 ├─ 阶段 28 外部入口一次性消费（MainActivity.readIntent + stripOneShotExtras；小部件 like/save 冷热启动）
 └─ 阶段 29 测试与文档收尾（新增 6 项守卫；JVM 300 + APK 3 = 303；公告/文档/发布同步）

v1.8  ✅ 已完成并发布（2026-12-18）
 ├─ 阶段 30 小部件头像/账号行下移留白（4 套布局 paddingTop 4dp → 8dp；正文/天气/底栏不动）
 ├─ 阶段 31 修复小部件头像发灰 + 头像改动同步（circleCrop 不透明绘制；编辑页直接刷新全部小部件；账号卡片 refresh 重载头像）
 └─ 阶段 32 测试与文档收尾（新增 7 项守卫；JVM 307 + APK 3 = 310；公告/文档/发布同步）

v1.9  ✅ 已完成并发布（2026-12-19）
 ├─ 阶段 33 底部标签改并列顶层页 + 轻量方向切换动画（TabHostController：常驻保留状态/不写返回栈；新页 ±28dp、旧页 ∓12dp + 0.18 变暗、260ms 标准缓动；快速连点收敛；不启横向翻页手势）
 ├─ 阶段 34 底栏动作配置与执行器（ActionConfig 三动作 + ActionExecutor：URL / JS 点击 / 原生三模式、稳定选择器、限次重试日志、隐藏网页原入口开关、页面/历史同步选中）
 ├─ 阶段 35 软件更新改二级页（UpdateActivity 两块卡片：更新区域 + Markdown 更新公告；更新源可选 5 个；Updater 异步 check/autoCheck/download/install，静默检查不弹窗）
 └─ 阶段 36 收尾（测试与文档、发版：新增 V19LogicTest 49 + 守卫 18；JVM 383 + APK 3 = 386 全绿；v1.9 公告/文档/发布同步）

v1.10  ✅ 已完成并发布（2026-12-19）
 ├─ 阶段 37 个人资料编辑保存同步回 icity.ly 账号（ProfileSync + 隐藏 WebView 提交站点资料表单：昵称/头像；未登录或失败只保存本地并提示；AccountCardController 展开态复位修复旧资料残留；MainActivity 消费刷新标记 reload 首页）
 ├─ 阶段 38 日记时间列显示年月日 + 最新在前（Diary.timeMs/timestampMs/dateLabel/timeLabel/sortNewestFirst；抓取 ts 与缓存 ts；列表/详情时间下显示 YYYY年M月D日；加载与合并后按时间降序）
 └─ 阶段 39 收尾（测试与文档、发版：新增 V110LogicTest 48 + 守卫 15；JVM 446 + APK 3 = 449 全绿；v1.10 公告/文档/发布同步）

v1.11  ✅ 已完成并发布（2026-12-19）
 ├─ 阶段 40 日记时间补齐与排序修复（DiaryScraper 跨页 state + li.day-cut 日期分隔 + icResolveTime 时分推算；Diary.fillMissingTimes 兜底与 merge.enrichFromExisting；无年份 M月D日 解析；列表/详情年月日仍显示）
 ├─ 阶段 41 软件更新页反馈（检查/下载按钮按压缩放 0.97 + 涟漪；检查中按钮文案/不确定进度条/重复点提示；Updater.CheckProgress 逐源进度消息；结果 Toast 与缓存失败提示）
 ├─ 阶段 42 小部件存为图片重写（SaveImageActivity inflate 四套真实 widget 布局、WidgetProvider.circleCrop 圆头像、离屏 360dp×176dp 渲染、TextClock 手动写时间；4 套布局加弹性占位使天气靠左、时间右下）
 └─ 阶段 43 收尾（测试与文档、发版：新增 V111LogicTest 23 + 守卫 16；JVM 485 + APK 3 = 488 全绿；v1.11 公告/文档/发布同步）

v1.12  ✅ 已完成并发布（2026-12-21）
 ├─ 阶段 44 首页提示与底栏流畅化（去掉「已回到首页」Toast；`ActionExecutor` 同 URL 不重复 `loadUrl`；`MainActivity.onNavClick` 先高亮选中；`TabHostController` 非当前页 `INVISIBLE` 保留布局 + `setZ` 调层级 + `pendingTab` 连点排队 + `cancelAnim`；`AccountCardController` 头像内存缓存）
 └─ 阶段 45 页面转场交还系统原生 + 收尾（API 34+ 直接 `startActivity`/`finish` 不覆写窗口转场；删除 `PageBack`/`NavApi34`/自绘手势进度/活跃栈，`NavBack` 只留 `onBack()`，API 33+ 统一 `OnBackInvokedCallback`；API<34 保留整页并排滑动；新增守卫 6 项并改写旧守卫，JVM 488 + APK 3 = 491 全绿；v1.12 公告/文档/发布同步）

v1.13  ✅ 已完成并发布（2026-12-21）
 ├─ 阶段 46 未登录禁止编辑个人资料（LoginState PROBE_JS 首页加载探测 + icity_logged_in 持久化；账号卡片「登录后编辑」提示并回首页；ProfileEditActivity onCreate/saveProfile 双拦截）
 ├─ 阶段 47 日记图文详情（DiaryScraper 收集 images ≤9；Diary/DiaryStore/merge 图片字段与 mediaSummary；ImageLoader 内存+磁盘缓存+下采样+Cookie；DiaryDetailActivity 朋友圈式网格 1/2/3 列 + 全屏查看器 + 旧缓存提示）
 ├─ 阶段 48 Material 3 主题（THEME_M3 + AppTheme.M3 + 11 颜色角色 + M3 字阶/圆角/按钮/28dp 对话框 + 底栏指示胶囊；M3.spring/tap/pop 只挂关键状态；设置页三项单选默认原生；小部件/存为图片适配）
 └─ 阶段 49 收尾（测试与文档、真机实测、发版：新增 V113LogicTest 28 + v113Guards 16；JVM 532 + APK 3 = 535 全绿；模拟器实测未登录拦截/M3/日记详情；v1.13 公告/文档/发布同步）

v1.14  ✅ 已完成、构建并发布（2026-12-21，Release `v1.14`）
 ├─ 阶段 50 网页内 Material 3 皮肤（用户反馈 v1.13 只换了应用内原生 UI，首页 icity.ly 网页还是旧样子；新增 `WebThemeCss` + `WebTheme`，仅 m3 主题注入 `<style id="icity-m3-web-skin">`，覆盖顶栏/发布框/三标签/信息流卡片/元信息/日期标签/图片/回复框/登录欢迎页；切回原生或推特风即时移除，网页原色铁律不变）
 └─ 阶段 51 收尾（测试与文档：新增 V114LogicTest 38 + v114Guards 14；JVM 584 + APK 3 = 587 全绿；雷电模拟器实测 M3 皮肤、个人主页、展开回复、切原生即时还原、再切 M3 即时恢复；v1.14 公告 + README/页面设计/手册/测试说明/开发计划/memory 同步；未执行 git push / tag / Release）

v1.15  ✅ 已完成、构建并发布（2026-12-21，Release `v1.15`）
v1.16  ⛔ 已撤回（Release 与 tag 已删除）
v1.17  ✅ 已完成、构建并发布（2026-12-21，Release `v1.17`）
 ├─ 阶段 52 悬浮胶囊底栏与主题颜色（底栏改悬浮胶囊 + 圆角浅色 ripple + 删切页黑遮罩；新增 `ThemeColors` 6 色 + 10 个 `AppColor*` overlay；「主题与颜色」弹窗；纯图片日记详情隐藏［图片］/分隔线、账号名 18sp；底栏文字防截断）
 └─ 阶段 53 收尾（测试与文档：新增 V115LogicTest 31 + v115Guards；JVM 629 + APK 3 = 632 全绿；雷电模拟器实测底栏胶囊/日记详情/主题 6 色与网页皮肤换色/原生风暖橙；v1.15 公告 + README/页面设计/手册/测试说明/开发计划/memory 同步；已推送 main（`8bbb4e4`）+ tag `v1.15`，Actions 发布 Release，附件 351,230 字节、SHA-256 与本地一致）

v1.16+  ⏳ 候选，未排期（第 3 节，需用户拍板才开工）
```

---

## 2. v1.1 阶段任务卡（已全部关闭）

### 阶段 1：设置页去粉 + 主题体系统一 ✅
- 目标：删掉设置页整套粉色，两套主题（原生浏览器风 / 谷歌·推特风）共用一套结构，只换语义色。
- 产出：`ThemeManager`、`res/values/attrs.xml`、`AppTheme.Native` / `AppTheme.Gxt`、新 drawable（`settings_page_bg`/`settings_group_bg`/`settings_icon_bg`/`settings_nav_bg`/`row_ripple`）、重写 `activity_app_settings.xml`。
- 验收：res/java 无粉色色值（守卫）；设置页底部导航与首页同款（56dp 通栏 + 分隔线）。

### 阶段 2：修主题切换 ✅
- 目标：点「主题」必弹选择框，选完立即全页生效。
- 产出：`AppSettingsActivity` 弹窗改只 `setSingleChoiceItems`；选完写 `SharedPreferences` → `recreate()`；`MainActivity.onResume` 检测主题变化重建底栏/悬浮钮；`WidgetProvider.updateAll()`。
- 验收：守卫「`ThemeManager.apply` 在 `setContentView` 前」×2；装机确认弹窗及变色。

### 阶段 3：修首页反转色 ✅
- 目标：深色模式下 icity.ly 永远按网页原色显示。
- 产出：删 `values-night`；`MainActivity` 加 `FORCE_DARK_OFF`（API 29–32）+ `setAlgorithmicDarkeningAllowed(false)`（API 33+）；styles 两套主题 `android:forceDarkAllowed=false`；删 CSS 滤镜 `applyWebTheme`；UA 追加 `iCityApp/<版本>`。
- 验收：守卫 6 条（见测试说明第 2 节）；装机确认。

### 阶段 4：账号卡片展开态改造 ✅
- 目标：展开后显示昵称，旁边是「个人信息编辑」按钮，点按钮才跳资料编辑页。
- 产出：`AccountCardController` 详情头部改为「昵称 + 胶囊按钮」；按钮 `collapse()` 后经 `MainActivity(open_profile_edit=true)` 加载 `https://icity.ly/users/edit`；删底部旧大按钮「编辑个人主页」。
- 验收：守卫 5 条；装机确认。

### 阶段 5：软件更新 ✅
- 目标：接入 GitHub Releases，能检查、看公告、下载、校验、安装。
- 产出：`UpdateChecker`（解析/挑选/清洗）、`Updater`（手动 + 启动静默 6h 限频；下载 `cache/update/icity.apk`；SHA-256 校验；未知来源授权引导；`UpdateFileProvider` 暴露 content Uri）、`REQUEST_INSTALL_PACKAGES`、`.github/workflows/release-apk.yml`、`v1.1-changes.md`。
- 验收：JVM 23 项逻辑测试 + 更新类静态守卫 13 条；Release v1.1 附件与本地 SHA 一致。

### 阶段 6：改名 + 流程落地 ✅
- 目标：按用户要求改名；按 SevenGridV2 的工作流补文档与测试。
- 产出：`app_name`/设置页/README/公告改名 `iCity安卓网页封装`；GitHub 仓库改名 `iCity-Android-WebView`（GitHub 不支持中文仓库名），`UpdateChecker.REPO` 同步；重打 tag `v1.1` 重发；新增 `test.sh` + `tests/`（81 项）；新增四份流程文档。
- 验收：`bash test.sh` 全绿；Actions success；Release 附件 `size 251802` / `SHA 9e2c93c2…` 与本地一致。

---

## 2.1 v1.2 阶段任务卡（已全部关闭）

| 阶段 | 目标 | 主要产出 | 验收 |
|---|---|---|---|
| 7 上传压缩 | 网页选图 >5MB 自动压 | `ImageCompressor`（阈值 5MB，JPEG 质量/缩边循环，EXIF 旋转）、`UpdateFileProvider.uploadUri`、`MainActivity.onActivityResult` 后台压缩 | 守卫 5 条 + A 类镜像/逻辑测试；装机实测传 >5MB 大图 |
| 8 更新镜像 | 点击更新默认镜像 | `UpdateChecker.MIRROR_PREFIXES` / `mirrorCandidates`；`Updater.fetchReleases()` 与下载循环逐条重试 | 守卫 3 条 + 镜像候选 5 条逻辑测试；本机 curl 验证 gh-proxy.com 对 API 与 APK 均 200 |
| 9 液态玻璃 | 把玻璃材质真正用上 | `Glass`（page/card/field/pill/button/ghostButton/avatarRing/attr 解析）、`GlassCard`；设置页 3 组改 GlassCard、四页根容器 Glass.page | 守卫 14 条 |
| 10 应用介绍 | 新独立页面，与许可拆开 | `AppInfoActivity` + `activity_app_info.xml`；设置页 `row_app_info` 与 `row_license` 两行；`LicenseActivity` 换主题+玻璃 | 守卫（row_app_info / AppInfoActivity 注册 / 文案含镜像与 5MB） |
| 11 个人编辑 | 中文界面、能改头像 | `ProfileEditActivity` + `activity_profile_edit.xml`；头像 512 方形 PNG；`WidgetProvider.KEY_BIO`；卡片按钮改跳原生页；保留网页版入口 | 守卫（卡片跳转/中文文案/裁剪保存/KEY_BIO/网页入口/主题）；装机实测 |
| 12 小部件修复 | 原生风配色统一、推特风头像圆 | `widget_layout_light.xml` 换 `widget_card_bg_light`；`widget_header_bg_light` → #FFFFFF；`WidgetProvider.circleCrop` 预裁圆头像 | 守卫（浅色布局不误用深色底、卡片/标题栏同色、circleCrop、setTextColor ≥8）；装机看桌面 |

---

## 2.2 v1.3 阶段任务卡（已全部关闭）

| 阶段 | 目标 | 主要产出 | 验收 |
|---|---|---|---|
| 13 应用名 | 应用显示名恢复 iCity，仅项目/仓库名保留 | `strings.xml` `app_name=iCity`；设置页应用名/页脚、应用介绍页、README/公告同步；仓库仍 `iCity-Android-WebView` | 命名守卫 6 条 + APK label = iCity |
| 14 日记页签 | 导航栏多「日记」，缩列往期全部日记；不记头像，记账号名称/正文/「图片」或「视频」 | `Diary` 模型、`DiaryStore`（`diaries.json`）、`DiaryScraper`（`ul.posts-list` 通用抓取 + needLogin）、`DiaryActivity`（1px 隐藏 WebView 共享 Cookie 翻页 `/u/<账号>/posts?page=N`、`Diary.merge` 去重、玻璃卡片列表）、`activity_diary.xml`、`ic_diary(_light).xml`；`MainActivity` 底栏 3 项；`AppSettingsActivity` 底栏同步 | 日记守卫（隐藏 WebView / 翻页 / 合并缓存 / 无 ImageView 头像 / 媒体标签 / 底栏三页一致）+ `DiaryTest` 46 项 |
| 15 长文淡化 + 次级页 | 文字将超显示范围时结尾淡化省略；点开次级页看全文 | `FadeTextView`（`LinearGradient` 着色器 + `getEllipsisCount` + `ellipsize=END`，3 行截断）；`DiaryDetailActivity` + `activity_diary_detail.xml`（全文、账号名称、时间、媒体标签、查看原帖 → `MainActivity(open_url)`） | 守卫（渐变/省略判断/不盖底色/全文/查看原帖/主题）+ 装机看淡化效果 |
| 16 卡片 A+C+E | 账号卡片展开内容：A 微信式资料头部 + C 小部件预览卡 + E 数字概览 | `AccountCardController.buildDetail` 改 ScrollView：大头像 + 昵称 + 编辑按钮 + 账号 + 签名 + 天气胶囊；`buildWidgetPreview`（按当前主题与内容）；`statTile` 三格（往期日记篇数 / 资料完整度 x/5 / 当前版本） | 卡片守卫 +6 条；装机看展开观感 |

---

## 2.3 v1.4 阶段任务卡（已全部关闭）

| 阶段 | 目标 | 主要产出 | 验收 |
|---|---|---|---|
| 17 日记全量同步 | 同步所有往期日记，不只更新后新发的；修正文/时间与列表裁切 | `DiaryScraper.SCRAPE_ALL_JS`（页面内 `fetch` + `IC-Load-More: true` + `data-online-bottom-time` / `data-load-more-page` 游标，最多 200 页）、`CAPTURE_JS`、`icNextLink`；`div.comment` 正文、排除回复区的 `time.timeago` 时间；`DiaryActivity` 轮询 `window.__icityDiaryResult` / `__icityDiaryStatus` + `DiaryScraper.unquote`；`DiaryStore` 缓存 v2；`Diary.displayContent()`；列表头部账号/时间限宽（90dp/104dp）省略 | 守卫（SCRAPE_ALL_JS / __icityDiaryResult / unquote / IC-Load-More / div.comment / 排除回复区 / 缓存 v2 / 头部限宽 / displayContent）+ DiaryTest 新增 30 项；装机同步旧日记确认全量与时间正确 |
| 18 小部件 4×2 + 账号/地区 | 小部件改 4×2、额头更小；账号名称移到左边；地区选填 | `widget_info.xml` 250dp×110dp；4 套布局重排（标题栏 26dp、返回 18dp、标题 12sp 左对齐、头像 28dp、正文 2 行、天气+时间同行、底栏 28dp）；`WidgetProvider` 天气空时隐藏 `widget_weather_row`；`ProfileEditActivity` / `WidgetConfigActivity` 天气可清空；`AccountCardController` 天气空时隐藏胶囊与预览天气、完整度改 x/4 | 守卫（尺寸/26dp/左对齐/2 行/隐藏天气行/原样写入 KEY_WEATHER/卡片与预览隐藏）+ 装机看 4×2 桌面与清空地区效果 |
| 19 收尾 | 纯媒体日记占位、测试与文档、发版 | `Diary.isUsable/displayContent`、v1.4 公告、README/页面设计/测试说明/项目手册/本计划、测试扩到 237 项 | `bash test.sh` 237 全绿 + APK 1.4 校验 + GitHub Release v1.4 |

---

## 2.4 v1.5 阶段任务卡（已全部关闭）

| 阶段 | 目标 | 主要产出 | 验收 |
|---|---|---|---|
| 20 统一页面转场 | 首页→设置→二级方向统一、可中断、防堆叠 | `res/anim/nav_push_in/out`、`nav_pop_in/out`（280ms、fast_out_slow_in、+24dp/-8dp/0.6）、`nav_fade_in/out`（120ms）；`NavTransitions`（push/pushAndFinish/pop/backToRoot、320ms 锁、减弱动态）；`NavActivity/NavBack/PageBack`；`NavApi33/34`（API34 `OnBackAnimationCallback` 进度驱动） | 守卫 4 套动画参数/锁/回根反向/继承 NavActivity/预测性返回 + 装机看首页→设置→二级→返回/手势 |
| 21 卡片 Container Transform | 不重排、不拉伸、可中断、不与页面动画叠加 | 重写 `AccountCardController`：`MorphView` 自绘圆角矩形、`ClipFrame` 裁剪切详情、alpha 分段 0–180/0–70/200–280ms、反向同轴、`resetCollapsed`；「个人信息编辑」直接 `NavTransitions.push`；`AppSettingsActivity.onStop` 复位 | 守卫（无 setLayoutParams/translationY、MorphView/ClipFrame、时间段、可中断、直接推页）+ 装机看展开/中途返回/再进编辑 |
| 22 返回与主题收尾 | 手势可取消不重播；二级主题统一；无白闪/不重建跳动 | `AndroidManifest` `enableOnBackInvokedCallback`；WidgetConfig 设置入口 `ThemeManager.apply` + push、桌面入口 `AppTheme.WidgetDialog`；License `AppTheme.Native`；`windowDisablePreview`；`MainActivity.applyTheme` 仅主题变化才重建底栏；设置页 `recreating` 单次重建 + 保存滚动 | 守卫（Manifest/主题/disablePreview/底栏仅变化重建/recreating/STATE_SCROLL）+ 装机看深色切页、切主题、WidgetConfig |
| 23 收尾 | 测试与文档、发版 | `StaticGuardTest.navGuards` 40 项；v1.5 公告；README/页面设计/测试说明/手册/本计划/转场方案同步 | `bash test.sh` JVM 277 + APK 3 全绿 + Release v1.5 |

---

## 2.5 v1.6 阶段任务卡（已全部关闭）

| 阶段 | 目标 | 主要产出 | 验收 |
|---|---|---|---|
| 24 小部件顶部去昵称 | 顶部只保留返回箭头与「日记」；卡片内头像/昵称/账号/正文/时间不动 | 4 套 `widget_*` 布局标题文本改「日记」；`WidgetProvider` `widget_title` 固定「日记」；`AccountCardController.buildWidgetPreview` 与 `SaveImageActivity` 标题同步 | 守卫（4 套布局 `widget_back`/`widget_title`「日记」且无「· 日记」、卡片保留 5 个 id、WidgetProvider/预览/存图不同步昵称）+ 装机看桌面小部件 |
| 25 整页并排滑动 | 新页把旧页整体顶出，两页并排可见，透明 1、无淡入淡出/缩放；返回反向可打断 | 4 套 `nav_*` 动画改 `±100%p` 整页 translate（去 alpha，280ms fast_out_slow_in）；`PageBack` 映射 `width*p` 并同步驱动上一页 `-width*(1-p)`；`NavTransitions` 弱引用活跃栈 `previousOf`；`NavActivity` onResume/onPause/onDestroy 登记出栈 | 守卫 17 项新增/改写 + 装机看 首页↔设置↔日记↔二级、返回手势取消/继续、深色切换 |
| 26 收尾 | 测试与文档、发版 | 测试 294 JVM + 3 APK = 297 全绿；v1.6 公告；README/页面设计/测试说明/手册/计划/方案/memory 同步 | `bash test.sh` 全绿 + Release v1.6 |

---

## 2.7 v1.8 阶段任务卡（已全部关闭）

| 阶段 | 目标 | 主要产出 | 验收 |
|---|---|---|---|
| 30 小部件下移留白 | 头像与账号行稍微朝下空一点 | 4 套 `widget_*` 布局 `widget_body` `paddingTop` 4dp → 8dp；卡片内其它元素位置不变 | 守卫 4 项（4 套布局 8dp）+ 装机看桌面小部件 |
| 31 头像发灰与同步 | 小部件头像不再灰；编辑头像后应用到小部件与账号卡片 | `WidgetProvider.circleCrop` 不透明底圆 + `paint.setAlpha(255)`；`ProfileEditActivity.refreshWidgets` 直接更新全部小部件；`AccountCardController` 保存 `avatarView` 并在 `refresh` 调 `applyAvatar` | 守卫 3 项 + 装机换头像后看小部件与设置页账号卡片 |
| 32 收尾 | 测试与文档、发版 | 测试 307 JVM + 3 APK = 310 全绿；v1.8 公告；README/页面设计/测试说明/手册/计划/方案/memory 同步 | `bash test.sh` 全绿 + Release v1.8 |

---

## 2.6 v1.7 阶段任务卡（已全部关闭）

| 阶段 | 目标 | 主要产出 | 验收 |
|---|---|---|---|
| 27 转场方向按深度统一 | 方向不靠调用点各自决定；同深度按前进；底栏/返回顺序不变 | `NavTransitions`：`depthOf/depthOfIntent/depthOfName/isForward`（首页 0、日记 1、设置/日记详情 2、设置子页 3），`enterAnim/exitAnim` 由深度选 push/pop，`push/pushAndFinish/backToRoot` 共用；移除 `isForwardTab` | 守卫 3 项（深度表/方向判断/动画选择）+ 装机看首页↔设置↔二级、设置→日记→首页、查看原帖/网页版编辑 |
| 28 外部入口一次性消费 | 冷热启动统一处理、消费后清理、热启动不丢小部件动作 | `MainActivity.readIntent`（onCreate/onNewIntent 共用，含 like/save 提示与 open_profile_edit/open_url）、`stripOneShotExtras`（removeExtra ×3） | 守卫 3 项 + 装机看冷/热启动小部件「喜欢」、重建不重复提示 |
| 29 收尾 | 测试与文档、发版 | 测试 300 JVM + 3 APK = 303 全绿；v1.7 公告；README/页面设计/测试说明/手册/计划/方案/memory 同步 | `bash test.sh` 全绿 + Release v1.7 |

---

## 2.8 v1.9 阶段任务卡（已全部关闭）

| 阶段 | 目标 | 主要产出 | 验收 |
|---|---|---|---|
| 33 标签并列顶层页与切换动画 | 底栏三页是并列顶层页，不写返回栈；切换轻微位移/变暗、方向按索引、快速连点不串 | `TabHostController`（懒创建常驻、`snapTo/selectTab/completeAnim`、260ms `PathInterpolator(0.4,0,0.2,1)`、新页 `dir*28dp→0`、旧页 `0→-dir*12dp`、遮罩 `0→0.18`、减弱动态直切、不启横向手势）；`DiaryPage` / `SettingsPage` 页面控制器替代独立 Activity；`MainActivity` 恢复标签/URL/滚动、返回优先级（全屏→收卡片→回首页标签→网页回退→退出）；`NavTransitions` 深度表改 Main 0 + 六二级页 1 | 守卫 18 项 v19Guards 中标签部分 + 装机看三标签来回/快速连点/滚动保留/返回键 |
| 34 底栏动作配置与执行器 | 底栏布局交互不变，点击逻辑接入配置化执行器 | `ActionConfig`（home/diary/settings 三动作：id/URL/选择器/模式/回退/maxRetries/matchPaths/navIndex）；`ActionExecutor`（URL 直载、JS 点击、原生三模式；`RETRY_DELAY 320` 限次；日志含 actionId/URL/原因；`onPageChanged/onPageFinished/onHistoryChanged`；隐藏网页原入口只 `visibility:hidden` + `data-icity-hidden`，开关默认关）；`MainActivity` 底栏 `onNavClick` 与 `refreshNavSelection` 同步选中 | `V19LogicTest` 49 项中动作/路径部分 + 守卫 18 项中执行器部分 + 装机点底栏/网页内切页看选中态与隐藏开关 |
| 35 软件更新二级页与多源 | 更新不再弹窗，进二级页；两块卡片；多更新源与 Markdown 公告 | `UpdateActivity` + `activity_update.xml`（更新区域 + 更新公告两块 `GlassCard`；源选择对话框；检查/下载安装/进度）；`MarkdownNotes.parse` 零依赖解析 + 原生渲染；`UpdateChecker.SOURCES/candidatesFor/sourceById`；`Updater` 重写（异步 `check/autoCheck/download/install`、SHA-256 校验、权限引导）；`SettingsPage` 入口 push | `V19LogicTest` 更新源/Markdown 部分 + 守卫 18 项 + 装机看源切换/公告排版/下载进度/安装 |
| 36 收尾 | 测试与文档、发版 | 测试 JVM 383（+V19LogicTest 49，守卫 241）+ APK 3 = 386 全绿；v1.9 公告；README/页面设计/测试说明/手册/计划/方案/memory 同步；GitHub main + tag `v1.9` + Release 附件校验 | `bash test.sh` 全绿 + Release v1.9 附件 314,288 字节与 SHA 一致 |

---

## 2.9 v1.10 阶段任务卡（已全部关闭）

| 阶段 | 目标 | 主要产出 | 验收 |
|---|---|---|---|
| 37 资料同步账号 | 应用内改头像/昵称能应用到 icity.ly 账号；返回卡片不显示旧值 | `ProfileSync`（脚本生成/结果解析/登录页判断/刷新标记）；`ProfileEditActivity` 保存同步流程（隐藏 WebView、站内资料页表单、超时/未登录/缺控件提示）；`MainActivity.onResume` 消费标记刷新首页；`AccountCardController.refresh` 展开态先复位 | `V110LogicTest` 中 ProfileSync 部分 + 守卫 15 项中同步部分 + 装机改头像/昵称保存后看站点变化与失败提示 |
| 38 日记年月日与排序 | 时间下面附年月日；新日记在最上面 | `Diary` 时间戳解析/`dateLabel`/`timeLabel`/`sortNewestFirst`；`DiaryScraper` 输出 `ts`；`DiaryStore` 存 `ts`；`DiaryPage` 时间列纵向两行 + 加载/合并排序；`DiaryDetailActivity` `detail_date` | `V110LogicTest` 日记部分 + 守卫 15 项中日记部分 + 装机看日记列表日期与排序 |
| 39 收尾 | 测试与文档、发版 | JVM 446（+V110LogicTest 48，守卫 256）+ APK 3 = 449 全绿；v1.10 公告；文档同步；GitHub main + tag `v1.10` + Release 附件校验 | `bash test.sh` 全绿 + Release v1.10 附件 322,483 字节与 SHA 一致 |

---

## 2.10 v1.11 阶段任务卡（已全部关闭）

| 阶段 | 目标 | 主要产出 | 验收 |
|---|---|---|---|
| 40 日记时间/排序修复 | 列表时间下真正显示年月日；按最新在最上（含跨天、跨页） | `DiaryScraper` 抓取脚本跨页共享 `state{dayMs,lastTs,now}`、`li.day-cut` 更新日期、`icResolveTime` 优先级、`parse` 末调 `Diary.fillMissingTimes`；`Diary.fillMissingTimes`/`parseRelative`/`parseClockOnly`/`enrichFromExisting`/`M月D日` 解析；`DiaryStore` 仍存 `timeMs/time` | `V111LogicTest` 23 项 + 守卫 16 项 + 装机看日记列表（时间、年月日、最新在顶） |
| 41 更新页反馈 | 按钮点击有按压反馈；检查更新有进度反馈 | `UpdateActivity.attachPressFeedback`/`setCheckUi`/`checkProgress` + 结果 Toast；`activity_update.xml` 新增不确定进度条 `update_check_progress`；`Updater.CheckProgress` + `check(ctx, sourceId, progress, cb)` + `fetchReleases` 逐源消息 + `hostOf` | 守卫更新部分 + 装机点「检查更新」「下载并安装」看按压/进度 |
| 42 存为图片重写 | 头像正常圆形；时间在右下；存图布局与桌面小部件一致 | `SaveImageActivity` inflate 四套真实布局 + 相同配色/正文/天气显隐/`circleCrop`/`TextClock`；离屏 `measure/layout/draw` 输出 PNG；4 套布局天气与时间行之间加 `weight` 占位、`widget_time_row` 右对齐；`WidgetProvider.buildContentSpan`/`circleCrop` 改 package-private | 守卫存图与布局部分 + 装机点小部件「存为图片」看相册图 |
| 43 收尾 | 测试与文档、发版 | JVM 485（+V111LogicTest 23，守卫 272）+ APK 3 = 488 全绿；v1.11 公告；文档同步；GitHub main + tag `v1.11` + Release 附件校验 | `bash test.sh` 全绿 + Release v1.11 附件 330,673 字节与 SHA 一致 |

---

## 2.11 v1.12 阶段任务卡（已全部关闭）

| 阶段 | 目标 | 主要产出 | 验收 |
|---|---|---|---|
| 44 首页提示与底栏流畅化 | 回首页不弹轻提示；连点底栏不抽动、切换更顺 | `MainActivity.onNavClick` 先 `applyNavSelection` 立即高亮、URL 回首页去掉 Toast；`ActionExecutor.execute` 同 URL 直接返回；`TabHostController` 非当前页 `View.INVISIBLE` + `wrap.setZ(0f/1f)`（去 `bringToFront`）、`pendingTab` 排队 + `runPending()`（去 `completeAnim`）、`cancelAnim`；`AccountCardController.avatarCache/avatarStamp` 头像缓存 | 守卫 6 项（v112Guards）+ 改写 v19Guards 标签/动画断言 + 装机连点底栏/切设置看流畅度与无提示 |
| 45 系统原生转场 + 收尾 | Android 14+ 页面转场与返回手势不闪跳/不抽动 | `NavTransitions` API 34+ 直接 `startActivity`/`finish()` 不调 `overrideActivityTransition`，API<34 保留整页并排滑动；删 `PageBack`/`NavApi34`/`previousOf`/`onActivityResumed`/`onActivityDestroyed`/`finishWithoutTransition`；`NavBack` 仅 `onBack()`；`NavApi33` 统一 API 33+；`NavActivity`/`WidgetConfigActivity`/`MainActivity` 返回回调简化；JVM 488（+v112Guards 6，改写后守卫 275）+ APK 3 = 491；v1.12 公告/文档同步；GitHub main + tag `v1.12` + Release 附件校验 | `bash test.sh` 全绿 + Release v1.12 附件 330,672 字节与 SHA 一致 |

---

## 2.12 v1.13 阶段任务卡（已全部关闭）

| 阶段 | 目标 | 主要产出 | 验收 |
|---|---|---|---|
| 46 未登录禁编辑 | 没登录不能编辑个人资料 | `LoginState`（`PROBE_JS` 探测登录落地页/已登录标记、`onProbeResult`、默认 false）；`MainActivity.onPageFinished` 对 icity 页面 `evaluateJavascript`；`AccountCardController` 未登录按钮「登录后编辑」+ Toast + `host.openHomeTab()`；`ProfileEditActivity.onCreate/saveProfile` 双拦截；`SettingsPage.Host.openHomeTab()` | 守卫 v113Guards 前 6 项 + 模拟器实测未登录拦截与恢复登录 |
| 47 日记图文详情 | 点开日记像朋友圈一样看全文与图片 | `DiaryScraper.icParseLi` 收集 `images`（≤9、去重、排除 data:）；`Diary.images`/`hasMedia`/`mediaSummary`/`enrichFromExisting`；`DiaryStore` 读写 `images`；`ImageLoader`；`activity_diary_detail.xml` 重写；`DiaryDetailActivity` 网格 + 全屏查看 + 旧缓存提示；`DiaryPage` 摘要 | `V113LogicTest` 28 项 + 守卫图片/详情项 + 模拟器注入数据实测（3/4/1 图、旧缓存无图、全屏看图） |
| 48 Material 3 主题 | 新增 M3 主题并注册，默认不变，Expressive 适度 | `WidgetProvider.THEME_M3`；`ThemeManager` 三分支与 `isM3`；`AppTheme.M3`+`AppTheme.M3.Dialog`+`m3_dialog_bg`；attrs 11 角色；`Glass`/`GlassCard`/`M3`；`SettingsPage` 三项单选与 `themeLabel`；`MainActivity` 底栏指示胶囊/`appliedTheme`/`applyThemeColors`；各页与 `WidgetProvider`/`SaveImageActivity` M3 配色；Expressive 仅底栏/卡片/同步完成/更新完成/图片加载/按钮按压 | 守卫 M3 角色/字阶/动效挂载点项 + 模拟器切 M3 截图与切回原生 |
| 49 收尾 | 测试、文档、真机验证、发版 | JVM 532（+V113LogicTest 28、v113Guards 16、守卫 291）+ APK 3 = 535 全绿；模拟器 19 项 + v1.13 人工脚本实测（root 暂存 Cookie/注入 diaries.json，验证后恢复并清理）；v1.13 公告；文档与 memory 同步；GitHub main + tag `v1.13` + Release 附件校验 | `bash test.sh` 全绿 + Release v1.13 附件 343,037 字节与 SHA `9713da02…70369cb` 一致 |

---

## 2.13 v1.14 阶段任务卡（已完成并发布）

| 阶段 | 目标 | 主要产出 | 验收 |
|---|---|---|---|
| 50 网页内 M3 皮肤 | Material 3 主题下首页 WebView 里的 icity.ly 网页界面也换成 M3 风格 | `WebThemeCss`（纯 Java：M3 网页覆盖 CSS + 幂等注入/移除 JS）；`WebTheme.apply`；`MainActivity.onPageFinished`（isCityUrl）、`onSettingsThemeChanged`、`applyTheme` 三处调用；`test.sh` 编译加入 `WebThemeCss.java` | `V114LogicTest` 38 项 + `v114Guards` 14 项 + 模拟器实测（首页/朋友/通知胶囊、发布框与回复框、个人主页日期标签与卡片、切原生还原、再切 M3 恢复） |
| 51 收尾 | 测试、文档、实测记录 | JVM 584（+V114LogicTest 38、v114Guards 14、守卫 305）+ APK 3 = 587 全绿；`v1.14-changes.md`；README/页面设计/手册/测试说明/开发计划与 memory 同步；本地 git 提交 | `bash test.sh` 全绿 + 模拟器实测通过；已推送 main + tag `v1.14`，Actions 发布 Release（附件 343,036 字节，SHA-256 与本地一致） |

---

## 2.14 v1.15 阶段任务卡（已完成并发布）

| 阶段 | 目标 | 主要产出 | 验收 |
|---|---|---|---|
| 52 悬浮胶囊底栏与主题颜色 | 去掉底栏按压黑框与小蓝框、改悬浮胶囊；主题可选颜色；纯图片日记详情去掉［图片］并修字阶 | `ThemeColors`（6 色板/规范化/深色夜间主色）；`styles.xml` 10 个 `AppColor*` overlay；`ThemeManager.signatureOf/colorOf/apply` overlay；`SettingsPage.showThemeDialog/selectColor/refreshThemeDialog`（主题与颜色弹窗、说明文案同步）；`MainActivity.bottomNavSlot/buildBottomNav/navItem/createNavBg`（悬浮胶囊/整项胶囊选中/圆角浅色 ripple/标签单行最小宽）；`TabHostController` 删除黑色遮罩；`Glass.mix`、`AccountCardController`、`WidgetProvider`、`SaveImageActivity`、`WebThemeCss.buildCss` 参数重载跟随颜色；`Diary.isPureMedia` + `DiaryDetailActivity` + `activity_diary_detail.xml`（隐藏［图片］/分隔线、账号名 18sp、时间 12sp） | `V115LogicTest` 31 项 + `v115Guards` + 模拟器实测（胶囊底栏/日记详情/6 色弹窗/文字完整） |
| 53 收尾 | 测试、文档、实测记录 | JVM 629（+V115LogicTest 31、守卫 328）+ APK 3 = 632 全绿；`v1.15-changes.md`；README/页面设计/手册/测试说明/开发计划与 memory 同步；本地 git 提交 | `bash test.sh` 全绿 + 模拟器实测通过；已推送 main（`8bbb4e4`）+ tag `v1.15`，Actions 发布 Release（附件 351,230 字节，SHA-256 `dbefdc88…d84f21036` 与本地一致） |

---

## 3. v1.16+ 候选清单（未排期，需用户拍板）

> 已随 v1.9 落地：C1 下载进度可视化（更新页进度条 + 字节文案）、C2 更新公告全文可滚动（`UpdateActivity` 第二块卡片 Markdown 渲染）、C7 主题切换去掉 `recreate()` 闪烁（设置页原地 `rebuildForTheme` + 重建底栏）。

| 编号 | 候选 | 动机 | 验收标准 | 状态 |
|---|---|---|---|---|
| C3 | 跟随系统深浅色（第三套主题 Material 3 已随 v1.13 落地） | 用户可能想再选 | 新主题只扩展 `attrs.xml` 与 `ThemeManager`，不动布局结构 | 待定 |
| C4 | 小部件增加更多样式或尺寸档 | 仿 KWGT 模板迭代 | 新布局过 RemoteViews 白名单守卫、嵌套 ≤ 10 | 待定 |
| C5 | CI 增加 `test` 步骤（ubuntu runner 上跑 JVM 分支，APK 校验跳过或装 aapt2） | 发版前自动挡错误 | workflow 先跑测试再发 Release；`test.sh` 支持无 aapt2 降级 | 待定 |
| C6 | 换正式 release keystore（弃用 debug 签名） | 目前 debug 密钥入库为可覆盖安装 | 升级前需用户确认「老包可覆盖」路径 | 待定（有破坏覆盖安装风险） |
| C8 | 动作配置支持网页内按钮自动点击（JS_CLICK）的更多入口（如底部原「设置/日记」入口定位不失效） | 站点改版时选择器可能失效 | 只改 `ActionConfig` 配置并记日志，不改执行器 | 待定 |

> 以上仅为候选，**未获用户确认不动手**；用户提出新需求时先落清单、问清再排阶段。

---

## 4. 决策项 / 待确认

| 编号 | 事项 | 当前决定 |
|---|---|---|
| D1 | 仓库名 / 应用名 | 仓库名 `iCity-Android-WebView`（GitHub 不允许中文）；应用显示名 `iCity`（v1.3 恢复） |
| D2 | 版本通道 | 只有正式版 `x.y`，无 alpha/beta/rc |
| D3 | 公告风格 | 三段式、项目符号、不用表格；SHA 只藏注释行 |
| D4 | 测试依赖 | 零依赖自写断言器；不引 JUnit/Gradle |
| D6 | 账号卡片展开内容 | 用户选定 **A + C + E**：微信式个人资料头部 + 小部件预览卡 + 数字概览（v1.3 已实现） |
| D7 | 更新镜像顺序 | v1.9 起多源可选（自动/gh_proxy/ghproxy.net/ghfast.top/GitHub 直连）；「自动」顺序 gh-proxy.com → ghproxy.net → ghfast.top → 直连 |
| D5 | 设置页主题切换方式 | v1.9 起改为原地重建（`SettingsPage.rebuildForTheme` + `MainActivity.onSettingsThemeChanged` 重建底栏/重绘已创建页面并保留滚动），不再 `recreate()` |

## 2.15 v1.16 阶段任务卡（已完成并发布）

| 序号 | 任务 | 主要改动 | 测试/验收 |
|---|---|---|---|
| 54 主题自定义颜色与圆形选中环 | 主题颜色可自定义；选中指示改为圆形同色描边环+留白；修复旧 overlay 残留 | `ThemeColors`（CUSTOM/PREF_CUSTOM_KEY/setCustom/HSV 推导整套色板）；`ThemeManager`（colorOf 注入、signatureOf、customAttr、apply 先重置主题清 overlay）；`Glass.attr` + `tintAccentTree`；`SettingsPage`（ThemeDialogUi、固定 40dp 圆环+22dp 圆点、自定义颜色行、HSV SeekBar 选择器、selectCustomColor）；各页接入 `tintAccentTree` | `V116LogicTest` 26 项 + `v116Guards` + 模拟器实测（圆形选中环/自定义 HSV 选色与整套换色/松绿↔海蓝热切正确） |
| 55 收尾 | 测试、文档、发版 | JVM 655 + APK 3 = 658 全绿；`v1.16-changes.md`；README/页面设计/手册/测试说明/开发计划与 memory 同步；出包即推送 main + tag `v1.16` | `bash test.sh` 全绿 + Actions 成功发布 Release v1.16，附件 355,325 字节、SHA-256 与本地一致 |

## 2.16 v1.17 阶段任务卡（已完成并发布）

| 序号 | 任务 | 主要改动 | 测试/验收 |
|---|---|---|---|
| 56 撤包与底栏去背景 | 撤回 v1.16 包；底部导航栏去掉整条胶囊背景/描边/投影，变为透明悬浮 | `MainActivity.buildBottomNav` 删除 `cap` GradientDrawable / `bar.setBackground(cap)` / 投影，改为 `bar.setBackground(null)` + `bar.setElevation(0f)`，保留选中项胶囊与圆角 ripple；版本 1.17 / 18；`v1.17-changes.md` | `v117Guards` 2 条 + JVM 657 + APK 3 = 660 全绿；模拟器实测首页/设置页底栏背景消失、图标与选中胶囊悬浮 |
| 57 收尾与发布 | 删除 v1.16 Release 与 tag，重建文档并推送 v1.17 | README/页面设计/手册/测试说明/开发计划/memory 同步；推 main + tag `v1.17` | Actions 发布 Release v1.17，附件 355,325 字节、SHA-256 `73751c97…6c61bced1e` 与本地一致 |