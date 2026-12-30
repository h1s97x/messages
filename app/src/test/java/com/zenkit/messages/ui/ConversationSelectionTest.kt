package com.zenkit.messages.ui

import com.zenkit.messages.domain.model.ConversationSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConversationSelectionTest {

    private fun conv(address: String, date: Long = 0L) = ConversationSummary(
        threadId = null,
        address = address,
        contactName = null,
        snippet = "s",
        date = date,
    )

    @Test
    fun splitArchivedKeepsOrderAndUsesCanonicalKeys() {
        val list = listOf(
            conv("+86 138 0013 8000", 4),
            conv("10086", 3),
            conv("13800138000", 2),
            conv("13900139000", 1),
        )
        assertEquals(setOf("13800138000", "10086"), ConversationSelection.normalizeKeys(listOf("+86 138 0013 8000", "  ", "10086")))
        val keys = ConversationSelection.normalizeKeys(listOf("13800138000"))
        val (visible, archived) = ConversationSelection.splitArchived(list, keys)
        assertEquals(listOf(3L, 1L), visible.map { it.date })
        assertEquals(listOf("10086", "13900139000"), visible.map { it.address })
        assertEquals(listOf("+86 138 0013 8000", "13800138000"), archived.map { it.address })
    }

    @Test
    fun toggleAndToggleAll() {
        assertEquals(setOf("a"), ConversationSelection.toggle(emptySet(), "a"))
        assertEquals(emptySet(), ConversationSelection.toggle(setOf("a"), "a"))
        assertEquals(setOf("a"), ConversationSelection.toggle(setOf("a"), ""))

        val keys = listOf("a", "b", "a")
        assertEquals(setOf("a", "b"), ConversationSelection.toggleAll(emptySet(), keys))
        assertTrue(ConversationSelection.allSelected(setOf("a", "b", "c"), keys))
        assertFalse(ConversationSelection.allSelected(setOf("a"), keys))
        assertFalse(ConversationSelection.allSelected(emptySet(), emptyList()))
        assertEquals(emptySet(), ConversationSelection.toggleAll(setOf("a", "b"), keys))
        assertEquals(setOf("a", "b", "c"), ConversationSelection.toggleAll(setOf("a", "c"), listOf("a", "b")))
        assertEquals(emptySet(), ConversationSelection.toggleAll(emptySet(), emptyList()))
    }

    @Test
    fun pruneDropsMissingConversations() {
        val list = listOf(conv("13800138000"), conv("10086"))
        assertEquals(setOf("13800138000"), ConversationSelection.prune(setOf("13800138000", "13900139000"), list))
        assertEquals(emptySet(), ConversationSelection.prune(emptySet(), list))
    }
}
