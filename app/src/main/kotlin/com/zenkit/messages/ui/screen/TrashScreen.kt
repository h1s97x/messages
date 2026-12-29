package com.zenkit.messages.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.messages.domain.format.ConversationDisplay
import com.zenkit.messages.domain.time.MessageTime
import com.zenkit.messages.domain.trash.DeletedSms
import com.zenkit.messages.domain.trash.RecentlyDeletedRules
import com.zenkit.messages.ui.MessagesUiState
import com.zenkit.messages.ui.MessagesViewModel
import com.zenkit.messages.ui.components.MessagesIconKind
import com.zenkit.messages.ui.theme.LocalMessagesPalette
import java.time.ZoneId

@Composable
fun TrashScreen(state: MessagesUiState, viewModel: MessagesViewModel) {
    val palette = LocalMessagesPalette.current
    val zone = remember { ZoneId.systemDefault() }
    val now = remember(state.trash) { System.currentTimeMillis() }
    BackHandler { viewModel.closeTrash() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        ZenTopBar(
            title = "最近删除",
            subtitle = "短信保留 ${RecentlyDeletedRules.RETENTION_DAYS} 天，到期自动彻底删除",
            onBack = viewModel::closeTrash,
            actions = {
                if (state.trash.isNotEmpty()) {
                    SmallPill(
                        label = "清空",
                        container = palette.dangerSoft,
                        content = palette.danger,
                        onClick = viewModel::requestClearTrash,
                    )
                }
            },
        )

        if (state.trash.isEmpty()) {
            ListCenteredState {
                StateBadge(MessagesIconKind.Delete)
                Spacer(Modifier.height(16.dp))
                Text("最近删除是空的", style = MaterialTheme.typography.titleMedium, color = palette.text)
                Spacer(Modifier.height(6.dp))
                Text(
                    "左滑删除或长按删除的短信会先移到这里，\n${RecentlyDeletedRules.RETENTION_DAYS} 天内可随时恢复。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp),
            ) {
                items(
                    items = state.trash,
                    key = { "${it.id}-${it.deletedAt}-${it.localOnly}-${it.date}" },
                ) { item ->
                    TrashRow(
                        item = item,
                        timeLabel = MessageTime.listLabel(item.date, now, zone),
                        remainingDays = RecentlyDeletedRules.remainingDays(item, now),
                        onRestore = { viewModel.restoreTrashItem(item) },
                        onDelete = { viewModel.deleteTrashItemPermanently(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TrashRow(
    item: DeletedSms,
    timeLabel: String,
    remainingDays: Int,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val title = ConversationDisplay.title(item.address, item.contactName)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surface)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.SemiBold,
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
                color = palette.muted,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = ConversationDisplay.snippet(item.body),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = palette.muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = buildString {
                    if (item.localOnly) append("本地记录 · ")
                    append("剩余 $remainingDays 天")
                },
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                modifier = Modifier.weight(1f),
            )
            SmallPill(
                label = "恢复",
                container = palette.accentSoft,
                content = palette.onAccentSoft,
                onClick = onRestore,
            )
            Spacer(Modifier.width(8.dp))
            SmallPill(
                label = "彻底删除",
                container = palette.surfaceAlt,
                content = palette.danger,
                onClick = onDelete,
            )
        }
    }
}
