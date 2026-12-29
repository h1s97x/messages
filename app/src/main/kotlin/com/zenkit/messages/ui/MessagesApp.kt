package com.zenkit.messages.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenkit.messages.domain.format.ConversationDisplay
import com.zenkit.messages.permissions.MessagesPermissions
import com.zenkit.messages.ui.components.MessagesIcon
import com.zenkit.messages.ui.components.MessagesIconKind
import com.zenkit.messages.ui.components.pressScale
import com.zenkit.messages.ui.components.rememberMessagesHaptics
import com.zenkit.messages.ui.screen.ChatScreen
import com.zenkit.messages.ui.screen.ConversationListScreen
import com.zenkit.messages.ui.screen.PermissionCheckingScreen
import com.zenkit.messages.ui.screen.PermissionScreen
import com.zenkit.messages.ui.theme.LocalMessagesPalette
import com.zenkit.messages.ui.theme.MessagesShapes
import kotlinx.coroutines.delay

private enum class AppRoute { LIST, CHAT }

@Composable
fun MessagesApp(viewModel: MessagesViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val palette = LocalMessagesPalette.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    // 退场动画期间保留上一帧的会话数据，避免内容瞬间空白
    var lastChat by remember { mutableStateOf<ChatUiState?>(null) }
    SideEffect {
        state.chat?.let { lastChat = it }
    }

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
                val route = if (state.screen == MessagesScreen.CHAT && state.chat != null) {
                    AppRoute.CHAT
                } else {
                    AppRoute.LIST
                }
                val chatForDisplay = state.chat ?: lastChat
                AnimatedContent(
                    targetState = route,
                    transitionSpec = {
                        val transform = when {
                            // 进入聊天页：自右侧推入
                            targetState == AppRoute.CHAT -> {
                                (slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { full -> full } +
                                    fadeIn(tween(160))) togetherWith
                                    (slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { full -> -full / 4 } +
                                        fadeOut(tween(300)))
                            }
                            // 返回会话列表：聊天页向右滑出
                            initialState == AppRoute.CHAT -> {
                                (slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { full -> -full / 4 } +
                                    fadeIn(tween(300))) togetherWith
                                    (slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { full -> full } +
                                        fadeOut(tween(220)))
                            }
                            else -> fadeIn(tween(200)) togetherWith fadeOut(tween(160))
                        }
                        // 返回列表时聊天页留在上层向右滑出；进入聊天页时新页在上层
                        transform.apply {
                            targetContentZIndex = if (targetState == AppRoute.LIST && initialState == AppRoute.CHAT) -1f else 1f
                        }
                    },
                    label = "appRoute",
                ) { target ->
                    when (target) {
                        AppRoute.LIST -> ConversationListScreen(state = state, viewModel = viewModel)
                        AppRoute.CHAT -> chatForDisplay?.let { ChatScreen(chat = it, viewModel = viewModel) }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 88.dp),
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = RoundedCornerShape(18.dp),
                containerColor = if (palette.isDark) palette.surfaceAlt else palette.text,
                contentColor = if (palette.isDark) palette.text else palette.surface,
                actionColor = palette.accent,
                dismissActionContentColor = palette.muted,
            )
        }
    }

    ActionSheetHost(
        target = state.actionSheet,
        onCopy = viewModel::copyActionSheetTarget,
        onDelete = viewModel::requestDeleteActionSheetTarget,
        onDismiss = viewModel::dismissActionSheet,
    )

    state.confirm?.let { dialog ->
        ConfirmDialog(
            dialog = dialog,
            onConfirm = viewModel::confirmDialog,
            onDismiss = viewModel::cancelDialog,
        )
    }
}

/**
 * 长按操作面板：底部弹出，带遮罩淡入与面板上滑 / 下滑退出动画。
 * 目标被清除后保留 [displayed] 直到退场动画结束。
 */
@Composable
private fun ActionSheetHost(
    target: LongPressTarget?,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var displayed by remember { mutableStateOf<LongPressTarget?>(target) }
    var shown by remember { mutableStateOf(target != null) }
    LaunchedEffect(target) {
        if (target != null) {
            displayed = target
            shown = true
        } else if (displayed != null) {
            shown = false
            delay(200)
            displayed = null
        }
    }
    val current = displayed ?: return
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = if (shown) {
            spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
        } else {
            tween(180, easing = FastOutSlowInEasing)
        },
        label = "actionSheetProgress",
    )
    val palette = LocalMessagesPalette.current
    val scrimInteraction = remember { MutableInteractionSource() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = progress.coerceIn(0f, 1f) }
                    .background(palette.scrim)
                    .clickable(
                        interactionSource = scrimInteraction,
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
            ActionSheetPanel(
                target = current,
                onCopy = onCopy,
                onDelete = onDelete,
                onDismiss = onDismiss,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = (1f - progress) * size.height
                    },
            )
        }
    }
}

@Composable
private fun ActionSheetPanel(
    target: LongPressTarget,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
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
    Column(
        modifier = modifier
            .clip(MessagesShapes.Sheet)
            .background(palette.surface)
            .navigationBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 4.dp)
                    .clip(MessagesShapes.Pill)
                    .background(palette.surfaceAlt),
            )
        }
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
        ActionSheetRow(
            icon = MessagesIconKind.Copy,
            label = "复制内容",
            tint = palette.text,
            iconTint = palette.onAccentSoft,
            iconBackground = palette.accentSoft,
            onClick = {
                haptics.tick()
                onCopy()
            },
        )
        ActionSheetRow(
            icon = MessagesIconKind.Delete,
            label = "删除",
            tint = palette.danger,
            iconTint = palette.danger,
            iconBackground = palette.dangerSoft,
            onClick = {
                haptics.longPress()
                onDelete()
            },
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.hairline))
        ActionSheetRow(
            icon = null,
            label = "取消",
            tint = palette.muted,
            iconTint = palette.muted,
            iconBackground = palette.surfaceAlt,
            centered = true,
            onClick = {
                haptics.tick()
                onDismiss()
            },
        )
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun ActionSheetRow(
    icon: MessagesIconKind?,
    label: String,
    tint: Color,
    iconTint: Color,
    iconBackground: Color,
    centered: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .pressScale(interaction, pressedScale = 0.98f)
            .clip(MessagesShapes.Control)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(iconBackground),
                contentAlignment = Alignment.Center,
            ) {
                MessagesIcon(kind = icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = iconTint)
            }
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
    val haptics = rememberMessagesHaptics()
    val iconInfo: Triple<MessagesIconKind, Color, Color> = when (dialog.action) {
        ConfirmAction.DELETE_CONVERSATION, ConfirmAction.DELETE_MESSAGE ->
            Triple(MessagesIconKind.Delete, palette.dangerSoft, palette.danger)
        ConfirmAction.DISCARD_CHAT ->
            Triple(MessagesIconKind.Close, palette.dangerSoft, palette.danger)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = palette.surface,
        titleContentColor = palette.text,
        textContentColor = palette.muted,
        icon = {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(iconInfo.second),
                contentAlignment = Alignment.Center,
            ) {
                MessagesIcon(
                    kind = iconInfo.first,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = iconInfo.third,
                    strokeWidth = 2.dp,
                )
            }
        },
        title = {
            Text(text = dialog.title, style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Text(text = dialog.description, style = MaterialTheme.typography.bodyMedium)
        },
        confirmButton = {
            DialogActionButton(
                label = dialog.confirmLabel,
                container = if (dialog.destructive) palette.danger else palette.accent,
                content = if (dialog.destructive) palette.onDanger else palette.onAccent,
                onClick = {
                    if (dialog.destructive) haptics.reject() else haptics.confirm()
                    onConfirm()
                },
            )
        },
        dismissButton = {
            DialogActionButton(
                label = "取消",
                container = palette.surfaceAlt,
                content = palette.text,
                onClick = {
                    haptics.tick()
                    onDismiss()
                },
            )
        },
    )
}

@Composable
private fun DialogActionButton(
    label: String,
    container: Color,
    content: Color,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .pressScale(interaction, pressedScale = 0.94f)
            .clip(MessagesShapes.Pill)
            .background(container)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 22.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = content)
    }
}
