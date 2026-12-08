# ReedFlow

面向 **Google Play** 打造的高品质纯原生 Android RSS 阅读器（`app.huashan.reedflow`），致敬经典极简阅读流与纸感排版体验。

## 核心设计目标

1. **温润纸感与高刷排版**：暖调羊皮纸日间模式与深邃墨黑夜间模式，针对中英文混排、字重对比与行高做精细调校。
2. **直觉化阅读流（Starred / Unread / All）**：顶部/底部三态瞬时切换（星标、未读、全部），配合高帧率左右滑动手势完成「已读/未读」与「星标收藏」。
3. **离线优先（Local-First）**：基于本地数据库缓存订阅源、正文与阅读状态，弱网与飞行模式下秒开秒读；后续可扩展 OPML 导入导出及 FreshRSS / Fever / Feedbin 同步协议。
4. **Google Play 合规与轻量交付**：原生 Kotlin + Jetpack Compose 构建，默认适配 Android 15+ Edge-to-Edge 全屏规范、R8 深度体积压缩与 `.aab`（Android App Bundle）分发。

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
