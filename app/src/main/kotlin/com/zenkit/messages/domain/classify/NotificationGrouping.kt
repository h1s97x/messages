package com.zenkit.messages.domain.classify

import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.model.ConversationSummary

/** 通知页按发送方聚合后的条目。 */
data class NotificationGroup(
    val address: String,
    val senderName: String,
    val latest: ConversationSummary,
    val messageCount: Int,
    val unreadCount: Int,
    val kind: NotificationKind = NotificationKind.OTHER,
)

object NotificationGrouping {

    fun group(notifications: List<ConversationSummary>): List<NotificationGroup> {
        if (notifications.isEmpty()) return emptyList()
        val grouped = LinkedHashMap<String, MutableList<ConversationSummary>>()
        for (conversation in notifications) {
            val key = PhoneNumber.canonicalKey(conversation.address).ifEmpty { conversation.address.trim() }
            grouped.getOrPut(key) { ArrayList() } += conversation
        }
        return grouped.values.mapNotNull { list ->
            val latest = list.maxByOrNull { it.date } ?: return@mapNotNull null
            NotificationGroup(
                address = latest.address,
                senderName = SenderDirectory.displayName(latest.address),
                latest = latest,
                messageCount = list.sumOf { it.messageCount.coerceAtLeast(1) },
                unreadCount = list.sumOf { it.unreadCount },
                kind = NotificationClassifier.classify(latest.snippet),
            )
        }.sortedWith(compareByDescending<NotificationGroup> { it.latest.date }.thenBy { it.address })
    }
}
