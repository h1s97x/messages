package com.zenkit.messages.domain

import com.zenkit.messages.domain.format.ConversationDisplay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ConversationDisplayTest {

    @Test
    fun titlePrefersContactNameThenFormattedNumber() {
        assertEquals("张三", ConversationDisplay.title("13800138000", " 张三 "))
        assertEquals("138 0013 8000", ConversationDisplay.title("13800138000", null))
        assertEquals("10086", ConversationDisplay.title("10086", "   "))
        assertEquals("未知号码", ConversationDisplay.title("", null))
    }

    @Test
    fun subtitleOnlyWhenContactNameExists() {
        assertEquals("138 0013 8000", ConversationDisplay.subtitle("13800138000", "张三"))
        assertEquals("10086", ConversationDisplay.subtitle("10086", "中国移动"))
        assertNull(ConversationDisplay.subtitle("13800138000", null))
        assertNull(ConversationDisplay.subtitle("13800138000", "  "))
    }

    @Test
    fun snippetCollapsesWhitespaceAndHandlesBlank() {
        assertEquals("你好 明天见", ConversationDisplay.snippet("  你好\n\n明天见  "))
        assertEquals("a b c", ConversationDisplay.snippet("a\tb\r\nc"))
        assertEquals("（空白短信）", ConversationDisplay.snippet(""))
        assertEquals("（空白短信）", ConversationDisplay.snippet(" \n "))
    }

    @Test
    fun unreadBadgeCapsAt99Plus() {
        assertNull(ConversationDisplay.unreadBadge(0))
        assertNull(ConversationDisplay.unreadBadge(-1))
        assertEquals("1", ConversationDisplay.unreadBadge(1))
        assertEquals("99", ConversationDisplay.unreadBadge(99))
        assertEquals("99+", ConversationDisplay.unreadBadge(100))
    }

    @Test
    fun initialsForChineseLatinAndNumbers() {
        assertEquals("张", ConversationDisplay.initials("张三"))
        assertEquals("A", ConversationDisplay.initials("Alice"))
        assertEquals("AL", ConversationDisplay.initials("Alice Lin"))
        assertEquals("86", ConversationDisplay.initials("10086"))
        assertEquals("00", ConversationDisplay.initials("138 0013 8000"))
        assertEquals("#", ConversationDisplay.initials("   "))
        assertEquals("#", ConversationDisplay.initials("——"))
    }
}
