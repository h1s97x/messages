package com.zenkit.messages.domain

import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.search.ConversationSearch
import com.zenkit.messages.domain.search.SearchQuery
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConversationSearchTest {

    private val zhangSan = ConversationSummary(
        threadId = 1,
        address = "+8613800138000",
        contactName = "张三",
        snippet = "明天上午十点开会",
        date = 3000,
        unreadCount = 2,
        lastDirection = SmsDirection.INBOX,
    )
    private val service = ConversationSummary(
        threadId = 2,
        address = "10086",
        contactName = "中国移动",
        snippet = "您本月流量已使用 5GB",
        date = 2000,
        lastDirection = SmsDirection.INBOX,
    )
    private val unknown = ConversationSummary(
        threadId = null,
        address = "13900139000",
        contactName = null,
        snippet = "快递已放门口",
        date = 1000,
        lastDirection = SmsDirection.SENT,
    )
    private val all = listOf(zhangSan, service, unknown)

    private fun titles(query: String): List<String> =
        ConversationSearch.filter(all, query).map { it.address }

    @Test
    fun blankQueryReturnsAll() {
        assertEquals(3, ConversationSearch.filter(all, "").size)
        assertEquals(3, ConversationSearch.filter(all, "   ").size)
        assertEquals(emptyList(), ConversationSearch.tokenize("  "))
    }

    @Test
    fun matchesByNameNumberAndSnippet() {
        assertEquals(listOf("+8613800138000"), titles("张"))
        assertEquals(listOf("+8613800138000"), titles("13800138000"))
        assertEquals(listOf("+8613800138000"), titles("8000"))
        assertEquals(listOf("+8613800138000"), titles("开会"))
        assertEquals(listOf("10086"), titles("移动"))
        assertEquals(listOf("10086"), titles("5gb"))
        assertEquals(listOf("13900139000"), titles("139 0013 9000"))
        assertEquals(emptyList(), titles("不存在"))
    }

    @Test
    fun matchesContactNamePinyinInitials() {
        assertEquals(listOf("+8613800138000"), titles("zs"))
        assertEquals(listOf("+8613800138000"), titles("ZS"))
        assertEquals(listOf("10086"), titles("zgyd"))
        assertEquals(listOf("10086"), titles("yd"))
        assertEquals(listOf("+8613800138000"), titles("zs 138"))
        assertEquals(emptyList(), titles("ls"))
    }

    @Test
    fun multipleTokensRequireAllMatches() {
        assertEquals(listOf("+8613800138000"), titles("张 138"))
        assertEquals(listOf("+8613800138000"), titles("张 开会"))
        assertEquals(emptyList(), titles("张 10086"))
    }

    @Test
    fun tokenizeLowercasesAndSplitsOnWhitespace() {
        assertEquals(listOf("hello", "world"), ConversationSearch.tokenize("  Hello\nWorld "))
    }

    @Test
    fun likePatternEscapesWildcards() {
        assertEquals("%100\\%%", SearchQuery.likePattern("100%"))
        assertEquals("%a\\_b%", SearchQuery.likePattern("a_b"))
        assertEquals("%c\\\\d%", SearchQuery.likePattern("c\\d"))
        assertTrue(SearchQuery.likePattern("短信").startsWith("%"))
    }
}
