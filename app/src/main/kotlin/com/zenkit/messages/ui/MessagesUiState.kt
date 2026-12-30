package com.zenkit.messages.ui

import com.zenkit.messages.domain.classify.CategoryOverrides
import com.zenkit.messages.domain.classify.NotificationGroup
import com.zenkit.messages.domain.classify.NotificationKind
import com.zenkit.messages.domain.classify.OtpCodeEntry
import com.zenkit.messages.domain.favorite.FavoriteMessage
import com.zenkit.messages.domain.model.CallLogItem
import com.zenkit.messages.domain.model.ContactGroupItem
import com.zenkit.messages.domain.model.ContactItem
import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.model.MessageSearchHit
import com.zenkit.messages.domain.model.SimOption
import com.zenkit.messages.domain.model.SmsMessage
import com.zenkit.messages.domain.rules.BlockReason
import com.zenkit.messages.domain.schedule.ScheduledMessage
import com.zenkit.messages.domain.settings.MessagesSettings
import com.zenkit.messages.domain.trash.DeletedSms

enum class PermissionUiState {
    /** 尚未检查权限（启动瞬间）。 */
    CHECKING,

    /** 首次进入：展示用途说明与授权按钮。 */
    ONBOARDING,

    /** 用户拒绝过必需权限：展示引导与重新授权 / 去设置入口。 */
    DENIED,

    /** 已获得 READ_SMS 与 SEND_SMS。 */
    GRANTED,
}

enum class MessagesScreen { LIST, CHAT, SETTINGS, TRASH, BLOCKED }

enum class ListTab { MESSAGES, NOTIFICATIONS }

enum class ContactPickerTab { CALLS, GROUPS, CONTACTS }

/** 命中拦截规则的会话（仅在应用内过滤，进入拦截箱）。 */
data class BlockedEntry(
    val conversation: ConversationSummary,
    val reason: BlockReason,
)

data class ChatUiState(
    val threadId: Long? = null,
    /** 会话号码；新建会话时即收件人输入框的内容（多个收件人用逗号分隔）。 */
    val address: String = "",
    val contactName: String? = null,
    /** 新建会话尚未成功发出第一条短信。 */
    val isNew: Boolean = false,
    val loading: Boolean = false,
    val messages: List<SmsMessage> = emptyList(),
    /** 从搜索结果进入时定位并高亮的目标短信 id。 */
    val focusMessageId: Long? = null,
    val draft: String = "",
    val sending: Boolean = false,
    val error: String? = null,
) {
    /** 有未发送内容时返回会话列表前需要确认。 */
    val hasInput: Boolean
        get() = draft.isNotBlank() || (isNew && address.isNotBlank())
}

data class MessagesUiState(
    val permission: PermissionUiState = PermissionUiState.CHECKING,
    val loading: Boolean = false,
    /** 当前可见（未命中拦截规则）的全部会话，按置顶排序，用于计数与搜索。 */
    val conversations: List<ConversationSummary> = emptyList(),
    /** 按搜索关键词过滤后的会话。 */
    val filteredConversations: List<ConversationSummary> = emptyList(),
    /** 分类为「消息」的会话（分页展示开启时使用）。 */
    val messageConversations: List<ConversationSummary> = emptyList(),
    /** 分类为「通知」按发送方聚合后的分组（分页展示开启时使用）。 */
    val notificationGroups: List<NotificationGroup> = emptyList(),
    /** 通知页当前筛选的细分类；null 表示全部。 */
    val notificationFilter: NotificationKind? = null,
    /** 通知页顶部验证码卡片展示的最新验证码；没有时为 null。 */
    val latestOtp: OtpCodeEntry? = null,
    /** 命中拦截规则的会话。 */
    val blockedEntries: List<BlockedEntry> = emptyList(),
    val query: String = "",
    /** 短信全文搜索命中项。 */
    val searchHits: List<MessageSearchHit> = emptyList(),
    val searchingMessages: Boolean = false,
    val searchHasMore: Boolean = false,
    val loadingMoreSearch: Boolean = false,
    val error: String? = null,
    val screen: MessagesScreen = MessagesScreen.LIST,
    val listTab: ListTab = ListTab.MESSAGES,
    val chat: ChatUiState? = null,
    val confirm: ConfirmDialogState? = null,
    val actionSheet: LongPressTarget? = null,
    val isDefaultSms: Boolean = false,
    val pinnedKeys: Set<String> = emptySet(),
    /** 已归档会话的规范化号码 key。 */
    val archivedKeys: Set<String> = emptySet(),
    /** 当前可见（未拦截、未归档）会话之外被归档的会话。 */
    val archivedConversations: List<ConversationSummary> = emptyList(),
    /** 是否正在查看归档会话列表。 */
    val viewingArchived: Boolean = false,
    /** 收藏的短信（仅保存在应用本地），按时间倒序。 */
    val favorites: List<FavoriteMessage> = emptyList(),
    /** 是否正在查看收藏短信列表。 */
    val viewingFavorites: Boolean = false,
    /** 会话列表多选模式。 */
    val selectionMode: Boolean = false,
    val selectedConversationKeys: Set<String> = emptySet(),
    val recentRecipients: List<ConversationSummary> = emptyList(),
    val simOptions: List<SimOption> = emptyList(),
    val selectedSimId: Int? = null,
    val settings: MessagesSettings = MessagesSettings(),
    /** 尚未到点的定时短信，按发送时间升序。 */
    val scheduledMessages: List<ScheduledMessage> = emptyList(),
    val categoryOverrides: CategoryOverrides = CategoryOverrides(),
    val trash: List<DeletedSms> = emptyList(),
    val contactPickerOpen: Boolean = false,
    val contactTab: ContactPickerTab = ContactPickerTab.CONTACTS,
    val contactQuery: String = "",
    val contacts: List<ContactItem> = emptyList(),
    val contactsLoading: Boolean = false,
    val contactsLoaded: Boolean = false,
    val calls: List<CallLogItem> = emptyList(),
    val callsLoading: Boolean = false,
    val callsLoaded: Boolean = false,
    val groups: List<ContactGroupItem> = emptyList(),
    val groupsLoading: Boolean = false,
    val groupsLoaded: Boolean = false,
    val selectedContactNumbers: List<String> = emptyList(),
) {
    val totalCount: Int get() = conversations.size
    val unreadCount: Int get() = conversations.count { it.unreadCount > 0 }
    val messageUnreadCount: Int get() = messageConversations.count { it.unreadCount > 0 }
    val notificationUnreadCount: Int get() = notificationGroups.sumOf { it.unreadCount }
    val visibleNotificationGroups: List<NotificationGroup>
        get() = notificationFilter?.let { kind -> notificationGroups.filter { it.kind == kind } } ?: notificationGroups
    val queryActive: Boolean get() = query.isNotBlank()
}

sealed interface LongPressTarget {
    data class Conversation(val conversation: ConversationSummary) : LongPressTarget
    data class MessageItem(val message: SmsMessage) : LongPressTarget
}

enum class ConfirmAction { DELETE_CONVERSATION, DELETE_CONVERSATIONS, DELETE_MESSAGE, DISCARD_CHAT, CLEAR_TRASH }

data class ConfirmDialogState(
    val action: ConfirmAction,
    val title: String,
    val description: String,
    val confirmLabel: String,
    val destructive: Boolean = false,
    val conversation: ConversationSummary? = null,
    val message: SmsMessage? = null,
)

sealed interface MessagesEvent {
    data class Message(val text: String) : MessagesEvent
    data object RequestPermission : MessagesEvent
    data class RequestPermissions(val permissions: List<String>) : MessagesEvent
    data object RequestDefaultSms : MessagesEvent
    data class SaveToContacts(val address: String) : MessagesEvent
    data class RequestExportBackup(val suggestedName: String) : MessagesEvent
    data object RequestImportBackup : MessagesEvent
}
