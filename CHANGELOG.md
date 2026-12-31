# Changelog

All notable changes to Messages will be documented in this file.

The format is based on Keep a Changelog.

## [0.0.6] - 2027-01-01

本版本为 CI 与覆盖率工程铺设：补齐 PR 检查流水线并启用 Kover 覆盖率门槛；不改变业务功能、不新增运行时依赖；版本号由 0.0.5 升至 0.0.6（`VERSION_CODE=6`）。

### Added

- CNB `.cnb.yml` 新增 `main.pull_request` 的 `pull-request-check` 流水线：PR 创建、重新打开或源分支推送时，与 `main.push` 的 `build-and-test` 一样运行 `:app:testDebugUnitTest`、`:app:assembleDebug`、`:app:ktlintCheck`、`:app:koverXmlReportDebug`、`:app:koverVerifyDebug`；`sync-to-github` 仍仅在 `main.push` 执行，PR 作业不引用密钥。
- `app/build.gradle.kts` 新增 Kover debug 变体验证规则：行覆盖率最低 13%（`minBound(13)`），低于门槛时 `:app:koverVerifyDebug` 失败并阻断流水线；Kover 插件保持 `0.9.11`，未新增运行时依赖。
- `README.md` 新增「CI 与覆盖率」章节；`docs/ENGINEERING.md` 更新为当前 33 个测试文件 / 173 项单测与最新覆盖率基线；`TODO.md` 同步 0.0.6 工程记录与未验证项。

### Changed

- 覆盖率基线（2027-01-01，`:app` debug 变体，仅 JVM 单测）：行 18.47%（1695 / 9176）、指令 15.03%（13554 / 90179）、分支 27.10%（1466 / 5409）、方法 28.14%（273 / 970）、类 41.51%（88 / 212）。门槛 13% 按当前行覆盖率留约 5 个百分点余量，用于防止覆盖率回退；统计范围包含 Compose UI、`BuildConfig` 等，不含 `androidTest` / 真机插桩。
- 版本号 `0.0.5` → `0.0.6`（`VERSION_CODE=6`）；未申请 `INTERNET` 权限，未引入第三方 SDK。

### Verified

- `:app:testDebugUnitTest`：173 个测试全部通过（33 个文件）。
- `:app:assembleDebug`：构建成功，`app/build/outputs/apk/debug/app-debug.apk`，11,248,473 字节（约 10.73 MB）。
- `:app:ktlintCheck`：通过（无代码风格违规）。
- `:app:koverXmlReportDebug` 与 `:app:koverVerifyDebug`：通过；已临时将门槛提高到 99 验证 `koverVerifyDebug` 会因行覆盖率不足报 `Rule violated` 并失败，随后恢复 13。
- 未启动模拟器 / 真机；CNB 远端 `main.push`、`pull_request` 触发、Docker 构建 / Gradle 缓存与 GitHub 同步未在本机实测，仅验证 `.cnb.yml` 结构与本地等效 Gradle 命令。

## [0.0.5] - 2026-12-31

### Added

- 通知页验证码卡片：新增 `OtpCodes`，从通知分组的最新短信中挑选时间最新、可提取的 4–8 位验证码；开启「消息与通知分页展示」时在通知页顶部展示「验证码」卡片，大号显示验证码与发送方 / 时间，点按卡片即可复制到剪贴板并提示。
- 验证码 24 小时自动删除：`AutoDeletePolicy` 新增 `deleteOtpAfter24h` 开关，设置页「自动删除信息」新增「验证码 24 小时后自动删除」，仅删除收到超过 24 小时的验证码短信并保留当天验证码；随每日自动删除检查执行，设置编解码与本地备份同步兼容该字段。
- 收藏短信：新增 `FavoriteMessage`、`FavoriteMessages` 与 `FavoriteMessagesCodec`，长按单条短信可「收藏短信 / 取消收藏」；会话列表上方显示「收藏短信 N 条」入口，进入独立收藏列表可点按回到原会话或移除收藏；收藏快照持久化到应用私有存储（最多 500 条，按规范化号码 / 时间 / 方向 / 正文去重），原短信删除后仍保留，并随本地备份导出导入。

### Verified

- `:app:testDebugUnitTest`：173 个测试全部通过（33 个文件；新增 `OtpCodesTest`、`FavoriteMessagesTest`，并在 `BackupCodecTest`、`BlockRulesTest`、`MessagesSettingsCodecTest` 补充验证码卡片选取、24 小时自动删除规则、收藏编解码与备份字段断言）。
- `:app:ktlintCheck`：通过（无代码风格违规）。
- `:app:assembleDebug`：构建成功，`app/build/outputs/apk/debug/app-debug.apk`，11,248,473 字节（约 10.73 MB）。
- 按约定仅做代码、单元测试、静态检查与构建，**未启动模拟器 / AVD / 真机实测**；以下均未在设备上核对：通知页验证码卡片展示、长验证码 / 多发送方切换与点按复制、设置页验证码 24 小时后自动删除开关与跨天自动删除触发、保留当天验证码的效果、长按「收藏短信 / 取消收藏」、列表上方收藏入口与收藏列表空态、点按收藏打开原会话、移除收藏、备份导出 / 导入包含收藏及结果提示、新增卡片 / 列表的深色模式与字体缩放布局。

### Known limitations

- 通知页验证码卡片仅在开启「消息与通知分页展示」且处于通知页列表时显示，只从通知分组的最新短信中提取验证码；识别基于本地关键词规则，可能漏识别或误判，不支持从任意历史短信中挑选验证码。
- 验证码 24 小时自动删除复用每日自动删除检查，每天最多执行一次，需打开本应用并刷新会话后才触发；要求本应用为默认短信应用才能删除系统短信库记录，且仅覆盖正文可识别出验证码的短信。
- 收藏短信最多 500 条，仅保存在应用私有存储，不跨设备同步；收藏是本地快照，原短信删除后仍可在收藏列表查看，但点按回到原会话时不会恢复已删除原文；备份导出 / 导入包含收藏内容。

## [0.0.4] - 2026-12-31

### Added

- 定时发送：聊天输入框新增时钟按钮，可将当前草稿定时发送；提供「1 小时后 / 今晚 20:00 / 明天 09:00」快捷时间与系统日期时间选择器，校验收件人、正文、至少晚于当前 1 分钟、最多 30 天内与待发送上限 50 条；通过 `AlarmManager` 优先精确闹钟、不可用时退回休眠可唤醒的普通定时触发 `ScheduledSendReceiver`，到点发送并写入系统短信库（非默认应用降级为本地叠加层）并弹出结果通知；开机或应用更新后自动重排待发送计划；设置页新增「定时短信」列表，可查看并取消待发送计划。
- 本地备份与恢复：新增 `MiniJson`、`BackupCodec`（`zenkit-messages-backup` v1）与 `BackupImportRules`；设置页通过系统文件选择器导出 / 导入明文 JSON，包含应用设置、拦截规则、分类纠正、置顶、归档、最多 50 条待发送定时短信与最近最多 5000 条短信（文件上限 20 MB）；导入覆盖当前配置、忽略过期定时短信，并按号码 / 时间 / 方向 / 正文去重补回系统短信库缺少的短信（非默认短信应用时跳过短信正文）。
- 拼音搜索：新增 `PinyinSearch`，支持联系人姓名拼音首字母（基于 `GB2312` 一级汉字区间表）与系统 `sortKey` 全拼匹配，接入会话过滤、正文搜索联系人号码匹配、联系人选择器、通话记录 / 群组筛选与联系人分组首字母。
- 会话归档与多选：长按会话可归档 / 取消归档，主列表隐藏已归档会话并在列表上方显示「已归档 N 个会话」入口，进入归档视图可查看与操作；长按选择「多选」支持全选 / 取消全选，批量标记已读、归档 / 取消归档、切换消息 / 通知分类与删除（确认后移入最近删除并清理归档标记）；归档记录持久化并随本地备份导出导入。

### Verified

- `:app:testDebugUnitTest`：165 个测试全部通过（31 个文件；新增 `ScheduledSendTest`、`BackupCodecTest`、`PinyinSearchTest`、`ConversationSelectionTest`，并在 `ContactGroupingTest`、`ContactSearchTest`、`ConversationSearchTest`、`BackupCodecTest`、`MessagesUiStateTest` 补充拼音匹配、备份归档字段与多选确认动作断言）。
- `:app:ktlintCheck`：通过（无代码风格违规）。
- `:app:assembleDebug`：构建成功，`app/build/outputs/apk/debug/app-debug.apk`，11,215,709 字节（约 10.70 MB）。
- 按约定仅做代码、单元测试、静态检查与构建，**未启动模拟器 / AVD / 真机实测**；以下均未在设备上核对：定时发送弹窗与日期时间选择、AlarmManager 精确 / 降级触发与 Doze / 厂商省电 / 开机重排、到点发送与失败通知、设置页定时短信列表与取消、SAF 备份导出 / 导入文件选择器与大数据量导入、非默认应用导入跳过短信正文、拼音首字母与全拼搜索在真实通讯录中的表现、长按归档与多选入口、多选头部 / 复选框 / 底部操作栏、归档入口与归档视图、批量已读 / 改标 / 归档 / 删除确认。

### Known limitations

- 定时短信依赖系统 `AlarmManager`，未授予精确闹钟权限（Android 12+）或系统省电 / 厂商后台策略可能延迟触发；到点发送需要 `SEND_SMS` 权限与可用 SIM 卡，失败仅弹出应用通知、不自动重试；卸载应用后计划与闹钟失效。
- 本地备份仅包含最近最多 5000 条短信与 50 条待发送定时短信，文件上限 20 MB；明文 JSON，请自行妥善保管；导入覆盖当前设置、规则、分类、置顶、归档与定时短信，不合并配置；非默认短信应用时跳过短信正文写回。
- 拼音首字母基于 `GB2312` 一级汉字区间表，生僻字 / 非 GB2312 字符会被忽略，多音字不纠正；`sortKey` 全拼依赖系统联系人提供 `sortKey`，会话搜索仅支持姓名原文与首字母，不做分词或模糊纠错。
- 会话归档按规范化号码生效，同一号码的多个线程会一起归档；归档仅隐藏不删除，归档视图不参与搜索；多选批量操作复用现有单会话逻辑，系统库写入仍受默认短信应用限制。

## [0.0.3] - 2026-12-31

### Added

- 通知四分类筛选：通知页按「验证码 / 交易账单 / 营销推广 / 其他服务通知」本地细分（验证码优先，其次交易账单、营销推广，兜底其他），顶部筛选胶囊显示「全部」与各类数量，筛选只收窄列表、不改变未读总数；长按改标仍可把通知改为消息或反向改标。
- 拦截规则增强：支持号段 / 通配前缀拦截（如 `1069*`、`+852`，自动归一化并拒绝少于 2 位数字的输入）；新增「内置营销词库」开关，启用后在自定义关键词之外匹配内置本地高频营销词库（纯常量表，不联网）；规则匹配优先级为白名单 → 精确号码 → 号段前缀 → 关键词 → 服务号码 → 陌生号码；拦截箱展示命中原因，并提供「恢复并标记正常」将号码加入白名单并改标为正常消息；`MessagesSettingsCodec` 新增 `blockPrefixes` / `blockBuiltin` 键并兼容旧版本键（缺失时回落默认值）。
- 联系人联动升级：注册联系人 / 通话记录 `ContentObserver`（350ms 防抖，`onCleared` 注销），通讯录或通话记录变化后清空联系人缓存、头像缓存并刷新会话列表、联系人选择器与当前聊天页的联系人姓名；会话 / 通知 / 拦截箱 / 选择器头像优先显示联系人照片（`PhoneLookup` + 缩略图降采样缓存，未授权或无照片时回退首字母）；新建会话输入收件人时按姓名片段或号码前缀联想历史会话号码；陌生有效号码长按菜单新增「保存到联系人」，通过系统联系人编辑页回填号码。

### Verified

- `:app:testDebugUnitTest`：142 个测试全部通过（27 个文件；新增 `NotificationKindTest`，并在 `MessagesUiStateTest`、`BlockRulesTest`、`MessagesSettingsCodecTest`、`ContactSearchTest` 补充四分类筛选、号段前缀 / 内置词库 / 旧键兼容、历史号码联想与保存到联系人判断断言）。
- `:app:ktlintCheck`：通过（无代码风格违规）。
- `:app:assembleDebug`：构建成功，`app/build/outputs/apk/debug/app-debug.apk`，11,117,225 字节（约 10.60 MB）。
- 按约定仅做代码、单元测试、静态检查与构建，**未启动模拟器 / AVD / 真机实测**；以下均未在设备上核对：通知页筛选胶囊与分类标签、号段 / 内置词库拦截与拦截箱「恢复并标记正常」、联系人变更自动刷新与观察者生命周期、联系人头像照片加载与无权限回退、历史号码联想、保存到联系人跳转与返回刷新、通知静默行为。

### Known limitations

- 号段拦截与内置营销词库仅在应用内生效（过滤本应用列表、拦截箱与本应用通知），不阻止系统短信库落库，也不屏蔽系统短信应用的通知。
- 通知四分类基于正文关键词与验证码规则本地判断，不联网识别，可能误判；分类仅作用于通知页的分组展示，不改变原始短信内容。
- 联系人观察者与头像缓存仅在应用进程存活时工作；未授予 `READ_CONTACTS` 时自动回退为号码 / 首字母头像，不提供历史号码联想中的联系人姓名。
- 「保存到联系人」依赖系统联系人编辑页（`ACTION_INSERT_OR_EDIT`）；设备无联系人应用或无可处理该 Intent 的组件时提示无法打开。

## [0.0.2] - 2026-12-30

### Added

- 消息 / 通知双页：底部胶囊 Tab「消息 | 通知」并带未读红点；本地分类（联系人匹配或普通手机号归为消息；106 / 95 开头、短号、含「验证码 / 账单 / 提醒 / 退订」等关键词归为通知）；会话或单条短信长按可手动「标为通知 / 标为消息」并持久化；通知页按发送方归并，内置本地服务名称映射与色块头像；可在设置中关闭「消息与通知分页展示」回到单列表。
- 设置页：消息与通知分页展示、左滑删除、最近删除（保留 30 天，支持恢复 / 彻底删除 / 清空）、自动删除信息（按天数 / 按类型）、拦截规则设置（黑名单号码、关键词、陌生号码、服务号码，命中进入拦截箱）、通知管理（新短信通知开关）、高级设置（默认短信应用、权限、关于信息）。
- 联系人选择器升级：顶部「取消 / 选择项目 / 完成(N)」，通话 / 群组 / 联系人三 Tab，搜索框「在 N 个联系人号码中搜索」，拼音分组 + A–Z 索引，头像与多选复选框；新增可选权限 `READ_CALL_LOG` 用于读取通话记录，群组来自系统通讯录群组；取消不改动输入框，完成将所选号码填入收件人。
- 多收件人：收件人支持逗号 / 分号 / 换行分隔，最多 20 个，发送前统一校验。
- 本地存储：新增 `LocalRulesStore` 与 `MessagesSettingsCodec`，保存设置、分类改标、最近删除与自动删除执行日期。

### Verified

- `:app:testDebugUnitTest`：110 个测试全部通过（24 个文件；新增 `MessageClassifierTest`、`NotificationGroupingTest`、`BlockRulesTest`、`RecentlyDeletedTest`、`MessagesSettingsCodecTest`、`ContactGroupingTest`，并在 `SmsAssemblerTest` / `SmsRulesTest` 补充最新消息 ID 与多收件人断言）。
- `:app:assembleDebug`：构建成功，`app/build/outputs/apk/debug/app-debug.apk`，11,084,457 字节（约 10.57 MB）。
- 按约定仅做代码、单元测试与构建，**未启动模拟器 / AVD / 真机实测**；双页 Tab、设置页各子页、最近删除、拦截箱、联系人选择器与通话记录读取均未在设备上目视核对。

### Known limitations

- 拦截规则仅在应用内生效：列表过滤、拦截箱与本应用的新短信通知均按规则处理，但不会阻止系统短信库落库，也不会屏蔽系统短信应用的默认通知。
- 自动删除信息需本应用为默认短信应用才能删除系统短信库记录；非默认时受系统限制，删除可能失败并提示。
- 最近删除保存在应用私有存储，仅能恢复或彻底清除由本应用删除的短信。
- 本地分类与通知分组名称来自内置规则，不联网、不做云端识别，可能误判，可手动改标。
- 明确未做：5G 消息 / RCS、智能信息服务、恶意网址识别（需联网）、个人信息收集清单与第三方信息共享清单页面。

## [Unreleased]

### Added

- 默认短信应用：新增默认短信角色请求入口、列表页非默认提示横幅；`SmsDeliverReceiver` 写入系统收件箱并提醒；补齐 `SENDTO` / `SEND` 外部起草入口。
- 草稿：按规范化号码保存到应用私有存储，进入会话自动恢复，发送成功或放弃后清除。
- 本地已发送叠加层持久化：通过 `SentOverlayCodec` 编码写入应用私有存储，重启后仍可显示并参与会话归并。
- 多 SIM：枚举可用 SIM 卡，聊天输入区提供发送卡选择并持久化；发送使用对应 `SubscriptionManager` 订阅。
- 联系人：新增通讯录选择弹窗（支持搜索）、输入区通讯录入口、最近联系人快捷填入与收件人号码实时校验。
- 快捷回复：输入区新增常用短语快捷填入。
- 会话置顶：长按置顶 / 取消置顶并持久化，置顶会话排在列表最前并显示标记。
- 验证码：从短信正文识别 4–8 位验证码，长按面板支持一键复制。
- 发送回执与重发：每个分条附带发送结果回执，失败时提示原因并撤回本地消息；系统标记失败的短信可长按「重新发送」。
- 通知：新增新短信通知渠道与提醒，点击打开应用。
- 搜索：正文搜索纳入联系人姓名对应号码并支持「加载更多」分页去重。
- 权限：先申请必需权限，再申请接收短信、联系人、通知与电话状态等可选权限；打开系统设置失败时给出提示。

### Verified

- `:app:testDebugUnitTest`：77 个测试全部通过（18 个文件；新增 `VerificationCodeTest`、`SmsSendStatusTest`、`SendToParserTest`、`ContactSearchTest`、`QuickRepliesTest`、`SentOverlayCodecTest`、`ConversationOrderTest`、`SearchPagingTest` 及搜索/过滤相关断言）。
- `:app:assembleDebug`：构建成功，`app/build/outputs/apk/debug/app-debug.apk`，11,226,835 字节（约 10.71 MB）。
- 按本轮安排仅做代码、单元测试与构建，**未启动模拟器 / AVD / 真机实测**；新增与调整的界面、通知、默认短信角色、多 SIM 与发送回执均未在设备上核对。

### Known limitations

- 非默认短信应用无法写入系统短信库：本地已发送记录仅本应用可见，删除短信或会话可能失败；未授予 `RECEIVE_SMS` 时仅回到前台刷新。
- 不支持彩信（MMS）、会话归档 / 收藏 / 黑名单 / 定时短信 / 备份导出、拼音首字母搜索与送达回执（详见 `TODO.md`）。

## [0.0.1] - 2026-12-29

### 变更

- 套件统一发布：版本号统一为 `0.0.1`（`VERSION_NAME=0.0.1`，`VERSION_CODE=1`），与 ZenKit 其余 App 对齐。
- 包名 / `applicationId` 未改动，功能与代码逻辑无变更。

## [0.2.0] — 2026-12-29

### Added

- 主题：`MessagesPalette` 新增 `onDanger`、`shimmerBase`、`shimmerHighlight` 语义色；`MessagesShapes` 新增 `Card`（22dp）、`CardSmall`（18dp）、`Sheet`（顶部 28dp）、`Control`（16dp）、`Menu`（20dp）、`Bubble`（18dp）；字体层级按 v2 标准统一；新增 `values/colors.xml`、`values-night/colors.xml`、`values-night/themes.xml`，修复深色模式冷启动白闪。
- 动效基础组件 `MessagesMotion.kt`：`MessagesHaptics`（轻点 / 选择 / 长按 / 确认 / 拒绝触感）、`Modifier.pressScale` 按压缩放回弹、`Reveal` 错峰入场。
- 会话列表：8 行流光骨架加载态；标题栏随滚动折叠、标题与搜索框 `AnimatedContent` 交替；会话行按 2dp 间隙分组圆角（首尾 20dp）并按序号错峰入场；搜索结果按「会话」「消息内容」分组卡片展示；搜索框聚焦描边、清除按钮缩放显隐；空态 / 失败态使用 78dp 渐变状态徽标与带按压缩放的胶囊按钮。
- 聊天页：发出 / 收到气泡流光骨架；气泡首次出现错峰淡入上移；输入区与收件人框聚焦高亮描边；发送按钮颜色 / 缩放过渡与加载图标切换；分段提示以展开 / 收起动画出现；空态 / 失败态统一为状态徽标 + 胶囊按钮。
- 页面与弹层动效：会话列表 ↔ 聊天页水平推入 / 滑出 + 淡入淡出过渡；长按操作面板改为底部弹出（28dp 顶圆角、拖拽条、图标徽标、遮罩淡入、弹簧上滑与下滑退场）；确认弹窗升级为 28dp 圆角 + 语义色图标徽标 + 胶囊按钮；权限检查页改为双环扩散脉冲；权限引导页主视觉渐变阴影与内容按 40ms 错峰入场。
- 搜索结果定位：点击「消息内容」命中项后打开所在会话并滚动到目标短信（上方保留一条上下文），目标气泡描边高亮后淡出；新增纯函数 `ChatScrollTarget` 与 6 个单元测试。

### Changed

- 会话列表、聊天页、权限页主要按钮与可点击行统一加入按压缩放与触感反馈。
- 发送短信后不再主动收起键盘，连续发送时输入框保持焦点。

### Fixed

- 修复深色模式下 Snackbar 容器与文字对比不足的问题（改为 `surfaceAlt` / `text`）。
- 修复深色模式冷启动窗口背景为浅色导致的闪白。
- 修复点击消息搜索结果只打开会话、无法定位到具体短信的问题。

### Verified

- `:app:testDebugUnitTest`：49 个测试全部通过（9 个文件；新增 `ChatScrollTargetTest` 6 个）。
- `:app:assembleDebug`：构建成功，`app/build/outputs/apk/debug/app-debug.apk`，10,755,586 字节（约 10.26 MB）。
- `aapt2 dump badging`：包名 `com.zenkit.messages`、版本 0.2.0 (2)、应用名「短信」、权限仍仅 `READ_SMS` / `SEND_SMS` / `RECEIVE_SMS` / `READ_CONTACTS`。
- 按本轮安排仅做代码、单元测试与构建，**未启动模拟器 / AVD / 真机实测**；新增与调整的视觉动效、深色模式、横竖屏与输入法适配均未在设备上目视核对。

### Not yet verified / Known limitations

- 前端视觉与动效尚未上机核对（留待后续统一实测安排）。
- 未成为默认短信应用：已发送记录落库、删除、改写已读位受系统限制并已降级处理（详见 `TODO.md`）。
- 不支持多 SIM 选择、MMS、草稿持久化、发送 / 送达回执、通知提醒；发布签名与 release 构建待统一处理。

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
