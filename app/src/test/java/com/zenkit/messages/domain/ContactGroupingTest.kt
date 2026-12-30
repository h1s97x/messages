package com.zenkit.messages.domain

import com.zenkit.messages.domain.contacts.ContactGrouping
import com.zenkit.messages.domain.model.CallLogItem
import com.zenkit.messages.domain.model.ContactGroupItem
import com.zenkit.messages.domain.model.ContactItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ContactGroupingTest {

    @Test
    fun initialPrefersSortKeyThenNameThenHash() {
        assertEquals("Z", ContactGrouping.initial("张三", "zhangsan"))
        assertEquals("A", ContactGrouping.initial("Alice"))
        assertEquals("B", ContactGrouping.initial("Bob", "阿波"))
        assertEquals("W", ContactGrouping.initial("王五"))
        assertEquals("Z", ContactGrouping.initial("张三"))
        assertEquals("#", ContactGrouping.initial(""))
        assertEquals("#", ContactGrouping.initial("𠮷"))
    }

    @Test
    fun groupSortsLettersAndItems() {
        val contacts = listOf(
            ContactItem("王五", "13700137000"),
            ContactItem("张三", "13800138000", sortKey = "zhangsan"),
            ContactItem("Bob", "13900139000"),
            ContactItem("Alice", "13600136000", sortKey = "alice"),
            ContactItem("张伟", "13500135000", sortKey = "zhangwei"),
        )
        val sections = ContactGrouping.group(contacts)
        assertEquals(listOf("A", "B", "W", "Z"), sections.map { it.letter })
        assertEquals(listOf("Alice"), sections[0].items.map { it.name })
        assertEquals(listOf("王五"), sections[2].items.map { it.name })
        assertEquals(listOf("张三", "张伟"), sections[3].items.map { it.name })
        assertEquals(26, ContactGrouping.INDEX_LETTERS.size)
        assertTrue(ContactGrouping.group(emptyList()).isEmpty())
    }

    @Test
    fun searchMatchesNameAndNumber() {
        val contacts = listOf(
            ContactItem("张三", "13800138000", sortKey = "zhangsan"),
            ContactItem("李四", "13900139000", sortKey = "lisi"),
        )
        assertEquals(listOf("张三"), ContactGrouping.search(contacts, "张").map { it.name })
        assertEquals(listOf("李四"), ContactGrouping.search(contacts, "1390013").map { it.name })
        assertEquals(2, ContactGrouping.search(contacts, "").size)
        assertTrue(ContactGrouping.search(contacts, "不存在").isEmpty())
        assertEquals(listOf("张三"), ContactGrouping.search(contacts, "zs").map { it.name })
        assertEquals(listOf("李四"), ContactGrouping.search(contacts, "lisi").map { it.name })
        assertEquals(listOf("李四"), ContactGrouping.search(contacts, "ls").map { it.name })
    }

    @Test
    fun groupPlacesChineseWithoutSortKeyByPinyinInitial() {
        val contacts = listOf(
            ContactItem("王五", "13700137000"),
            ContactItem("张三", "13800138000"),
            ContactItem("李四", "13900139000"),
        )
        val sections = ContactGrouping.group(contacts)
        assertEquals(listOf("L", "W", "Z"), sections.map { it.letter })
        assertEquals(listOf("李四"), sections[0].items.map { it.name })
        assertEquals(listOf("王五"), sections[1].items.map { it.name })
        assertEquals(listOf("张三"), sections[2].items.map { it.name })
    }

    @Test
    fun groupCallsDeduplicatesByCanonicalNumber() {
        val calls = listOf(
            CallLogItem(number = "+86 138 0013 8000", name = "张三", date = 1000, count = 1),
            CallLogItem(number = "13800138000", name = null, date = 3000, count = 2),
            CallLogItem(number = "10086", name = null, date = 2000, count = 1),
        )
        val grouped = ContactGrouping.groupCalls(calls)
        assertEquals(2, grouped.size)
        assertEquals("13800138000", grouped[0].number)
        assertEquals("张三", grouped[0].name)
        assertEquals(3000L, grouped[0].date)
        assertEquals(3, grouped[0].count)
        assertEquals("10086", grouped[1].number)
    }

    @Test
    fun searchCallsAndGroups() {
        val calls = listOf(
            CallLogItem(number = "13800138000", name = "张三", date = 1000),
            CallLogItem(number = "10086", name = null, date = 2000),
        )
        assertEquals(listOf("张三"), ContactGrouping.searchCalls(calls, "张").map { it.name })
        assertEquals(listOf("张三"), ContactGrouping.searchCalls(calls, "zs").map { it.name })
        assertEquals(listOf("10086"), ContactGrouping.searchCalls(calls, "10086").map { it.number })
        assertEquals(2, ContactGrouping.searchCalls(calls, " ").size)

        val groups = listOf(
            ContactGroupItem(id = 1L, title = "同事", numbers = listOf("13800138000", "13900139000")),
            ContactGroupItem(id = 2L, title = "家人", numbers = listOf("13600136000")),
        )
        assertEquals(listOf("家人"), ContactGrouping.searchGroups(groups, "家").map { it.title })
        assertEquals(listOf("家人"), ContactGrouping.searchGroups(groups, "jr").map { it.title })
        assertEquals(listOf("同事"), ContactGrouping.searchGroups(groups, "ts").map { it.title })
        assertEquals(listOf("同事"), ContactGrouping.searchGroups(groups, "1390013").map { it.title })
        assertEquals(2, ContactGrouping.searchGroups(groups, "").size)
    }

    @Test
    fun multiSelectToggleAndTriState() {
        var selected = emptyList<String>()
        selected = ContactGrouping.toggle(selected, " 13800138000 ")
        selected = ContactGrouping.toggle(selected, "13900139000")
        assertEquals(listOf("13800138000", "13900139000"), selected)
        selected = ContactGrouping.toggle(selected, "13800138000")
        assertEquals(listOf("13900139000"), selected)
        assertEquals(selected, ContactGrouping.toggle(selected, "   "))

        val numbers = listOf("13800138000", "13900139000")
        assertEquals(false, ContactGrouping.groupChecked(emptyList(), numbers))
        assertEquals(null, ContactGrouping.groupChecked(listOf("13800138000"), numbers))
        assertEquals(true, ContactGrouping.groupChecked(numbers, numbers))
        assertEquals(false, ContactGrouping.groupChecked(emptyList(), emptyList()))

        val partial = listOf("13800138000")
        val merged = ContactGrouping.toggleGroup(partial, numbers)
        assertEquals(numbers, merged)
        val cleared = ContactGrouping.toggleGroup(numbers, numbers)
        assertTrue(cleared.isEmpty())
    }

    @Test
    fun composeAddressJoinsWithCommaSpace() {
        assertEquals("13800138000, 13900139000", ContactGrouping.composeAddress(listOf(" 13800138000 ", "13900139000", "")))
        assertEquals("", ContactGrouping.composeAddress(emptyList()))
    }
}
