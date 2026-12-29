package com.zenkit.messages.domain.contacts

import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.model.ContactItem
import com.zenkit.messages.domain.model.ConversationSummary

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
                    contact.number.replace(" ", "").replace("-", "").contains(trimmed) ||
                    (digits.isNotEmpty() && PhoneNumber.digits(contact.number).contains(digits))
            }
            .take(max)
            .toList()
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
}
