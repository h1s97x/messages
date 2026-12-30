package com.zenkit.messages.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.messages.domain.contacts.ContactGroupSection
import com.zenkit.messages.domain.contacts.ContactGrouping
import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.model.ContactItem
import com.zenkit.messages.permissions.MessagesPermissions
import com.zenkit.messages.ui.ContactPickerTab
import com.zenkit.messages.ui.MessagesUiState
import com.zenkit.messages.ui.MessagesViewModel
import com.zenkit.messages.ui.components.ConversationAvatar
import com.zenkit.messages.ui.components.MessagesIcon
import com.zenkit.messages.ui.components.MessagesIconKind
import com.zenkit.messages.ui.components.pressScale
import com.zenkit.messages.ui.components.rememberMessagesHaptics
import com.zenkit.messages.ui.theme.LocalMessagesPalette
import com.zenkit.messages.ui.theme.MessagesShapes
import kotlinx.coroutines.launch

@Composable
fun ContactPickerScreen(state: MessagesUiState, viewModel: MessagesViewModel) {
    val palette = LocalMessagesPalette.current
    val context = LocalContext.current
    BackHandler { viewModel.closeContactPicker() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            PickerHeader(
                selectedCount = state.selectedContactNumbers.size,
                onCancel = viewModel::closeContactPicker,
                onDone = viewModel::confirmContactSelection,
            )
            PickerTabs(selected = state.contactTab, onSelect = viewModel::selectContactTab)
            PickerSearchField(
                query = state.contactQuery,
                contactCount = state.contacts.size,
                onQueryChange = viewModel::onContactQueryChange,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                when (state.contactTab) {
                    ContactPickerTab.CONTACTS -> ContactsTabContent(state, viewModel, context)
                    ContactPickerTab.GROUPS -> GroupsTabContent(state, viewModel, context)
                    ContactPickerTab.CALLS -> CallsTabContent(state, viewModel, context)
                }
            }
        }
    }
}

@Composable
private fun PickerHeader(
    selectedCount: Int,
    onCancel: () -> Unit,
    onDone: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    val cancelInteraction = remember { MutableInteractionSource() }
    val doneInteraction = remember { MutableInteractionSource() }
    val doneEnabled = selectedCount > 0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .pressScale(cancelInteraction, pressedScale = 0.94f)
                .clip(MessagesShapes.Pill)
                .clickable(
                    interactionSource = cancelInteraction,
                    indication = null,
                    onClick = {
                        haptics.tick()
                        onCancel()
                    },
                )
                .padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
            Text("取消", style = MaterialTheme.typography.bodyLarge, color = palette.text)
        }
        Text(
            text = "选择项目",
            style = MaterialTheme.typography.titleMedium,
            color = palette.text,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .pressScale(doneInteraction, pressedScale = 0.94f)
                .clip(MessagesShapes.Pill)
                .background(if (doneEnabled) palette.accent else palette.surfaceAlt)
                .clickable(
                    interactionSource = doneInteraction,
                    indication = null,
                    onClick = {
                        haptics.tick()
                        onDone()
                    },
                )
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (selectedCount > 0) "完成 ($selectedCount)" else "完成",
                style = MaterialTheme.typography.labelLarge,
                color = if (doneEnabled) palette.onAccent else palette.muted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PickerTabs(selected: ContactPickerTab, onSelect: (ContactPickerTab) -> Unit) {
    val palette = LocalMessagesPalette.current
    val haptics = rememberMessagesHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(MessagesShapes.Pill)
            .background(palette.surface)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContactPickerTab.entries.forEach { tab ->
            val active = tab == selected
            val interaction = remember(tab) { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .pressScale(interaction, pressedScale = 0.96f)
                    .clip(MessagesShapes.Pill)
                    .background(if (active) palette.accent else Color.Transparent)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = {
                            haptics.tick()
                            onSelect(tab)
                        },
                    )
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = when (tab) {
                        ContactPickerTab.CALLS -> "通话"
                        ContactPickerTab.GROUPS -> "群组"
                        ContactPickerTab.CONTACTS -> "联系人"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) palette.onAccent else palette.text,
                )
            }
        }
    }
}

@Composable
private fun PickerSearchField(
    query: String,
    contactCount: Int,
    onQueryChange: (String) -> Unit,
) {
    val palette = LocalMessagesPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .height(44.dp)
            .clip(MessagesShapes.Pill)
            .background(palette.surface)
            .border(1.dp, palette.hairline, MessagesShapes.Pill)
            .padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MessagesIcon(
            kind = MessagesIconKind.Search,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = palette.muted,
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = "在 $contactCount 个联系人号码中搜索",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                    color = palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, color = palette.text),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            val interaction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .pressScale(interaction, pressedScale = 0.85f)
                    .clip(CircleShape)
                    .background(palette.surfaceAlt)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = { onQueryChange("") },
                    ),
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
private fun ContactsTabContent(
    state: MessagesUiState,
    viewModel: MessagesViewModel,
    context: android.content.Context,
) {
    val hasContacts = MessagesPermissions.hasContacts(context)
    when {
        !hasContacts -> PickerPermissionGuide(
            icon = MessagesIconKind.Users,
            title = "允许访问联系人？",
            description = "授权后可按拼音 A–Z 分组选择联系人号码，支持多选并一键填入收件人。",
            primaryLabel = "允许访问联系人",
            onAllow = { viewModel.requestPermissions(listOf(MessagesPermissions.READ_CONTACTS)) },
            onOpenSettings = { MessagesPermissions.openAppSettings(context) },
        )

        state.contactsLoading -> PickerLoading("正在读取联系人…")

        else -> {
            val filtered = remember(state.contacts, state.contactQuery) {
                ContactGrouping.search(state.contacts, state.contactQuery)
            }
            val sections = remember(filtered) { ContactGrouping.group(filtered) }
            if (sections.isEmpty()) {
                PickerEmpty(if (state.contacts.isEmpty()) "通讯录中没有联系人" else "没有匹配的联系人")
            } else {
                ContactSections(
                    sections = sections,
                    selected = state.selectedContactNumbers,
                    onToggle = viewModel::toggleContactNumber,
                )
            }
        }
    }
}

@Composable
private fun ContactSections(
    sections: List<ContactGroupSection>,
    selected: List<String>,
    onToggle: (String) -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val headerIndex = remember(sections) {
        val map = HashMap<String, Int>()
        var index = 0
        for (section in sections) {
            map[section.letter] = index
            index += 1 + section.items.size
        }
        map
    }
    val letters = remember(sections) { sections.map { it.letter } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(end = 22.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
        ) {
            sections.forEach { section ->
                item(key = "header-${section.letter}") {
                    LetterHeader(section.letter)
                }
                itemsIndexed(
                    items = section.items,
                    key = { index, contact -> "contact-${section.letter}-$index-${contact.number}-${contact.name}" },
                ) { _, contact ->
                    ContactPickerRow(
                        contact = contact,
                        checked = contact.number.trim() in selected,
                        onClick = { onToggle(contact.number) },
                    )
                }
            }
        }
        AlphabetIndex(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 2.dp),
            letters = ContactGrouping.INDEX_LETTERS + "#",
            available = letters.toSet(),
            onLetter = { letter ->
                val exact = headerIndex[letter]
                val target = exact ?: run {
                    val next = letters.firstOrNull { it == "#" || (letter != "#" && it >= letter) } ?: letters.lastOrNull()
                    next?.let { headerIndex[it] } ?: 0
                }
                scope.launch { listState.animateScrollToItem(target.coerceAtLeast(0)) }
            },
        )
    }
}

@Composable
private fun LetterHeader(letter: String) {
    val palette = LocalMessagesPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 4.dp),
    ) {
        Text(
            text = letter,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
            ),
            color = palette.onAccentSoft,
        )
    }
}

@Composable
private fun AlphabetIndex(
    letters: List<String>,
    available: Set<String>,
    onLetter: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMessagesPalette.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        letters.forEach { letter ->
            val active = letter in available
            Box(
                modifier = Modifier
                    .width(20.dp)
                    .height(14.dp)
                    .clickable(
                        enabled = active,
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = { onLetter(letter) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = letter,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    ),
                    color = if (active) palette.onAccentSoft else palette.muted.copy(alpha = 0.45f),
                )
            }
        }
    }
}

@Composable
private fun ContactPickerRow(
    contact: ContactItem,
    checked: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    PickerRow(
        title = contact.name,
        subtitle = contact.number,
        avatarTitle = contact.name,
        avatarAddress = contact.number,
        checked = checked,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        background = if (checked) palette.accentSoft.copy(alpha = 0.45f) else palette.surface,
        onClick = onClick,
    )
}

@Composable
private fun GroupsTabContent(
    state: MessagesUiState,
    viewModel: MessagesViewModel,
    context: android.content.Context,
) {
    val hasContacts = MessagesPermissions.hasContacts(context)
    when {
        !hasContacts -> PickerPermissionGuide(
            icon = MessagesIconKind.Users,
            title = "允许访问联系人？",
            description = "授权后可按联系人群组批量勾选成员号码，一键填入收件人。",
            primaryLabel = "允许访问联系人",
            onAllow = { viewModel.requestPermissions(listOf(MessagesPermissions.READ_CONTACTS)) },
            onOpenSettings = { MessagesPermissions.openAppSettings(context) },
        )

        state.groupsLoading -> PickerLoading("正在读取群组…")

        else -> {
            val filtered = remember(state.groups, state.contactQuery) {
                ContactGrouping.searchGroups(state.groups, state.contactQuery)
            }
            if (filtered.isEmpty()) {
                PickerEmpty(if (state.groups.isEmpty()) "通讯录中没有群组" else "没有匹配的群组")
            } else {
                val palette = LocalMessagesPalette.current
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                ) {
                    items(items = filtered, key = { it.id }) { group ->
                        val checked = ContactGrouping.groupChecked(state.selectedContactNumbers, group.numbers)
                        PickerRow(
                            title = group.title,
                            subtitle = "${group.numbers.size} 个号码",
                            avatarTitle = group.title,
                            avatarAddress = null,
                            checked = checked,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 3.dp),
                            background = if (checked == true) palette.accentSoft.copy(alpha = 0.45f) else palette.surface,
                            onClick = { viewModel.toggleContactGroup(group) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CallsTabContent(
    state: MessagesUiState,
    viewModel: MessagesViewModel,
    context: android.content.Context,
) {
    val hasCallLog = MessagesPermissions.hasCallLog(context)
    when {
        !hasCallLog -> PickerPermissionGuide(
            icon = MessagesIconKind.Phone,
            title = "允许访问通话记录？",
            description = "授权后可在「通话」页按最近通话快速勾选号码，支持多选。",
            primaryLabel = "允许访问通话记录",
            onAllow = { viewModel.requestPermissions(listOf(MessagesPermissions.READ_CALL_LOG)) },
            onOpenSettings = { MessagesPermissions.openAppSettings(context) },
        )

        state.callsLoading -> PickerLoading("正在读取通话记录…")

        else -> {
            val filtered = remember(state.calls, state.contactQuery) {
                ContactGrouping.searchCalls(state.calls, state.contactQuery)
            }
            if (filtered.isEmpty()) {
                PickerEmpty(if (state.calls.isEmpty()) "暂无通话记录" else "没有匹配的通话记录")
            } else {
                val palette = LocalMessagesPalette.current
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                ) {
                    items(items = filtered, key = { it.number }) { call ->
                        val title = call.name?.takeIf { it.isNotBlank() } ?: PhoneNumber.display(call.number)
                        val subtitle = if (call.name.isNullOrBlank()) {
                            "通话 ${call.count.coerceAtLeast(1)} 次"
                        } else {
                            "${PhoneNumber.display(call.number)} · 通话 ${call.count.coerceAtLeast(1)} 次"
                        }
                        val checked = call.number.trim() in state.selectedContactNumbers
                        PickerRow(
                            title = title,
                            subtitle = subtitle,
                            avatarTitle = title,
                            avatarAddress = call.number,
                            checked = checked,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 3.dp),
                            background = if (checked) palette.accentSoft.copy(alpha = 0.45f) else palette.surface,
                            onClick = { viewModel.toggleContactNumber(call.number) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerRow(
    title: String,
    subtitle: String,
    avatarTitle: String,
    avatarAddress: String?,
    checked: Boolean?,
    modifier: Modifier = Modifier,
    background: Color = Color.Transparent,
    onClick: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.98f)
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ConversationAvatar(title = avatarTitle, size = 40.dp, address = avatarAddress)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp),
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        PickerCheckBox(checked)
    }
}

@Composable
private fun PickerCheckBox(checked: Boolean?) {
    val palette = LocalMessagesPalette.current
    val filled = checked == true || checked == null
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (filled) palette.accent else palette.surfaceAlt)
            .border(1.dp, if (filled) palette.accent else palette.hairline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        when (checked) {
            true -> MessagesIcon(
                kind = MessagesIconKind.Check,
                contentDescription = "已选择",
                modifier = Modifier.size(13.dp),
                tint = palette.onAccent,
                strokeWidth = 2.4.dp,
            )

            null -> Box(
                modifier = Modifier
                    .size(width = 9.dp, height = 2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(palette.onAccent),
            )

            false -> Unit
        }
    }
}

@Composable
private fun PickerPermissionGuide(
    icon: MessagesIconKind,
    title: String,
    description: String,
    primaryLabel: String,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = LocalMessagesPalette.current
    ListCenteredState {
        StateBadge(icon)
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.text,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.muted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        PillButton(label = primaryLabel, primary = true, onClick = onAllow)
        Spacer(Modifier.height(10.dp))
        PillButton(label = "去系统设置开启", primary = false, onClick = onOpenSettings)
    }
}

@Composable
private fun PickerLoading(text: String) {
    val palette = LocalMessagesPalette.current
    ListCenteredState {
        CircularProgressIndicator(color = palette.accent, strokeWidth = 3.dp)
        Spacer(Modifier.height(14.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = palette.muted)
    }
}

@Composable
private fun PickerEmpty(text: String) {
    val palette = LocalMessagesPalette.current
    ListCenteredState {
        StateBadge(MessagesIconKind.Users)
        Spacer(Modifier.height(16.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, color = palette.text)
        Spacer(Modifier.height(6.dp))
        Text(
            "可以切换上方标签或调整搜索关键词。",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.muted,
            textAlign = TextAlign.Center,
        )
    }
}
