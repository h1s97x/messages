package com.zenkit.messages.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.messages.domain.format.ConversationDisplay
import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.model.SmsMessage
import com.zenkit.messages.domain.sms.SmsSegments
import com.zenkit.messages.domain.time.MessageTime
import com.zenkit.messages.ui.ChatUiState
import com.zenkit.messages.ui.MessagesViewModel
import com.zenkit.messages.ui.components.MessagesIcon
import com.zenkit.messages.ui.components.MessagesIconKind
import com.zenkit.messages.ui.theme.LocalMessagesPalette
import com.zenkit.messages.ui.theme.MessagesShapes
import java.time.ZoneId

@Composable
fun ChatScreen(chat: ChatUiState, viewModel: MessagesViewModel) {
    val palette = LocalMessagesPalette.current
    val zone = remember { ZoneId.systemDefault() }
    val listState = rememberLazyListState()

    val headerTitle = when {
        chat.isNew && chat.address.isBlank() -> "新短信"
        chat.isNew -> PhoneNumber.display(chat.address)
        else -> ConversationDisplay.title(chat.address, chat.contactName)
    }
    val headerSubtitle = if (chat.isNew) {
        "新建会话"
    } else {
        ConversationDisplay.subtitle(chat.address, chat.contactName) ?: "短信"
    }

    LaunchedEffect(chat.messages.size, chat.threadId) {
        if (chat.messages.isNotEmpty()) {
            listState.animateScrollToItem(chat.messages.lastIndex)
        }
    }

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
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(palette.surface)
                    .clickable(onClick = viewModel::closeChat),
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
                    ListCenteredState {
                        CircularProgressIndicator(color = palette.accent, strokeWidth = 3.dp)
                        Spacer(Modifier.height(14.dp))
                        Text("正在读取短信…", style = MaterialTheme.typography.bodyMedium, color = palette.muted)
                    }
                }

                chat.error != null && chat.messages.isEmpty() -> {
                    ListCenteredState {
                        StateBadge(MessagesIconKind.Message)
                        Spacer(Modifier.height(14.dp))
                        Text("读取短信失败", style = MaterialTheme.typography.titleMedium, color = palette.text)
                        Spacer(Modifier.height(6.dp))
                        Text(chat.error, style = MaterialTheme.typography.bodyMedium, color = palette.muted)
                        Spacer(Modifier.height(18.dp))
                        PillButton(label = "重试", primary = true, onClick = viewModel::retryChat)
                    }
                }

                chat.messages.isEmpty() -> {
                    ListCenteredState {
                        StateBadge(MessagesIconKind.Message)
                        Spacer(Modifier.height(14.dp))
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
                        items(count = chat.messages.size, key = { index -> chat.messages[index].id }) { index ->
                            val message = chat.messages[index]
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
            if (chat.isNew) {
                RecipientRow(
                    value = chat.address,
                    enabled = !chat.sending,
                    onChange = viewModel::onRecipientChange,
                )
                Spacer(Modifier.height(8.dp))
            }
            if (chat.draft.isNotBlank()) {
                SegmentHint(chat.draft)
            }
            val canSend = !chat.sending &&
                chat.draft.isNotBlank() &&
                (!chat.isNew || chat.address.isNotBlank())
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 10.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 46.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(palette.surface)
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
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(if (canSend) palette.accent else palette.surfaceAlt)
                        .clickable(enabled = canSend, onClick = viewModel::sendMessage),
                    contentAlignment = Alignment.Center,
                ) {
                    if (chat.sending) {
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
    onLongClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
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
                    .pointerInput(message.id) {
                        detectTapGestures(onLongPress = { onLongClick() })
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
private fun RecipientRow(
    value: String,
    enabled: Boolean,
    onChange: (String) -> Unit,
) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(MessagesShapes.Control)
            .background(palette.surface)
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
                    text = "输入手机号或服务号码",
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                    color = palette.muted,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                enabled = enabled,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, color = palette.text),
                cursorBrush = SolidColor(palette.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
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
