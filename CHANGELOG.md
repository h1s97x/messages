# Changelog

All notable changes to ZenKit Messages will be documented in this file.

The format is based on Keep a Changelog.

## [0.1.0] — 2026-12-28

### Added

- 仓库骨架：单模块 Android app（`com.zenkit.messages`），Kotlin 2.4.21 + Compose 1.7.8 + Material 3 1.4.0 + AGP 9.4.1 + Gradle 9.8.2，compileSdk / targetSdk 36、minSdk 26、JVM 17；以 composite build 引用 `zenkit-common`；声明 `READ_SMS`、`SEND_SMS`、`RECEIVE_SMS`、`READ_CONTACTS`（无 `INTERNET`）；应用名「短信」。
- 接入 ZenKit v2 统一应用图标（`zenkit-app-icons-v2` 的 `messages`，湖光青 `#12A6C9`）：`mipmap-xxxhdpi/ic_launcher_foreground.png` + `ic_launcher_background.png`（432×432）作为自适应前景 / 背景层，`mipmap-anydpi-v26/ic_launcher.xml` 与 `ic_launcher_round.xml` 引用；由完整图标 `messages.png` 缩放生成 mdpi–xxxhdpi 的 `ic_launcher.png` / `ic_launcher_round.png` 传统兜底（48 / 72 / 96 / 144 / 192 px）；Manifest 的 `android:icon` / `android:roundIcon` 指向 `@mipmap/ic_launcher` / `@mipmap/ic_launcher_round`；移除占位图标（`drawable/ic_launcher_foreground.xml`、`values/colors.xml`）。
- `domain/` 纯 Kotlin 层：
  - `SmsMessage` / `ConversationSummary` / `MessageSearchHit` / `SmsDirection` 模型。
  - `PhoneNumber`：归一化、去中国区号 `0086` / `86`、3-4-4 与区号格式化、展示回退「未知号码」、查询写法变体、5–15 位合法性校验。
  - `ConversationDisplay`：标题回退链、副标题、摘要空白压缩与截断、未读角标、头像缩写。
  - `MessageTime`：会话列表时间（今天 `HH:mm` / 昨天 / 星期X / `M月d日` / `yyyy/M/d`）、聊天日期分隔、完整时间戳与 24 小时制时刻。
  - `SmsSegments`：GSM 7-bit（扩展字符按 2 计，160 / 153）与 UCS-2（70 / 67）分条估算；`SmsRules` 收件人与正文校验。
  - `ConversationSearch`：会话多关键词过滤（姓名 / 号码片段 / 摘要）与 SQL LIKE 转义。
- `data/` 层：`MessagesRepository` 接口、`SystemMessagesRepository`（基于 `content://sms` 读取会话与消息、`PhoneLookup` 解析联系人、`SmsManager` 发送并尝试写入已发送库、删除会话/短信、标记已读）、纯 Kotlin `SmsAssembler`（会话归并、未读计数、跳过草稿）、`AppContainer`。
- `receiver/` 与 `permissions/`：`SmsReceiver` 监听 `SMS_RECEIVED` 并通过进程内 `SmsRefreshBus` 通知前台刷新；`MessagesPermissions` 区分必需（读取/发送短信）与可选（读取联系人/接收短信）权限，支持跳转应用详情设置。
- UI（全简体中文）：
  - 主题：`ZenKitTheme` + 浅 / 深两套 `MessagesPalette`（橙色强调色）、`MessagesShapes`、Typography；Canvas 绘制的 `MessagesIcon` 图标集与字母头像 `ConversationAvatar`。
  - 会话列表：标题与「共 N 个会话 · M 个未读」、刷新 / 搜索按钮、会话行（头像、姓名或格式化号码、摘要、「我：」/「发送失败：」前缀、时间、未读角标）、长按复制 / 删除、新建短信浮动按钮、加载 / 失败 / 空 / 无结果状态。
  - 搜索：会话过滤 + 正文 LIKE 搜索（250ms 防抖，最多 50 条），结果分「会话」「消息内容」两组。
  - 聊天页：日期分隔条、左右气泡（发出强调色 / 收到浅色 / 失败警示色）、长按复制 / 删除、新建会话收件人输入、多行输入框、分段计费提示、发送按钮加载态、离开前放弃确认。
  - 权限引导：首次用途说明、拒绝后重新授权或前往系统设置、`onResume` 自动复查。
  - `SentOverlay`：非默认短信应用发出的短信保存在进程内本地叠加层，让聊天页与会话列表即时可见；同时对已打开会话乐观清除未读（仅进程内）。
  - `MessagesViewModel`：单根状态机，管理权限、会话列表、聊天、搜索防抖、发送、长按操作面板、确认弹窗与 Snackbar 事件。
- 单元测试 43 个（8 个文件）：`PhoneNumberTest` 6、`ConversationDisplayTest` 5、`MessageTimeTest` 5、`SmsSegmentsTest` 5、`SmsRulesTest` 2、`ConversationSearchTest` 5（以上 domain 共 28）、`SmsAssemblerTest` 9、`SentOverlayTest` 6。
- 文档：`README.md`、`CHANGELOG.md`、`TODO.md`、`LICENSE`（Apache License 2.0）。

### Verified

- `:app:testDebugUnitTest`：43 个测试全部通过。
- `:app:assembleDebug`：构建成功，`app/build/outputs/apk/debug/app-debug.apk`，10,984,386 字节（约 10.5 MB）。
- `aapt2 dump badging`：包名 `com.zenkit.messages`、版本 0.1.0 (1)、应用名「短信」、权限仅 `READ_SMS` / `SEND_SMS` / `RECEIVE_SMS` / `READ_CONTACTS`、自适应图标指向 `mipmap-anydpi-v26/ic_launcher.xml`；APK 内含自适应前景 / 背景 PNG 与五档密度传统兜底 PNG。
- 模拟器 `emulator-5554`（Android 16 / API 36）：安装 debug APK 并启动 `MainActivity` 成功，logcat 无崩溃；通过 `pm grant` 授予权限后再次启动成功。**界面与交互流程未完成实测**（模拟器被并行任务频繁抢占前台）。

### Not yet verified / Known limitations

- 未成为默认短信应用：已发送记录落库、删除、改写已读位受系统限制并已降级处理（详见 `TODO.md`）。
- 未在真机验证；未做 UI / 仪器自动化测试；未测大短信量下的列表性能。
- 不支持多 SIM 选择、MMS、草稿持久化、发送/送达回执、通知提醒。
- 发布签名、CI 与远端仓库稍后统一处理。
