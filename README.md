# ReedFlow

一款受 Reeder 启发的 Android RSS 阅读器。

*A Reeder-inspired RSS reader for Android, with Readwise Reader built in. Kotlin + Jetpack Compose, GPL-3.0.*

## 为什么做它

我一直很喜欢 Reeder，可在 Android 上找一款体验一样的阅读器，找了十多年也没找到。现在有了 AI，我自己做出了一款满意的，开源出来给大家用。

我平时也离不开 Readwise，所以 ReedFlow 可以直接连 Readwise Reader 账号读里面的文章，在 RSS 里点个星标就能顺手存进 Readwise。

## 功能

**阅读**
- Reeder 式的三层结构：订阅源 → 按日期分组的文章列表 → 正文，左右滑动标已读、加星标，下拉刷新。
- 纸感单色界面，浅色、深色和纯黑 OLED 三种外观。
- 正文排版：标题、列表、引用、表格、代码、斜体、高亮都按原文显示，Readwise 摘要里的 Markdown 也会渲染。
- 全文提取、仿生阅读（Bionic Reading，英文词首加粗）、滚动自动标已读。

**订阅与同步**
- 本机 RSS / Atom / JSON Feed，免登录；支持 OPML 导入导出。
- Miniflux（自建，原生 API）、Feedbin、Inoreader 账号同步。
- Readwise Reader：账号直连，阅读 Inbox / Later / Archive 和资料库；读完自动归档。

**稍后读**
- 星标时自动发送到 Readwise Reader，也可以同时发到 Instapaper、Raindrop.io、Wallabag，或者你自己定义的 HTTP 请求。
- 没网时星标也不会丢：先排队，联网后自动补发；补发前取消星标就不再发送。
- Pocket 已在 2025 年关停，不再支持。

**字体**
- 默认思源黑体，内置在安装包里；其他中英文字体按需下载，也能导入自己的字体文件。
- 中文和英文可以分开选（Android 10 及以上），正文可单独开粗体和斜体。

**隐私**
- 所有账号凭据用 Android Keystore 加密保存在本机。
- 没有统计、广告或追踪。
- 应用意外退出时，原因只记在本机（设置 → About ReedFlow → Crash reports），不会上传；报告问题时可以自己复制出来附上。

## 下载

从 [Releases](https://github.com/geekhuashan/reedflow/releases) 下载最新的 `ReedFlow-vX.Y-android-arm64-v8a.apk`，系统要求 Android 8.0 及以上（arm64）。之后在 App 的 **Settings → About ReedFlow → Check Now** 里就能在线升级，每次都会校验 SHA-256，并且签名必须与当前安装的一致。

## 阅读字体

在 **Settings & Sync → Reading** 管理字体，也可在文章顶部的 **⋯** 菜单即时切换。思源黑体随安装包提供，霞鹜文楷、思源宋体、朱雀仿宋和英文库点击后下载并缓存，可离线使用。

- 中文使用 [Adobe 思源黑体](https://github.com/adobe-fonts/source-han-sans/tree/2.005R)、[Adobe 思源宋体](https://github.com/adobe-fonts/source-han-serif/tree/2.003R)、[霞鹜文楷屏幕阅读版](https://github.com/lxgw/LxgwWenKai-Screen/releases/tag/v1.530)、[朱雀仿宋](https://github.com/TrionesType/zhuque/releases/tag/v0.212)以及原有资源圆体。MiSans 从[小米官网](https://hyperos.mi.com/font/zh/)下载后导入。
- 英文包括 Roboto、Poppins、Open Sans、Lato、Montserrat、Inter、Source Serif 4、Playfair Display 和 JetBrains Mono，以及原有的 Literata、Lora、IBM Plex Sans、Atkinson Hyperlegible。Android 10 及以上可在同一篇文章里单独选英文款式。
- [字体清单](app/src/main/java/app/huashan/reedflow/ui/theme/ReaderFontManager.kt)记录每个自动下载文件的版本、来源和 SHA-256。新版清单使用作者或 Google Fonts 的固定版本。资源圆体放在本仓库的 `fonts-1` Release 里（原样文件 + OFL 许可证），直接下载即可。旧版已缓存的 Noto Serif SC 仍可读取。
- 自定义字体通过 **Import font file…** 导入 `.ttf`、`.otf` 或 `.ttc`，字体集合使用第一张字体。导入文件留在设备上，清理下载缓存不会删除。文章正文设置 **Bold body text** 和 **Italic body text** 可独立开启。

## 从源码构建

需要 JDK 21 和 Android SDK（compileSdk 36）。

```bash
./gradlew testGithubDebugUnitTest testPlayDebugUnitTest   # 单元测试
./gradlew assembleGithubDebug                              # 调试版 APK
```

有两个渠道：`github` 带应用内更新，`play` 去掉了自更新和安装权限，用于 Google Play。

签名发布包用 `./scripts/build-release.sh` 构建。首次运行会在 `.private/android-keystore/` 生成你自己的签名密钥，这个目录已被 `.gitignore` 排除，不要提交。自己构建的版本签名和官方 Release 不同，两者不能互相覆盖安装。

## 参与

欢迎提 Issue 和 Pull Request。提交前请跑一遍单元测试，代码和测试里不要放真实的账号或令牌（测试请用 `NOT_A_REAL_TOKEN` 这类占位符）。

## 许可

- 代码：[GNU GPL v3.0](LICENSE)。
- 字体：各自的许可证，见上面的字体来源；内置的思源黑体使用 SIL Open Font License 1.1。

ReedFlow 是独立项目，与 Reeder 及其开发者没有任何关联。Reeder 是其所有者的商标。
