# ReedFlow

面向 **Google Play** 打造的高品质纯原生 Android RSS 阅读器（`app.huashan.reedflow`），致敬经典极简阅读流与纸感排版体验。

## 核心设计目标（已于 Stitch 定稿）

1. **纯正无彩色极简灰阶（Pure Monochrome Gray）**：零彩色品牌大按钮、零套娃白卡片框；三阶哑光灰（`#EBEBEB` 订阅层 / `#F6F6F6` 日期分组列表层 / `#FAFAFA` 正文阅读层）与暗色夜间版（`#161618` / `#121214` / Pure OLED），界面唯一色彩仅来自订阅源 16px Favicon 与右侧 56×56 缩略图。
2. **全套 SIL OFL 1.1 开源中文字体内置（免系统默认思源黑体粗闷感）**：
   - **界面与时间线列表**：内置 **更纱黑体（`Sarasa UI SC`）/ 霞鹜新晰黑（`LXGW Neo XiHei`）+ `Inter`**，中英文基线严格对齐；未读标题严控 `500 Medium` 清朗字重（禁用 `700` 糊笔粗体）。
   - **长文阅读器三态切换（`晰黑 · 霞鹜文楷 · 思源宋体`）**：默认提供 **霞鹜文楷屏幕阅读版（`LXGW WenKai Screen`）** 温润人文排版与 **思源宋体（`Source Han Serif SC`）+ `Literata`** 刊物衬线排版，全部基于 SIL Open Font License 1.1，Google Play 商业上架零版权风险。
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

## 本机开发与构建命令

本机（Mac mini M4）工具链环境变量：

```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
export ANDROID_HOME="/opt/homebrew/share/android-commandlinetools"
```

常用命令：

```bash
# 1. 运行单元测试
./gradlew testDebugUnitTest

# 2. 编译 Debug APK
./gradlew assembleDebug

# 3. 编译 Google Play 上架用签名 AAB 与 Release APK（证书保存在本地 .private/android-keystore/）
./scripts/build-release.sh
```

## Google Play 上架路线图

- [x] **M0 · 工程与合规基线**：确定 `app.huashan.reedflow` 包名、Kotlin + Jetpack Compose 工程骨架、Edge-to-Edge、R8 混淆、Upload Keystore 隔离方案与阅读流原型界面。
- [ ] **M1 · 本地 RSS/Atom 引擎**：Room 数据库 + WorkManager 定时拉取 + RSS 2.0 / Atom / JSON Feed 解析 + OPML 导入导出。
- [ ] **M2 · 沉浸阅读器与手势**：列表阻尼滑动归档/标星、正文净化抽取（Readability）、图片缓存灯箱与自定义字体/字号/边距。
- [ ] **M3 · 自托管与云同步**：FreshRSS / Fever API / Feedbin 账号同步（凭据经 Android Keystore 加密）。
- [ ] **M4 · Google Play 提审准备**：隐私政策页面、Data Safety 表单声明、无崩溃 Automated Pre-launch 测试、Play Store 多尺寸截图与内测轨道（Closed Testing）发布。
