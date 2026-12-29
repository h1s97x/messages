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
    /** 最新一条短信的 id（本地叠加层为负数），用于单条分类覆盖。 */
    val latestMessageId: Long? = null,
)

/** 全文搜索命中项：消息本体 + 所属会话的联系人名称。 */
data class MessageSearchHit(
    val message: SmsMessage,
    val contactName: String? = null,
)

/** 通讯录中的联系人条目：用于新建短信时选择联系人与号码联想。 */
data class ContactItem(
    val name: String,
    val number: String,
    /** 系统排序键（中文环境下通常为拼音），用于 A–Z 分组。 */
    val sortKey: String = "",
    val contactId: Long = 0,
)

/** 可用的 SIM 卡（多卡设备上供发送时选择）。 */
data class SimOption(
    val subscriptionId: Int,
    val slotIndex: Int,
    val label: String,
    val isDefault: Boolean = false,
)
