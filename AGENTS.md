# ReedFlow · AGENTS 协作约定

本仓库是受 Reeder 启发的原生 Android RSS 阅读器（包名 `app.huashan.reedflow`），以 GPL-3.0 开源。人和 AI 编码助手在这里工作都遵循本文件；维护者本机上还会继承上级工作区的 `AGENTS.md`。只维护本 `AGENTS.md`，不新建 `CLAUDE.md` 或软链接。

## 1. 产品定位与商标

- 品牌名 **ReedFlow**，`applicationId = "app.huashan.reedflow"`（上架 Google Play 后不可更改）。
- ReedFlow 与 Reeder 及其开发者无关。应用名、图标、截图、商店描述和 README 里不能把它称为 Reeder 或“Android 版 Reeder”，也不能使用 Reeder 的图标和素材；可以写“受 Reeder 启发”。
- 独立产品，不属于 `huashan.app` 站群，不需要同步到网页端。

## 2. 技术栈与工程约定

- Kotlin + Jetpack Compose（Material 3 + 自定义单色纸感主题），启用 `enableEdgeToEdge()`。
- `minSdk = 26`，`targetSdk = 35`，`compileSdk = 36`。
- 两个渠道：`github`（应用内更新）和 `play`（去掉自更新与安装权限）。
- 常用命令：`./gradlew testGithubDebugUnitTest testPlayDebugUnitTest`、`./gradlew assembleGithubDebug`；签名发布包用 `scripts/build-release.sh`。
- Android 资源目录不用 `res/raw/`（维护者的隐私检查会把 `raw` 路径段当作私密附件拦下），静态文件放 `assets/` 或 `res/xml/`、`res/values/`。
- 可下载字体在 `ui/theme/ReaderFontManager.kt` 里登记固定版本的地址和 SHA-256；只收录允许再分发的字体（OFL、Apache 等），商业或仅限个人使用的字体只能由用户自己导入，不能放进仓库或 Release。

## 3. 凭据与隐私

- 签名密钥（`.p12` / `.jks`）和 `keystore.properties` 只放在本地 `.private/android-keystore/`，已被 `.gitignore` 排除，不得进入提交或构建资源。
- 账号令牌、密码一律用 Android Keystore 加密保存（`data/CredentialVault.kt`）。代码、测试、日志和提交信息里不出现真实凭据；测试用 `NOT_A_REAL_TOKEN`、`UNIT_TEST_PLACEHOLDER`、`PASSWORD_SENTINEL` 这类占位符。
- 维护者推送 `main` 前在本机跑隐私检查（`audit`、`review-history`、`approve-push`），推送后读回远端核对；只推送到 `https://github.com/geekhuashan/reedflow.git`。

## 4. 发布

- `scripts/publish-github-release.sh` 构建、校验并把 APK 和 `.sha256` 发布为 GitHub 最新 Release；发布前 `HEAD` 必须等于 `origin/main`，`versionCode` 每次递增。
- 应用内更新取版本号最高、带 APK 的 Release，下载后校验 SHA-256，签名不一致时系统会拒绝覆盖安装。
- 版本号从 0.2 起按 `0.2-beta.N` 递增（应用内更新按数字比较，`0.2` 高于全部 `0.1-beta.*`；不要发布 2.0 这类更高的号，否则之后的 0.x 版本收不到更新）。
- 新版本的 Release 说明写在 `docs/release-notes/<tag>.md`（如 `v0.2-beta.1.md`），发布脚本会读取并附上 SHA-256；没有这个文件时用脚本里的通用说明。
