# ReedFlow

**一款受 Reeder 启发的 Android RSS 阅读器：安静、好读，内置 Readwise Reader。**

[![最新版本](https://img.shields.io/github/v/release/geekhuashan/reedflow?label=release)](https://github.com/geekhuashan/reedflow/releases/latest)
[![GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B%20·%20arm64-3DDC84?logo=android&logoColor=white)

*A calm, Reeder-inspired RSS reader for Android with Readwise Reader built in. Kotlin + Jetpack Compose, GPL-3.0. [English summary ↓](#english)*

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/01-timeline.png" width="160" alt="按日期分组的文章列表"><br><sub>按日期分组的列表</sub></td>
    <td align="center"><img src="docs/screenshots/02-reader.png" width="160" alt="中文正文阅读"><br><sub>纸感正文</sub></td>
    <td align="center"><img src="docs/screenshots/03-reader-dark.png" width="160" alt="深色主题下的英文衬线正文"><br><sub>深色 · 英文衬线</sub></td>
    <td align="center"><img src="docs/screenshots/04-reading-style.png" width="160" alt="读文章时随手调字体和主题"><br><sub>随手调样式</sub></td>
    <td align="center"><img src="docs/screenshots/05-services.png" width="160" alt="支持的同步服务"><br><sub>多种同步方式</sub></td>
  </tr>
</table>

<sub>截图里的文章是公有领域作品（王羲之《兰亭集序》、陶渊明《桃花源记》、梭罗《瓦尔登湖》）和本项目自己的开发日志。</sub>

## 为什么做它

我一直很喜欢 Reeder，可在 Android 上找一款体验一样的阅读器，找了十多年也没找到。现在有了 AI，我自己做出了一款满意的，开源出来给大家用。

我平时也离不开 Readwise，所以 ReedFlow 可以直接连 Readwise Reader 账号读里面的文章，在 RSS 里点个星标就能顺手存进 Readwise。

## 0.2 beta 有什么新东西

从 0.1 beta 进到 0.2 beta，这一版把稳定性和阅读手感都过了一遍。

- **更稳**：修掉了两个会让应用闪退的问题。一个是文章里图片地址格式不对，另一个是正文超过 2 MB。
- **长文章不卡**：正文在后台解析，边读边排版。一篇 120 万字的文章，以前打开要卡 8 秒多，现在和打开普通文章一样快。
- **崩溃记录**：应用万一退出，原因会记在本机，可以一键复制，方便报告问题。记录不会上传。
- **列表更好扫**：列表里每篇文章都显示日期；标题默认加粗，列表标题和正文标题可以分别设置。
- **底栏不再误触**：读的时候底栏自动隐藏，读到文末会自动出现。底栏隐藏时，轻点屏幕底部只会把底栏叫出来，不会误按到按钮。

## 功能

### 阅读

- 和 Reeder 一样的三层结构：订阅源 → 按日期分组的文章列表 → 正文。左右滑动可以标已读、加星标，下拉刷新。
- 纸感单色界面，有浅色、深色和纯黑 OLED 三种外观。
- 原文的标题、列表、引用、表格、代码、斜体和高亮都会照样显示，Readwise 摘要里的 Markdown 也会渲染。
- 支持全文提取、仿生阅读（Bionic Reading，英文词首加粗）、滚动时自动标已读。
- 在正文里点 **⋯**，就能直接换主题、字体、字号和行距，不用退出文章。

### 订阅与同步

| 来源 | 说明 |
| --- | --- |
| 本机 RSS / Atom / JSON Feed | 不用登录；支持 OPML 导入和导出 |
| [Miniflux](https://miniflux.app) | 自建服务，使用原生 REST API |
| [Feedbin](https://feedbin.com) | 同步订阅、未读和星标 |
| [Inoreader](https://www.inoreader.com) | 用 OAuth 令牌连接 |
| [Readwise Reader](https://readwise.io/read) | 阅读 Inbox、Later、Archive 和资料库，读完自动归档 |

### 稍后读

- 点星标时，文章会自动发到 Readwise Reader；也可以同时发到 Instapaper、Raindrop.io、Wallabag，或者你自己定义的 HTTP 请求。
- 没网时星标也不会丢：先排队，联网后自动补发。在补发之前取消星标，就不会再发出去。
- Pocket 已在 2025 年关停，不再支持。

### 字体

- 默认是思源黑体，已经内置在安装包里。其他中英文字体按需下载，也可以导入自己的字体文件。
- 中文和英文可以选不同的字体（需要 Android 10 及以上）。正文可以单独加粗或改成斜体。

<details>
<summary>字体清单与来源</summary>

在 **Settings & Sync → Reading** 管理字体，也可以在文章顶部的 **⋯** 菜单里随时切换。思源黑体随安装包提供。霞鹜文楷、思源宋体、朱雀仿宋和英文字体点一下就会下载，之后离线也能用。

- 中文字体：[Adobe 思源黑体](https://github.com/adobe-fonts/source-han-sans/tree/2.005R)、[Adobe 思源宋体](https://github.com/adobe-fonts/source-han-serif/tree/2.003R)、[霞鹜文楷屏幕阅读版](https://github.com/lxgw/LxgwWenKai-Screen/releases/tag/v1.530)、[朱雀仿宋](https://github.com/TrionesType/zhuque/releases/tag/v0.212)，还有资源圆体。MiSans 需要先从[小米官网](https://hyperos.mi.com/font/zh/)下载，再导入。
- 英文字体：Roboto、Poppins、Open Sans、Lato、Montserrat、Inter、Source Serif 4、Playfair Display、JetBrains Mono、Literata、Lora、IBM Plex Sans、Atkinson Hyperlegible。
- 每个自动下载的字体文件，版本、来源和 SHA-256 都记在[字体清单](app/src/main/java/app/huashan/reedflow/ui/theme/ReaderFontManager.kt)里，全部使用作者或 Google Fonts 发布的固定版本。资源圆体放在本仓库的 `fonts-1` Release 里，是原样文件，附 OFL 许可证。
- 用 **Import font file…** 可以导入自己的 `.ttf`、`.otf` 或 `.ttc` 文件；如果是字体集合，只用其中第一款。导入的字体只留在这台设备上，清理下载缓存也不会删掉。

</details>

### 隐私

- 所有账号凭据都用 Android Keystore 加密，只保存在本机。
- 没有统计、广告或追踪。
- 崩溃记录只保存在本机，不会自动上传，由你决定要不要复制出来发给别人。

## 安装

### Google Play（封闭式测试）

1. 先加入测试群组：[ReedFlow Testers](https://groups.google.com/g/reedflow-testers)（自助加入，仅用于获取测试资格）。
2. 在网页端确认参与测试：[成为测试人员](https://play.google.com/apps/testing/app.huashan.reedflow)。
3. 前往 [Google Play](https://play.google.com/store/apps/details?id=app.huashan.reedflow) 安装。

> Google Play 版本由 Play 应用签名重新签名，与 GitHub 渠道的 APK 无法直接覆盖安装。如需切换，请先在应用内导出 OPML 备份。

### GitHub Release（APK）

1. 打开 [Releases](https://github.com/geekhuashan/reedflow/releases/latest)，下载 `ReedFlow-v…-android-arm64-v8a.apk`。
2. 在手机上打开这个文件。系统可能会提示你允许浏览器或文件管理器安装应用，按提示允许即可。
3. 以后升级不用再手动下载：到 **Settings → About ReedFlow → Check Now** 就能在线更新。每次更新都会校验 SHA-256，而且新版本的签名必须和手机上已安装的一致。

需要 Android 8.0 及以上的 64 位（arm64）手机。从 0.1 beta 升级到 0.2 beta 是直接覆盖安装，订阅、已读状态和设置都会保留。

## 常见问题

**应用闪退了怎么办？**
打开 **Settings → About ReedFlow → Crash reports**，点 **Copy**，把内容贴到新的 [Issue](https://github.com/geekhuashan/reedflow/issues) 里。记录里主要是出错的代码位置、应用版本和系统版本；出错信息偶尔会带出文章或服务器的网址，贴出来之前可以先看一眼。

**数据存在哪里？**
订阅和文章存在手机本地的 SQLite 数据库里。如果连接了 Miniflux、Feedbin、Inoreader 或 Readwise，状态会同步回对应的服务。要换手机，可以先导出 OPML。

**和 Reeder 是什么关系？**
没有关系。ReedFlow 是独立项目，只是受 Reeder 的启发。

## 从源码构建

需要 JDK 21 和 Android SDK（compileSdk 36）。

```bash
./gradlew testGithubDebugUnitTest testPlayDebugUnitTest   # 单元测试
./gradlew assembleGithubDebug                              # 调试版 APK
```

<details>
<summary>渠道与签名</summary>

有两个渠道：`github` 渠道带应用内更新；`play` 渠道去掉了自更新和安装权限，用于 Google Play。

签名发布包用 `./scripts/build-release.sh` 构建。第一次运行时，它会在 `.private/android-keystore/` 里生成你自己的签名密钥。这个目录已经被 `.gitignore` 排除，不要提交。自己构建的版本签名和官方 Release 不同，两者不能互相覆盖安装。

</details>

## 参与

欢迎提 Issue 和 Pull Request。提交前请先跑一遍单元测试。代码和测试里不要放真实的账号或令牌，测试请用 `NOT_A_REAL_TOKEN` 这类占位符。

## 许可

- 代码：[GNU GPL v3.0](LICENSE)。
- 字体：各自适用自己的许可证，见上面的字体来源；内置的思源黑体使用 SIL Open Font License 1.1。



---

## English

ReedFlow is a calm, paper-like RSS reader for Android, inspired by Reeder.

- **Sources:** local RSS/Atom/JSON Feed with OPML import and export, Miniflux, Feedbin, Inoreader, and Readwise Reader (Inbox, Later, Archive, and Library).
- **Read later:** starring an article sends it to Readwise Reader, and optionally to Instapaper, Raindrop.io, Wallabag, or a custom HTTP request. When you're offline, stars wait in a queue and are sent once you're back online.
- **Reading:** light, dark, and pure-black themes. You can pick separate CJK and Latin fonts, import your own fonts, and use full-text extraction and Bionic Reading.
- **0.2 beta:** two crash fixes, very long articles open without freezing, and crash reports that stay on your device.
- **Install:**
  - **Google Play (Closed Testing):** join the [ReedFlow Testers Google Group](https://groups.google.com/g/reedflow-testers), opt in on the [testing page](https://play.google.com/apps/testing/app.huashan.reedflow), then install from [Google Play](https://play.google.com/store/apps/details?id=app.huashan.reedflow).
  - **GitHub Release (APK):** download the arm64 APK from [Releases](https://github.com/geekhuashan/reedflow/releases/latest). Android 8.0 or later is required. Later updates install from inside the app under *Settings → About ReedFlow → Check Now*.
- **Privacy:** no analytics or ads. Credentials are encrypted with Android Keystore.

Licensed under GPL-3.0. ReedFlow is not affiliated with Reeder or its developer.
