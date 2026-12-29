package com.zenkit.messages.domain

import com.zenkit.messages.domain.search.SearchQuery
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class SearchQueryTest {

    @Test
    fun likePatternEscapesWildcards() {
        assertEquals("%abc%", SearchQuery.likePattern("abc"))
        assertEquals("%100\\%%", SearchQuery.likePattern("100%"))
        assertEquals("%a\\_b%", SearchQuery.likePattern("a_b"))
        assertEquals("%c\\\\d%", SearchQuery.likePattern("c\\d"))
    }

    @Test
    fun messageFilterWithoutContacts() {
        val filter = SearchQuery.messageFilter("100%", emptyList(), excludeType = 3)
        assertFalse(filter.selection.contains(" IN ("))
        assertEquals(
            "(body LIKE ? ESCAPE '\\' OR address LIKE ? ESCAPE '\\') AND type!=?",
            filter.selection,
        )
        assertContentEquals(arrayOf("%100\\%%", "%100\\%%", "3"), filter.args)
    }

    @Test
    fun messageFilterWithContactNumbers() {
        val filter = SearchQuery.messageFilter("张三", listOf("13800138000", "13800138000"), excludeType = 3)
        assertEquals(
            "(body LIKE ? ESCAPE '\\' OR address LIKE ? ESCAPE '\\' OR address IN (?)) AND type!=?",
            filter.selection,
        )
        assertContentEquals(arrayOf("%张三%", "%张三%", "13800138000", "3"), filter.args)
    }
}
