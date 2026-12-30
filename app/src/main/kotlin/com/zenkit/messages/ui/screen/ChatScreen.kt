package com.zenkit.messages.ui.screen

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.messages.domain.chat.QuickReplies
import com.zenkit.messages.domain.contacts.RecipientSuggestions
import com.zenkit.messages.domain.format.ConversationDisplay
import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.model.SimOption
import com.zenkit.messages.domain.model.SmsMessage
import com.zenkit.messages.domain.schedule.SchedulePresets
import com.zenkit.messages.domain.sms.SmsRules
import com.zenkit.messages.domain.sms.SmsSegments
import com.zenkit.messages.domain.time.MessageTime
import com.zenkit.messages.ui.ChatScrollTarget
import com.zenkit.messages.ui.ChatUiState
import com.zenkit.messages.ui.MessagesViewModel
import com.zenkit.messages.ui.components.MessagesIcon
import com.zenkit.messages.ui.components.MessagesIconKind
import com.zenkit.messages.ui.components.pressScale
import com.zenkit.messages.ui.components.rememberMessagesHaptics
import com.zenkit.messages.ui.theme.LocalMessagesPalette
import com.zenkit.messages.ui.theme.MessagesShapes
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun ChatScreen(
    chat: ChatUiState,
    recentRecipients: List<ConversationSummary>,
    recipientHistory: List<ConversationSummary>,
    simOptions: List<SimOption>,
    selectedSimId: Int?,
    viewModel: MessagesViewModel,
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    val zone = remember { ZoneId.systemDefault() }
    val listState = rememberLazyListState()
    var showScheduleDialog by remember { mutableStateOf(false) }

    val recipients = remember(chat.address) { SmsRules.recipients(chat.address) }
    val historyRecipients = remember(chat.isNew, chat.address, recipientHistory) {
        if (!chat.isNew || chat.address.isBlank()) {
            emptyList()
        } else {
            RecipientSuggestions.matching(recipientHistory, chat.address)
        }
    }
    val headerTitle = when {
        chat.isNew && recipients.isEmpty() -> "新短信"
        chat.isNew && recipients.size > 1 -> "新短信（${recipients.size} 个收件人）"
        chat.isNew -> PhoneNumber.display(recipients.first())
        else -> ConversationDisplay.title(chat.address, chat.contactName)
    }
    val headerSubtitle = if (chat.isNew) {
        if (recipients.size > 1) "群发短信 · 逐个发送" else "新建会话"
    } else {
        ConversationDisplay.subtitle(chat.address, chat.contactName) ?: "短信"
    }

    // 从搜索结果进入时先定位到目标短信，其余场景滚动到最新一条
    var focusHandled by remember(chat.threadId, chat.focusMessageId) { mutableStateOf(false) }
    LaunchedEffect(chat.messages.size, chat.threadId, chat.focusMessageId) {
        if (chat.messages.isEmpty()) return@LaunchedEffect
        val focusId = chat.focusMessageId
        val focusIndex = ChatScrollTarget.indexOf(chat.messages, focusId)
        if (focusId != null && focusIndex != null && !focusHandled) {
            focusHandled = true
            listState.scrollToItem(ChatScrollTarget.scrollIndex(chat.messages, focusId))
            return@LaunchedEffect
        }
        listState.animateScrollToItem(chat.messages.lastIndex)
    }

    // 会话内只播放一次入场动效的已出现短信 id
    val animatedIds = remember { hashSetOf<Long>() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val backInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .pressScale(backInteraction, pressedScale = 0.88f)
                    .clip(CircleShape)
                    .background(palette.surface)
                    .clickable(
                        interactionSource = backInteraction,
                        indication = LocalIndication.current,
                    ) {
                        haptics.tick()
                        viewModel.closeChat()
                    },
                contentAlignment = Alignment.Center,
            ) {
                MessagesIcon(kind = MessagesIconKind.Back, contentDescription = "返回会话列表", tint = palette.text)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = headerSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            when {
                chat.loading && chat.messages.isEmpty() -> {
                    ChatSkeleton()
                }

                chat.error != null && chat.messages.isEmpty() -> {
                    ListCenteredState {
                        StateBadge(MessagesIconKind.Message)
                        Spacer(Modifier.height(16.dp))
                        Text("读取短信失败", style = MaterialTheme.typography.titleMedium, color = palette.text)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            chat.error.ifBlank { "请稍后重试" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.muted,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(20.dp))
                        PillButton(label = "重试", primary = true, icon = MessagesIconKind.Refresh, onClick = viewModel::retryChat)
                    }
                }

                chat.messages.isEmpty() -> {
                    ListCenteredState {
                        StateBadge(MessagesIconKind.Message)
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = if (chat.isNew) "开始新会话" else "还没有短信",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.text,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (chat.isNew) {
                                "输入收件人号码和短信内容，\n点击右下角发送按钮即可发送。"
                            } else {
                                "在下方输入短信内容并发送。"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.muted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                else -> {
                    val today = MessageTime.dayKey(System.currentTimeMillis(), zone)
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(
                            items = chat.messages,
                            key = { _, message -> message.id },
                        ) { index, message ->
                            val previous = chat.messages.getOrNull(index - 1)
                            val day = MessageTime.dayKey(message.date, zone)
                            val showDay = previous == null || MessageTime.dayKey(previous.date, zone) != day
                            Column(Modifier.fillMaxWidth()) {
                                if (showDay) {
                                    DaySeparator(MessageTime.dayLabel(day, today))
                                }
                                MessageBubble(
                                    message = message,
                                    timeLabel = MessageTime.clock(message.date, zone),
                                    animateIn = animatedIds.add(message.id),
                                    appearDelay = minOf(index, 8) * 26,
                                    highlight = chat.focusMessageId != null && message.id == chat.focusMessageId,
                                    onLongClick = { viewModel.onMessageLongPress(message) },
                                )
                            }
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            if (chat.isNew && chat.address.isBlank() && recentRecipients.isNotEmpty()) {
                SuggestionRow(label = "最近联系人") {
                    recentRecipients.forEach { item ->
                        SuggestionChip(
                            label = ConversationDisplay.title(item.address, item.contactName),
                            onClick = { viewModel.pickRecipient(item.address, item.contactName) },
                        )
                    }
                }
            }
            if (chat.isNew && chat.address.isNotBlank() && historyRecipients.isNotEmpty()) {
                SuggestionRow(label = "历史号码") {
                    historyRecipients.forEach { item ->
                        val name = item.contactName?.takeIf { it.isNotBlank() }
                        val label = if (name != null) {
                            "$name ${PhoneNumber.display(item.address)}"
                        } else {
                            PhoneNumber.display(item.address)
                        }
                        SuggestionChip(
                            label = label,
                            onClick = { viewModel.pickRecipient(item.address, item.contactName) },
                        )
                    }
                }
            }
            if (simOptions.size > 1) {
                SuggestionRow(label = "发送卡") {
                    SuggestionChip(
                        label = "默认",
                        selected = selectedSimId == null,
                        onClick = { viewModel.selectSim(null) },
                    )
                    simOptions.forEach { sim ->
                        SuggestionChip(
                            label = sim.label,
                            selected = selectedSimId == sim.subscriptionId,
                            onClick = { viewModel.selectSim(sim.subscriptionId) },
                        )
                    }
                }
            }
            if (chat.draft.isBlank() && !chat.sending && !chat.loading && chat.address.isNotBlank()) {
                SuggestionRow(label = "快捷回复") {
                    QuickReplies.DEFAULTS.forEach { reply ->
                        SuggestionChip(
                            label = reply,
                            onClick = { viewModel.onDraftChange(reply) },
                        )
                    }
                }
            }
            if (chat.isNew) {
                RecipientRow(
                    value = chat.address,
                    enabled = !chat.sending,
                    onChange = viewModel::onRecipientChange,
                    onPickContact = viewModel::openContactPicker,
                )
                val recipientError = if (chat.address.isNotBlank()) SmsRules.recipientError(chat.address) else null
                if (recipientError != null) {
                    Text(
                        text = recipientError,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.danger,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 22.dp, end = 22.dp, top = 2.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            AnimatedVisibility(
                visible = chat.draft.isNotBlank(),
                enter = fadeIn(tween(150)) + expandVertically(tween(180)),
                exit = fadeOut(tween(100)) + shrinkVertically(tween(140)),
            ) {
                SegmentHint(chat.draft)
            }
            val canSend = !chat.sending &&
                chat.draft.isNotBlank() &&
                (!chat.isNew || chat.address.isNotBlank())
            val canSchedule = canSend
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 10.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                var inputFocused by remember { mutableStateOf(false) }
                val inputBorder by animateColorAsState(
                    targetValue = if (inputFocused) palette.accent.copy(alpha = 0.65f) else palette.hairline,
                    animationSpec = tween(180),
                    label = "inputBorder",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 46.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(palette.surface)
                        .border(1.dp, inputBorder, RoundedCornerShape(23.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (chat.draft.isEmpty()) {
                        Text(
                            text = "输入短信内容…",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                            color = palette.muted,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = chat.draft,
                        onValueChange = viewModel::onDraftChange,
                        enabled = !chat.sending,
                        maxLines = 5,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 16.sp,
                            lineHeight = 23.sp,
                            color = palette.text,
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { inputFocused = it.isFocused },
                    )
                }
                Spacer(Modifier.width(6.dp))
                val scheduleInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .pressScale(scheduleInteraction, pressedScale = 0.88f)
                        .clip(CircleShape)
                        .background(palette.surface)
                        .border(1.dp, palette.hairline, CircleShape)
                        .clickable(
                            interactionSource = scheduleInteraction,
                            indication = LocalIndication.current,
                            enabled = canSchedule,
                        ) {
                            haptics.tick()
                            showScheduleDialog = true
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    MessagesIcon(
                        kind = MessagesIconKind.Clock,
                        contentDescription = "定时发送",
                        tint = if (canSchedule) palette.text else palette.muted,
                        strokeWidth = 1.9.dp,
                    )
                }
                Spacer(Modifier.width(6.dp))
                val sendInteraction = remember { MutableInteractionSource() }
                val sendBackground by animateColorAsState(
                    targetValue = if (canSend || chat.sending) palette.accent else palette.surfaceAlt,
                    animationSpec = tween(180),
                    label = "sendBg",
                )
                val sendScale by animateFloatAsState(
                    targetValue = if (canSend || chat.sending) 1f else 0.92f,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
                    label = "sendScale",
                )
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = sendScale
                            scaleY = sendScale
                        }
                        .size(46.dp)
                        .pressScale(sendInteraction, pressedScale = 0.88f)
                        .then(
                            if (canSend) {
                                Modifier.shadow(
                                    elevation = 6.dp,
                                    shape = CircleShape,
                                    ambientColor = palette.accent.copy(alpha = 0.35f),
                                    spotColor = palette.accent.copy(alpha = 0.45f),
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clip(CircleShape)
                        .background(sendBackground)
                        .clickable(
                            interactionSource = sendInteraction,
                            indication = LocalIndication.current,
                            enabled = canSend,
                        ) {
                            haptics.tick()
                            viewModel.sendMessage()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = chat.sending,
                        transitionSpec = {
                            (fadeIn(tween(140)) + scaleIn(initialScale = 0.7f)) togetherWith
                                (fadeOut(tween(100)) + scaleOut(targetScale = 0.7f))
                        },
                        label = "sendIcon",
                    ) { sending ->
                        if (sending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = palette.onAccent,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            MessagesIcon(
                                kind = MessagesIconKind.Send,
                                contentDescription = "发送短信",
                                tint = if (canSend) palette.onAccent else palette.muted,
                                strokeWidth = 1.9.dp,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showScheduleDialog) {
        ScheduleSendDialog(
            onDismiss = { showScheduleDialog = false },
            onPick = { at ->
                showScheduleDialog = false
                viewModel.scheduleCurrentDraft(at)
            },
        )
    }
}

@Composable
private fun ScheduleSendDialog(
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val context = LocalContext.current
    val haptics = rememberMessagesHaptics()
    val zone = remember { ZoneId.systemDefault() }
    val now = remember { System.currentTimeMillis() }
    val presets = remember(now, zone) {
        listOf(
            "1 小时后" to SchedulePresets.inOneHour(now),
            "今晚 20:00" to SchedulePresets.tonight(now, zone),
            "明天 09:00" to SchedulePresets.tomorrowMorning(now, zone),
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = {
            Text(
                text = "定时发送",
                style = MaterialTheme.typography.titleMedium,
                color = palette.text,
            )
        },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = "到点后自动发送输入框中的短信内容。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
                Spacer(Modifier.height(8.dp))
                presets.forEach { (label, at) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = LocalIndication.current,
                            ) {
                                haptics.tick()
                                onPick(at)
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                                color = palette.text,
                            )
                            Text(
                                text = MessageTime.fullLabel(at, zone),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted,
                            )
                        }
                        MessagesIcon(
                            kind = MessagesIconKind.Clock,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = palette.onAccentSoft,
                            strokeWidth = 1.8.dp,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = LocalIndication.current,
                        ) {
                            haptics.tick()
                            val local = Instant.ofEpochMilli(now).atZone(zone)
                            DatePickerDialog(
                                context,
                                { _, year, month, day ->
                                    val date = LocalDate.of(year, month + 1, day)
                                    TimePickerDialog(
                                        context,
                                        { _, hour, minute ->
                                            val at = date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
                                            onPick(at)
                                        },
                                        local.hour,
                                        local.minute,
                                        true,
                                    ).show()
                                },
                                local.year,
                                local.monthValue - 1,
                                local.dayOfMonth,
                            ).show()
                        }
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "选择日期与时间…",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                        color = palette.onAccentSoft,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = palette.muted)
            }
        },
    )
}

@Composable
private fun ChatSkeleton() {
    val palette = LocalMessagesPalette.current
    val transition = rememberInfiniteTransition(label = "chatShimmer")
    val x by transition.animateFloat(
        initialValue = -360f,
        targetValue = 1080f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1300, easing = LinearEasing)),
        label = "chatShimmerX",
    )
    val brush = Brush.linearGradient(
        colors = listOf(palette.shimmerBase, palette.shimmerHighlight, palette.shimmerBase),
        start = Offset(x, 0f),
        end = Offset(x + 320f, 160f),
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(6) { index ->
            val outgoing = index % 2 == 1
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (outgoing) Arrangement.End else Arrangement.Start,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (outgoing) 0.48f else 0.62f)
                        .height(if (index % 3 == 0) 54.dp else 40.dp)
                        .clip(bubbleShape(outgoing))
                        .background(brush),
                )
            }
        }
    }
}

@Composable
private fun DaySeparator(label: String) {
    val palette = LocalMessagesPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = palette.muted,
            modifier = Modifier
                .clip(MessagesShapes.Pill)
                .background(palette.surfaceAlt)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

private fun bubbleShape(outgoing: Boolean): Shape = RoundedCornerShape(
    topStart = 18.dp,
    topEnd = 18.dp,
    bottomStart = if (outgoing) 18.dp else 6.dp,
    bottomEnd = if (outgoing) 6.dp else 18.dp,
)

@Composable
private fun MessageBubble(
    message: SmsMessage,
    timeLabel: String,
    animateIn: Boolean,
    appearDelay: Int,
    highlight: Boolean,
    onLongClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    val outgoing = !message.isIncoming
    val failed = message.isFailed
    val bubbleColor = when {
        failed -> palette.dangerSoft
        outgoing -> palette.accent
        else -> palette.surface
    }
    val textColor: Color = when {
        failed -> palette.danger
        outgoing -> palette.onAccent
        else -> palette.text
    }
    val appear = remember(message.id) { Animatable(if (animateIn) 0f else 1f) }
    LaunchedEffect(message.id) {
        if (appear.value < 1f) {
            if (appearDelay > 0) delay(appearDelay.toLong())
            appear.animateTo(1f, tween(durationMillis = 280, easing = FastOutSlowInEasing))
        }
    }
    // 搜索命中定位后的高亮描边：停留片刻后淡出
    val highlightAnim = remember(message.id) { Animatable(if (highlight) 1f else 0f) }
    LaunchedEffect(message.id) {
        if (highlight) {
            delay(1300)
            highlightAnim.animateTo(0f, tween(durationMillis = 1100, easing = FastOutSlowInEasing))
        }
    }
    val hl = highlightAnim.value
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .graphicsLayer {
                alpha = appear.value
                translationY = (1f - appear.value) * 10.dp.toPx()
                scaleX = 1f + 0.025f * hl
                scaleY = 1f + 0.025f * hl
            },
        horizontalArrangement = if (outgoing) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(0.82f),
            horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start,
        ) {
            Box(
                modifier = Modifier
                    .clip(bubbleShape(outgoing))
                    .background(bubbleColor)
                    .then(
                        if (hl > 0.01f) {
                            Modifier.border(
                                width = 2.dp,
                                color = (if (outgoing) palette.onAccent else palette.accent)
                                    .copy(alpha = 0.85f * hl),
                                shape = bubbleShape(outgoing),
                            )
                        } else {
                            Modifier
                        },
                    )
                    .pointerInput(message.id) {
                        detectTapGestures(
                            onLongPress = {
                                haptics.longPress()
                                onLongClick()
                            },
                        )
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    text = message.body.ifEmpty { ConversationDisplay.EMPTY_SNIPPET },
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 23.sp),
                    color = textColor,
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = if (failed) "$timeLabel · 发送失败" else timeLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = if (failed) palette.danger else palette.muted,
            )
        }
    }
}

@Composable
private fun SuggestionRow(
    label: String,
    content: @Composable () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = palette.muted,
            maxLines = 1,
        )
        content()
    }
}

@Composable
private fun SuggestionChip(
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .pressScale(interaction, pressedScale = 0.95f)
            .clip(MessagesShapes.Pill)
            .background(if (selected) palette.accent else palette.surface)
            .border(1.dp, if (selected) palette.accent else palette.hairline, MessagesShapes.Pill)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
            ) {
                haptics.tick()
                onClick()
            }
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
            color = if (selected) palette.onAccent else palette.text,
            maxLines = 1,
        )
    }
}

@Composable
private fun RecipientRow(
    value: String,
    enabled: Boolean,
    onChange: (String) -> Unit,
    onPickContact: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    var focused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (focused) palette.accent.copy(alpha = 0.65f) else palette.hairline,
        animationSpec = tween(180),
        label = "recipientBorder",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(MessagesShapes.Control)
            .background(palette.surface)
            .border(1.dp, borderColor, MessagesShapes.Control)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "收件人",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = palette.muted,
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = "输入手机号，多个号码用逗号分隔",
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                    color = palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                enabled = enabled,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, color = palette.text),
                cursorBrush = SolidColor(palette.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Next),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
            )
        }
        Spacer(Modifier.width(8.dp))
        val pickInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .pressScale(pickInteraction, pressedScale = 0.94f)
                .clip(MessagesShapes.Pill)
                .background(palette.accentSoft)
                .clickable(
                    interactionSource = pickInteraction,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    onClick = onPickContact,
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "通讯录",
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                color = palette.onAccentSoft,
            )
        }
    }
}

@Composable
private fun SegmentHint(draft: String) {
    val palette = LocalMessagesPalette.current
    val info = remember(draft) { SmsSegments.analyze(draft.trim()) }
    if (info.parts <= 0) return
    val text = if (info.parts > 1) {
        "将分 ${info.parts} 条发送（共 ${info.units} 字）"
    } else {
        "共 ${info.units}/${info.limitPerPart} 字，按 1 条发送"
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = if (info.parts > 1) palette.danger else palette.muted,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = 22.dp, bottom = 4.dp),
    )
}
