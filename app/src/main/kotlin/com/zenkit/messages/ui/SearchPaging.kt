package com.zenkit.messages.ui

import com.zenkit.messages.domain.model.MessageSearchHit

/** 搜索分页追加：按消息 id 去重并保持原有顺序。 */
object SearchPaging {

    fun merge(existing: List<MessageSearchHit>, incoming: List<MessageSearchHit>): List<MessageSearchHit> {
        if (incoming.isEmpty()) return existing
        val seen = existing.mapTo(HashSet()) { it.message.id }
        val result = ArrayList<MessageSearchHit>(existing.size + incoming.size)
        result += existing
        for (hit in incoming) {
            if (seen.add(hit.message.id)) result += hit
        }
        return result
    }
}
