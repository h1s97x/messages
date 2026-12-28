package com.zenkit.messages.domain.model

/** 短信方向，取值映射见 [com.zenkit.messages.data.SmsAssembler.direction]。 */
enum class SmsDirection {
    INBOX,
    SENT,
    DRAFT,
    OUTBOX,
    FAILED,
    QUEUED,
    UNKNOWN,
}

data class SmsMessage(
    val id: Long,
    val threadId: Long?,
    val address: String,
    val body: String,
    val date: Long,
    val direction: SmsDirection,
    val read: Boolean,
) {
    val isIncoming: Boolean get() = direction == SmsDirection.INBOX
    val isFailed: Boolean get() = direction == SmsDirection.FAILED
}

/** 会话摘要：来自系统短信库按 thread_id（或号码）归并后的最近一条消息。 */
data class ConversationSummary(
    val threadId: Long?,
    val address: String,
    val contactName: String? = null,
    val snippet: String,
    val date: Long,
    val unreadCount: Int = 0,
    val messageCount: Int = 1,
    val lastDirection: SmsDirection = SmsDirection.INBOX,
)

/** 全文搜索命中项：消息本体 + 所属会话的联系人名称。 */
data class MessageSearchHit(
    val message: SmsMessage,
    val contactName: String? = null,
)
