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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.zenkit.messages.domain.contacts.ContactSearch
import com.zenkit.messages.domain.format.ConversationDisplay
import com.zenkit.messages.domain.sms.VerificationCode
import com.zenkit.messages.permissions.MessagesPermissions
import kotlinx.coroutines.launch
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
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // 退场动画期间保留上一帧的会话数据，避免内容瞬间空白
    var lastChat by remember { mutableStateOf<ChatUiState?>(null) }
    SideEffect {
        state.chat?.let { lastChat = it }
    }

    fun showSnack(text: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(text)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        viewModel.onPermissionResult()
    }
    val optionalLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        viewModel.onPermissionResult()
    }
    var optionalPrompted by remember { mutableStateOf(false) }
    LaunchedEffect(state.permission, state.isDefaultSms) {
        if (state.permission == PermissionUiState.GRANTED && !optionalPrompted) {
            val missing = MessagesPermissions.missingOptional(context)
            if (missing.isNotEmpty()) {
                optionalPrompted = true
                runCatching { optionalLauncher.launch(missing) }
            }
        }
    }
    val defaultSmsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { _ ->
        viewModel.onResume()
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is MessagesEvent.Message -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(event.text)
                }
                MessagesEvent.RequestPermission -> {
                    runCatching { permissionLauncher.launch(MessagesPermissions.CORE) }
                }
                MessagesEvent.RequestDefaultSms -> {
                    val intent = MessagesPermissions.createRequestDefaultSmsIntent(context)
                    if (intent == null) {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar("当前系统不支持设置默认短信应用")
                    } else {
                        runCatching { defaultSmsLauncher.launch(intent) }.onFailure {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar("无法打开默认短信设置")
                        }
                    }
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
                onOpenSettings = {
                    if (!MessagesPermissions.openAppSettings(context)) showSnack("无法打开系统设置")
                },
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
                        AppRoute.CHAT -> chatForDisplay?.let {
                            ChatScreen(
                                chat = it,
                                recentRecipients = state.recentRecipients,
                                simOptions = state.simOptions,
                                selectedSimId = state.selectedSimId,
                                viewModel = viewModel,
                            )
                        }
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
        pinned = (state.actionSheet as? LongPressTarget.Conversation)
            ?.let { viewModel.isPinned(it.conversation.address) } ?: false,
        onCopy = viewModel::copyActionSheetTarget,
        onCopyCode = viewModel::copyActionSheetCode,
        onResend = {
            (state.actionSheet as? LongPressTarget.MessageItem)?.let { viewModel.resendMessage(it.message) }
        },
        onTogglePin = {
            (state.actionSheet as? LongPressTarget.Conversation)?.let { viewModel.togglePin(it.conversation) }
        },
        onDelete = viewModel::requestDeleteActionSheetTarget,
        onDismiss = viewModel::dismissActionSheet,
    )

    if (state.contactPickerOpen) {
        ContactPickerDialog(state = state, viewModel = viewModel)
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
private fun ContactPickerDialog(state: MessagesUiState, viewModel: MessagesViewModel) {
    val palette = LocalMessagesPalette.current
    val filtered = remember(state.contacts, state.contactQuery) {
        ContactSearch.filter(state.contacts, state.contactQuery, limit = 60)
    }
    Dialog(
        onDismissRequest = viewModel::closeContactPicker,
        properties = DialogProperties(usePlatformDefaultWidth = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(palette.surface)
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Text(
                text = "选择联系人",
                style = MaterialTheme.typography.titleMedium,
                color = palette.text,
            )
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MessagesShapes.Pill)
                    .background(palette.surfaceAlt)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                if (state.contactQuery.isEmpty()) {
                    Text(
                        text = "搜索姓名或号码",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.muted,
                    )
                }
                BasicTextField(
                    value = state.contactQuery,
                    onValueChange = viewModel::onContactQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.text),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(10.dp))
            when {
                state.contactsLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = palette.accent, strokeWidth = 2.5.dp, modifier = Modifier.size(24.dp))
                    }
                }

                filtered.isEmpty() -> {
                    Text(
                        text = if (!MessagesPermissions.hasContacts(LocalContext.current)) {
                            "未授予联系人权限，可在系统设置中开启"
                        } else if (state.contacts.isEmpty()) {
                            "通讯录中没有联系人"
                        } else {
                            "没有匹配的联系人"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.muted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                    )
                }

                else -> {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(filtered, key = { "${it.name}-${it.number}" }) { contact ->
                            val interaction = remember { MutableInteractionSource() }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pressScale(interaction, pressedScale = 0.97f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = LocalIndication.current,
                                    ) { viewModel.pickContact(contact) }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = contact.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = palette.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = contact.number,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                DialogActionButton(
                    label = "关闭",
                    container = palette.surfaceAlt,
                    content = palette.text,
                    onClick = viewModel::closeContactPicker,
                )
            }
        }
    }
}

/**
 * 长按操作面板：底部弹出，带遮罩淡入与面板上滑 / 下滑退出动画。
 * 目标被清除后保留 [displayed] 直到退场动画结束。
 */
@Composable
private fun ActionSheetHost(
    target: LongPressTarget?,
    pinned: Boolean,
    onCopy: () -> Unit,
    onCopyCode: () -> Unit,
    onResend: () -> Unit,
    onTogglePin: () -> Unit,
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
                pinned = pinned,
                onCopy = onCopy,
                onCopyCode = onCopyCode,
                onResend = onResend,
                onTogglePin = onTogglePin,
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
    pinned: Boolean,
    onCopy: () -> Unit,
    onCopyCode: () -> Unit,
    onResend: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    val title: String
    val subtitle: String
    val verificationCode: String?
    val resendable: Boolean
    when (target) {
        is LongPressTarget.Conversation -> {
            val conversation = target.conversation
            title = ConversationDisplay.title(conversation.address, conversation.contactName)
            subtitle = conversation.snippet
            verificationCode = null
            resendable = false
        }
        is LongPressTarget.MessageItem -> {
            val message = target.message
            title = ConversationDisplay.title(message.address, null)
            subtitle = ConversationDisplay.snippet(message.body)
            verificationCode = VerificationCode.extract(message.body)
            resendable = message.isFailed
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
        if (verificationCode != null) {
            ActionSheetRow(
                icon = MessagesIconKind.Check,
                label = "复制验证码 $verificationCode",
                tint = palette.text,
                iconTint = palette.onAccentSoft,
                iconBackground = palette.accentSoft,
                onClick = {
                    haptics.tick()
                    onCopyCode()
                },
            )
        }
        if (resendable) {
            ActionSheetRow(
                icon = MessagesIconKind.Refresh,
                label = "重新发送",
                tint = palette.text,
                iconTint = palette.onAccentSoft,
                iconBackground = palette.accentSoft,
                onClick = {
                    haptics.tick()
                    onResend()
                },
            )
        }
        if (target is LongPressTarget.Conversation) {
            ActionSheetRow(
                icon = MessagesIconKind.Check,
                label = if (pinned) "取消置顶" else "置顶会话",
                tint = palette.text,
                iconTint = palette.onAccentSoft,
                iconBackground = palette.accentSoft,
                onClick = {
                    haptics.tick()
                    onTogglePin()
                },
            )
        }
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
