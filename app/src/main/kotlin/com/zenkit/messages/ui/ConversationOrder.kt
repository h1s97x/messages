package com.zenkit.messages.ui

import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.model.ConversationSummary

/** 会话排序：置顶会话按原顺序排在前面，其余保持原顺序（默认按时间倒序）。 */
object ConversationOrder {

    fun key(address: String): String = PhoneNumber.canonicalKey(address).ifEmpty { address.trim() }

    fun sort(
        conversations: List<ConversationSummary>,
        pinnedKeys: Set<String>,
    ): List<ConversationSummary> {
        if (pinnedKeys.isEmpty()) return conversations
        val (pinned, rest) = conversations.partition { key(it.address) in pinnedKeys }
        return pinned + rest
    }
}
