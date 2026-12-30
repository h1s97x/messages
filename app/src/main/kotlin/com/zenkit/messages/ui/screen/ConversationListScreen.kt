package com.zenkit.messages.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.messages.domain.classify.MessageCategory
import com.zenkit.messages.domain.classify.NotificationGroup
import com.zenkit.messages.domain.classify.NotificationKind
import com.zenkit.messages.domain.classify.OtpCodeEntry
import com.zenkit.messages.domain.favorite.FavoriteMessage
import com.zenkit.messages.domain.format.ConversationDisplay
import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.model.MessageSearchHit
import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.time.MessageTime
import com.zenkit.messages.ui.ConversationOrder
import com.zenkit.messages.ui.ConversationSelection
import com.zenkit.messages.ui.ListTab
import com.zenkit.messages.ui.MessagesUiState
import com.zenkit.messages.ui.MessagesViewModel
import com.zenkit.messages.ui.PermissionUiState
import com.zenkit.messages.ui.SentOverlay
import com.zenkit.messages.ui.components.ConversationAvatar
import com.zenkit.messages.ui.components.MessagesIcon
import com.zenkit.messages.ui.components.MessagesIconKind
import com.zenkit.messages.ui.components.pressScale
import com.zenkit.messages.ui.components.rememberMessagesHaptics
import com.zenkit.messages.ui.theme.LocalMessagesPalette
import com.zenkit.messages.ui.theme.MessagesShapes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId

private enum class ListHeaderMode { TITLE, SEARCH, ARCHIVE, FAVORITES }

private enum class ListContentState {
    LOADING,
    ERROR,
    EMPTY,
    EMPTY_MESSAGES,
    EMPTY_NOTIFICATIONS,
    EMPTY_ARCHIVED,
    EMPTY_FAVORITES,
    RESULTS,
    LIST,
}

private fun conversationKey(conversation: ConversationSummary): String =
    conversation.threadId?.let { "thread-$it" } ?: "address-${conversation.address}-${conversation.date}"

private fun groupedShape(index: Int, count: Int): Shape = RoundedCornerShape(
    topStart = if (index == 0) 20.dp else 4.dp,
    topEnd = if (index == 0) 20.dp else 4.dp,
    bottomStart = if (index == count - 1) 20.dp else 4.dp,
    bottomEnd = if (index == count - 1) 20.dp else 4.dp,
)

@Composable
fun ConversationListScreen(state: MessagesUiState, viewModel: MessagesViewModel) {
    val palette = LocalMessagesPalette.current
    val keyboard = LocalSoftwareKeyboardController.current
    val haptics = rememberMessagesHaptics()
    var searching by rememberSaveable { mutableStateOf(false) }
    val zone = remember { ZoneId.systemDefault() }
    val now = remember(state.conversations) { System.currentTimeMillis() }
    val listState = rememberLazyListState()

    val closeSearch: () -> Unit = {
        searching = false
        viewModel.clearQuery()
        keyboard?.hide()
    }

    BackHandler(enabled = state.selectionMode) { viewModel.cancelSelection() }
    BackHandler(enabled = !state.selectionMode && state.viewingFavorites) { viewModel.closeFavorites() }
    BackHandler(enabled = !state.selectionMode && !state.viewingFavorites && state.viewingArchived) { viewModel.closeArchive() }
    BackHandler(enabled = !state.selectionMode && !state.viewingFavorites && !state.viewingArchived && searching) { closeSearch() }
    LaunchedEffect(searching) {
        if (!searching && state.query.isNotEmpty()) viewModel.clearQuery()
    }

    val collapsed by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 36
        }
    }
    val headerMode = when {
        state.viewingFavorites && !state.selectionMode -> ListHeaderMode.FAVORITES
        state.viewingArchived && !state.selectionMode -> ListHeaderMode.ARCHIVE
        searching && !state.selectionMode -> ListHeaderMode.SEARCH
        else -> ListHeaderMode.TITLE
    }

    // 会话内只播放一次入场动效的已出现会话 key（普通集合，避免触发额外重组）
    val animatedIds = remember { hashSetOf<String>() }
    var fabShown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { fabShown = true }
    val showTabs = state.settings.splitTabs &&
        !searching &&
        state.permission == PermissionUiState.GRANTED &&
        !state.selectionMode &&
        !state.viewingArchived &&
        !state.viewingFavorites
    val fabBottomPadding by animateDpAsState(
        targetValue = if (showTabs) 92.dp else 20.dp,
        animationSpec = tween(220),
        label = "fabBottomPadding",
    )
    val selectionList = when {
        state.viewingFavorites -> emptyList()
        state.viewingArchived -> state.archivedConversations
        state.settings.splitTabs && state.listTab == ListTab.NOTIFICATIONS -> state.notificationGroups.map { it.latest }
        state.settings.splitTabs && state.listTab == ListTab.MESSAGES -> state.messageConversations
        else -> state.conversations
    }
    val selectionKeys = ConversationSelection.keysOf(selectionList)
    val selectedConversations = (state.conversations + state.archivedConversations).filter {
        ConversationSelection.keyOf(it.address) in state.selectedConversationKeys
    }
    val selectedAllNotifications = selectedConversations.isNotEmpty() && selectedConversations.all { conversation ->
        state.categoryOverrides.categoryFor(
            conversation.address,
            conversation.snippet,
            conversation.contactName,
            conversation.latestMessageId,
        ) == MessageCategory.NOTIFICATION
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp),
            ) {
                if (state.selectionMode) {
                    SelectionHeader(
                        selectedCount = state.selectedConversationKeys.size,
                        allSelected = ConversationSelection.allSelected(state.selectedConversationKeys, selectionKeys),
                        hasItems = selectionKeys.isNotEmpty(),
                        onCancel = {
                            haptics.tick()
                            viewModel.cancelSelection()
                        },
                        onToggleAll = {
                            haptics.tick()
                            viewModel.toggleSelectAll()
                        },
                    )
                } else {
                    AnimatedContent(
                        targetState = headerMode,
                        transitionSpec = {
                            (fadeIn(tween(180)) + slideInVertically(tween(220, easing = FastOutSlowInEasing)) { -it / 5 }) togetherWith
                                (fadeOut(tween(120)) + slideOutVertically(tween(160)) { -it / 6 })
                        },
                        label = "listHeader",
                    ) { mode ->
                        when (mode) {
                            ListHeaderMode.TITLE -> TitleHeader(
                                totalCount = state.totalCount,
                                unreadCount = state.unreadCount,
                                collapsed = collapsed,
                                onRefresh = {
                                    haptics.tick()
                                    viewModel.refresh()
                                },
                                onSearch = {
                                    haptics.tick()
                                    searching = true
                                },
                                onSettings = {
                                    haptics.tick()
                                    viewModel.openSettings()
                                },
                            )

                            ListHeaderMode.SEARCH -> SearchHeader(
                                query = state.query,
                                onQueryChange = viewModel::onQueryChange,
                                onClose = closeSearch,
                            )

                            ListHeaderMode.ARCHIVE -> ArchiveTitleHeader(
                                count = state.archivedConversations.size,
                                collapsed = collapsed,
                                onBack = {
                                    haptics.tick()
                                    viewModel.closeArchive()
                                },
                            )

                            ListHeaderMode.FAVORITES -> FavoritesTitleHeader(
                                count = state.favorites.size,
                                collapsed = collapsed,
                                onBack = {
                                    haptics.tick()
                                    viewModel.closeFavorites()
                                },
                            )
                        }
                    }
                }

                val dividerAlpha by animateFloatAsState(
                    targetValue = if (collapsed && !searching && !state.selectionMode) 1f else 0f,
                    animationSpec = tween(200),
                    label = "headerDivider",
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp)
                        .height(1.dp)
                        .graphicsLayer { alpha = dividerAlpha }
                        .background(palette.hairline),
                )
            }

            if (!state.isDefaultSms &&
                !searching &&
                !state.selectionMode &&
                !state.viewingArchived &&
                !state.viewingFavorites &&
                state.permission == com.zenkit.messages.ui.PermissionUiState.GRANTED
            ) {
                DefaultSmsBanner(
                    onSetDefault = {
                        haptics.tick()
                        viewModel.requestDefaultSms()
                    },
                )
            }

            if (!state.viewingArchived &&
                !state.viewingFavorites &&
                !state.selectionMode &&
                !searching &&
                state.archivedConversations.isNotEmpty() &&
                state.permission == com.zenkit.messages.ui.PermissionUiState.GRANTED
            ) {
                ArchivedBar(
                    count = state.archivedConversations.size,
                    onClick = {
                        haptics.tick()
                        viewModel.openArchive()
                    },
                )
            }

            if (!state.viewingArchived &&
                !state.viewingFavorites &&
                !state.selectionMode &&
                !searching &&
                state.favorites.isNotEmpty() &&
                state.permission == com.zenkit.messages.ui.PermissionUiState.GRANTED
            ) {
                FavoritesBar(
                    count = state.favorites.size,
                    onClick = {
                        haptics.tick()
                        viewModel.openFavorites()
                    },
                )
            }

            val splitTabs = state.settings.splitTabs
            val swipeEnabled = state.settings.swipeDelete && !state.selectionMode
            val contentState = when {
                state.viewingFavorites && state.favorites.isEmpty() -> ListContentState.EMPTY_FAVORITES
                state.viewingFavorites -> ListContentState.LIST
                state.loading && state.conversations.isEmpty() && state.archivedConversations.isEmpty() ->
                    ListContentState.LOADING
                state.error != null && state.conversations.isEmpty() && state.archivedConversations.isEmpty() ->
                    ListContentState.ERROR
                state.viewingArchived && state.archivedConversations.isEmpty() -> ListContentState.EMPTY_ARCHIVED
                state.queryActive && !state.viewingArchived -> ListContentState.RESULTS
                splitTabs && state.listTab == ListTab.MESSAGES && state.messageConversations.isEmpty() ->
                    ListContentState.EMPTY_MESSAGES
                splitTabs && state.listTab == ListTab.NOTIFICATIONS && state.notificationGroups.isEmpty() ->
                    ListContentState.EMPTY_NOTIFICATIONS
                !state.viewingArchived && !splitTabs && state.conversations.isEmpty() -> ListContentState.EMPTY
                else -> ListContentState.LIST
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                AnimatedContent(
                    targetState = contentState,
                    transitionSpec = {
                        fadeIn(tween(240)) togetherWith fadeOut(tween(140))
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "listContent",
                ) { target ->
                    Box(Modifier.fillMaxSize()) {
                        when (target) {
                            ListContentState.LOADING -> LoadingSkeleton()

                            ListContentState.ERROR -> ListCenteredState {
                                StateBadge(MessagesIconKind.Message)
                                Spacer(Modifier.height(16.dp))
                                Text("读取短信失败", style = MaterialTheme.typography.titleMedium, color = palette.text)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = state.error ?: "请稍后重试",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.muted,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(20.dp))
                                PillButton(label = "重试", primary = true, icon = MessagesIconKind.Refresh, onClick = viewModel::refresh)
                            }

                            ListContentState.EMPTY -> ListCenteredState {
                                StateBadge(MessagesIconKind.Message)
                                Spacer(Modifier.height(16.dp))
                                Text("还没有短信", style = MaterialTheme.typography.titleMedium, color = palette.text)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "点击右下角 + 新建短信，\n收到的系统短信也会显示在这里。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.muted,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(20.dp))
                                PillButton(label = "新建短信", primary = true, icon = MessagesIconKind.Plus, onClick = viewModel::startNewChat)
                            }

                            ListContentState.EMPTY_MESSAGES -> ListCenteredState {
                                StateBadge(MessagesIconKind.Message)
                                Spacer(Modifier.height(16.dp))
                                Text("暂无消息", style = MaterialTheme.typography.titleMedium, color = palette.text)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "联系人发来的短信会显示在这里，\n验证码、账单、提醒等已归类到「通知」页。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.muted,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(20.dp))
                                PillButton(label = "新建短信", primary = true, icon = MessagesIconKind.Plus, onClick = viewModel::startNewChat)
                            }

                            ListContentState.EMPTY_NOTIFICATIONS -> ListCenteredState {
                                StateBadge(MessagesIconKind.Bell)
                                Spacer(Modifier.height(16.dp))
                                Text("暂无通知", style = MaterialTheme.typography.titleMedium, color = palette.text)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "验证码、账单、提醒等服务短信\n会按发送方归类显示在这里。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.muted,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(20.dp))
                                PillButton(
                                    label = "查看消息",
                                    primary = false,
                                    icon = MessagesIconKind.Message,
                                    onClick = { viewModel.selectListTab(ListTab.MESSAGES) },
                                )
                            }

                            ListContentState.EMPTY_ARCHIVED -> ListCenteredState {
                                StateBadge(MessagesIconKind.Archive)
                                Spacer(Modifier.height(16.dp))
                                Text("暂无归档会话", style = MaterialTheme.typography.titleMedium, color = palette.text)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "长按会话或进入多选后，\n可将不常用的会话归档到这里。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.muted,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(20.dp))
                                PillButton(
                                    label = "返回短信",
                                    primary = false,
                                    icon = MessagesIconKind.Back,
                                    onClick = viewModel::closeArchive,
                                )
                            }

                            ListContentState.RESULTS -> SearchResults(state = state, zone = zone, now = now, viewModel = viewModel)

                            ListContentState.EMPTY_FAVORITES -> ListCenteredState {
                                StateBadge(MessagesIconKind.Star)
                                Spacer(Modifier.height(16.dp))
                                Text("暂无收藏短信", style = MaterialTheme.typography.titleMedium, color = palette.text)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "长按短信选择「收藏短信」，\n收藏内容仅保存在本应用本地。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.muted,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(20.dp))
                                PillButton(
                                    label = "返回短信",
                                    primary = false,
                                    icon = MessagesIconKind.Back,
                                    onClick = viewModel::closeFavorites,
                                )
                            }

                            ListContentState.LIST -> {
                                if (state.viewingFavorites) {
                                    FavoriteList(
                                        favorites = state.favorites,
                                        conversations = state.conversations + state.archivedConversations,
                                        zone = zone,
                                        now = now,
                                        viewModel = viewModel,
                                    )
                                } else {
                                    val showNotificationGroups = splitTabs && state.listTab == ListTab.NOTIFICATIONS && !state.viewingArchived
                                    val conversations = when {
                                        state.viewingArchived -> state.archivedConversations
                                        splitTabs && state.listTab == ListTab.MESSAGES -> state.messageConversations
                                        else -> state.conversations
                                    }
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(top = 4.dp, bottom = 120.dp),
                                    ) {
                                        if (showNotificationGroups) {
                                            if (!state.selectionMode && state.latestOtp != null) {
                                                val otp = state.latestOtp
                                                item(key = "otp-card") {
                                                    OtpCard(
                                                        entry = otp,
                                                        timeLabel = MessageTime.listLabel(otp.date, now, zone),
                                                        onClick = { viewModel.copyOtpCode(otp) },
                                                    )
                                                }
                                            }
                                            item(key = "notification-filters") {
                                                NotificationFilterRow(
                                                    groups = state.notificationGroups,
                                                    selected = state.notificationFilter,
                                                    onSelect = { kind ->
                                                        haptics.tick()
                                                        viewModel.selectNotificationFilter(kind)
                                                    },
                                                )
                                            }
                                            val groups = state.visibleNotificationGroups
                                            if (groups.isEmpty()) {
                                                item(key = "notification-filter-empty") {
                                                    Text(
                                                        text = "该分类暂无通知",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = palette.muted,
                                                        textAlign = TextAlign.Center,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 20.dp, vertical = 40.dp),
                                                    )
                                                }
                                            }
                                            itemsIndexed(
                                                items = groups,
                                                key = { _, group -> "ng-${group.address}-${group.latest.threadId ?: group.latest.date}" },
                                            ) { index, group ->
                                                val key = "ng-${group.address}"
                                                NotificationGroupRow(
                                                    group = group,
                                                    timeLabel = MessageTime.listLabel(group.latest.date, now, zone),
                                                    shape = groupedShape(index, groups.size),
                                                    animateIn = animatedIds.add(key),
                                                    appearDelay = minOf(index, 8) * 26,
                                                    pinned = ConversationOrder.key(group.address) in state.pinnedKeys,
                                                    selectable = state.selectionMode,
                                                    selected = ConversationSelection.keyOf(group.address) in state.selectedConversationKeys,
                                                    onClick = {
                                                        if (state.selectionMode) {
                                                            viewModel.toggleSelection(group.latest)
                                                        } else {
                                                            viewModel.openNotificationGroup(group)
                                                        }
                                                    },
                                                    onLongClick = {
                                                        if (state.selectionMode) {
                                                            viewModel.toggleSelection(group.latest)
                                                        } else {
                                                            viewModel.onConversationLongPress(group.latest)
                                                        }
                                                    },
                                                )
                                            }
                                        } else {
                                            itemsIndexed(
                                                items = conversations,
                                                key = { _, conversation -> conversationKey(conversation) },
                                            ) { index, conversation ->
                                                val key = conversationKey(conversation)
                                                SwipeableConversationRow(
                                                    conversation = conversation,
                                                    timeLabel = MessageTime.listLabel(conversation.date, now, zone),
                                                    shape = groupedShape(index, conversations.size),
                                                    animateIn = animatedIds.add(key),
                                                    appearDelay = minOf(index, 8) * 26,
                                                    pinned = ConversationOrder.key(conversation.address) in state.pinnedKeys,
                                                    selectable = state.selectionMode,
                                                    selected = ConversationSelection.keyOf(conversation.address) in state.selectedConversationKeys,
                                                    swipeEnabled = swipeEnabled,
                                                    onClick = {
                                                        if (state.selectionMode) {
                                                            viewModel.toggleSelection(conversation)
                                                        } else {
                                                            viewModel.openConversation(conversation)
                                                        }
                                                    },
                                                    onLongClick = {
                                                        if (state.selectionMode) {
                                                            viewModel.toggleSelection(conversation)
                                                        } else {
                                                            viewModel.onConversationLongPress(conversation)
                                                        }
                                                    },
                                                    onSwipeDelete = { viewModel.swipeDeleteConversation(conversation) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showTabs,
            enter = fadeIn(tween(200)) + slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 2 },
            exit = fadeOut(tween(140)) + slideOutVertically(tween(180)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
        ) {
            BottomTabBar(
                selected = state.listTab,
                messageUnread = state.messageUnreadCount,
                notificationUnread = state.notificationUnreadCount,
                onSelect = { tab ->
                    haptics.tick()
                    viewModel.selectListTab(tab)
                },
            )
        }

        AnimatedVisibility(
            visible = fabShown && !state.selectionMode && !state.viewingArchived && !state.viewingFavorites,
            enter = scaleIn(
                spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
                initialScale = 0.6f,
            ) + fadeIn(tween(150)),
            exit = scaleOut(tween(160), targetScale = 0.7f) + fadeOut(tween(110)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = fabBottomPadding),
        ) {
            val interaction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .pressScale(interaction, pressedScale = 0.9f)
                    .shadow(
                        elevation = 12.dp,
                        shape = CircleShape,
                        ambientColor = palette.accent.copy(alpha = 0.45f),
                        spotColor = palette.accent.copy(alpha = 0.55f),
                    )
                    .clip(CircleShape)
                    .background(palette.accent)
                    .clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                    ) {
                        haptics.tick()
                        viewModel.startNewChat()
                    },
                contentAlignment = Alignment.Center,
            ) {
                MessagesIcon(
                    kind = MessagesIconKind.Plus,
                    contentDescription = "新建短信",
                    modifier = Modifier.size(26.dp),
                    tint = palette.onAccent,
                    strokeWidth = 2.4.dp,
                )
            }
        }

        AnimatedVisibility(
            visible = state.selectionMode,
            enter = fadeIn(tween(180)) + slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 2 },
            exit = fadeOut(tween(120)) + slideOutVertically(tween(160)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            SelectionActionBar(
                archived = state.viewingArchived,
                categoryLabel = if (selectedAllNotifications) "标为消息" else "标为通知",
                categoryIcon = if (selectedAllNotifications) MessagesIconKind.Message else MessagesIconKind.Bell,
                onRead = viewModel::markSelectedRead,
                onCategory = viewModel::toggleSelectedCategory,
                onArchive = viewModel::archiveSelected,
                onDelete = viewModel::requestDeleteSelected,
            )
        }
    }
}

@Composable
private fun TitleHeader(
    totalCount: Int,
    unreadCount: Int,
    collapsed: Boolean,
    onRefresh: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val topPadding by animateDpAsState(
        targetValue = if (collapsed) 4.dp else 10.dp,
        animationSpec = tween(220),
        label = "titleTopPadding",
    )
    val subtitleAlpha by animateFloatAsState(
        targetValue = if (collapsed) 0f else 1f,
        animationSpec = tween(200),
        label = "subtitleAlpha",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "短信",
                style = MaterialTheme.typography.headlineLarge,
                color = palette.text,
            )
            Text(
                text = "共 $totalCount 个会话 · $unreadCount 个未读",
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .graphicsLayer { alpha = subtitleAlpha },
            )
        }
        HeaderIconButton(
            icon = MessagesIconKind.Refresh,
            description = "刷新短信",
            onClick = onRefresh,
        )
        Spacer(Modifier.width(8.dp))
        HeaderIconButton(
            icon = MessagesIconKind.Search,
            description = "搜索短信",
            onClick = onSearch,
        )
        Spacer(Modifier.width(8.dp))
        HeaderIconButton(
            icon = MessagesIconKind.Settings,
            description = "打开设置",
            onClick = onSettings,
        )
    }
}

@Composable
private fun SelectionHeader(
    selectedCount: Int,
    allSelected: Boolean,
    hasItems: Boolean,
    onCancel: () -> Unit,
    onToggleAll: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "已选 $selectedCount 项",
            style = MaterialTheme.typography.titleLarge,
            color = palette.text,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        if (hasItems) {
            HeaderTextAction(
                label = if (allSelected) "取消全选" else "全选",
                tint = palette.onAccentSoft,
                onClick = onToggleAll,
            )
            Spacer(Modifier.width(8.dp))
        }
        HeaderTextAction(label = "取消", tint = palette.muted, onClick = onCancel)
    }
}

@Composable
private fun HeaderTextAction(
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .pressScale(interaction, pressedScale = 0.93f)
            .clip(MessagesShapes.Pill)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
    }
}

@Composable
private fun ArchiveTitleHeader(
    count: Int,
    collapsed: Boolean,
    onBack: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val topPadding by animateDpAsState(
        targetValue = if (collapsed) 4.dp else 10.dp,
        animationSpec = tween(220),
        label = "archiveTopPadding",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderIconButton(
            icon = MessagesIconKind.Back,
            description = "返回短信",
            onClick = onBack,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(text = "已归档", style = MaterialTheme.typography.headlineLarge, color = palette.text)
            Text(
                text = "共 $count 个会话",
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
    }
}

@Composable
private fun ArchivedBar(count: Int, onClick: () -> Unit) {
    val palette = LocalMessagesPalette.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .pressScale(interaction, pressedScale = 0.98f)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surface)
            .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MessagesIcon(
            kind = MessagesIconKind.Archive,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = palette.onAccentSoft,
            strokeWidth = 1.9.dp,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = "已归档 $count 个会话",
            style = MaterialTheme.typography.labelLarge,
            color = palette.text,
            modifier = Modifier.weight(1f),
        )
        MessagesIcon(
            kind = MessagesIconKind.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = palette.muted,
        )
    }
}

@Composable
private fun FavoritesTitleHeader(
    count: Int,
    collapsed: Boolean,
    onBack: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val topPadding by animateDpAsState(
        targetValue = if (collapsed) 4.dp else 10.dp,
        animationSpec = tween(220),
        label = "favoritesTopPadding",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderIconButton(
            icon = MessagesIconKind.Back,
            description = "返回短信",
            onClick = onBack,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(text = "收藏短信", style = MaterialTheme.typography.headlineLarge, color = palette.text)
            Text(
                text = "共 $count 条 · 仅保存在本机",
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
    }
}

@Composable
private fun FavoritesBar(count: Int, onClick: () -> Unit) {
    val palette = LocalMessagesPalette.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .pressScale(interaction, pressedScale = 0.98f)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surface)
            .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MessagesIcon(
            kind = MessagesIconKind.Star,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = palette.onAccentSoft,
            strokeWidth = 1.9.dp,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = "收藏短信 $count 条",
            style = MaterialTheme.typography.labelLarge,
            color = palette.text,
            modifier = Modifier.weight(1f),
        )
        MessagesIcon(
            kind = MessagesIconKind.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = palette.muted,
        )
    }
}

@Composable
private fun FavoriteList(
    favorites: List<FavoriteMessage>,
    conversations: List<ConversationSummary>,
    zone: ZoneId,
    now: Long,
    viewModel: MessagesViewModel,
) {
    val contactNames = remember(conversations) {
        val map = HashMap<String, String>()
        conversations.forEach { conversation ->
            val name = conversation.contactName?.trim().orEmpty()
            if (name.isNotEmpty()) map[SentOverlay.addressKey(conversation.address)] = name
        }
        map
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 120.dp),
    ) {
        itemsIndexed(
            items = favorites,
            key = { _, favorite -> favorite.key },
        ) { index, favorite ->
            FavoriteRow(
                favorite = favorite,
                contactName = contactNames[SentOverlay.addressKey(favorite.address)],
                timeLabel = MessageTime.listLabel(favorite.date, now, zone),
                shape = groupedShape(index, favorites.size),
                onClick = { viewModel.openFavorite(favorite) },
                onRemove = { viewModel.removeFavorite(favorite) },
            )
        }
    }
}

@Composable
private fun FavoriteRow(
    favorite: FavoriteMessage,
    contactName: String?,
    timeLabel: String,
    shape: Shape,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    val interaction = remember { MutableInteractionSource() }
    val title = ConversationDisplay.title(favorite.address, contactName)
    val prefix = when (favorite.direction) {
        SmsDirection.SENT, SmsDirection.OUTBOX, SmsDirection.QUEUED -> "我："
        SmsDirection.FAILED -> "发送失败："
        else -> ""
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .pressScale(interaction, pressedScale = 0.98f)
            .clip(shape)
            .background(palette.surface)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
            ) {
                haptics.tick()
                onClick()
            }
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ConversationAvatar(title = title, size = 46.dp, address = favorite.address)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium,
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
            Spacer(Modifier.height(3.dp))
            Text(
                text = prefix + ConversationDisplay.snippet(favorite.body),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                color = palette.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(4.dp))
        HeaderTextAction(
            label = "取消收藏",
            tint = palette.muted,
            onClick = {
                haptics.tick()
                onRemove()
            },
        )
    }
}

@Composable
private fun SelectionActionBar(
    archived: Boolean,
    categoryLabel: String,
    categoryIcon: MessagesIconKind,
    onRead: () -> Unit,
    onCategory: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 12.dp,
                shape = MessagesShapes.Pill,
                ambientColor = Color.Black.copy(alpha = 0.16f),
                spotColor = Color.Black.copy(alpha = 0.2f),
            )
            .clip(MessagesShapes.Pill)
            .background(palette.surface)
            .border(1.dp, palette.hairline, MessagesShapes.Pill)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SelectionAction(label = "已读", icon = MessagesIconKind.Check, tint = palette.text, onClick = onRead)
        SelectionAction(label = categoryLabel, icon = categoryIcon, tint = palette.text, onClick = onCategory)
        SelectionAction(
            label = if (archived) "取消归档" else "归档",
            icon = MessagesIconKind.Archive,
            tint = palette.text,
            onClick = onArchive,
        )
        SelectionAction(label = "删除", icon = MessagesIconKind.Delete, tint = palette.danger, onClick = onDelete)
    }
}

@Composable
private fun RowScope.SelectionAction(
    label: String,
    icon: MessagesIconKind,
    tint: Color,
    onClick: () -> Unit,
) {
    val haptics = rememberMessagesHaptics()
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .weight(1f)
            .pressScale(interaction, pressedScale = 0.92f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
            ) {
                haptics.tick()
                onClick()
            }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MessagesIcon(
            kind = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = tint,
            strokeWidth = 1.9.dp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
private fun SelectIndicator(selected: Boolean) {
    val palette = LocalMessagesPalette.current
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (selected) palette.accent else palette.surface)
            .border(1.5.dp, if (selected) palette.accent else palette.hairline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            MessagesIcon(
                kind = MessagesIconKind.Check,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = palette.onAccent,
                strokeWidth = 2.6.dp,
            )
        }
    }
}

@Composable
private fun BottomTabBar(
    selected: ListTab,
    messageUnread: Int,
    notificationUnread: Int,
    onSelect: (ListTab) -> Unit,
) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier
            .shadow(
                elevation = 12.dp,
                shape = MessagesShapes.Pill,
                ambientColor = Color.Black.copy(alpha = 0.16f),
                spotColor = Color.Black.copy(alpha = 0.2f),
            )
            .clip(MessagesShapes.Pill)
            .background(palette.surface)
            .border(1.dp, palette.hairline, MessagesShapes.Pill)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TabBarItem(
            label = "消息",
            unread = messageUnread,
            selected = selected == ListTab.MESSAGES,
            onClick = { onSelect(ListTab.MESSAGES) },
        )
        TabBarItem(
            label = "通知",
            unread = notificationUnread,
            selected = selected == ListTab.NOTIFICATIONS,
            onClick = { onSelect(ListTab.NOTIFICATIONS) },
        )
    }
}

@Composable
private fun TabBarItem(
    label: String,
    unread: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .width(104.dp)
            .pressScale(interaction, pressedScale = 0.95f)
            .clip(MessagesShapes.Pill)
            .background(if (selected) palette.accent else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected) palette.onAccent else palette.text,
            )
            if (unread > 0) {
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (selected) palette.onAccent else palette.danger),
                )
            }
        }
    }
}

@Composable
private fun SearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    val cancelInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchField(
            query = query,
            onQueryChange = onQueryChange,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .pressScale(cancelInteraction, pressedScale = 0.93f)
                .clip(MessagesShapes.Pill)
                .clickable(
                    interactionSource = cancelInteraction,
                    indication = LocalIndication.current,
                ) {
                    haptics.tick()
                    onClose()
                }
                .padding(horizontal = 10.dp, vertical = 10.dp),
        ) {
            Text("取消", style = MaterialTheme.typography.labelLarge, color = palette.onAccentSoft)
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
    val animatedIds = remember { hashSetOf<String>() }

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
                Spacer(Modifier.height(16.dp))
                Text("没有找到相关短信", style = MaterialTheme.typography.titleMedium, color = palette.text)
                Spacer(Modifier.height(6.dp))
                Text(
                    "试试其他关键词：联系人姓名、号码片段或短信内容。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                PillButton(label = "清除搜索", primary = false, icon = MessagesIconKind.Close, onClick = viewModel::clearQuery)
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
                    itemsIndexed(
                        items = state.filteredConversations,
                        key = { _, conversation ->
                            "search-conversation-${conversation.threadId ?: conversation.address}"
                        },
                    ) { index, conversation ->
                        ConversationRow(
                            conversation = conversation,
                            timeLabel = MessageTime.listLabel(conversation.date, now, zone),
                            shape = groupedShape(index, state.filteredConversations.size),
                            animateIn = animatedIds.add("c-${conversationKey(conversation)}"),
                            appearDelay = minOf(index, 8) * 26,
                            pinned = ConversationOrder.key(conversation.address) in state.pinnedKeys,
                            onClick = { viewModel.openConversation(conversation) },
                            onLongClick = { viewModel.onConversationLongPress(conversation) },
                        )
                    }
                }
                if (hasHits) {
                    item(key = "header-hits") {
                        ResultSectionHeader(title = "消息内容", count = state.searchHits.size)
                    }
                    itemsIndexed(
                        items = state.searchHits,
                        key = { _, hit -> "search-hit-${hit.message.id}" },
                    ) { index, hit ->
                        MessageHitRow(
                            hit = hit,
                            timeLabel = MessageTime.listLabel(hit.message.date, now, zone),
                            shape = roundedGroupShape(index),
                            animateIn = animatedIds.add("h-${hit.message.id}"),
                            appearDelay = minOf(index, 8) * 26,
                            onClick = { viewModel.openSearchHit(hit) },
                        )
                    }
                    if (state.searchHasMore) {
                        item(key = "load-more-hits") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (state.loadingMoreSearch) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = palette.accent,
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("正在加载…", style = MaterialTheme.typography.bodyMedium, color = palette.muted)
                                } else {
                                    PillButton(
                                        label = "加载更多",
                                        primary = false,
                                        icon = MessagesIconKind.Refresh,
                                        onClick = viewModel::loadMoreSearch,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DefaultSmsBanner(onSetDefault: () -> Unit) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(palette.accentSoft)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "未设为默认短信应用，发送记录与通知可能无法保存",
            style = MaterialTheme.typography.bodySmall,
            color = palette.onAccentSoft,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        val interaction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .pressScale(interaction, pressedScale = 0.94f)
                .clip(MessagesShapes.Pill)
                .background(palette.accent)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                ) { onSetDefault() }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "设为默认",
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                color = palette.onAccent,
            )
        }
    }
}

/** 搜索结果每条是独立卡片，统一 18dp 圆角；首尾略微放大与分组卡片呼应。 */
private fun roundedGroupShape(index: Int): Shape = RoundedCornerShape(
    topStart = if (index == 0) 20.dp else 18.dp,
    topEnd = if (index == 0) 20.dp else 18.dp,
    bottomStart = 18.dp,
    bottomEnd = 18.dp,
)

@Composable
private fun ResultSectionHeader(title: String, count: Int) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 26.dp, end = 26.dp, top = 12.dp, bottom = 6.dp),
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
                lineHeight = 16.sp,
            ),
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
    val haptics = rememberMessagesHaptics()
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
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        MessagesIcon(kind = icon, contentDescription = description, tint = palette.text)
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMessagesPalette.current
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (focused) palette.accent.copy(alpha = 0.65f) else palette.hairline,
        animationSpec = tween(180),
        label = "searchBorder",
    )
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    Row(
        modifier = modifier
            .height(46.dp)
            .clip(MessagesShapes.Pill)
            .background(palette.surface)
            .border(1.dp, borderColor, MessagesShapes.Pill)
            .padding(start = 14.dp, end = 8.dp),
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
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused },
            )
        }
        AnimatedVisibility(
            visible = query.isNotEmpty(),
            enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.6f),
            exit = fadeOut(tween(80)) + scaleOut(targetScale = 0.6f),
        ) {
            val clearInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .pressScale(clearInteraction, pressedScale = 0.85f)
                    .clip(CircleShape)
                    .background(palette.surfaceAlt)
                    .clickable(
                        interactionSource = clearInteraction,
                        indication = LocalIndication.current,
                    ) { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                MessagesIcon(
                    kind = MessagesIconKind.Close,
                    contentDescription = "清空搜索",
                    modifier = Modifier.size(13.dp),
                    tint = palette.muted,
                    strokeWidth = 2.2.dp,
                )
            }
        }
    }
}

@Composable
private fun SwipeableConversationRow(
    conversation: ConversationSummary,
    timeLabel: String,
    shape: Shape,
    animateIn: Boolean,
    appearDelay: Int,
    pinned: Boolean,
    selectable: Boolean,
    selected: Boolean,
    swipeEnabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSwipeDelete: () -> Unit,
) {
    if (!swipeEnabled) {
        ConversationRow(
            conversation = conversation,
            timeLabel = timeLabel,
            shape = shape,
            animateIn = animateIn,
            appearDelay = appearDelay,
            pinned = pinned,
            selectable = selectable,
            selected = selected,
            onClick = onClick,
            onLongClick = onLongClick,
        )
        return
    }
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val key = conversationKey(conversation)
    val offsetX = remember(key) { Animatable(0f) }
    val thresholdPx = with(density) { 96.dp.toPx() }
    var widthPx by remember(key) { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { widthPx = it.width },
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = 16.dp, vertical = 2.dp)
                .graphicsLayer { alpha = if (offsetX.value < -1f) 1f else 0f }
                .clip(shape)
                .background(palette.dangerSoft)
                .padding(end = 24.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MessagesIcon(
                    kind = MessagesIconKind.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = palette.danger,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(6.dp))
                Text("删除", style = MaterialTheme.typography.labelLarge, color = palette.danger)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offsetX.value }
                .pointerInput(key, swipeEnabled, widthPx) {
                    if (!swipeEnabled) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = {},
                        onDragCancel = {
                            scope.launch {
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                                )
                            }
                        },
                        onDragEnd = {
                            scope.launch {
                                if (offsetX.value < -thresholdPx) {
                                    haptics.longPress()
                                    val target = -widthPx.toFloat().coerceAtLeast(300f)
                                    offsetX.animateTo(
                                        targetValue = target,
                                        animationSpec = tween(180, easing = FastOutSlowInEasing),
                                    )
                                    onSwipeDelete()
                                    // 删除失败或延迟时把行滑回原位，避免停在屏幕外
                                    delay(420)
                                    offsetX.snapTo(0f)
                                } else {
                                    offsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                                    )
                                }
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val minOffset = -widthPx.toFloat().coerceAtLeast(300f)
                            scope.launch {
                                offsetX.snapTo((offsetX.value + dragAmount).coerceIn(minOffset, 0f))
                            }
                        },
                    )
                },
        ) {
            ConversationRow(
                conversation = conversation,
                timeLabel = timeLabel,
                shape = shape,
                animateIn = animateIn,
                appearDelay = appearDelay,
                pinned = pinned,
                selectable = selectable,
                selected = selected,
                onClick = onClick,
                onLongClick = onLongClick,
            )
        }
    }
}

@Composable
private fun OtpCard(
    entry: OtpCodeEntry,
    timeLabel: String,
    onClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .pressScale(interaction, pressedScale = 0.98f)
            .clip(shape)
            .background(palette.accentSoft)
            .border(1.dp, palette.accent.copy(alpha = 0.35f), shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
            ) {
                haptics.tick()
                onClick()
            }
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(MessagesShapes.Pill)
                    .background(palette.accent)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "验证码",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.onAccent,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = entry.senderName,
                style = MaterialTheme.typography.labelLarge,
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
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = entry.code,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 34.sp,
                    lineHeight = 40.sp,
                    letterSpacing = 3.sp,
                ),
                color = palette.text,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(palette.accent),
                contentAlignment = Alignment.Center,
            ) {
                MessagesIcon(
                    kind = MessagesIconKind.Copy,
                    contentDescription = "复制验证码",
                    modifier = Modifier.size(20.dp),
                    tint = palette.onAccent,
                    strokeWidth = 2.dp,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "点按卡片复制验证码",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = palette.onAccentSoft,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotificationFilterRow(
    groups: List<NotificationGroup>,
    selected: NotificationKind?,
    onSelect: (NotificationKind?) -> Unit,
) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NotificationFilterChip(
            label = "全部 ${groups.size}",
            selected = selected == null,
            palette = palette,
            onClick = { onSelect(null) },
        )
        NotificationKind.entries.forEach { kind ->
            val count = groups.count { it.kind == kind }
            NotificationFilterChip(
                label = "${kind.label} $count",
                selected = selected == kind,
                palette = palette,
                onClick = {
                    onSelect(kind)
                },
            )
        }
    }
}

@Composable
private fun NotificationFilterChip(
    label: String,
    selected: Boolean,
    palette: com.zenkit.messages.ui.theme.MessagesPalette,
    onClick: () -> Unit,
) {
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
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
            color = if (selected) palette.onAccent else palette.text,
            maxLines = 1,
        )
    }
}

@Composable
private fun NotificationGroupRow(
    group: NotificationGroup,
    timeLabel: String,
    shape: Shape,
    animateIn: Boolean,
    appearDelay: Int,
    pinned: Boolean,
    selectable: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    val key = "ng-${group.address}"
    val appear = remember(key) { Animatable(if (animateIn) 0f else 1f) }
    LaunchedEffect(key) {
        if (appear.value < 1f) {
            if (appearDelay > 0) delay(appearDelay.toLong())
            appear.animateTo(1f, tween(durationMillis = 280, easing = FastOutSlowInEasing))
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val title = group.senderName
    val hasUnread = group.unreadCount > 0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .graphicsLayer {
                alpha = appear.value
                translationY = (1f - appear.value) * 14.dp.toPx()
            }
            .pressScale(interaction, pressedScale = 0.978f)
            .clip(shape)
            .background(if (selected) palette.accentSoft else palette.surface)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = {
                    haptics.tick()
                    onClick()
                },
                onLongClick = {
                    haptics.longPress()
                    onLongClick()
                },
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectable) {
            SelectIndicator(selected = selected)
            Spacer(Modifier.width(10.dp))
        }
        ConversationAvatar(title = title, size = 46.dp, address = group.address)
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
                if (pinned) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(MessagesShapes.Pill)
                            .background(palette.accentSoft)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "置顶",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = palette.onAccentSoft,
                        )
                    }
                }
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
                    text = group.latest.snippet,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(MessagesShapes.Pill)
                        .background(palette.accentSoft)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = group.kind.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = palette.onAccentSoft,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(MessagesShapes.Pill)
                        .background(palette.surfaceAlt)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "${group.messageCount} 条",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = palette.muted,
                    )
                }
                val badge = ConversationDisplay.unreadBadge(group.unreadCount)
                if (badge != null) {
                    Spacer(Modifier.width(6.dp))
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: ConversationSummary,
    timeLabel: String,
    shape: Shape,
    animateIn: Boolean,
    appearDelay: Int,
    pinned: Boolean,
    selectable: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    val key = conversationKey(conversation)
    val appear = remember(key) { Animatable(if (animateIn) 0f else 1f) }
    LaunchedEffect(key) {
        if (appear.value < 1f) {
            if (appearDelay > 0) delay(appearDelay.toLong())
            appear.animateTo(1f, tween(durationMillis = 280, easing = FastOutSlowInEasing))
        }
    }
    val interaction = remember { MutableInteractionSource() }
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
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .graphicsLayer {
                alpha = appear.value
                translationY = (1f - appear.value) * 14.dp.toPx()
            }
            .pressScale(interaction, pressedScale = 0.978f)
            .clip(shape)
            .background(if (selected) palette.accentSoft else palette.surface)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = {
                    haptics.tick()
                    onClick()
                },
                onLongClick = {
                    haptics.longPress()
                    onLongClick()
                },
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectable) {
            SelectIndicator(selected = selected)
            Spacer(Modifier.width(10.dp))
        }
        ConversationAvatar(title = title, size = 46.dp, address = conversation.address)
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
                if (pinned) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(MessagesShapes.Pill)
                            .background(palette.accentSoft)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "置顶",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = palette.onAccentSoft,
                        )
                    }
                }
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
    shape: Shape,
    animateIn: Boolean,
    appearDelay: Int,
    onClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    val message = hit.message
    val title = ConversationDisplay.title(message.address, hit.contactName)
    val key = "hit-${message.id}"
    val appear = remember(key) { Animatable(if (animateIn) 0f else 1f) }
    LaunchedEffect(key) {
        if (appear.value < 1f) {
            if (appearDelay > 0) delay(appearDelay.toLong())
            appear.animateTo(1f, tween(durationMillis = 280, easing = FastOutSlowInEasing))
        }
    }
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .graphicsLayer {
                alpha = appear.value
                translationY = (1f - appear.value) * 14.dp.toPx()
            }
            .pressScale(interaction, pressedScale = 0.978f)
            .clip(shape)
            .background(palette.surface)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
            ) {
                haptics.tick()
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ConversationAvatar(title = title, size = 28.dp, address = message.address)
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
private fun LoadingSkeleton() {
    val palette = LocalMessagesPalette.current
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(
        initialValue = -360f,
        targetValue = 1080f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1300, easing = LinearEasing)),
        label = "shimmerX",
    )
    val brush = Brush.linearGradient(
        colors = listOf(palette.shimmerBase, palette.shimmerHighlight, palette.shimmerBase),
        start = Offset(x, 0f),
        end = Offset(x + 320f, 160f),
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 4.dp),
    ) {
        repeat(8) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .height(70.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = if (index == 0) 20.dp else 4.dp,
                            topEnd = if (index == 0) 20.dp else 4.dp,
                            bottomStart = 4.dp,
                            bottomEnd = 4.dp,
                        ),
                    )
                    .background(palette.surface)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(brush),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.42f)
                            .height(13.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(brush),
                    )
                    Spacer(Modifier.height(9.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(brush),
                    )
                }
            }
        }
    }
}

@Composable
internal fun ListCenteredState(content: @Composable ColumnScope.() -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = shown,
            enter = fadeIn(tween(240)) + scaleIn(
                initialScale = 0.94f,
                animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow),
            ),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
        }
    }
}

@Composable
internal fun StateBadge(icon: MessagesIconKind) {
    val palette = LocalMessagesPalette.current
    val brush = remember(palette) {
        Brush.linearGradient(
            colors = listOf(
                palette.accentSoft,
                lerp(palette.accentSoft, palette.accent, 0.16f),
            ),
        )
    }
    Box(
        modifier = Modifier
            .size(78.dp)
            .clip(CircleShape)
            .background(brush)
            .border(1.dp, palette.accent.copy(alpha = 0.14f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        MessagesIcon(kind = icon, contentDescription = null, modifier = Modifier.size(34.dp), tint = palette.onAccentSoft, strokeWidth = 1.8.dp)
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
    val haptics = rememberMessagesHaptics()
    val interaction = remember { MutableInteractionSource() }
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
            .pressScale(interaction, pressedScale = 0.95f)
            .clip(MessagesShapes.Pill)
            .background(background)
            .then(if (primary) Modifier else Modifier.border(1.dp, palette.hairline, MessagesShapes.Pill))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
            ) {
                if (enabled) haptics.tick()
                onClick()
            }
            .padding(horizontal = 22.dp, vertical = 12.dp)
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
