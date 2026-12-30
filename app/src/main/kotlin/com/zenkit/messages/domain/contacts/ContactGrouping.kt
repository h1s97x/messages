package com.zenkit.messages.domain.contacts

import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.model.CallLogItem
import com.zenkit.messages.domain.model.ContactGroupItem
import com.zenkit.messages.domain.model.ContactItem
import com.zenkit.messages.domain.search.PinyinSearch

data class ContactGroupSection(
    val letter: String,
    val items: List<ContactItem>,
)

/** 联系人选择器的分组、索引、搜索与多选工具（纯 Kotlin）。 */
object ContactGrouping {

    val INDEX_LETTERS: List<String> = ('A'..'Z').map { it.toString() }

    /** 分组首字母：优先系统 sortKey 首字母，其次姓名首字母，中文按拼音首字母归类，无法识别归入 `#`。 */
    fun initial(name: String, sortKey: String = ""): String {
        val candidates = listOf(sortKey.trim(), name.trim())
        for (candidate in candidates) {
            val ch = candidate.firstOrNull() ?: continue
            val upper = ch.uppercaseChar()
            if (upper in 'A'..'Z') return upper.toString()
        }
        for (candidate in candidates) {
            val pinyin = PinyinSearch.firstLetter(candidate) ?: continue
            return pinyin.uppercaseChar().toString()
        }
        return "#"
    }

    /** 按首字母分组：A–Z 顺序，`#` 排在最后；组内按 sortKey / 姓名排序。 */
    fun group(contacts: List<ContactItem>): List<ContactGroupSection> {
        if (contacts.isEmpty()) return emptyList()
        val buckets = LinkedHashMap<String, MutableList<ContactItem>>()
        for (contact in contacts) {
            val letter = initial(contact.name, contact.sortKey)
            buckets.getOrPut(letter) { ArrayList() } += contact
        }
        val sortedKeys = buckets.keys.sortedWith(compareBy<String> { it == "#" }.thenBy { it })
        return sortedKeys.map { letter ->
            val sorted = buckets.getValue(letter).sortedWith(
                compareBy<ContactItem> { it.sortKey.lowercase().ifEmpty { it.name.lowercase() } }
                    .thenBy { it.name.lowercase() }
                    .thenBy { it.number },
            )
            ContactGroupSection(letter, sorted)
        }
    }

    fun search(contacts: List<ContactItem>, query: String): List<ContactItem> =
        ContactSearch.filter(contacts, query, limit = 500)

    /** 通话记录按号码去重，保留最新时间并累计次数，按时间倒序。 */
    fun groupCalls(calls: List<CallLogItem>): List<CallLogItem> {
        if (calls.isEmpty()) return emptyList()
        val grouped = LinkedHashMap<String, CallLogItem>()
        for (call in calls) {
            val number = call.number.trim()
            if (number.isEmpty()) continue
            val key = PhoneNumber.canonicalKey(number).ifEmpty { number }
            val existing = grouped[key]
            grouped[key] = if (existing == null) {
                call.copy(number = key)
            } else {
                existing.copy(
                    name = existing.name ?: call.name,
                    date = maxOf(existing.date, call.date),
                    count = existing.count + call.count.coerceAtLeast(1),
                )
            }
        }
        return grouped.values.sortedByDescending { it.date }
    }

    fun searchCalls(calls: List<CallLogItem>, query: String): List<CallLogItem> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return calls
        val lower = trimmed.lowercase()
        val digits = PhoneNumber.digits(trimmed)
        return calls.filter { call ->
            call.name?.lowercase()?.contains(lower) == true ||
                (call.name != null && PinyinSearch.matches(call.name, null, trimmed)) ||
                call.number.lowercase().contains(lower) ||
                call.number.replace(" ", "").contains(trimmed) ||
                (digits.isNotEmpty() && PhoneNumber.digits(call.number).contains(digits))
        }
    }

    fun searchGroups(groups: List<ContactGroupItem>, query: String): List<ContactGroupItem> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return groups
        val lower = trimmed.lowercase()
        return groups.filter { group ->
            group.title.lowercase().contains(lower) ||
                PinyinSearch.matches(group.title, null, trimmed) ||
                group.numbers.any { it.contains(trimmed) }
        }
    }

    /** 勾选 / 取消勾选一个号码，保持选中顺序。 */
    fun toggle(selected: List<String>, number: String): List<String> {
        val trimmed = number.trim()
        if (trimmed.isEmpty()) return selected
        return if (trimmed in selected) selected - trimmed else selected + trimmed
    }

    /** 群组复选框状态：true 全选，false 未选，null 部分选中。 */
    fun groupChecked(selected: List<String>, numbers: List<String>): Boolean? {
        if (numbers.isEmpty()) return false
        val selectedCount = numbers.count { it in selected }
        return when (selectedCount) {
            0 -> false
            numbers.size -> true
            else -> null
        }
    }

    fun toggleGroup(selected: List<String>, numbers: List<String>): List<String> {
        val allSelected = numbers.isNotEmpty() && numbers.all { it in selected }
        return if (allSelected) {
            selected.filterNot { it in numbers }
        } else {
            val out = selected.toMutableList()
            for (number in numbers) {
                if (number !in out) out += number
            }
            out
        }
    }

    /** 回填到收件人输入框：多个号码用逗号分隔。 */
    fun composeAddress(numbers: List<String>): String =
        numbers.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
}
