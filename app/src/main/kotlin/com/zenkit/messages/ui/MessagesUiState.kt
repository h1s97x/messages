package com.zenkit.messages.ui

import com.zenkit.messages.domain.model.ContactItem
import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.model.MessageSearchHit
import com.zenkit.messages.domain.model.SimOption
import com.zenkit.messages.domain.model.SmsMessage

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

enum class MessagesScreen { LIST, CHAT }

data class ChatUiState(
    val threadId: Long? = null,
    /** 会话号码；新建会话时即收件人输入框的内容。 */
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
    /** 全部会话（已合并本地已发送叠加层并按置顶排序），用于计数。 */
    val conversations: List<ConversationSummary> = emptyList(),
    /** 按搜索关键词过滤后的会话。 */
    val filteredConversations: List<ConversationSummary> = emptyList(),
    val query: String = "",
    /** 短信全文搜索命中项。 */
    val searchHits: List<MessageSearchHit> = emptyList(),
    val searchingMessages: Boolean = false,
    val searchHasMore: Boolean = false,
    val loadingMoreSearch: Boolean = false,
    val error: String? = null,
    val screen: MessagesScreen = MessagesScreen.LIST,
    val chat: ChatUiState? = null,
    val confirm: ConfirmDialogState? = null,
    val actionSheet: LongPressTarget? = null,
    val isDefaultSms: Boolean = false,
    val pinnedKeys: Set<String> = emptySet(),
    val recentRecipients: List<ConversationSummary> = emptyList(),
    val simOptions: List<SimOption> = emptyList(),
    val selectedSimId: Int? = null,
    val contactPickerOpen: Boolean = false,
    val contactQuery: String = "",
    val contacts: List<ContactItem> = emptyList(),
    val contactsLoading: Boolean = false,
) {
    val totalCount: Int get() = conversations.size
    val unreadCount: Int get() = conversations.count { it.unreadCount > 0 }
    val queryActive: Boolean get() = query.isNotBlank()
}

sealed interface LongPressTarget {
    data class Conversation(val conversation: ConversationSummary) : LongPressTarget
    data class MessageItem(val message: SmsMessage) : LongPressTarget
}

enum class ConfirmAction { DELETE_CONVERSATION, DELETE_MESSAGE, DISCARD_CHAT }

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
    data object RequestDefaultSms : MessagesEvent
}
