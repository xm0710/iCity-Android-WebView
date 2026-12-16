# iCity安卓网页封装 · 开发计划

| 项 | 内容 |
|---|---|
| 文档版本 | v1.1 |
| 日期 | 2026-12-16 |
| 依据 | `README.md`、`页面结构与交互设计.md`、`项目手册-环境与工作流程.md`、`测试流程说明.md` |
| 工程路径 | `E:/Projects/icity-app` |
| 技术栈 | 纯 Android 框架 Java 8（无 Gradle / 无 AndroidX / 无第三方库）；`build.sh` = aapt2 + javac + d8 + zipalign + apksigner |
| 工具链 | JDK 17 `E:/DevTools/jdk-17`、Android SDK `E:/DevTools/android-sdk`（platform android-35、build-tools 34.0.0） |
| 工作准则 | 每阶段结束必须 `bash build.sh` 通过 + `bash test.sh` 全绿 + 更新本计划与项目手册「当前状态」；不引新依赖 |

---

## 0. 基线核对（2026-12-16，v1.1 发布后）

| 类别 | 现状 |
|---|---|
| 源码 | `java/com/icity/app/` 11 个文件、约 2292 行：`MainActivity`(604) `AccountCardController`(439) `Updater`(288) `SaveImageActivity`(266) `WidgetProvider`(185) `AppSettingsActivity`(161) `LicenseActivity`(49) `UpdateChecker`(112) `UpdateFileProvider`(84) `WidgetConfigActivity`(80) `ThemeManager`(24) |
| 资源 | 7 个布局（`activity_app_settings` / `activity_license` / `activity_widget_config` / `widget_layout` / `widget_layout_light` / `widget_gxt_layout` / `widget_gxt_layout_light`）、`values/attrs.xml`+`styles.xml`+`colors.xml`+`strings.xml`、`raw/apache_license.txt`、`xml/widget_info.xml` |
| 构建 | `build.sh`，产物根目录 `icity.apk`：251,802 字节，SHA-256 `9e2c93c2…b34144`，versionName 1.1 / versionCode 2 |
| 测试 | `test.sh`：JVM 78 项（A 逻辑 23 + B 结构 55）+ APK 核对 3 项 = 81 项全绿 |
| CI / 发布 | `.github/workflows/release-apk.yml`（tag `v*` → Release 附 `icity.apk`）；`xm0710/iCity-Android-WebView` 仓库已发 `v1.1` |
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

v1.2+  ⏳ 候选，未排期（第 3 节，需用户拍板才开工）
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

## 3. v1.2+ 候选清单（未排期，需用户拍板）

| 编号 | 候选 | 动机 | 验收标准 | 状态 |
|---|---|---|---|---|
| C1 | 更新下载进度可视化（通知/进度条） | 目前下载只弹「正在下载」，大包无进度感 | 下载中显示进度；失败可重试；不影响前台网页 | 待定 |
| C2 | 设置页「立即检查更新」后显示发布说明全文可滚动 | 长公告弹窗展示受限 | 弹窗正文可滚动、点链接外跳 | 待定 |
| C3 | 第三套主题 / 跟随系统深浅色 | 用户可能想再选 | 新主题只扩展 `attrs.xml` 与 `ThemeManager`，不动布局结构 | 待定 |
| C4 | 小部件增加更多样式或尺寸档 | 仿 KWGT 模板迭代 | 新布局过 RemoteViews 白名单守卫、嵌套 ≤ 10 | 待定 |
| C5 | CI 增加 `test` 步骤（ubuntu runner 上跑 JVM 分支，APK 校验跳过或装 aapt2） | 发版前自动挡错误 | workflow 先跑测试再发 Release；`test.sh` 支持无 aapt2 降级 | 待定 |
| C6 | 换正式 release keystore（弃用 debug 签名） | 目前 debug 密钥入库为可覆盖安装 | 升级前需用户确认「老包可覆盖」路径 | 待定（有破坏覆盖安装风险） |
| C7 | 设置页主题切换去掉 `recreate()` 闪烁 | 观感更顺 | 两套主题运行时重绘，不闪 | 待定 |

> 以上仅为候选，**未获用户确认不动手**；用户提出新需求时先落清单、问清再排阶段。

---

## 4. 决策项 / 待确认

| 编号 | 事项 | 当前决定 |
|---|---|---|
| D1 | 仓库名 | `iCity-Android-WebView`（GitHub 不允许中文）；应用显示名 `iCity安卓网页封装` |
| D2 | 版本通道 | 只有正式版 `x.y`，无 alpha/beta/rc |
| D3 | 公告风格 | 三段式、项目符号、不用表格；SHA 只藏注释行 |
| D4 | 测试依赖 | 零依赖自写断言器；不引 JUnit/Gradle |
| D5 | 设置页主题切换方式 | 选完 `recreate()` 立即生效（接受闪一下） |
