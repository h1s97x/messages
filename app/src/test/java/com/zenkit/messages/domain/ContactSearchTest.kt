package com.zenkit.messages.domain.contacts

import com.zenkit.messages.domain.model.ContactItem
import com.zenkit.messages.domain.model.ConversationSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ContactSearchTest {

    private val contacts = listOf(
        ContactItem(name = "张三", number = "+86 138 0013 8000"),
        ContactItem(name = "李四", number = "13900139000"),
        ContactItem(name = "Alice", number = "10086"),
        ContactItem(name = "王五", number = "136 1234 5678"),
    )

    @Test
    fun filterByNameNumberAndDigits() {
        assertEquals(listOf("张三"), ContactSearch.filter(contacts, "张").map { it.name })
        assertEquals(listOf("Alice"), ContactSearch.filter(contacts, "ALI").map { it.name })
        assertEquals(listOf("张三"), ContactSearch.filter(contacts, "13800138000").map { it.name })
        assertEquals(listOf("李四"), ContactSearch.filter(contacts, "139 0013").map { it.name })
        assertEquals(listOf("王五"), ContactSearch.filter(contacts, "12345678").map { it.name })
        assertEquals(listOf("Alice"), ContactSearch.filter(contacts, "10086").map { it.name })
    }

    @Test
    fun filterEmptyQueryReturnsAllUpToLimit() {
        assertEquals(4, ContactSearch.filter(contacts, "").size)
        assertEquals(4, ContactSearch.filter(contacts, "  ").size)
        assertEquals(2, ContactSearch.filter(contacts, "", limit = 2).size)
        assertTrue(ContactSearch.filter(contacts, "不存在").isEmpty())
    }

    @Test
    fun filterRespectsLimit() {
        assertEquals(1, ContactSearch.filter(contacts, "", limit = 1).size)
        assertEquals(1, ContactSearch.filter(contacts, "1", limit = 1).size)
    }

    @Test
    fun recentDeduplicatesCanonicalNumbersAndKeepsOrder() {
        fun conv(address: String, date: Long, name: String? = null) = ConversationSummary(
            threadId = null,
            address = address,
            contactName = name,
            snippet = "s",
            date = date,
        )
        val list = listOf(
            conv("+86 138 0013 8000", 500, "张三"),
            conv("13800138000", 400),
            conv("10086", 300),
            conv("  ", 200),
            conv("13900139000", 100),
        )
        val recent = RecipientSuggestions.recent(list, limit = 2)
        assertEquals(listOf("+86 138 0013 8000", "10086"), recent.map { it.address })
        assertEquals(3, RecipientSuggestions.recent(list, limit = 10).size)
        assertTrue(RecipientSuggestions.recent(emptyList()).isEmpty())
        assertTrue(RecipientSuggestions.recent(list, limit = 0).size == 1)
    }
}
