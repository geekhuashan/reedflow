# ReedFlow

面向 **Google Play** 打造的高品质纯原生 Android RSS 阅读器（`app.huashan.reedflow`），致敬经典极简阅读流与纸感排版体验。

## 核心设计目标（已于 Stitch 定稿）

1. **纯正无彩色极简灰阶（Pure Monochrome Gray）**：零彩色品牌大按钮、零套娃白卡片框；三阶哑光灰（`#EBEBEB` 订阅层 / `#F6F6F6` 日期分组列表层 / `#FAFAFA` 正文阅读层）与暗色夜间版（`#161618` / `#121214` / Pure OLED），界面唯一色彩仅来自订阅源 16px Favicon 与右侧 56×56 缩略图。
2. **阅读字体**：默认内置 Adobe 思源黑体简体中文版（`Source Han Sans CN`）。备用中英文字体按需下载，亦可导入本机字体，并独立调整正文粗体和斜体。
2. **直觉化单手手势与顶栏四键**：底部三态切换条（`☆` / `[ ● UNREAD ]` / `☰`），列表右滑切换已读、左滑切换星标；正文页顶栏保留完整四键（`○` 未读、`☆` 星标、`BR` 英文仿生阅读词首加粗、`☰` 全文净化抽取）。
3. **Miniflux 原生一等公民 + 多源兼容**：
   - **Miniflux 原生 REST API v1**（`X-Auth-Token` / Basic Auth）：直连 `/v1/entries` 与 `/v1/feeds`，基于 `changed_at` / 正文长度自动刷新服务端 `crawler` 补抓后的全文，彻底消除 GReader 协议未读数漂移与旧摘要死缓存问题。
   - **本地离线 RSS/Atom/JSON Feed + OPML 导入导出**：免登录开箱即用，保障离线秒开与 Google Play 提审体验。
   - **Feedbin & Inoreader 云账号同步**：面向 Google Play 通用订阅用户。
4. **Google Play 合规与轻量交付**：原生 Kotlin + Jetpack Compose 构建，默认适配 Android 15+ Edge-to-Edge 全屏规范、Android Keystore 凭据加密、R8 深度体积压缩与 `.aab`（Android App Bundle）分发。

## 工程结构

```text
reedflow/
├── AGENTS.md                 # 工作区协作、隐私防护与 Google Play 合规约定
├── README.md                 # 项目说明与构建指南
├── gradle/libs.versions.toml # Gradle Version Catalog 依赖版本集中管理
├── scripts/build-release.sh  # 本机离线 Upload Key 生成与签名 AAB/APK 打包脚本
└── app/
    ├── build.gradle.kts      # 应用构建配置（minSdk 26 / targetSdk 35 / R8 / Signing）
    ├── proguard-rules.pro    # Release 混淆规则
    └── src/
        ├── main/java/app/huashan/reedflow/
        │   ├── MainActivity.kt
        │   ├── model/        # 订阅源、文章条目与三态过滤领域模型
        │   └── ui/           # 纸感主题（theme/）与主阅读流界面（home/）
        └── test/java/app/huashan/reedflow/
            └── model/        # 领域逻辑单元测试
```

## 阅读字体和下载来源

在 **Settings & Sync → Reading** 管理字体，也可在文章顶部的 **⋯** 菜单即时切换。思源黑体随安装包提供，霞鹜文楷、思源宋体、朱雀仿宋和英文库点击后下载并缓存，可离线使用。

- 中文使用 [Adobe 思源黑体](https://github.com/adobe-fonts/source-han-sans/tree/2.005R)、[Adobe 思源宋体](https://github.com/adobe-fonts/source-han-serif/tree/2.003R)、[霞鹜文楷屏幕阅读版](https://github.com/lxgw/LxgwWenKai-Screen/releases/tag/v1.530)、[朱雀仿宋](https://github.com/TrionesType/zhuque/releases/tag/v0.212)以及原有资源圆体。MiSans 从[小米官网](https://hyperos.mi.com/font/zh/)下载后导入。
- 英文包括 Roboto、Poppins、Open Sans、Lato、Montserrat、Inter、Source Serif 4、Playfair Display 和 JetBrains Mono，以及原有的 Literata、Lora、IBM Plex Sans、Atkinson Hyperlegible。Android 10 及以上可在同一篇文章里单独选英文款式。
- [字体清单](app/src/main/java/app/huashan/reedflow/ui/theme/ReaderFontManager.kt)记录每个自动下载文件的版本、来源和 SHA-256。新版清单使用作者或 Google Fonts 的固定版本。已有资源圆体仍通过本仓库的私有 `fonts-1` Release 获取，需要 GitHub 只读授权。旧版已缓存的 Noto Serif SC 仍可读取。
- 自定义字体通过 **Import font file…** 导入 `.ttf`、`.otf` 或 `.ttc`，字体集合使用第一张字体。导入文件留在设备上，清理下载缓存不会删除。文章正文设置 **Bold body text** 和 **Italic body text** 可独立开启。

## 本机开发与构建命令

本机（Mac mini M4）工具链环境变量：

```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
export ANDROID_HOME="/opt/homebrew/share/android-commandlinetools"
```

常用命令（双渠道隔离：`github` 直装在线更新版 vs `play` Google Play 纯净商店版）：

```bash
# 1. 运行双渠道单元测试
./gradlew testGithubDebugUnitTest testPlayDebugUnitTest

# 2. 编译双渠道签名发布包（同时产出 arm64-v8a APK + SHA-256 + Google Play 纯净 AAB）
./scripts/build-release.sh

# 3. 推送已审阅的 main 分支后，一键发布 GitHub Release（供手机下载与 App 内在线 OTA 更新）
./scripts/publish-github-release.sh
```

> **在线更新使用方法（私有仓库 `geekhuashan/reedflow`）**：
> 1. 首次在手机浏览器登录 GitHub 打开 Release 页面下载安装 `ReedFlow-v1.0.0-android-arm64-v8a.apk`。
> 2. 打开 App 进入 **Settings & Sync → GitHub Read-Only Token**，粘贴一枚仅对 `geekhuashan/reedflow` 开启 `Contents: Read-only` 的 GitHub Fine-Grained Token（由 Android Keystore 硬件加密保存）。
> 3. 以后每次本机改完代码运行 `./scripts/publish-github-release.sh` 发新版本（如 `v1.0.1`），手机点 **Check Now → Update** 即可自动校验 SHA-256 并原地覆盖升级（保留全部订阅与 Miniflux 登录状态）。
> 4. `play` 渠道（`ReedFlow-vX.Y.Z-google-play.aab`）自动剥离 `REQUEST_INSTALL_PACKAGES` 权限与自更新入口，100% 符合 Google Play 商店审核政策。

## Google Play 上架路线图

- [x] **M0 · 工程与合规基线**：确定 `app.huashan.reedflow` 包名、Kotlin + Jetpack Compose 工程骨架、Edge-to-Edge、R8 混淆与本地 `.private/` Upload Keystore 隔离方案。
- [x] **M1 · 本地离线引擎与开源字体体系**：WAL 本地 SQLite 数据库、WorkManager 定时拉取、RSS 2.0 / Atom / JSON Feed 解析、网页 Feed 智能嗅探、OPML 2.0 导入导出、正文内置思源黑体（`SIL OFL 1.1`）与中英文字体按需下载缓存。
- [x] **M2 · 沉浸阅读器与 120Hz 手势**：无框三阶哑光灰（Light / Matte Dark / Pure OLED）、日期分组时间线、阻尼左右滑动手势（已读/星标）、正文顶栏四键（`○` 未读、`☆` 星标、`BR` 英文仿生阅读加粗、`☰` 全文净化抽取）。
- [x] **M3 · Miniflux 原生一等公民与多云端同步**：Miniflux 原生 REST API v1（`X-Auth-Token` / Basic Auth、`changed_at` 补抓全文刷新、服务端 `fetch-content`、权威未读对账）、Feedbin 与 Inoreader 账号同步（凭据经 Android Keystore AES-256-GCM 硬件加密）。
- [ ] **M4 · Google Play Console 提审发布**：上传 `.private/releases/reedflow-release.aab`（12 MB，安装包约 9.4 MB）、填写 Play Data Safety 零追踪声明、上传 8 屏多尺寸商店截图与 Closed Testing / Production 发布。
