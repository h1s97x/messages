package com.zenkit.messages.domain.classify

import com.zenkit.messages.domain.format.PhoneNumber

/** 手动纠正后的分类覆盖：会话级按规范化号码，单条按消息 id。 */
data class CategoryOverrides(
    val conversations: Map<String, MessageCategory> = emptyMap(),
    val messages: Map<Long, MessageCategory> = emptyMap(),
) {

    fun categoryFor(
        address: String,
        body: String,
        contactName: String? = null,
        messageId: Long? = null,
    ): MessageCategory {
        val key = keyOf(address)
        if (key.isNotEmpty()) {
            conversations[key]?.let { return it }
        }
        if (messageId != null) {
            messages[messageId]?.let { return it }
        }
        return MessageClassifier.classify(address, body, contactName)
    }

    fun withConversation(address: String, category: MessageCategory): CategoryOverrides {
        val key = keyOf(address)
        if (key.isEmpty()) return this
        return copy(conversations = conversations + (key to category))
    }

    fun withMessage(messageId: Long, category: MessageCategory): CategoryOverrides =
        copy(messages = messages + (messageId to category))

    fun encode(): Set<String> {
        val out = LinkedHashSet<String>()
        conversations.forEach { (key, category) -> out += "c:${category.code()}:$key" }
        messages.forEach { (id, category) -> out += "m:${category.code()}:$id" }
        return out
    }

    companion object {
        fun keyOf(address: String): String =
            PhoneNumber.canonicalKey(address).ifEmpty { address.trim() }

        fun decode(entries: Set<String>?): CategoryOverrides {
            if (entries.isNullOrEmpty()) return CategoryOverrides()
            val conversations = LinkedHashMap<String, MessageCategory>()
            val messages = LinkedHashMap<Long, MessageCategory>()
            for (raw in entries) {
                val parts = raw.split(':', limit = 3)
                if (parts.size != 3) continue
                val category = when (parts[1]) {
                    "M" -> MessageCategory.MESSAGE
                    "N" -> MessageCategory.NOTIFICATION
                    else -> continue
                }
                when (parts[0]) {
                    "c" -> if (parts[2].isNotBlank()) conversations[parts[2]] = category
                    "m" -> parts[2].toLongOrNull()?.let { messages[it] = category }
                }
            }
            return CategoryOverrides(conversations, messages)
        }

        private fun MessageCategory.code(): String = if (this == MessageCategory.MESSAGE) "M" else "N"
    }
}
