# 工程化现状（Messages）

更新于 2027-01-01。记录本仓 CI、测试、覆盖率与静态检查的现状，作为后续趋势对比的基线。

构建环境：Gradle `9.8.2`、AGP `9.4.1`、Kotlin `2.4.21`、JVM `17`。

## CI（CNB）

`.cnb.yml` 在 `main.push` 下包含 `build-and-test` 与 `sync-to-github`，在 `main.pull_request` 下包含 `pull-request-check`：

- `main.push`：`build-and-test` 运行单测、构建 debug APK、ktlint 检查、Kover XML 报告与覆盖率门槛验证；全部通过后由 `sync-to-github` 同步到 GitHub 同名仓库。
- `main.pull_request`：PR 创建、重新打开或源分支推送时触发 `pull-request-check`，运行同样的单测、构建、ktlint 与覆盖率检查；不引用密钥仓库、不同步 GitHub。
- 构建环境：`ci/android.Dockerfile`（`eclipse-temurin:17-jdk-jammy` + Android cmdline-tools + `platforms;android-36`、`build-tools;36.0.0`、`platform-tools`），由 CNB 的 `docker.build` 构建并缓存。
- 公共库：通过 JitPack 坐标 `com.github.h1s97x:common:v0.1.0` 解析（首次需要联网），流水线不克隆 `zenkit-common`。本地如需源码联调，仍可在 `settings.gradle.kts` 通过 `-PzenkitCommonPath=<zenkit-common 目录>` 走 composite build。
- 命令（`build-and-test` 与 `pull-request-check` 相同）：

  ```bash
  chmod +x ./gradlew
  ./gradlew :app:testDebugUnitTest :app:assembleDebug :app:ktlintCheck \
    :app:koverXmlReportDebug :app:koverVerifyDebug \
    --no-daemon --console=plain
  ```

- Gradle 缓存：声明 `gradle:/root/.gradle:copy-on-write` 数据卷。

## 本地基线（2027-01-01，0.0.6）

- `:app:testDebugUnitTest`：33 个测试文件、173 项单元测试全部通过（0 失败 / 0 错误 / 0 跳过）。
- `:app:assembleDebug`：构建成功，产物 `app/build/outputs/apk/debug/app-debug.apk`（11,248,473 字节，versionCode `6` / versionName `0.0.6`，未申请 `INTERNET` 权限）。
- `:app:ktlintCheck`：主源码、单测源码与 Kotlin 脚本均通过，0 项告警。
- `:app:koverVerifyDebug`：通过行覆盖率不低于 13% 的门槛校验。
- 本地命令：`./gradlew :app:testDebugUnitTest :app:assembleDebug :app:ktlintCheck :app:koverXmlReportDebug :app:koverVerifyDebug`（使用本地 `zenkit-common` 时加 `-PzenkitCommonPath=<zenkit-common 路径>`；未运行 `gradlew --stop`）。

## 覆盖率（Kover）

- 已接入 Kover Gradle 插件 `0.9.11`（`org.jetbrains.kotlinx.kover`，Apache-2.0）：版本写在 `gradle/libs.versions.toml`，根 `build.gradle.kts` 声明 `apply false`，`app/build.gradle.kts` 应用插件；未新增运行时依赖。
- 最低门槛：`app/build.gradle.kts` 中为 `debug` 变体配置 Kover `verify` 规则 `minBound(13)`（默认 `CoverageUnit.LINE`、`AggregationType.COVERED_PERCENTAGE`），即 `:app` debug 变体行覆盖率不得低于 13%；低于门槛时 `:app:koverVerifyDebug` 失败。已本地验证：临时将门槛调至 99 时任务报 `Rule violated: lines covered percentage is 18.472100, but expected minimum is 99` 并失败，恢复 13 后通过；该任务已纳入 CNB 的 `main.push` 与 `main.pull_request` 流水线。
- 生成报告：

  ```bash
  ./gradlew :app:koverHtmlReportDebug :app:koverXmlReportDebug
  ```

  报告位置：`app/build/reports/kover/htmlDebug/index.html`、`app/build/reports/kover/reportDebug.xml`（JaCoCo 兼容格式）。报告与验证任务会自动触发该构建变体的单元测试。
- 基线（2027-01-01，0.0.6，`:app` debug 变体，173 项 JVM 单元测试）：

  | 指标 | 已覆盖 / 总数 | 覆盖率 |
  | --- | --- | --- |
  | 行（LINE） | 1695 / 9176 | 18.47% |
  | 指令（INSTRUCTION） | 13554 / 90179 | 15.03% |
  | 分支（BRANCH） | 1466 / 5409 | 27.10% |
  | 方法（METHOD） | 273 / 970 | 28.14% |
  | 类（CLASS） | 88 / 212 | 41.51% |

- 说明：当前只统计本地 JVM 单元测试（不含 `androidTest` / 真机插桩测试），统计范围包含 Compose UI、`BuildConfig` 等。门槛 13% 按当前行覆盖率 18.47% 留约 5 个百分点余量设置，用于防止覆盖率回退；剩余未覆盖行几乎全部位于 Compose 界面（`ui/screen/*`、`MessagesApp`、主题与图标）、依赖 `Context` / `ContentResolver` / `SharedPreferences` 的 `MessagesViewModel` 与 `SystemMessagesRepository`、以及 `BroadcastReceiver`，纯 JVM 单测无法触达；如需继续提升需引入 Robolectric 或仪器化测试。
- 历史基线：2026-12-30（126 项单测）行覆盖率 15.02%（1003 / 6677）；新增验证码卡片、验证码 24 小时后自动删除、收藏短信与对应单测后升至 18.47%（1695 / 9176）。

## 静态检查（ktlint）

- 已接入 ktlint Gradle 插件 `15.0.1`（`org.jlleitschuh.gradle.ktlint`，使用插件默认 ktlint `1.5.0`）：版本写在 `gradle/libs.versions.toml`，根 `build.gradle.kts` 声明 `apply false`，`app/build.gradle.kts` 应用插件；未额外接入 detekt。
- 配置（根 `.editorconfig`）：采用 `ktlint_code_style = intellij_idea` 对齐现有写法；`ktlint_function_naming_ignore_when_annotated_with = Composable` 允许 Compose 组件首字母大写；关闭 6 条当前代码未遵循的换行类规则（`argument-list-wrapping`、`class-signature`、`comment-wrapping`、`condition-wrapping`、`function-signature`、`multiline-if-else`），其余规则全部启用。
- 为通过检查只做了不改变语义的格式化修正：ktlintFormat 自动整理 14 个源码文件：移除 18 处未使用 import、调整 import 排序、把 `when` 分支里用分号分隔的多条语句（`SentOverlayCodec.kt`、`MessagesSettings.kt`、`RecentlyDeleted.kt` 的转义解析）拆成每行一句、`togetherWith` 等换行对齐。无逻辑改动。
- 当前基线：`./gradlew :app:ktlintCheck` **0 项告警**；已纳入 CNB 的 `build-and-test` 与 `pull-request-check` 流水线。
- 后续可逐步开启上述关闭的规则并在 CI 中收紧，不建议使用 `ignoreFailures` 掩盖新告警。
