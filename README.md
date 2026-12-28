# ZenKit 短信（ZenKit Messages）

面向国内使用习惯的 Android 原生短信应用，全简体中文界面，直接读写系统短信库，无网络权限、无广告、无统计，是 ZenKit 中文化工具套件的一员。视觉与交互对标 ColorOS 17 系统短信的清爽风格。

> 当前状态：**v0.1.0 MVP 可构建运行**（debug APK 可产出，43 个 JVM 单元测试全部通过）。已在 Android 模拟器上安装并成功启动到首屏、无崩溃日志；但界面与交互流程**尚未完成实测**（模拟器被并行任务占用，详见下文「验证结果」）。

## 功能

### 会话列表

- 顶部大标题「短信」与副标题「共 N 个会话 · M 个未读」，右侧刷新与搜索按钮。
- 会话行：字母头像、联系人姓名（无联系人时显示格式化号码）、最新短信摘要、时间标签、未读数量角标；已发出的最新一条会带「我：」前缀，失败短信带「发送失败：」前缀。
- 搜索框：一边输入一边过滤会话（按联系人姓名、号码片段、摘要），250ms 防抖后同时搜索系统短信正文，结果分「会话」「消息内容」两组展示；无结果时给出提示与「清除搜索」。
- 长按会话弹出操作面板：复制内容、删除会话（带二次确认）。
- 右下角悬浮按钮「新建短信」；加载中、读取失败（可重试）、空列表均有对应状态页。
- 时间显示：今天 `HH:mm`、昨天、一周内 `星期X`、今年 `M月d日`、更早 `yyyy/M/d`。
- 从系统设置返回或点击刷新时重新读取；收到新短信（`SMS_RECEIVED`）时前台页面自动刷新。

### 聊天详情

- 顶栏：返回按钮、标题（联系人姓名或格式化号码）、副标题（新建会话 / 格式化号码 / 联系人名）。
- 消息按日期分组，顶部有「今天 / 昨天 / M月d日 星期X / yyyy年M月d日 星期X」分隔条；发出的消息靠右使用强调色气泡，收到的消息靠左；失败短信使用警示色并标注「发送失败」。
- 长按气泡弹出操作面板：复制内容、删除这条短信（带二次确认）。
- 底部输入区：支持多行输入（最多 5 行），实时显示分段提示（如「共 35/70 字，按 1 条发送」或「将分 2 条发送（共 80 字）」）；发送中显示进度圈。
- 新建会话：输入收件人号码与正文后发送；离开时有未发送内容会二次确认放弃。
- 回到列表（返回键或顶栏按钮）时刷新会话与未读状态。

### 权限引导

- 首次进入展示用途说明：读取短信（必需）、发送短信（必需）、读取联系人（可选）、接收短信（可选）、完全离线。
- 拒绝必需权限后显示拒绝引导页，可「重新授权」或「前往系统设置」；只授予读取与发送即可进入主界面，可选权限被拒不阻塞使用。
- 权限仅用于本机读写系统短信与解析联系人姓名；`AndroidManifest.xml` 未声明 `INTERNET`。

### 国内使用习惯与中文化

- 默认资源即简体中文，应用名「短信」，全部界面文案为中文。
- 时间一律 24 小时制（`HH:mm`），相对日期按本地日历日判断。
- 号码展示遵循国内习惯：中国大陆 11 位手机号 `3-4-4` 分组（如 `138 0013 8000`），带 `+86` 的号码显示为 `+86 138 0013 8000`，固话按区号分组。
- 会话归并时把 `+86` / `86` / `0086` 前缀视为同一号码；联系人名称通过 `PhoneLookup` 解析。
- 分段计费提示区分普通英文（GSM 7-bit，单条 160 / 分段 153）与中文、emoji（UCS-2，单条 70 / 分段 67）。

## 权限与隐私

- 声明权限：`READ_SMS`、`SEND_SMS`（必需），`RECEIVE_SMS`、`READ_CONTACTS`（可选增强）。
- 未声明 `INTERNET`，完全离线；无账号、无云同步、无埋点、无崩溃上报。
- 所有短信读写在系统短信库 `content://sms` 中完成，本应用不保存短信数据库；仅在应用私有 `SharedPreferences` 中记录「是否已请求过权限」，以及进程内临时保存本地已发送消息与已读清除状态（见「已知限制」）。

## 技术栈

- Kotlin 2.4.21 + Jetpack Compose 1.7.8 + Material 3 1.4.0
- AGP 9.4.1（内置 Kotlin，app 模块不单独 apply `kotlin-android`）+ Gradle 9.8.2，JVM 17
- minSdk 26 / targetSdk 36 / compileSdk 36
- ViewModel：`lifecycle-viewmodel-compose` 2.10.0 + `lifecycle-runtime-compose`（`collectAsStateWithLifecycle`）
- 共享设计系统：`com.zenkit:common` 0.1.0（本仓库不修改，通过 `-PzenkitCommonPath=F:/code/h1s97x/zenkit-common` 以 composite build 引用；复用 `ZenKitTheme`、`ZenKitColors`、`ZenKitShapes`）
- 依赖原则：除 Compose / AndroidX / `zenkit-common` 外不引入额外三方库；测试只用 `kotlin("test-junit")`；无 GMS、Firebase、广告或统计 SDK
- 图标：接入 ZenKit v2 统一应用图标（`zenkit-app-icons-v2` 的 `messages`，湖光青主色 `#12A6C9`，白色对话气泡）——自适应层为 `mipmap-xxxhdpi/ic_launcher_foreground.png` + `ic_launcher_background.png`（432×432），由 `mipmap-anydpi-v26/ic_launcher.xml` 与 `ic_launcher_round.xml` 引用；另含 mdpi–xxxhdpi（48 / 72 / 96 / 144 / 192 px）的 `ic_launcher.png` / `ic_launcher_round.png` 传统兜底 PNG；`AndroidManifest.xml` 的 `android:icon` / `android:roundIcon` 分别指向 `@mipmap/ic_launcher` / `@mipmap/ic_launcher_round`

## 模块与目录

```text
app/src/main/kotlin/com/zenkit/messages/
  MainActivity.kt          单 Activity，edge-to-edge，onResume 时触发权限复查与刷新
  MessagesApplication.kt   持有 AppContainer
  domain/                  纯 Kotlin 业务逻辑（不依赖 Android，全部可 JVM 单测）
    model/MessageModels.kt SmsDirection / SmsMessage / ConversationSummary / MessageSearchHit
    format/PhoneNumber.kt  归一化、去中国区号、3-4-4 与区号格式化、号码查询写法变体、合法性校验
    format/ConversationDisplay.kt  标题回退链、副标题、摘要压缩、未读角标、头像缩写
    time/MessageTime.kt    会话列表时间、聊天日期分隔、完整时间戳、24 小时制时刻
    sms/SmsSegments.kt     GSM 7-bit / UCS-2 计费单位与分条估算
    sms/SmsRules.kt        收件人号码与正文校验（中文错误文案）
    search/ConversationSearch.kt   会话多关键词过滤与 SQL LIKE 转义
  data/                    系统短信读写
    SmsAssembler.kt        系统短信行 → 领域模型、按 thread_id / 规范化号码归并会话、未读计数
    MessagesRepository.kt  仓储接口与 MessageWriteException / SmsSendOutcome
    SystemMessagesRepository.kt  ContentResolver 查询、PhoneLookup 联系人解析、SmsManager 发送、
                          删除与标记已读（非默认应用被拒绝时转为中文异常）
    AppContainer.kt        手工依赖容器
  receiver/SmsReceiver.kt  监听 SMS_RECEIVED，通过进程内 SmsRefreshBus 通知前台刷新
  permissions/MessagesPermissions.kt  权限常量、必需/全部权限判断、跳转应用详情设置
  ui/
    MessagesUiState.kt     权限、列表、聊天、弹窗、事件等界面状态
    MessagesViewModel.kt   单根 ViewModel：权限流程、加载、搜索防抖、聊天空状态、发送、长按操作
    SentOverlay.kt         非默认短信应用发出的消息在当前进程内的本地叠加层
    MessagesApp.kt         根 Composable：页面切换、返回键、Snackbar、长按操作面板与确认弹窗
    screen/ConversationListScreen.kt  会话列表、搜索、空状态、会话行、消息命中行
    screen/ChatScreen.kt   聊天页：气泡、日期分隔、收件人输入、分段提示、输入框与发送按钮
    screen/PermissionScreen.kt  权限检查中 / 首次说明 / 拒绝引导
    components/MessagesIcons.kt   Canvas 绘制图标集
    components/ConversationAvatar.kt  字母头像
    theme/MessagesTheme.kt 浅 / 深两套 MessagesPalette、MessagesShapes、Typography
app/src/test/java/com/zenkit/messages/
  domain/PhoneNumberTest.kt           6 个用例：归一化、规范化键、格式化、展示、查询变体、合法性
  domain/ConversationDisplayTest.kt   5 个用例：标题回退、副标题、摘要压缩、未读角标、头像缩写
  domain/MessageTimeTest.kt           5 个用例：列表时间、日期分隔、完整时间戳、24 小时制时刻、星期
  domain/SmsSegmentsTest.kt           5 个用例：空内容、GSM 单条/分段、扩展字符按 2 计、中文与 emoji
  domain/SmsRulesTest.kt              2 个用例：号码校验、正文校验
  domain/ConversationSearchTest.kt    5 个用例：分词、多关键词、号码片段匹配、摘要匹配、LIKE 转义
  data/SmsAssemblerTest.kt            9 个用例：方向映射、装配、分组排序、号码回退、未读计数、跳过草稿、联系人名、空输入、同时间排序
  ui/SentOverlayTest.kt               6 个用例：号码键、消息合并排序、会话摘要更新、新增会话、旧叠加层不改摘要、空叠加层
app/src/main/res/
  values/strings.xml       应用名「短信」
  values/themes.xml        无 ActionBar 的启动主题
  mipmap-anydpi-v26/       自适应图标（ic_launcher / ic_launcher_round，引用 PNG 前景与背景层）
  mipmap-mdpi ~ xxxhdpi/   传统兜底图标 ic_launcher.png / ic_launcher_round.png（48 / 72 / 96 / 144 / 192 px）
  mipmap-xxxhdpi/          自适应前景 ic_launcher_foreground.png 与背景 ic_launcher_background.png（432×432）
```

## 构建与测试

环境要求：JDK 17、Android SDK（compileSdk 36）。需搭配本地 `zenkit-common` 源码：

```bash
./gradlew :app:testDebugUnitTest -PzenkitCommonPath=F:/code/h1s97x/zenkit-common --console=plain
./gradlew :app:assembleDebug -PzenkitCommonPath=F:/code/h1s97x/zenkit-common --console=plain
```

或一次执行 `./gradlew :app:testDebugUnitTest :app:assembleDebug -PzenkitCommonPath=F:/code/h1s97x/zenkit-common --console=plain`。
本机 C 盘空间紧张时可在命令前加 `GRADLE_USER_HOME=F:/gradle` 指定 Gradle 缓存目录。

## 验证结果

- `:app:testDebugUnitTest`：**43 个测试全部通过**（8 个测试文件：domain 28、data 9、ui 6，BUILD SUCCESSFUL）。
- `:app:assembleDebug`：**构建成功**，APK 为 `app/build/outputs/apk/debug/app-debug.apk`，10,984,386 字节（约 10.5 MB，debug 签名）。
- `aapt2 dump badging`：包名 `com.zenkit.messages`、版本 0.1.0 (1)、应用名「短信」、权限为 `READ_SMS` / `SEND_SMS` / `RECEIVE_SMS` / `READ_CONTACTS`，自适应图标指向 `mipmap-anydpi-v26/ic_launcher.xml`；APK 内已打包自适应前景 / 背景 PNG 与五档密度传统兜底 PNG。
- 模拟器（`emulator-5554`，Android 16 / API 36）：
  - 已安装 debug APK，启动 `MainActivity` 成功（系统日志显示 `Displayed com.zenkit.messages/.MainActivity`），logcat 无崩溃记录。
  - 已通过 `pm grant` 授予四项权限后再次启动成功，无崩溃。
  - **未完成界面与交互实测**：该模拟器正被并行任务频繁抢占前台（启动后数秒内被其他应用的 Activity 或 ANR 弹窗覆盖，截图无法停留在本应用），因此会话列表/聊天页渲染、发送短信、搜索、长按复制删除、权限弹窗、深色模式等流程均未在模拟器上人工验证，也无 UI 自动化测试覆盖。

## 已知限制与降级项

完整清单与后续计划见 [TODO.md](TODO.md)，要点如下：

- **未实现成为默认短信应用**：未申请 `ROLE_SMS`。非默认短信应用无法向系统短信库写入已发送记录、删除短信或改写已读位：
  - 发出的短信在「系统未能写入」时保存在当前进程内的本地叠加层，界面即时可见，但重启应用后消失，其他短信应用也看不到；
  - 删除短信/会话依赖系统允许写入，否则提示「删除失败：需要将本应用设为默认短信应用」；
  - 已读状态仅在本次进程内乐观清除，系统短信库的未读位无法改写；
  - 接收短信仅依赖 `SMS_RECEIVED` 广播刷新前台页面（需要 `RECEIVE_SMS` 权限），应用未运行时不做通知提醒。
- **发送结果仅代表已交给系统**：调用 `SmsManager` 后即提示「已发送」，未接入发送/送达回执，网络侧失败不会反映到界面；发送失败的气泡仅展示，不支持点击重发。
- **不支持彩信（MMS）与草稿**：只读 `content://sms`，不读取/发送彩信与附件；系统草稿（`DRAFT`）不展示，输入框内容不持久化。
- **单卡发送**：使用系统默认 `SmsManager`，未做多 SIM 卡选择与分卡记录。
- **搜索限制**：正文搜索为 SQLite `LIKE`（仅匹配 `BODY`，最多 50 条，无分页）；点击消息命中只会打开所在会话，不会定位或高亮具体短信。
- **性能未验证**：会话列表一次性读取全部系统短信后在内存归并，未做分页；大数据量下的耗时与内存占用未测。
- **界面未实测**、**未做 UI 自动化测试**：43 个单测只覆盖纯 Kotlin 的 domain、data 装配器与本地叠加层。
- **桌面图标未目视核对**：新图标已打包进 APK 并通过资源引用检查，但未在桌面/圆形、圆角、水滴遮罩下截图确认。
- **签名与发布**：仅 debug 构建，发布签名与 CI、远端仓库稍后统一处理。

## 许可证

本项目以 [Apache License 2.0](LICENSE) 授权。
