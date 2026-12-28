package com.zenkit.messages.domain.search

import com.zenkit.messages.domain.format.ConversationDisplay
import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.model.ConversationSummary

/** 会话列表搜索：空格分词，多个关键词需同时命中标题、号码或最近内容。 */
object ConversationSearch {

    fun tokenize(query: String): List<String> =
        query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }

    fun matches(conversation: ConversationSummary, tokens: List<String>): Boolean {
        if (tokens.isEmpty()) return true
        val title = ConversationDisplay.title(conversation.address, conversation.contactName).lowercase()
        val formatted = PhoneNumber.format(conversation.address).lowercase()
        val raw = conversation.address.lowercase()
        val canonical = PhoneNumber.canonicalKey(conversation.address).lowercase()
        val snippet = conversation.snippet.lowercase()
        return tokens.all { token ->
            title.contains(token) ||
                formatted.contains(token) ||
                raw.contains(token) ||
                canonical.contains(token) ||
                snippet.contains(token)
        }
    }

    fun filter(conversations: List<ConversationSummary>, query: String): List<ConversationSummary> {
        val tokens = tokenize(query)
        if (tokens.isEmpty()) return conversations
        return conversations.filter { matches(it, tokens) }
    }
}

/** 构造 SQLite LIKE 模式并转义 %、_、\，配套 `ESCAPE '\'` 使用。 */
object SearchQuery {
    fun likePattern(query: String): String {
        val escaped = query
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        return "%$escaped%"
    }
}
