package com.zenkit.messages.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.messages.domain.classify.SenderDirectory
import com.zenkit.messages.domain.format.ConversationDisplay
import com.zenkit.messages.domain.time.MessageTime
import com.zenkit.messages.ui.BlockedEntry
import com.zenkit.messages.ui.MessagesUiState
import com.zenkit.messages.ui.MessagesViewModel
import com.zenkit.messages.ui.components.ConversationAvatar
import com.zenkit.messages.ui.components.MessagesIconKind
import com.zenkit.messages.ui.theme.LocalMessagesPalette
import com.zenkit.messages.ui.theme.MessagesShapes
import java.time.ZoneId

@Composable
fun BlockedScreen(state: MessagesUiState, viewModel: MessagesViewModel) {
    val palette = LocalMessagesPalette.current
    val zone = remember { ZoneId.systemDefault() }
    val now = remember(state.blockedEntries) { System.currentTimeMillis() }
    BackHandler { viewModel.closeBlocked() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        ZenTopBar(
            title = "拦截箱",
            subtitle = "仅在本应用内过滤并静默提醒，不阻止运营商送达",
            onBack = viewModel::closeBlocked,
        )

        if (state.blockedEntries.isEmpty()) {
            ListCenteredState {
                StateBadge(MessagesIconKind.Shield)
                Spacer(Modifier.height(16.dp))
                Text("拦截箱是空的", style = MaterialTheme.typography.titleMedium, color = palette.text)
                Spacer(Modifier.height(6.dp))
                Text(
                    "命中号码黑名单、号段、关键字、内置词库、陌生号码或服务号规则的会话会显示在这里，可随时恢复并标记正常。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                )
            }
            return@Column
        }

        Text(
            text = "以下会话只是在应用内被过滤，系统短信仍正常接收；点「恢复并标记正常」后恢复显示并标为正常消息。",
            style = MaterialTheme.typography.bodySmall,
            color = palette.muted,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp),
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp),
        ) {
            items(
                items = state.blockedEntries,
                key = { "${it.conversation.threadId ?: it.conversation.address}-${it.reason.name}" },
            ) { entry ->
                BlockedRow(
                    entry = entry,
                    timeLabel = MessageTime.listLabel(entry.conversation.date, now, zone),
                    onClick = { viewModel.openConversation(entry.conversation) },
                    onAllow = { viewModel.allowBlocked(entry.conversation.address) },
                )
            }
        }
    }
}

@Composable
private fun BlockedRow(
    entry: BlockedEntry,
    timeLabel: String,
    onClick: () -> Unit,
    onAllow: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val conversation = entry.conversation
    val title = conversation.contactName?.takeIf { it.isNotBlank() }
        ?: SenderDirectory.displayName(conversation.address)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ConversationAvatar(title = title, size = 42.dp, address = conversation.address)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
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
                        color = palette.muted,
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = ConversationDisplay.snippet(conversation.snippet),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = palette.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "命中规则：${entry.reason.label}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = palette.danger,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(end = 8.dp)
                    .clip(MessagesShapes.Pill)
                    .background(palette.dangerSoft)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
            SmallPill(
                label = "恢复并标记正常",
                container = palette.accentSoft,
                content = palette.onAccentSoft,
                onClick = onAllow,
            )
        }
    }
}
