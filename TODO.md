# TODO

按约定，做不完或降级的功能都如实记录在这里，不假装做完。

## P0 后续优先

- [ ] **成为默认短信应用（本次未要求、未实现）**
  - 通过 `RoleManager.createRequestRoleIntent(RoleManager.ROLE_SMS)` 引导用户设置；在 `AndroidManifest.xml` 补齐默认短信应用所需的 `SENDTO` / `SMS_DELIVER` 入口与 `SMS_DELIVER` 广播接收器。
  - 成为默认后：发出的短信可写入 `Telephony.Sms.Sent`，可正常删除/清空系统短信、改写已读位、在后台写入新收到的短信并发出通知。
  - 当前降级：
    - 发送后尝试 `resolver.insert(Telephony.Sms.Sent.CONTENT_URI, …)`，非默认应用会被系统拒绝（`persisted = false`）；此时短信记入进程内 `SentOverlay`，界面即时可见，但**重启应用后消失**，其他短信应用也看不到记录。
    - 删除会话 / 删除单条短信依赖系统允许写入，否则提示「删除失败：需要将本应用设为默认短信应用」；仅存在于本地叠加层的会话可直接从本地删除。
    - 打开会话时尝试 `resolver.update` 将 `READ` / `SEEN` 置 1，失败则静默；界面仅在当前进程内乐观清除未读，系统库未读位不变，重启后未读角标会重新出现。
- [ ] **界面与交互实测（未开始，留待统一实测安排）**
  - 0.1.0 仅验证过安装与启动无崩溃；0.2.0 按本轮安排只做代码、单测与构建，未启动模拟器 / 真机。
  - 待上机核对：会话列表 / 聊天渲染、发送短信、新建会话、搜索、长按操作面板复制 / 删除、确认弹窗、权限弹窗（授予 / 拒绝 / 重新授权 / 前往系统设置）、无短信空状态、大短信量列表、中文与 emoji 分段提示与实际分条一致。
  - 0.2.0 新增前端效果均未目视核对：配色层次与圆角、按压缩放与触感、列表 / 气泡错峰入场、骨架流光、折叠标题、底部操作面板与弹窗动效、页面过渡、深色模式（含冷启动窗口背景）、横竖屏 / 字体缩放 / 输入法弹出时输入框位置、搜索结果定位与高亮。
- [x] **图标替换为正式资产（已完成）**
  - 已接入 `F:/code/h1s97x/zenkit-app-icons-v2/` 的 `messages` 图标：`mipmap-xxxhdpi/ic_launcher_foreground.png` + `ic_launcher_background.png` 作为自适应层，mdpi–xxxhdpi 的 `ic_launcher.png` / `ic_launcher_round.png` 作为传统兜底，并移除占位 `drawable/ic_launcher_foreground.xml` 与 `values/colors.xml`。
  - 剩余：未在桌面 / 圆形、圆角、水滴遮罩下截图目视核对新图标（仅打包与资源引用检查通过）；v2 资产未提供 monochrome 层，未接入 API 33+ 主题图标。
- [ ] **发布签名与 release 构建**
  - 当前仅有 debug 构建（AGP 默认 debug 签名）；发布签名配置（keystore、`signingConfigs`、release 构建验证）待统一处理。
  - 远端仓库 `origin` 已配置、CI 配置 `.cnb.yml` 已存在；按要求本轮未 push。

## 功能缺口

- [ ] **发送结果回执与失败重发**
  - 调用 `SmsManager.sendTextMessage` / `sendMultipartTextMessage` 时 `sentIntent` / `deliveryIntent` 均为 `null`，返回即提示「已发送」；未接入 `RESULT_OK` / 送达回执，短信实际发送失败（无信号、欠费等）界面无法感知。
  - 系统中已有的失败短信（`TYPE_FAILED`）只以警示色气泡和「发送失败」文字展示，无点击重发；聊天页的「重试」仅重新读取，不重发。
- [ ] **多 SIM 卡**
  - 使用系统默认 `SmsManager`，未用 `SubscriptionManager` 枚举 SIM 卡、未提供选用哪张卡发送，也不分卡展示与记录。
- [ ] **彩信（MMS）**
  - 只读 `content://sms`，不读取/发送/删除彩信与附件；含 MMS 的会话不完整。
- [ ] **草稿**
  - 系统 `TYPE_DRAFT` 记录在会话列表、聊天详情和正文搜索中都被跳过；输入框内容只存在 ViewModel 内存中，返回列表时确认即丢弃，进程被杀不保留。
- [ ] **通知与后台刷新**
  - `SmsReceiver` 仅在进程存活时通过 `SmsRefreshBus` 通知前台 `ViewModel` 刷新；应用未运行时不发通知栏提醒、不写库；`RECEIVE_SMS` 未授权时收不到广播，只靠 `onResume` 刷新。
- [ ] **联系人选择与号码联想**
  - 新建会话只能手动输入号码，不从联系人列表选择，无号码历史联想或号码合法性实时提示（仅在点击发送时校验并 Snackbar 提示）。
- [ ] **常用辅助功能**
  - 未做：会话置顶 / 归档 / 收藏、免打扰或黑名单拦截、定时短信、快捷回复短语、验证码识别与复制、SIM 卡短信容量、备份与导出、通知管理。

## 降级实现与已知限制

- [ ] **搜索限制**
  - 会话过滤在内存中进行（联系人姓名、号码片段、摘要），仅简单子串匹配，不支持拼音首字母。
  - 正文搜索使用 SQLite `LIKE … ESCAPE '\'`，只匹配 `BODY` 列，不搜号码/联系人姓名；大小写不敏感由 SQLite 决定；最多返回 50 条，无分页与「加载更多」。
- [ ] **会话加载与性能**
  - `loadConversations()` 一次性查询系统全部短信（除草稿）并在内存按 `thread_id` 归并，无分页、无缓存；短信数量大时首屏耗时与内存占用会上升，未做性能测试与优化。
  - 会话归并键：有 `THREAD_ID` 按 `t:<thread_id>` 分组；缺少 `THREAD_ID` 的历史数据按规范化号码 `a:<号码>` 分组；既无 `THREAD_ID` 又无号码的按原始地址分组。跨 thread 的同一号码不会被合并成同一会话。
  - 联系人为空时回退显示号码；联系人解析结果在进程内缓存且不随通讯录变更失效，需重启应用或重装才会刷新；未授予 `READ_CONTACTS` 时始终显示号码。
- [ ] **分段估算**
  - 分段提示由本地 `SmsSegments` 估算（GSM 03.38 基本字符 160/153，扩展字符按 2 计，UCS-2 70/67），实际分条由系统 `SmsManager.divideMessage` 决定，两者在极端字符（如代理对 emoji、运营商定制规则）下可能与本地估算不一致；界面提示以本地估算为准。
- [ ] **已发送本地叠加层**
  - 仅当 `persistSent` 返回 `false` 时写入；按规范化号码分组，同一号码的本地消息与系统消息合并排序。叠加层与 `overlayNames` 只在内存中，进程被杀或退出后丢失；删除会话时优先清理本地叠加层。
  - 若系统在写入过程中抛异常被吞掉（`persistSent` 内 `catch`），同样降级为本地叠加层。
- [ ] **权限细节**
  - 首次授权一次性请求四项权限（`READ_SMS`、`SEND_SMS`、`RECEIVE_SMS`、`READ_CONTACTS`），未按「先必需、后可选」分两次请求。
  - 必需权限仅判断 `READ_SMS` + `SEND_SMS`；若用户拒绝「不再询问」，页面停留在拒绝引导页，需手动点「前往系统设置」。
  - `MessagesPermissions.openAppSettings()` 在部分定制系统没有应用详情页时静默失败（无提示）。
  - 未处理权限在运行中被系统收回（如系统设置里关闭）——除下一次查询抛 `SecurityException` 时回到拒绝引导页外，无主动监听。
- [ ] **界面与体验未验证项**
  - 0.2.0 的视觉与动效、深色配色、小屏 / 大屏 / 横屏 / 分屏适配、字体缩放、无障碍朗读（图标 `contentDescription` 仅覆盖主要按钮）、输入法弹出时输入框位置均未在设备上核对。
  - 新短信到达时若用户正在搜索，刷新会保留关键词并重算过滤，但不会自动清除正在进行的搜索任务；未做竞态测试。
- [ ] **测试覆盖**
  - 49 个单测只覆盖 `domain/`（28）、`data/SmsAssembler`（9）、`ui/SentOverlay`（6）、`ui/ChatScrollTarget`（6）；`SystemMessagesRepository`（ContentResolver / SmsManager 调用）、`MessagesViewModel`（状态机与协程）没有单测（未引入 Robolectric / MockK 等额外测试依赖），也没有 Compose UI 测试。

## 工程与发布

- [ ] 发布签名配置（keystore、`signingConfigs`、release 构建验证）。
- [x] 远端仓库与 CI 配置（`origin`、`.cnb.yml` 已存在；按要求未 push）。
- [x] 版本号独立提交（`chore(release): 升级至 0.2.0`）。
- [ ] 将可复用能力下沉到 `zenkit-common`（本次未修改共享库）：语义色板（`surfaceAlt` / `accentSoft` / `danger` / `shimmer` 等）、`pressScale` / `Reveal` / 触感封装、底部操作面板与确认弹窗等公共组件可在出现复用时再统一。
