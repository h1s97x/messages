package com.zenkit.messages.ui

import com.zenkit.messages.domain.model.ConversationSummary

/** 会话归档与多选：纯 Kotlin，方便单测。 */
object ConversationSelection {

    /** 归档与置顶共用规范化号码作为 key。 */
    fun keyOf(address: String): String = ConversationOrder.key(address)

    fun normalizeKeys(raw: Collection<String>): Set<String> =
        raw.mapNotNull { keyOf(it).takeIf { key -> key.isNotEmpty() } }.toCollection(LinkedHashSet())

    /** 拆分普通会话与已归档会话，保留各自原有顺序。 */
    fun splitArchived(
        conversations: List<ConversationSummary>,
        archivedKeys: Set<String>,
    ): Pair<List<ConversationSummary>, List<ConversationSummary>> {
        val visible = ArrayList<ConversationSummary>(conversations.size)
        val archived = ArrayList<ConversationSummary>()
        for (conversation in conversations) {
            if (keyOf(conversation.address) in archivedKeys) archived += conversation else visible += conversation
        }
        return visible to archived
    }

    fun keysOf(conversations: List<ConversationSummary>): List<String> =
        conversations.map { keyOf(it.address) }.filter { it.isNotEmpty() }.distinct()

    fun toggle(selected: Set<String>, key: String): Set<String> {
        if (key.isEmpty()) return selected
        return if (key in selected) selected - key else selected + key
    }

    /** 全部已选时取消全选，否则选中 [keys] 中的全部 key。 */
    fun toggleAll(selected: Set<String>, keys: Collection<String>): Set<String> {
        val valid = keys.filter { it.isNotEmpty() }.distinct()
        if (valid.isEmpty()) return emptySet()
        return if (valid.all { it in selected }) selected - valid.toSet() else selected + valid
    }

    fun allSelected(selected: Set<String>, keys: Collection<String>): Boolean {
        val valid = keys.filter { it.isNotEmpty() }.distinct()
        return valid.isNotEmpty() && valid.all { it in selected }
    }

    /** 数据刷新后只保留仍存在的已选会话。 */
    fun prune(selected: Set<String>, conversations: List<ConversationSummary>): Set<String> {
        if (selected.isEmpty()) return selected
        val existing = keysOf(conversations).toSet()
        return selected.filterTo(LinkedHashSet()) { it in existing }
    }
}
