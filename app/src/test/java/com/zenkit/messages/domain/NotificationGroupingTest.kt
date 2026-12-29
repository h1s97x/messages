package com.zenkit.messages.domain

import com.zenkit.messages.domain.classify.NotificationGrouping
import com.zenkit.messages.domain.model.ConversationSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NotificationGroupingTest {

    private fun conversation(
        address: String,
        date: Long,
        unread: Int = 0,
        count: Int = 1,
        threadId: Long? = null,
    ) = ConversationSummary(
        threadId = threadId,
        address = address,
        snippet = "内容$date",
        date = date,
        unreadCount = unread,
        messageCount = count,
    )

    @Test
    fun groupsBySenderAndKeepsLatest() {
        val groups = NotificationGrouping.group(
            listOf(
                conversation("10086", date = 1000, unread = 1, count = 1, threadId = 1),
                conversation("10086", date = 3000, unread = 2, count = 2, threadId = 2),
                conversation("10010", date = 2000, unread = 0, count = 1, threadId = 3),
            ),
        )
        assertEquals(2, groups.size)
        val first = groups[0]
        assertEquals("10086", first.address)
        assertEquals("中国移动", first.senderName)
        assertEquals(3000L, first.latest.date)
        assertEquals(3, first.messageCount)
        assertEquals(3, first.unreadCount)
        val second = groups[1]
        assertEquals("10010", second.address)
        assertEquals("中国联通", second.senderName)
        assertEquals(1, second.messageCount)
        assertEquals(0, second.unreadCount)
    }

    @Test
    fun mergesSameNumberWrittenDifferently() {
        val groups = NotificationGrouping.group(
            listOf(
                conversation("+86 138 0013 8000", date = 1000, unread = 1),
                conversation("13800138000", date = 2000, unread = 1),
            ),
        )
        assertEquals(1, groups.size)
        assertEquals("13800138000", groups[0].address)
        assertEquals("138 0013 8000", groups[0].senderName)
        assertEquals(2, groups[0].messageCount)
        assertEquals(2, groups[0].unreadCount)
    }

    @Test
    fun emptyInputReturnsEmptyList() {
        assertTrue(NotificationGrouping.group(emptyList()).isEmpty())
    }
}
