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
        val contactName = conversation.contactName.orEmpty()
        return tokens.all { token ->
            title.contains(token) ||
                formatted.contains(token) ||
                raw.contains(token) ||
                canonical.contains(token) ||
                snippet.contains(token) ||
                PinyinSearch.matches(contactName, null, token)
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

    /** 构造正文搜索的 WHERE 子句与参数：匹配正文、号码片段，以及联系人姓名查出的号码。 */
    fun messageFilter(query: String, contactNumbers: List<String>, excludeType: Int): SqlSelection {
        val pattern = likePattern(query)
        val clauses = ArrayList<String>()
        val args = ArrayList<String>()
        clauses += "${TelephonySms.BODY} LIKE ? ESCAPE '\\'"
        args += pattern
        clauses += "${TelephonySms.ADDRESS} LIKE ? ESCAPE '\\'"
        args += pattern
        val numbers = contactNumbers.distinct()
        if (numbers.isNotEmpty()) {
            val placeholders = numbers.joinToString(",") { "?" }
            clauses += "${TelephonySms.ADDRESS} IN ($placeholders)"
            args += numbers
        }
        return SqlSelection(
            selection = "(${clauses.joinToString(" OR ")}) AND ${TelephonySms.TYPE}!=?",
            args = (args + excludeType.toString()).toTypedArray(),
        )
    }
}

data class SqlSelection(val selection: String, val args: Array<String>)

/** SQL 列名常量，避免领域层依赖 Android 的 Telephony 类。 */
private object TelephonySms {
    const val BODY = "body"
    const val ADDRESS = "address"
    const val TYPE = "type"
}
