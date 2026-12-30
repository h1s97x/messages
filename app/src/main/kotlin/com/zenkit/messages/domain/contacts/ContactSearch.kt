package com.zenkit.messages.domain.contacts

import com.zenkit.messages.domain.classify.MessageClassifier
import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.model.ContactItem
import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.search.PinyinSearch

/** 联系人选择与最近收件人联想（纯 Kotlin）。 */
object ContactSearch {

    fun filter(contacts: List<ContactItem>, query: String, limit: Int = 30): List<ContactItem> {
        val trimmed = query.trim()
        val max = limit.coerceAtLeast(1)
        if (trimmed.isEmpty()) return contacts.take(max)
        val lower = trimmed.lowercase()
        val digits = PhoneNumber.digits(trimmed)
        return contacts.asSequence()
            .filter { contact ->
                contact.name.lowercase().contains(lower) ||
                    PinyinSearch.matches(contact.name, contact.sortKey, trimmed) ||
                    contact.number.replace(" ", "").replace("-", "").contains(trimmed) ||
                    (digits.isNotEmpty() && PhoneNumber.digits(contact.number).contains(digits))
            }
            .take(max)
            .toList()
    }
}

/** 陌生号码快捷操作判断（纯 Kotlin）。 */
object ContactActions {

    /** 未保存到通讯录且不是服务号的可用号码才展示「保存到联系人」。 */
    fun canSaveToContacts(address: String, contactName: String?): Boolean {
        if (!contactName.isNullOrBlank()) return false
        val trimmed = address.trim()
        if (trimmed.isEmpty()) return false
        return PhoneNumber.isValid(trimmed) && !MessageClassifier.isServiceAddress(trimmed, null)
    }
}

/** 新建会话时展示的最近会话收件人。 */
object RecipientSuggestions {

    fun recent(conversations: List<ConversationSummary>, limit: Int = 5): List<ConversationSummary> {
        val max = limit.coerceAtLeast(1)
        val seen = HashSet<String>()
        val result = ArrayList<ConversationSummary>()
        for (conversation in conversations) {
            val key = PhoneNumber.canonicalKey(conversation.address).ifEmpty { conversation.address.trim() }
            if (key.isEmpty() || !seen.add(key)) continue
            result += conversation
            if (result.size >= max) break
        }
        return result
    }

    /** 按已输入内容联想历史会话：支持姓名片段或号码前缀，跳过已完整输入的同一号码。 */
    fun matching(
        conversations: List<ConversationSummary>,
        query: String,
        limit: Int = 5,
    ): List<ConversationSummary> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.any { it == ',' || it == ';' || it == '，' || it == '；' }) return emptyList()
        val max = limit.coerceAtLeast(1)
        val lower = trimmed.lowercase()
        val digits = PhoneNumber.digits(trimmed)
        val queryKey = PhoneNumber.canonicalKey(trimmed).ifEmpty { trimmed }
        val seen = HashSet<String>()
        val result = ArrayList<ConversationSummary>()
        for (conversation in conversations) {
            val key = PhoneNumber.canonicalKey(conversation.address).ifEmpty { conversation.address.trim() }
            if (key.isEmpty() || key == queryKey) continue
            val name = conversation.contactName?.trim().orEmpty()
            val nameMatch = name.isNotEmpty() &&
                (name.lowercase().contains(lower) || PinyinSearch.matches(name, null, trimmed))
            val numberMatch = digits.isNotEmpty() &&
                (PhoneNumber.digits(conversation.address).startsWith(digits) || key.startsWith(queryKey))
            if (!nameMatch && !numberMatch) continue
            if (!seen.add(key)) continue
            result += conversation
            if (result.size >= max) break
        }
        return result
    }
}
