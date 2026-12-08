# ReedFlow · AGENTS 协作约定

本项目是面向 **Google Play 上架** 的 Reeder 风格纯原生 Android RSS 阅读器（包名 `app.huashan.reedflow`），继承工作区总规则 [AI for development / AGENTS.md](../../AGENTS.md)。仅维护本 `AGENTS.md`，不新建 `CLAUDE.md` 或软链接。

## 1. 产品定位与商标合规边界

- **应用名称与包名**：正式品牌名 **ReedFlow**，`applicationId = "app.huashan.reedflow"`（上架 Google Play 后永久不可更改）。
- **Google Play 商标与元数据合规**：应用标题、副标题、图标、截图与商店描述中严禁冒用 `Reeder` 商标或照搬第三方受版权保护的图标素材；设计上追求温润纸感排版、单手高刷手势与极简阅读流。
- **独立产品边界**：本项目为面向 Google Play 分发的独立原生 Android 应用，不属于 `huashan.app` 家庭多端站群，无需同步到生活台或学习站网页。

## 2. 技术栈与工程约定

- **语言与 UI**：Kotlin + Jetpack Compose（Material 3 + 自定义纸感排版主题），全面启用 `enableEdgeToEdge()` 适配 Android 15/16+ 系统栏规范。
- **SDK 基线**：`minSdk = 26`（Android 8.0+），`targetSdk = 35` / `compileSdk = 36`（满足 Google Play 目标 API 级别要求）。
- **构建产物**：
  - 日常调试与真机安装：`./gradlew assembleDebug`
  - 单元测试：`./gradlew testDebugUnitTest`
  - Google Play 上架包：`./gradlew bundleRelease`（产出 `.aab` Android App Bundle，开启 R8 代码混淆与资源压缩）
- **目录禁忌**：Android 资源目录避免使用 `res/raw/`（工作区 `privacy_guard.py` 将 `raw` 路径段识别为原始私密附件目录并阻断提交），内置配置或静态文本请放入 `assets/` 或 `res/xml/`、`res/values/`。

## 3. 签名证书与隐私防护

- **Upload Keystore 严格隔离**：Google Play Upload Key（`.p12` / `.jks`）与 `keystore.properties` 仅存放在本仓库本地 `.private/android-keystore/`（已由 `.gitignore` 与 `.git/info/exclude` 双重排除），并按人生资料灾备规范做离线加密备份，**严禁进入任何 Git 提交或构建包资源**。
- **无硬编码凭据**：后续接入 FreshRSS / Fever / Feedbin / Inoreader 等同步协议或云端服务时，所有账户令牌必须存入 Android Keystore 加密存储，测试代码统一使用 `NOT_A_REAL_TOKEN`、`UNIT_TEST_PLACEHOLDER`、`PASSWORD_SENTINEL` 等合规占位符。
- **Git 发布流程**：本仓库启用工作区 `privacy_guard.py`（`review-required`），仅允许向已核实的本人私有仓库 `https://github.com/geekhuashan/reedflow.git` 的 `main` 分支推送；每次推送前必须通过 `audit`、`review-history` 与 `approve-push` 审阅并读回远端树校验。

## 4. 项目资料索引

项目资料索引沿用 [工作区资料索引工作流](../../../AI%20for%20Project/00-管理/资料索引工作流.md)。完成本项目资料的实质增删改或搬迁后，按原项目 ID 增量同步，检索一处受影响内容并检查覆盖与缺口；保留来源、版本及本人贡献的证据边界。
