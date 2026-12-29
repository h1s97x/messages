package com.zenkit.messages.ui

import com.zenkit.messages.domain.model.SmsMessage

/**
 * 聊天页滚动定位规则：从搜索结果进入时定位到目标短信，其余场景滚动到最新一条。
 * 纯函数抽离便于单元测试。
 */
object ChatScrollTarget {
    /** 目标短信在列表中的下标；未指定或已被删除时返回 null。 */
    fun indexOf(messages: List<SmsMessage>, focusMessageId: Long?): Int? {
        if (focusMessageId == null) return null
        val index = messages.indexOfFirst { it.id == focusMessageId }
        return index.takeIf { it >= 0 }
    }

    /**
     * 列表应滚动到的 item 下标：命中目标时多留一条上一条短信作为上下文，
     * 没有目标或列表为空时落到最后一条。
     */
    fun scrollIndex(messages: List<SmsMessage>, focusMessageId: Long?): Int {
        if (messages.isEmpty()) return 0
        val target = indexOf(messages, focusMessageId)
        return if (target != null) (target - 1).coerceAtLeast(0) else messages.lastIndex
    }
}
