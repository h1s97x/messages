package com.zenkit.messages.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.rules.AutoDeletePolicy
import com.zenkit.messages.domain.schedule.ScheduledMessage
import com.zenkit.messages.domain.settings.MessagesSettings
import com.zenkit.messages.domain.sms.SmsRules
import com.zenkit.messages.domain.time.MessageTime
import com.zenkit.messages.permissions.MessagesPermissions
import com.zenkit.messages.ui.MessagesUiState
import com.zenkit.messages.ui.MessagesViewModel
import com.zenkit.messages.ui.components.MessagesIcon
import com.zenkit.messages.ui.components.MessagesIconKind
import com.zenkit.messages.ui.components.pressScale
import com.zenkit.messages.ui.components.rememberMessagesHaptics
import com.zenkit.messages.ui.theme.LocalMessagesPalette
import com.zenkit.messages.ui.theme.MessagesShapes
import java.time.ZoneId

private enum class SettingsPage { MAIN, AUTO_DELETE, BLOCK_RULES, SCHEDULED, BACKUP, ABOUT }

@Composable
fun SettingsScreen(state: MessagesUiState, viewModel: MessagesViewModel) {
    var page by rememberSaveable { mutableStateOf(SettingsPage.MAIN) }
    BackHandler {
        if (page != SettingsPage.MAIN) page = SettingsPage.MAIN else viewModel.closeSettings()
    }
    when (page) {
        SettingsPage.MAIN -> SettingsMain(
            state = state,
            viewModel = viewModel,
            onOpenAutoDelete = { page = SettingsPage.AUTO_DELETE },
            onOpenBlockRules = { page = SettingsPage.BLOCK_RULES },
            onOpenScheduled = { page = SettingsPage.SCHEDULED },
            onOpenBackup = { page = SettingsPage.BACKUP },
            onOpenAbout = { page = SettingsPage.ABOUT },
        )

        SettingsPage.AUTO_DELETE -> AutoDeletePage(
            state = state,
            settings = state.settings,
            viewModel = viewModel,
            onBack = { page = SettingsPage.MAIN },
        )

        SettingsPage.BLOCK_RULES -> BlockRulesPage(
            settings = state.settings,
            viewModel = viewModel,
            onBack = { page = SettingsPage.MAIN },
        )

        SettingsPage.SCHEDULED -> ScheduledPage(
            state = state,
            viewModel = viewModel,
            onBack = { page = SettingsPage.MAIN },
        )

        SettingsPage.BACKUP -> BackupPage(
            state = state,
            viewModel = viewModel,
            onBack = { page = SettingsPage.MAIN },
        )

        SettingsPage.ABOUT -> AboutPage(onBack = { page = SettingsPage.MAIN })
    }
}

@Composable
private fun SettingsMain(
    state: MessagesUiState,
    viewModel: MessagesViewModel,
    onOpenAutoDelete: () -> Unit,
    onOpenBlockRules: () -> Unit,
    onOpenScheduled: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val context = LocalContext.current
    val haptics = rememberMessagesHaptics()
    val settings = state.settings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 40.dp),
    ) {
        ZenTopBar(
            title = "设置",
            subtitle = "全部功能本地离线运行，不联网、不上传",
            onBack = viewModel::closeSettings,
        )

        SettingsSectionTitle("消息列表")
        SettingsCard {
            SettingSwitchRow(
                title = "消息与通知分页展示",
                subtitle = "关闭后全部短信在单个列表展示",
                checked = settings.splitTabs,
                onCheckedChange = {
                    haptics.tick()
                    viewModel.setSplitTabs(it)
                },
            )
            RowDivider()
            SettingSwitchRow(
                title = "左滑删除",
                subtitle = "在会话列表向左滑动删除会话，删除后移入最近删除",
                checked = settings.swipeDelete,
                onCheckedChange = {
                    haptics.tick()
                    viewModel.setSwipeDelete(it)
                },
            )
            RowDivider()
            SettingLinkRow(
                title = "最近删除",
                subtitle = if (state.trash.isEmpty()) {
                    "保留 30 天，可恢复或彻底删除"
                } else {
                    "${state.trash.size} 条短信 · 保留 30 天"
                },
                onClick = {
                    haptics.tick()
                    viewModel.openTrash()
                },
            )
        }

        SettingsSectionTitle("自动删除信息")
        SettingsCard {
            SettingLinkRow(
                title = "自动删除信息",
                subtitle = "按天数和按类型（验证码 / 通知类）自动清理",
                trailing = settings.autoDelete.summary(),
                onClick = {
                    haptics.tick()
                    onOpenAutoDelete()
                },
            )
            if (settings.autoDelete.active && !state.isDefaultSms) {
                RowDivider()
                Text(
                    text = "当前未设为默认短信应用，自动删除不会生效。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.danger,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }

        SettingsSectionTitle("定时发送")
        SettingsCard {
            val zone = remember { ZoneId.systemDefault() }
            val next = state.scheduledMessages.firstOrNull()
            SettingLinkRow(
                title = "定时短信",
                subtitle = if (next == null) {
                    "在聊天输入框旁点击时钟图标选择发送时间"
                } else {
                    "${state.scheduledMessages.size} 条待发送 · 到点自动发送"
                },
                trailing = next?.let { MessageTime.listLabel(it.scheduledAt, System.currentTimeMillis(), zone) },
                onClick = {
                    haptics.tick()
                    onOpenScheduled()
                },
            )
        }

        SettingsSectionTitle("备份与恢复")
        SettingsCard {
            SettingLinkRow(
                title = "本地备份与恢复",
                subtitle = "导出或导入设置、拦截规则、分类、置顶、定时短信与短信",
                onClick = {
                    haptics.tick()
                    onOpenBackup()
                },
            )
        }

        SettingsSectionTitle("拦截规则")
        SettingsCard {
            SettingLinkRow(
                title = "拦截规则设置",
                subtitle = "号码黑名单、关键字、陌生号码、服务号",
                trailing = settings.blockRules.summary(),
                onClick = {
                    haptics.tick()
                    onOpenBlockRules()
                },
            )
            RowDivider()
            SettingLinkRow(
                title = "拦截箱",
                subtitle = if (state.blockedEntries.isEmpty()) {
                    "仅在本应用内过滤，不阻止运营商送达"
                } else {
                    "${state.blockedEntries.size} 个会话被过滤 · 可随时放行"
                },
                onClick = {
                    haptics.tick()
                    viewModel.openBlocked()
                },
            )
        }

        SettingsSectionTitle("通知管理")
        SettingsCard {
            SettingSwitchRow(
                title = "新短信通知",
                subtitle = notificationPermissionHint(),
                checked = settings.notificationsEnabled,
                onCheckedChange = {
                    haptics.tick()
                    viewModel.setNotificationsEnabled(it)
                },
            )
        }

        SettingsSectionTitle("高级设置")
        SettingsCard {
            SettingActionRow(
                title = "默认短信应用",
                subtitle = if (state.isDefaultSms) {
                    "已设为默认短信应用，可写入系统短信库并执行自动删除"
                } else {
                    "未设为默认短信应用，发送记录与自动删除可能无法保存"
                },
                actionLabel = if (state.isDefaultSms) "已设置" else "去设置",
                actionEnabled = !state.isDefaultSms,
                onClick = {
                    haptics.tick()
                    viewModel.requestDefaultSms()
                },
            )
            RowDivider()
            SettingLinkRow(
                title = "权限管理",
                subtitle = "查看和修改短信、联系人、通话记录、通知等权限",
                onClick = {
                    haptics.tick()
                    if (!MessagesPermissions.openAppSettings(context)) haptics.reject()
                },
            )
            RowDivider()
            SettingLinkRow(
                title = "关于信息",
                subtitle = "版本与隐私说明",
                onClick = {
                    haptics.tick()
                    onOpenAbout()
                },
            )
        }
    }
}

/** 新短信通知开关的副标题：提示系统通知权限状态。 */
@Composable
private fun notificationPermissionHint(): String {
    val context = LocalContext.current
    return if (MessagesPermissions.hasNotifications(context)) {
        "收到新短信时在系统通知栏提醒"
    } else {
        "系统通知权限未开启，开启开关时会申请授权"
    }
}

@Composable
private fun AutoDeletePage(
    state: MessagesUiState,
    settings: MessagesSettings,
    viewModel: MessagesViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    val policy = settings.autoDelete
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 40.dp),
    ) {
        ZenTopBar(title = "自动删除信息", subtitle = "当前规则：${policy.summary()}", onBack = onBack)

        SettingsNote(
            "自动删除每天首次打开应用时执行一次，只删除本应用可见的短信。非默认短信应用时无法删除系统短信，设为默认短信应用后才会生效。",
        )
        if (policy.active && !state.isDefaultSms) {
            Text(
                text = "当前未设为默认短信应用，以下规则暂不会执行。",
                style = MaterialTheme.typography.bodySmall,
                color = palette.danger,
                modifier = Modifier.padding(horizontal = 26.dp, vertical = 8.dp),
            )
        }

        SettingsSectionTitle("按保留天数")
        SettingsCard {
            PolicyChoiceRow(
                label = "不按天数删除",
                selected = policy.byDays == null,
                onClick = {
                    haptics.tick()
                    viewModel.setAutoDeleteDays(null)
                },
            )
            AutoDeletePolicy.DAY_CHOICES.forEach { days ->
                RowDivider()
                PolicyChoiceRow(
                    label = "$days 天后自动删除",
                    selected = policy.byDays == days,
                    onClick = {
                        haptics.tick()
                        viewModel.setAutoDeleteDays(days)
                    },
                )
            }
        }

        SettingsSectionTitle("按类型自动删除")
        SettingsCard {
            SettingSwitchRow(
                title = "验证码短信",
                subtitle = "打开应用时删除包含验证码 / 校验码的短信",
                checked = policy.deleteOtp,
                onCheckedChange = {
                    haptics.tick()
                    viewModel.setAutoDeleteOtp(it)
                },
            )
            RowDivider()
            SettingSwitchRow(
                title = "验证码 24 小时后自动删除",
                subtitle = "只删除收到超过 24 小时的验证码短信，保留当天验证码",
                checked = policy.deleteOtpAfter24h,
                onCheckedChange = {
                    haptics.tick()
                    viewModel.setAutoDeleteOtpAfter24h(it)
                },
            )
            RowDivider()
            SettingSwitchRow(
                title = "通知类短信",
                subtitle = "删除被本地规则分类为通知的短信",
                checked = policy.deleteNotifications,
                onCheckedChange = {
                    haptics.tick()
                    viewModel.setAutoDeleteNotifications(it)
                },
            )
        }
    }
}

@Composable
private fun PolicyChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalMessagesPalette.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.98f)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = palette.text,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (selected) palette.accent else palette.surfaceAlt)
                .then(if (selected) Modifier else Modifier.border(1.dp, palette.hairline, CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                MessagesIcon(
                    kind = MessagesIconKind.Check,
                    contentDescription = "已选择",
                    modifier = Modifier.size(13.dp),
                    tint = palette.onAccent,
                    strokeWidth = 2.4.dp,
                )
            }
        }
    }
}

@Composable
private fun BlockRulesPage(
    settings: MessagesSettings,
    viewModel: MessagesViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    val rules = settings.blockRules
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 40.dp),
    ) {
        ZenTopBar(title = "拦截规则设置", subtitle = "当前规则：${rules.summary()}", onBack = onBack)

        SettingsNote(
            "拦截仅在本应用内过滤并静默新短信提醒，不会阻止运营商送达，也不会修改或删除系统短信。关闭短信通知或未设为默认短信应用时，系统仍可能显示通知，请在系统短信应用中查看。",
        )

        SettingsSectionTitle("拦截类型")
        SettingsCard {
            SettingSwitchRow(
                title = "陌生号码",
                subtitle = "拦截未保存到通讯录且被分类为消息的号码",
                checked = rules.blockUnknown,
                onCheckedChange = {
                    haptics.tick()
                    viewModel.setBlockUnknown(it)
                },
            )
            RowDivider()
            SettingSwitchRow(
                title = "服务号",
                subtitle = "拦截 106 / 95 开头、短号码及常见服务号",
                checked = rules.blockService,
                onCheckedChange = {
                    haptics.tick()
                    viewModel.setBlockService(it)
                },
            )
            RowDivider()
            SettingSwitchRow(
                title = "内置营销词库",
                subtitle = "本地常量匹配代开发票、刷单、荐股等高频营销词，不联网",
                checked = rules.builtinKeywords,
                onCheckedChange = {
                    haptics.tick()
                    viewModel.setBuiltinKeywords(it)
                },
            )
        }

        SettingsSectionTitle("号段拦截")
        SettingsCard {
            RuleInputRow(placeholder = "输入号段前缀，如 1069* 或 +852", onAdd = viewModel::addBlockPrefix)
            rules.prefixes.forEach { prefix ->
                RowDivider()
                RuleEntryRow(label = "$prefix*", onRemove = {
                    haptics.tick()
                    viewModel.removeBlockPrefix(prefix)
                })
            }
            if (rules.prefixes.isEmpty()) {
                RowDivider()
                SettingsEmptyHint("暂无号段拦截，支持前缀通配，如 1069*、+852")
            }
        }

        SettingsSectionTitle("号码黑名单")
        SettingsCard {
            RuleInputRow(placeholder = "输入要拦截的手机号或号码", onAdd = viewModel::addBlockNumber)
            rules.numbers.forEach { number ->
                RowDivider()
                RuleEntryRow(label = number, onRemove = {
                    haptics.tick()
                    viewModel.removeBlockNumber(number)
                })
            }
            if (rules.numbers.isEmpty()) {
                RowDivider()
                SettingsEmptyHint("暂无黑名单号码")
            }
        }

        SettingsSectionTitle("关键字拦截")
        SettingsCard {
            RuleInputRow(placeholder = "输入要拦截的关键字", onAdd = viewModel::addBlockKeyword)
            rules.keywords.forEach { keyword ->
                RowDivider()
                RuleEntryRow(label = keyword, onRemove = {
                    haptics.tick()
                    viewModel.removeBlockKeyword(keyword)
                })
            }
            if (rules.keywords.isEmpty()) {
                RowDivider()
                SettingsEmptyHint("暂无拦截关键字，命中的短信会进入拦截箱")
            }
        }
    }
}

@Composable
private fun RuleInputRow(placeholder: String, onAdd: (String) -> Boolean) {
    val palette = LocalMessagesPalette.current
    var value by rememberSaveable { mutableStateOf("") }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(MessagesShapes.Pill)
                .background(palette.surfaceAlt)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.text),
                cursorBrush = SolidColor(palette.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.width(8.dp))
        SmallPill(label = "添加", container = palette.accent, content = palette.onAccent) {
            if (onAdd(value)) value = ""
        }
    }
}

@Composable
private fun RuleEntryRow(label: String, onRemove: () -> Unit) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
            color = palette.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        SmallPill(label = "移除", container = palette.surfaceAlt, content = palette.text, onClick = onRemove)
    }
}

@Composable
private fun SettingsEmptyHint(text: String) {
    val palette = LocalMessagesPalette.current
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = palette.muted,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun ScheduledPage(
    state: MessagesUiState,
    viewModel: MessagesViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val zone = remember { ZoneId.systemDefault() }
    val now = remember(state.scheduledMessages) { System.currentTimeMillis() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 40.dp),
    ) {
        ZenTopBar(
            title = "定时短信",
            subtitle = if (state.scheduledMessages.isEmpty()) "暂无待发送" else "${state.scheduledMessages.size} 条待发送",
            onBack = onBack,
        )
        SettingsNote(
            "定时短信通过系统闹钟触发发送；重启后会重新排程，但省电策略或精确闹钟权限可能导致延迟，请勿用于准点送达的关键场景。",
        )
        if (state.scheduledMessages.isEmpty()) {
            SettingsCard {
                SettingsEmptyHint("暂无待发送的定时短信。在聊天输入框中输入内容后，点击时钟图标即可选择发送时间。")
            }
        } else {
            SettingsCard {
                state.scheduledMessages.forEachIndexed { index, item ->
                    if (index > 0) RowDivider()
                    ScheduledMessageRow(
                        item = item,
                        title = scheduledTitle(item, state),
                        timeLabel = MessageTime.fullLabel(item.scheduledAt, zone),
                        remainLabel = MessageTime.listLabel(item.scheduledAt, now, zone),
                        onCancel = { viewModel.cancelScheduledMessage(item.id) },
                    )
                }
            }
        }
    }
}

private fun scheduledTitle(item: ScheduledMessage, state: MessagesUiState): String {
    val key = PhoneNumber.canonicalKey(item.address)
    val name = state.conversations.firstOrNull { PhoneNumber.canonicalKey(it.address) == key }?.contactName
    if (!name.isNullOrBlank()) return name
    return if (SmsRules.recipients(item.address).size > 1) {
        "${SmsRules.recipients(item.address).size} 个收件人"
    } else {
        PhoneNumber.display(item.address)
    }
}

@Composable
private fun ScheduledMessageRow(
    item: ScheduledMessage,
    title: String,
    timeLabel: String,
    remainLabel: String,
    onCancel: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = remainLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                    color = palette.onAccentSoft,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.body,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = palette.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "发送时间 $timeLabel",
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
            )
        }
        Spacer(Modifier.width(10.dp))
        SmallPill(
            label = "取消定时",
            container = palette.surfaceAlt,
            content = palette.danger,
            onClick = onCancel,
        )
    }
}

@Composable
private fun BackupPage(
    state: MessagesUiState,
    viewModel: MessagesViewModel,
    onBack: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 40.dp),
    ) {
        ZenTopBar(title = "本地备份与恢复", subtitle = "只在本地读写你选择的文件，不联网、不上传", onBack = onBack)

        SettingsNote(
            "备份文件为 JSON 文本，包含应用设置、拦截规则、分类纠正、置顶会话、定时短信与最近最多 5000 条短信。" +
                "文件保存位置由系统文件选择器决定；导入会覆盖当前设置与规则，并按去重结果补回系统短信库中缺少的短信。",
        )

        SettingsSectionTitle("导出备份")
        SettingsCard {
            SettingActionRow(
                title = "导出到文件",
                subtitle = "通过系统文件选择器选择保存位置，生成 JSON 备份文件",
                actionLabel = "导出",
                actionEnabled = true,
                onClick = {
                    haptics.tick()
                    viewModel.requestExportBackup()
                },
            )
        }

        SettingsSectionTitle("导入备份")
        SettingsCard {
            SettingActionRow(
                title = "从文件恢复",
                subtitle = if (state.isDefaultSms) {
                    "覆盖设置、规则与定时短信，并补回系统中尚不存在的备份短信"
                } else {
                    "覆盖设置、规则与定时短信；短信正文需设为默认短信应用后才能写回"
                },
                actionLabel = "导入",
                actionEnabled = true,
                onClick = {
                    haptics.tick()
                    viewModel.requestImportBackup()
                },
            )
            if (!state.isDefaultSms) {
                RowDivider()
                Text(
                    text = "当前未设为默认短信应用，导入时会跳过短信正文，其余配置仍会恢复。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.danger,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }

        SettingsSectionTitle("说明")
        SettingsCard {
            Text(
                text = "• 备份最多包含最近 5000 条短信，更早的短信不会写入备份文件。\n" +
                    "• 导入时按号码、时间、方向与正文去重，重复导入不会产生重复短信。\n" +
                    "• 文件读取或保存被取消时不会改动任何数据。",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.muted,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }
    }
}

@Composable
private fun AboutPage(onBack: () -> Unit) {
    val palette = LocalMessagesPalette.current
    val context = LocalContext.current
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "0.0.6"
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 40.dp),
    ) {
        ZenTopBar(title = "关于信息", onBack = onBack)

        SettingsSectionTitle("应用信息")
        SettingsCard {
            AboutRow(label = "应用名称", value = "短信")
            RowDivider()
            AboutRow(label = "版本", value = versionName)
            RowDivider()
            AboutRow(label = "运行方式", value = "本地离线")
        }

        SettingsSectionTitle("隐私说明")
        SettingsCard {
            Text(
                text = "全部功能在本地离线运行，应用未申请网络权限（INTERNET），不会上传短信、联系人、通话记录、设置或拦截规则数据。分类、拦截与自动删除均在设备本地完成。",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.muted,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }

        SettingsSectionTitle("已知限制")
        SettingsCard {
            Text(
                text = "• 拦截仅在本应用内过滤并静默提醒，不阻止运营商送达，也不修改或删除系统短信。\n" +
                    "• 自动删除与恢复短信需要将本应用设为默认短信应用。\n" +
                    "• 最近删除保留 30 天，超过期限自动彻底删除。\n" +
                    "• 非默认短信应用发送的短信仅保存在本应用本地记录中。",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.muted,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }
    }
}

@Composable
private fun AboutRow(label: String, value: String) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = palette.text, modifier = Modifier.weight(1f))
        Text(text = value, style = MaterialTheme.typography.bodyMedium, color = palette.muted)
    }
}

@Composable
internal fun ZenTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val interaction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .size(44.dp)
                .pressScale(interaction, pressedScale = 0.88f)
                .clip(CircleShape)
                .background(palette.surface)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                ) {
                    haptics.tick()
                    onBack()
                },
            contentAlignment = Alignment.Center,
        ) {
            MessagesIcon(kind = MessagesIconKind.Back, contentDescription = "返回", tint = palette.text)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 26.dp, end = 26.dp, top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 12.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(palette.accent),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                letterSpacing = 0.4.sp,
            ),
            color = palette.onAccentSoft,
        )
    }
}

@Composable
private fun SettingsNote(text: String) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.accentSoft)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        MessagesIcon(
            kind = MessagesIconKind.Shield,
            contentDescription = null,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(16.dp),
            tint = palette.onAccentSoft,
            strokeWidth = 1.9.dp,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = palette.onAccentSoft,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val palette = LocalMessagesPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(palette.surface),
        content = content,
    )
}

@Composable
private fun RowDivider() {
    val palette = LocalMessagesPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(1.dp)
            .background(palette.hairline),
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                color = palette.text,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accent,
                checkedBorderColor = palette.accent,
                uncheckedThumbColor = palette.muted,
                uncheckedTrackColor = palette.surfaceAlt,
                uncheckedBorderColor = palette.hairline,
            ),
        )
    }
}

@Composable
private fun SettingLinkRow(
    title: String,
    subtitle: String? = null,
    trailing: String? = null,
    onClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.98f)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                color = palette.text,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            }
        }
        if (!trailing.isNullOrBlank()) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = trailing,
                style = MaterialTheme.typography.bodySmall,
                color = palette.onAccentSoft,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(4.dp))
        MessagesIcon(
            kind = MessagesIconKind.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = palette.muted,
            strokeWidth = 1.8.dp,
        )
    }
}

@Composable
private fun SettingActionRow(
    title: String,
    subtitle: String? = null,
    actionLabel: String,
    actionEnabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.98f)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = actionEnabled,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                color = palette.text,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .clip(MessagesShapes.Pill)
                .background(if (actionEnabled) palette.accent else palette.surfaceAlt)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                color = if (actionEnabled) palette.onAccent else palette.muted,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun SmallPill(
    label: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val haptics = rememberMessagesHaptics()
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .pressScale(interaction, pressedScale = 0.94f)
            .clip(MessagesShapes.Pill)
            .background(container)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = {
                    haptics.tick()
                    onClick()
                },
            )
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
            color = content,
            maxLines = 1,
        )
    }
}
