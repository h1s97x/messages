package com.zenkit.messages.data

import com.zenkit.messages.domain.format.ConversationDisplay
import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.model.SmsMessage

/** 从系统短信库读出的一行，列名对应用户表字段，不直接引用 Android 常量。 */
data class RawSmsRow(
    val id: Long,
    val threadId: Long? = null,
    val address: String,
    val body: String,
    val date: Long,
    val type: Int,
    val read: Boolean,
)

/**
 * 系统短信行 → 领域模型的纯 Kotlin 装配器，方便单测；
 * 类型常量与 `Telephony.Sms.MESSAGE_TYPE_*` 保持一致。
 */
object SmsAssembler {

    const val TYPE_INBOX = 1
    const val TYPE_SENT = 2
    const val TYPE_DRAFT = 3
    const val TYPE_OUTBOX = 4
    const val TYPE_FAILED = 5
    const val TYPE_QUEUED = 6

    fun direction(type: Int): SmsDirection = when (type) {
        TYPE_INBOX -> SmsDirection.INBOX
        TYPE_SENT -> SmsDirection.SENT
        TYPE_DRAFT -> SmsDirection.DRAFT
        TYPE_OUTBOX -> SmsDirection.OUTBOX
        TYPE_FAILED -> SmsDirection.FAILED
        TYPE_QUEUED -> SmsDirection.QUEUED
        else -> SmsDirection.UNKNOWN
    }

    fun assemble(row: RawSmsRow): SmsMessage = SmsMessage(
        id = row.id,
        threadId = row.threadId?.takeIf { it > 0 },
        address = row.address.trim(),
        body = row.body,
        date = row.date,
        direction = direction(row.type),
        read = row.read,
    )

    /**
     * 按 thread_id 归并会话；缺少 thread_id 的历史数据按规范化号码归并。
     * 草稿不参与会话列表；[contactNames] 以规范化号码为键。
     */
    fun buildConversations(
        rows: List<RawSmsRow>,
        contactNames: Map<String, String> = emptyMap(),
    ): List<ConversationSummary> {
        val sorted = rows
            .filter { it.type != TYPE_DRAFT }
            .sortedWith(compareByDescending<RawSmsRow> { it.date }.thenByDescending { it.id })
        if (sorted.isEmpty()) return emptyList()

        val groups = LinkedHashMap<String, MutableList<RawSmsRow>>()
        sorted.forEach { row ->
            groups.getOrPut(groupKey(row)) { ArrayList() } += row
        }

        return groups.values.map { group ->
            val latest = group.first()
            val address = group.firstNotNullOfOrNull { it.address.trim().takeIf { a -> a.isNotEmpty() } }.orEmpty()
            val key = PhoneNumber.canonicalKey(address)
            val contactName = contactNames[key] ?: contactNames[address.trim()]
            val threadId = group.firstNotNullOfOrNull { it.threadId?.takeIf { id -> id > 0 } }
            ConversationSummary(
                threadId = threadId,
                address = address,
                contactName = contactName,
                snippet = ConversationDisplay.snippet(latest.body),
                date = latest.date,
                unreadCount = group.count { it.type == TYPE_INBOX && !it.read },
                messageCount = group.size,
                lastDirection = direction(latest.type),
                latestMessageId = latest.id,
            )
        }
    }

    private fun groupKey(row: RawSmsRow): String {
        val threadId = row.threadId?.takeIf { it > 0 }
        if (threadId != null) return "t:$threadId"
        val canonical = PhoneNumber.canonicalKey(row.address)
        return if (canonical.isNotEmpty()) "a:$canonical" else "raw:${row.address.trim()}"
    }
}
