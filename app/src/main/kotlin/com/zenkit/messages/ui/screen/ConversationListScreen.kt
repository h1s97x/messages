package com.zenkit.messages.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.messages.domain.format.ConversationDisplay
import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.model.MessageSearchHit
import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.time.MessageTime
import com.zenkit.messages.ui.MessagesUiState
import com.zenkit.messages.ui.MessagesViewModel
import com.zenkit.messages.ui.components.ConversationAvatar
import com.zenkit.messages.ui.components.MessagesIcon
import com.zenkit.messages.ui.components.MessagesIconKind
import com.zenkit.messages.ui.theme.LocalMessagesPalette
import com.zenkit.messages.ui.theme.MessagesShapes
import java.time.ZoneId

@Composable
fun ConversationListScreen(state: MessagesUiState, viewModel: MessagesViewModel) {
    val palette = LocalMessagesPalette.current
    val keyboard = LocalSoftwareKeyboardController.current
    var searching by rememberSaveable { mutableStateOf(false) }
    val zone = remember { ZoneId.systemDefault() }
    val now = remember(state.conversations) { System.currentTimeMillis() }

    val closeSearch: () -> Unit = {
        searching = false
        viewModel.clearQuery()
        keyboard?.hide()
    }

    BackHandler(enabled = searching) { closeSearch() }
    LaunchedEffect(searching) {
        if (!searching && state.query.isNotEmpty()) viewModel.clearQuery()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp),
            ) {
                if (searching) {
                    SearchField(
                        query = state.query,
                        onQueryChange = viewModel::onQueryChange,
                        onClose = closeSearch,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "短信",
                                style = MaterialTheme.typography.headlineLarge,
                                color = palette.text,
                            )
                            Text(
                                text = "共 ${state.totalCount} 个会话 · ${state.unreadCount} 个未读",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted,
                            )
                        }
                        HeaderIconButton(
                            icon = MessagesIconKind.Refresh,
                            description = "刷新短信",
                            onClick = viewModel::refresh,
                        )
                        Spacer(Modifier.width(8.dp))
                        HeaderIconButton(
                            icon = MessagesIconKind.Search,
                            description = "搜索短信",
                            onClick = { searching = true },
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 8.dp),
            ) {
                when {
                    state.loading && state.conversations.isEmpty() -> {
                        ListCenteredState {
                            CircularProgressIndicator(color = palette.accent, strokeWidth = 3.dp)
                            Spacer(Modifier.height(14.dp))
                            Text("正在读取短信…", style = MaterialTheme.typography.bodyMedium, color = palette.muted)
                        }
                    }

                    state.error != null && state.conversations.isEmpty() -> {
                        ListCenteredState {
                            StateBadge(MessagesIconKind.Message)
                            Spacer(Modifier.height(14.dp))
                            Text("读取短信失败", style = MaterialTheme.typography.titleMedium, color = palette.text)
                            Spacer(Modifier.height(6.dp))
                            Text(state.error, style = MaterialTheme.typography.bodyMedium, color = palette.muted)
                            Spacer(Modifier.height(18.dp))
                            PillButton(label = "重试", primary = true, onClick = viewModel::refresh)
                        }
                    }

                    state.queryActive -> {
                        SearchResults(state = state, zone = zone, now = now, viewModel = viewModel)
                    }

                    state.conversations.isEmpty() -> {
                        ListCenteredState {
                            StateBadge(MessagesIconKind.Message)
                            Spacer(Modifier.height(14.dp))
                            Text("还没有短信", style = MaterialTheme.typography.titleMedium, color = palette.text)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "点击右下角 + 新建短信，\n收到的系统短信也会显示在这里。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.muted,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(18.dp))
                            PillButton(label = "新建短信", primary = true, icon = MessagesIconKind.Plus, onClick = viewModel::startNewChat)
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 120.dp),
                        ) {
                            items(
                                items = state.conversations,
                                key = { conversation ->
                                    conversation.threadId?.let { "thread-$it" }
                                        ?: "address-${conversation.address}-${conversation.date}"
                                },
                            ) { conversation ->
                                ConversationRow(
                                    conversation = conversation,
                                    timeLabel = MessageTime.listLabel(conversation.date, now, zone),
                                    onClick = { viewModel.openConversation(conversation) },
                                    onLongClick = { viewModel.onConversationLongPress(conversation) },
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = viewModel::startNewChat,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(20.dp),
            shape = CircleShape,
            containerColor = palette.accent,
            contentColor = palette.onAccent,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
        ) {
            MessagesIcon(
                kind = MessagesIconKind.Plus,
                contentDescription = "新建短信",
                tint = palette.onAccent,
                strokeWidth = 2.4.dp,
            )
        }
    }
}

@Composable
private fun SearchResults(
    state: MessagesUiState,
    zone: ZoneId,
    now: Long,
    viewModel: MessagesViewModel,
) {
    val palette = LocalMessagesPalette.current
    val hasConversations = state.filteredConversations.isNotEmpty()
    val hasHits = state.searchHits.isNotEmpty()

    when {
        !hasConversations && !hasHits && state.searchingMessages -> {
            ListCenteredState {
                CircularProgressIndicator(color = palette.accent, strokeWidth = 3.dp)
                Spacer(Modifier.height(14.dp))
                Text("正在搜索短信内容…", style = MaterialTheme.typography.bodyMedium, color = palette.muted)
            }
        }

        !hasConversations && !hasHits -> {
            ListCenteredState {
                StateBadge(MessagesIconKind.Search)
                Spacer(Modifier.height(14.dp))
                Text("没有找到相关短信", style = MaterialTheme.typography.titleMedium, color = palette.text)
                Spacer(Modifier.height(6.dp))
                Text(
                    "试试其他关键词：联系人姓名、号码片段或短信内容。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                PillButton(label = "清除搜索", primary = false, onClick = viewModel::clearQuery)
            }
        }

        else -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 120.dp),
            ) {
                if (hasConversations) {
                    item(key = "header-conversations") {
                        ResultSectionHeader(title = "会话", count = state.filteredConversations.size)
                    }
                    items(
                        items = state.filteredConversations,
                        key = { conversation ->
                            "search-conversation-${conversation.threadId ?: conversation.address}"
                        },
                    ) { conversation ->
                        ConversationRow(
                            conversation = conversation,
                            timeLabel = MessageTime.listLabel(conversation.date, now, zone),
                            onClick = { viewModel.openConversation(conversation) },
                            onLongClick = { viewModel.onConversationLongPress(conversation) },
                        )
                    }
                }
                if (hasHits) {
                    item(key = "header-hits") {
                        ResultSectionHeader(title = "消息内容", count = state.searchHits.size)
                    }
                    items(
                        items = state.searchHits,
                        key = { hit -> "search-hit-${hit.message.id}" },
                    ) { hit ->
                        MessageHitRow(
                            hit = hit,
                            timeLabel = MessageTime.listLabel(hit.message.date, now, zone),
                            onClick = { viewModel.openSearchHit(hit) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultSectionHeader(title: String, count: Int) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 26.dp, end = 26.dp, top = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
            color = palette.onAccentSoft,
        )
        Spacer(Modifier.width(6.dp))
        Text(text = count.toString(), style = MaterialTheme.typography.labelSmall, color = palette.muted)
    }
}

@Composable
private fun HeaderIconButton(
    icon: MessagesIconKind,
    description: String,
    onClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(palette.surface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MessagesIcon(kind = icon, contentDescription = description, tint = palette.text)
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMessagesPalette.current
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(MessagesShapes.Pill)
            .background(palette.surface)
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MessagesIcon(kind = MessagesIconKind.Search, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.muted)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = "搜索联系人或短信内容",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, color = palette.text),
                cursorBrush = SolidColor(palette.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                MessagesIcon(kind = MessagesIconKind.Close, contentDescription = "清空搜索", modifier = Modifier.size(15.dp), tint = palette.muted)
            }
        }
        Box(
            modifier = Modifier
                .clip(MessagesShapes.Pill)
                .clickable(onClick = onClose)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Text("取消", style = MaterialTheme.typography.labelLarge, color = palette.onAccentSoft)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: ConversationSummary,
    timeLabel: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val title = ConversationDisplay.title(conversation.address, conversation.contactName)
    val hasUnread = conversation.unreadCount > 0
    val prefix = when (conversation.lastDirection) {
        SmsDirection.SENT, SmsDirection.OUTBOX, SmsDirection.QUEUED -> "我："
        SmsDirection.FAILED -> "发送失败："
        else -> ""
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(MessagesShapes.Card)
            .background(palette.surface)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ConversationAvatar(title = title, size = 46.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.Medium,
                        lineHeight = 22.sp,
                    ),
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                    color = if (hasUnread) palette.onAccentSoft else palette.muted,
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = prefix + conversation.snippet,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                val badge = ConversationDisplay.unreadBadge(conversation.unreadCount)
                if (badge != null) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = palette.onAccent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageHitRow(
    hit: MessageSearchHit,
    timeLabel: String,
    onClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val message = hit.message
    val title = ConversationDisplay.title(message.address, hit.contactName)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(MessagesShapes.Card)
            .background(palette.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ConversationAvatar(title = title, size = 28.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                color = palette.muted,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = ConversationDisplay.snippet(message.body),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val subtitle = ConversationDisplay.subtitle(message.address, hit.contactName)
        if (subtitle != null && subtitle != title) {
            Spacer(Modifier.height(2.dp))
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = palette.muted, maxLines = 1)
        }
    }
}

@Composable
internal fun ListCenteredState(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            content()
        }
    }
}

@Composable
internal fun StateBadge(icon: MessagesIconKind) {
    val palette = LocalMessagesPalette.current
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(palette.accentSoft),
        contentAlignment = Alignment.Center,
    ) {
        MessagesIcon(kind = icon, contentDescription = null, modifier = Modifier.size(32.dp), tint = palette.onAccentSoft, strokeWidth = 1.8.dp)
    }
}

@Composable
internal fun PillButton(
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: MessagesIconKind? = null,
    enabled: Boolean = true,
) {
    val palette = LocalMessagesPalette.current
    val background = when {
        primary && enabled -> palette.accent
        primary -> palette.accent.copy(alpha = 0.35f)
        else -> palette.surface
    }
    val contentColor = when {
        primary && enabled -> palette.onAccent
        primary -> palette.onAccent.copy(alpha = 0.6f)
        enabled -> palette.text
        else -> palette.muted
    }
    Row(
        modifier = modifier
            .clip(MessagesShapes.Pill)
            .background(background)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 11.dp)
            .alpha(if (enabled) 1f else 0.8f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            MessagesIcon(kind = icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = contentColor, strokeWidth = 1.9.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = contentColor)
    }
}
