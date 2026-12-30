package com.zenkit.messages.domain.contacts

import com.zenkit.messages.domain.model.ContactItem
import com.zenkit.messages.domain.model.ConversationSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
    fun filterByPinyinInitialsAndSortKeyFullPinyin() {
        val withSortKey = listOf(
            ContactItem(name = "张三", number = "13800138000", sortKey = "zhang san"),
            ContactItem(name = "李四", number = "13900139000", sortKey = "lisi"),
            ContactItem(name = "王五", number = "13612345678"),
        )
        assertEquals(listOf("张三"), ContactSearch.filter(withSortKey, "zs").map { it.name })
        assertEquals(listOf("张三"), ContactSearch.filter(withSortKey, "zhang").map { it.name })
        assertEquals(listOf("张三"), ContactSearch.filter(withSortKey, "zhang san").map { it.name })
        assertEquals(listOf("李四"), ContactSearch.filter(withSortKey, "lisi").map { it.name })
        assertEquals(listOf("李四"), ContactSearch.filter(withSortKey, "ls").map { it.name })
        assertEquals(listOf("王五"), ContactSearch.filter(withSortKey, "ww").map { it.name })
        assertTrue(ContactSearch.filter(withSortKey, "abc").isEmpty())
        assertEquals(listOf("Alice"), ContactSearch.filter(contacts, "ali").map { it.name })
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

    @Test
    fun matchingByNumberPrefixAndNameSkipsExactAndDedupes() {
        fun conv(address: String, name: String? = null, date: Long = 0L) = ConversationSummary(
            threadId = null,
            address = address,
            contactName = name,
            snippet = "s",
            date = date,
        )
        val list = listOf(
            conv("13800138000", "张三"),
            conv("13900139000", null),
            conv("+86 138 0013 8000", null),
            conv("13612345678", "李四"),
            conv("10086", "移动客服"),
        )
        assertEquals(listOf("13800138000"), RecipientSuggestions.matching(list, "138").map { it.address })
        assertTrue(RecipientSuggestions.matching(list, "13800138000").isEmpty())
        assertEquals(listOf("13612345678"), RecipientSuggestions.matching(list, "李").map { it.address })
        assertEquals(listOf("13800138000"), RecipientSuggestions.matching(list, "张").map { it.address })
        assertEquals(listOf("13800138000"), RecipientSuggestions.matching(list, "zs").map { it.address })
        assertEquals(listOf("13612345678"), RecipientSuggestions.matching(list, "ls").map { it.address })
        assertEquals(
            listOf("13800138000", "13900139000", "13612345678"),
            RecipientSuggestions.matching(list, "13").map { it.address },
        )
    }

    @Test
    fun matchingEmptyOrMultiRecipientQueriesReturnEmpty() {
        val list = listOf(
            ConversationSummary(threadId = null, address = "13800138000", contactName = "张三", snippet = "s", date = 0L),
        )
        assertTrue(RecipientSuggestions.matching(list, "").isEmpty())
        assertTrue(RecipientSuggestions.matching(list, "  ").isEmpty())
        assertTrue(RecipientSuggestions.matching(list, "138,139").isEmpty())
        assertTrue(RecipientSuggestions.matching(list, "138；139").isEmpty())
        assertTrue(RecipientSuggestions.matching(list, "138;139").isEmpty())
        assertTrue(RecipientSuggestions.matching(list, "138，139").isEmpty())
    }

    @Test
    fun matchingRespectsLimit() {
        val list = (0 until 5).map { index ->
            ConversationSummary(
                threadId = null,
                address = "1380013800$index",
                contactName = "好友$index",
                snippet = "s",
                date = index.toLong(),
            )
        }
        assertEquals(2, RecipientSuggestions.matching(list, "138", limit = 2).size)
        assertEquals(5, RecipientSuggestions.matching(list, "好友", limit = 10).size)
    }

    @Test
    fun canSaveToContactsOnlyForUnknownValidNumbers() {
        assertTrue(ContactActions.canSaveToContacts("13800138000", null))
        assertTrue(ContactActions.canSaveToContacts(" +86 138 0013 8000 ", null))
        assertTrue(ContactActions.canSaveToContacts("13800138000", "  "))
        assertFalse(ContactActions.canSaveToContacts("13800138000", "张三"))
        assertFalse(ContactActions.canSaveToContacts("", null))
        assertFalse(ContactActions.canSaveToContacts("   ", null))
        assertFalse(ContactActions.canSaveToContacts("123", null))
        assertFalse(ContactActions.canSaveToContacts("10086", null))
        assertFalse(ContactActions.canSaveToContacts("10690000", null))
    }
}
