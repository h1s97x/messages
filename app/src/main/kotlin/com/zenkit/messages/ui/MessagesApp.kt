package com.zenkit.messages.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenkit.messages.domain.format.ConversationDisplay
import com.zenkit.messages.permissions.MessagesPermissions
import com.zenkit.messages.ui.components.MessagesIcon
import com.zenkit.messages.ui.components.MessagesIconKind
import com.zenkit.messages.ui.screen.ChatScreen
import com.zenkit.messages.ui.screen.ConversationListScreen
import com.zenkit.messages.ui.screen.PermissionCheckingScreen
import com.zenkit.messages.ui.screen.PermissionScreen
import com.zenkit.messages.ui.theme.LocalMessagesPalette
import com.zenkit.messages.ui.theme.MessagesShapes

@Composable
fun MessagesApp(viewModel: MessagesViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val palette = LocalMessagesPalette.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        viewModel.onPermissionResult()
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is MessagesEvent.Message -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(event.text)
                }
                MessagesEvent.RequestPermission -> {
                    runCatching { permissionLauncher.launch(MessagesPermissions.ALL) }
                }
            }
        }
    }

    val granted = state.permission == PermissionUiState.GRANTED
    BackHandler(enabled = granted && state.screen == MessagesScreen.CHAT && state.chat != null) {
        viewModel.closeChat()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        when (state.permission) {
            PermissionUiState.CHECKING -> PermissionCheckingScreen()
            PermissionUiState.ONBOARDING, PermissionUiState.DENIED -> PermissionScreen(
                mode = state.permission,
                onAllow = viewModel::requestPermission,
                onOpenSettings = { MessagesPermissions.openAppSettings(context) },
            )
            PermissionUiState.GRANTED -> {
                val chat = state.chat
                if (state.screen == MessagesScreen.CHAT && chat != null) {
                    ChatScreen(chat = chat, viewModel = viewModel)
                } else {
                    ConversationListScreen(state = state, viewModel = viewModel)
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 84.dp),
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = RoundedCornerShape(16.dp),
                containerColor = palette.text,
                contentColor = palette.surface,
                actionColor = palette.accent,
                dismissActionContentColor = palette.muted,
            )
        }
    }

    state.actionSheet?.let { target ->
        ActionSheetDialog(
            target = target,
            onCopy = viewModel::copyActionSheetTarget,
            onDelete = viewModel::requestDeleteActionSheetTarget,
            onDismiss = viewModel::dismissActionSheet,
        )
    }

    state.confirm?.let { dialog ->
        ConfirmDialog(
            dialog = dialog,
            onConfirm = viewModel::confirmDialog,
            onDismiss = viewModel::cancelDialog,
        )
    }
}

@Composable
private fun ActionSheetDialog(
    target: LongPressTarget,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val title: String
    val subtitle: String
    when (target) {
        is LongPressTarget.Conversation -> {
            val conversation = target.conversation
            title = ConversationDisplay.title(conversation.address, conversation.contactName)
            subtitle = conversation.snippet
        }
        is LongPressTarget.MessageItem -> {
            val message = target.message
            title = ConversationDisplay.title(message.address, null)
            subtitle = ConversationDisplay.snippet(message.body)
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(palette.surface),
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
            ActionSheetRow(icon = MessagesIconKind.Copy, label = "复制内容", tint = palette.text, onClick = onCopy)
            ActionSheetRow(icon = MessagesIconKind.Delete, label = "删除", tint = palette.danger, onClick = onDelete)
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
            ActionSheetRow(icon = null, label = "取消", tint = palette.muted, centered = true, onClick = onDismiss)
        }
    }
}

@Composable
private fun ActionSheetRow(
    icon: MessagesIconKind?,
    label: String,
    tint: Color,
    centered: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
    ) {
        if (icon != null) {
            MessagesIcon(kind = icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = tint)
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = tint,
        )
    }
}

@Composable
private fun ConfirmDialog(
    dialog: ConfirmDialogState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        titleContentColor = palette.text,
        textContentColor = palette.muted,
        title = {
            Text(text = dialog.title, style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Text(text = dialog.description, style = MaterialTheme.typography.bodyMedium)
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = dialog.confirmLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (dialog.destructive) palette.danger else palette.onAccentSoft,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消", style = MaterialTheme.typography.labelLarge, color = palette.muted)
            }
        },
    )
}
