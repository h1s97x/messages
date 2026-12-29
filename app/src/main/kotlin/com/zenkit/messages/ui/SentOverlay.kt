package com.zenkit.messages.ui

import com.zenkit.messages.domain.format.ConversationDisplay
import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.model.SmsMessage

/**
 * 非默认短信应用发完短信后无法写入系统短信库，用会话内本地叠加层保证刚发出的消息仍可见。
 * 叠加层只存在于本次进程内存中，重启应用后消失。
 */
object SentOverlay {

    /** 按规范化号码聚合的键；空号码退化为去空白原文。 */
    fun addressKey(address: String): String =
        PhoneNumber.canonicalKey(address).ifEmpty { address.trim() }

    /**
     * 将本地已发送消息合并进系统消息列表，按时间升序；同一时间保持原有顺序（系统短信在前、本地消息在后）。
     * 本地消息 id 为负数且按发送顺序递减，因此不能按 id 排在同一时间之后。
     */
    fun mergeMessages(base: List<SmsMessage>, overlay: List<SmsMessage>): List<SmsMessage> {
        if (overlay.isEmpty()) return base
        return (base + overlay).sortedBy { it.date }
    }

    /**
     * 把本地已发送消息合并进会话列表：已有会话更新摘要、时间与条数；没有则新增一条会话。
     * [contactNameOf] 用于新会话补联系人名称。
     */
    fun mergeConversations(
        base: List<ConversationSummary>,
        overlay: List<SmsMessage>,
        contactNameOf: (String) -> String? = { null },
    ): List<ConversationSummary> {
        if (overlay.isEmpty()) return base
        val result = base.toMutableList()
        overlay.groupBy { addressKey(it.address) }.forEach { (key, messages) ->
            // 稳定排序后取最后一个：同一毫秒内以最后发送的那条为准。
            val latest = messages.sortedBy { it.date }.last()
            val index = result.indexOfFirst { addressKey(it.address) == key }
            if (index >= 0) {
                val old = result[index]
                result[index] = if (latest.date >= old.date) {
                    old.copy(
                        threadId = old.threadId ?: latest.threadId,
                        contactName = old.contactName ?: contactNameOf(key),
                        snippet = ConversationDisplay.snippet(latest.body),
                        date = latest.date,
                        messageCount = old.messageCount + messages.size,
                        lastDirection = SmsDirection.SENT,
                        latestMessageId = latest.id,
                    )
                } else {
                    old.copy(messageCount = old.messageCount + messages.size)
                }
            } else {
                result += ConversationSummary(
                    threadId = latest.threadId,
                    address = latest.address,
                    contactName = contactNameOf(key),
                    snippet = ConversationDisplay.snippet(latest.body),
                    date = latest.date,
                    unreadCount = 0,
                    messageCount = messages.size,
                    lastDirection = SmsDirection.SENT,
                    latestMessageId = latest.id,
                )
            }
        }
        return result.sortedWith(compareByDescending<ConversationSummary> { it.date })
    }
}
