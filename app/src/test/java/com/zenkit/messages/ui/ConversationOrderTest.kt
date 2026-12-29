package com.zenkit.messages.ui

import com.zenkit.messages.domain.model.ConversationSummary
import kotlin.test.Test
import kotlin.test.assertEquals

class ConversationOrderTest {

    private fun conversation(address: String, date: Long) = ConversationSummary(
        threadId = null,
        address = address,
        snippet = "snippet",
        date = date,
    )

    @Test
    fun keyNormalizesChineseNumbers() {
        assertEquals("13800138000", ConversationOrder.key("+86 138 0013 8000"))
        assertEquals("10086", ConversationOrder.key(" 10086 "))
        assertEquals("", ConversationOrder.key("   "))
    }

    @Test
    fun emptyPinsKeepsOriginalOrder() {
        val list = listOf(conversation("10086", 300), conversation("13800138000", 200))
        assertEquals(list, ConversationOrder.sort(list, emptySet()))
    }

    @Test
    fun pinnedConversationsMoveToTopKeepingRelativeOrder() {
        val a = conversation("+86 138 0013 8000", 300)
        val b = conversation("10086", 200)
        val c = conversation("13900139000", 100)
        val sorted = ConversationOrder.sort(listOf(a, b, c), setOf("10086", "13900139000"))
        assertEquals(listOf("10086", "13900139000", "+86 138 0013 8000"), sorted.map { it.address })
    }

    @Test
    fun pinsForAbsentKeysAreIgnored() {
        val a = conversation("10086", 300)
        val b = conversation("13800138000", 200)
        val sorted = ConversationOrder.sort(listOf(a, b), setOf("99999"))
        assertEquals(listOf(a, b), sorted)
    }
}
