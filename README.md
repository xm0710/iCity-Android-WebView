# iCity安卓网页封装

把 https://icity.ly 网页封装成的 Android 应用（WebView 壳）。

- 发布仓库：https://github.com/xm0710/iCity-Android-WebView
- 当前版本：**1.1**（versionCode 2）

## 文档

| 文档 | 内容 |
|---|---|
| `页面结构与交互设计.md` | 页面清单、逐页布局与交互、主题配色规范、小部件结构 |
| `项目手册-环境与工作流程.md` | 环境/构建/测试命令、签名、版本规则、出包流程、公告规范、铁律、Git 规范、坑速查 |
| `测试流程说明.md` | 测试架构（A 逻辑 23 + B 结构 55 + APK 核对 3）、怎么跑、守卫为什么存在、写测试规范 |
| `iCity开发计划.md` | v1.1 已完成阶段回顾 + v1.2+ 候选清单（待拍板） |

## 文件

- `icity.apk` —— 已签名、可直接安装的 Android 安装包（含账号卡片 Container Transform、底部导航栏、APP 设置页、开源许可页、桌面小部件、存图功能与软件更新）
- `build.sh` —— 一键重新构建脚本（支持 `ANDROID_SDK` / `JAVA_HOME` / `VERSION_NAME` / `VERSION_CODE` 环境变量）
- `java/` `res/` `AndroidManifest.xml` —— 源码与资源
- `.github/workflows/release-apk.yml` —— 打 `v*` tag 时自动发 Release 并附上 `icity.apk`
- `v1.1-changes.md` —— 1.1 版更新公告（会作为 Release 正文）
- `test.sh` + `tests/` —— 零依赖测试（JVM 逻辑/结构断言 + APK 成品核对）
- `页面结构与交互设计.md` / `项目手册-环境与工作流程.md` / `测试流程说明.md` / `iCity开发计划.md` —— 项目流程文档

## APK 信息

| 项目 | 值 |
|------|-----|
| 包名 | com.icity.app |
| 版本 | 1.1 (versionCode 2) |
| 应用名 | iCity安卓网页封装 |
| 最低系统 | Android 5.0 (API 21) |
| 目标系统 | Android 14 (API 34) |
| 签名 | v1 + v2 已签名（调试密钥，与 1.0 同一密钥可覆盖安装） |

## 功能

- 启动直接加载 https://icity.ly，WebView 展示（始终按网页原色显示，深色模式下不会被反转/暗化）
- **应用底部导航栏**（在 App 界面里，不在小部件里）：
  - 「**首页**」→ 回到 icity.ly 主页（当前页用强调色）
  - 「**设置**」→ 打开 **APP 设置页**（切换主题、编辑小部件内容、检查更新、清缓存）
- **账号信息卡片（Container Transform / 容器变换）**：
  - **固定在设置页顶部的银行卡样式摘要卡片**（头像 / 昵称 / @账号）
  - 点击后**同一个卡片容器从原位平滑位移放大铺满屏幕**：圆角渐变、遮罩淡入、摘要快速淡出、详情错峰淡入，文字不拉伸；关闭时沿原路径缩回（约 300ms，ease-out）
  - 展开后显示**个人信息名称（昵称）+ 旁边的「个人信息编辑」按钮**，点按钮才跳转 icity.ly 资料编辑页；下方是详细信息（账号 / 地点天气 / 最近日记 / 数据来源）
  - 点卡片外空白 / 关闭按钮 ✕ / 系统返回键均可收起
- **APP 设置页**（不再使用粉色主题；**跟随当前主题**重绘：原生浏览器风 = 白底蓝强调；谷歌·推特风 = 深色 Material 风；底部导航与首页同款）：
  - **主题**：点击弹出选择框，原生浏览器风 / 谷歌·推特风二选一；切换后**设置页、首页原生 UI（导航条/悬浮钮）与桌面小部件一起更新**
  - 应用名称 / 语言（展示项）
  - 编辑小部件内容（昵称 / 日记 / 天气）
  - **软件更新**：显示当前版本，点击检查 GitHub 仓库 `xm0710/iCity-Android-WebView` 的新 Release
  - 清除网页缓存（不删登录态）
  - **开源许可**：AndroidLiquidGlass / Backdrop 的 Apache License 2.0 全文
- 右下角悬浮「◈ 存到小部件」按钮：把当前日记抓取到桌面小部件
- 支持 JavaScript、Cookie 登录态、DOM Storage、图片/文件上传（可选中/拍照）
- 支持网页内视频播放与全屏、地理定位、外部链接跳转
- 返回键优先在网页内回退，无历史时才退出应用
- 使用 iCity 官方 512×512 图标

## v1.1 更新

- 版本号 1.0 → 1.1（versionCode 2）
- 设置页去掉粉色，改为跟随主题的配色，与首页风格统一
- 修复「主题」点击无弹窗 / 切换不生效
- 修复深色模式下首页网页颜色被反转（禁用 WebView 算法暗化 / 强制深色）
- 设置顶部卡片展开后显示个人信息名称 + 「个人信息编辑」按钮
- 新增软件更新（GitHub Releases 检查 → 更新公告 → 下载 → SHA-256 校验 → 安装）

## 软件更新

- 检查地址：`https://api.github.com/repos/xm0710/iCity-Android-WebView/releases?per_page=20`
- 入口：设置 → 软件更新（手动检查）；启动时也会静默检查（6 小时内最多一次，仅发现新版本才弹窗）
- 有新版本时：弹窗展示更新公告 → 点「立即更新」下载 `icity.apk` → 校验 SHA-256 → 调系统安装器
- 首次安装需允许「安装未知来源应用」
- 发版流程：改版本号 → `bash build.sh` 得到 `icity.apk` → 提交 → 打 tag `v1.1` 推送 → GitHub Actions 自动创建 Release 并上传 `icity.apk`（正文取 `v1.1-changes.md`，末尾附隐藏的 SHA-256 校验行）

## 桌面小部件（仿 KWGT 样式）

在桌面长按空白处 → 小部件 → 找到「iCity 日记」拖到桌面，添加时会弹出设置页。

### 方式一：导入已登录账号的某篇日记（推荐）

1. 打开 app，在 icity.ly 里正常登录（登录态会保留，不会因重启丢失）
2. 浏览到你想展示的那篇日记页面
3. 点屏幕右下角蓝色悬浮按钮「**◈ 存到小部件**」
4. app 会自动抓取当前页面的正文、昵称、账号、头像，存入小部件并刷新

> 抓取采用通用规则（取页面 `article/.content/.diary` 等容器中文本最长的内容）。
> 若 icity 某类页面结构特殊导致抓不准，可用下面的手动方式兜底。

### 方式二：手动编辑

- 桌面长按小部件 → 重新配置，手动填写昵称 / 账号 / 日记正文 / 地点天气
- 或在 APP「设置」→「编辑小部件内容」里填写
- 留空则保留原值
- 主题风格请到 APP「设置」页切换（小部件跟随应用主题）

### 小部件特性

- **两套主题 × 深浅色 = 4 种外观**：主题在 **APP「设置」页**里切换，桌面小部件跟随应用主题
  - **原生浏览器风**：严格照你发的两个 KWGT 模板，跟随系统深浅色自动切换
  - **谷歌·推特风**：Material You 大圆角 + 推特深蓝配色，Google 蓝标题、头像蓝色描边，同样自带深浅色
  - 两套主题的**交互和 UI 结构完全一致**（头像/昵称/正文/天气/时间/底栏），只换视觉风格
- **原生浏览器风的白天 / 夜晚**：跟随系统深浅色自动切换；运行时强制设色，避免 MIUI/HyperOS 深色模式把字反成黑色
- **额头已收窄**：标题栏压缩成顶部一条紧凑标题栏
- 大圆角卡片：返回箭头、圆形头像、昵称（加粗）+ @账号、加粗正文、日出天气图标、时钟、底部「喜欢 / 存为图片 / ···」栏
- 小组件本身**不含首页/设置导航栏**（那排已移到 App 界面底部）；小部件底部只有「喜欢 / 存为图片 / ···」一排
- **正文中的图片**：抓取时识别为图片位置，在小部件里以灰色字体显示为「［图片信息］」
- 图标为自绘线性图标（日出天气/时钟/喜欢/存图/返回），深浅两套配色各自适配
- **所有按钮均可交互**：
  - 卡片任意区域 / 返回箭头 / 头像 / 昵称 / 正文 / 天气 / 时间 → 打开 app
  - 「喜欢」→ 打开 app 并提示在网页内点赞
  - 「存为图片」→ **真正把小部件卡片渲染成一张 1000px 宽的高清 PNG，保存到相册 `Pictures/iCity/` 目录，并弹出「已保存到相册」提示**
  - 「···」→ 打开小部件设置页，重新编辑内容
- 时间（TextClock）自动走时；账号头像抓取后缓存在本地，离线也能显示
- 数据通过 SharedPreferences 在本地共享，不上传

> 说明：你提供的 `.kwgt` 是 Kustom Widget 引擎专用格式，无法直接打进普通 APK；
> 因此这里用原生 Android AppWidget 实现了同样的外观与可编辑能力，不依赖第三方 Kustom 应用。

### 历史修复（针对小米澎湃 OS）

- 修复「载入窗口小部件出现问题」：原布局用了 RemoteViews 不支持的 `<View>` 控件作分隔线，现已全部改为 `<TextView>`
- 简化 `widget_info`，去掉 Android 12 新增的 targetCell 属性
- 修复了启动时清除登录 Cookie 的问题，登录态现在可以正常保持

## 安装

把 `icity.apk` 传到安卓手机，在文件管理器中点击安装。
首次安装需允许「安装未知来源应用」。签名为调试密钥，属于个人封装用途。

## 重新构建

环境需 Java (JDK 17) + Android SDK（build-tools 34.0.0、platform android-35 或 android-34），然后：

```bash
# Git Bash；按本机路径传环境变量
JAVA_HOME="E:/DevTools/jdk-17" ANDROID_SDK="E:/DevTools/android-sdk" \
ANDROID_PLATFORM="E:/DevTools/android-sdk/platforms/android-35" \
BUILD_TOOLS="E:/DevTools/android-sdk/build-tools/34.0.0" \
bash build.sh
# 也可覆盖版本号：
VERSION_NAME=1.1 VERSION_CODE=2 bash build.sh
```

## 测试

```bash
JAVA_HOME="E:/DevTools/jdk-17" ANDROID_SDK="E:/DevTools/android-sdk" \
BUILD_TOOLS="E:/DevTools/android-sdk/build-tools/34.0.0" \
bash test.sh
```

- 零依赖自写断言器（`tests/`），纯 JVM 跑 `UpdateChecker` 逻辑 + 源码/资源结构守卫，共 78 项；
- 再用 aapt2 / apksigner 核对 `icity.apk` 的应用名、版本号、签名指纹 3 项；
- 详见 `测试流程说明.md`。
