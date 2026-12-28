package com.zenkit.messages.ui

import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.model.MessageSearchHit
import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.model.SmsMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SentOverlayTest {

    private fun message(
        id: Long,
        address: String = "+86 138 0013 8000",
        body: String = "新消息$id",
        date: Long = 5000,
        threadId: Long? = null,
    ) = SmsMessage(
        id = id,
        threadId = threadId,
        address = address,
        body = body,
        date = date,
        direction = SmsDirection.SENT,
        read = true,
    )

    @Test
    fun addressKeyUsesCanonicalNumber() {
        assertEquals("13800138000", SentOverlay.addressKey("+86 138 0013 8000"))
        assertEquals("10086", SentOverlay.addressKey(" 10086 "))
        assertEquals("", SentOverlay.addressKey("   "))
    }

    @Test
    fun mergeMessagesSortsByDateAndId() {
        val base = listOf(
            message(1, body = "a", date = 1000),
            message(3, body = "c", date = 3000),
        )
        val overlay = listOf(
            message(-1, body = "b", date = 2000),
            message(-2, body = "d", date = 3000),
        )
        val merged = SentOverlay.mergeMessages(base, overlay)
        assertEquals(listOf("a", "b", "c", "d"), merged.map { it.body })
        assertEquals(base, SentOverlay.mergeMessages(base, emptyList()))
    }

    @Test
    fun mergeConversationsUpdatesExistingConversation() {
        val base = listOf(
            ConversationSummary(
                threadId = 7,
                address = "+8613800138000",
                contactName = "张三",
                snippet = "旧消息",
                date = 1000,
                unreadCount = 2,
                messageCount = 3,
                lastDirection = SmsDirection.INBOX,
            ),
            ConversationSummary(
                threadId = 8,
                address = "10086",
                snippet = "更旧",
                date = 500,
                lastDirection = SmsDirection.INBOX,
            ),
        )
        val merged = SentOverlay.mergeConversations(
            base = base,
            overlay = listOf(message(-1, address = "13800138000", body = " 新的  回复 ", date = 4000, threadId = 7)),
        )
        assertEquals(2, merged.size)
        val first = merged[0]
        assertEquals(7L, first.threadId)
        assertEquals("张三", first.contactName)
        assertEquals("新的 回复", first.snippet)
        assertEquals(4000L, first.date)
        assertEquals(2, first.unreadCount)
        assertEquals(4, first.messageCount)
        assertEquals(SmsDirection.SENT, first.lastDirection)
        assertEquals("更旧", merged[1].snippet)
    }

    @Test
    fun mergeConversationsAddsNewConversationWithContactName() {
        val base = listOf(
            ConversationSummary(
                threadId = 8,
                address = "10086",
                snippet = "更旧",
                date = 500,
            ),
        )
        val merged = SentOverlay.mergeConversations(
            base = base,
            overlay = listOf(
                message(-1, address = "13900139000", body = "你好", date = 4000, threadId = null),
                message(-2, address = "+86 139 0013 9000", body = "在吗", date = 3000, threadId = null),
            ),
            contactNameOf = { key -> if (key == "13900139000") "李四" else null },
        )
        assertEquals(2, merged.size)
        val added = merged[0]
        assertEquals("13900139000", added.address)
        assertEquals("李四", added.contactName)
        assertEquals("你好", added.snippet)
        assertEquals(4000L, added.date)
        assertEquals(2, added.messageCount)
        assertEquals(0, added.unreadCount)
        assertEquals(SmsDirection.SENT, added.lastDirection)
    }

    @Test
    fun mergeConversationsIgnoresOlderOverlayForSnippet() {
        val base = listOf(
            ConversationSummary(threadId = 1, address = "10086", snippet = "系统消息", date = 9000),
        )
        val merged = SentOverlay.mergeConversations(
            base = base,
            overlay = listOf(message(-1, address = "10086", body = "迟到的本地消息", date = 1000, threadId = 1)),
        ).single()
        assertEquals("系统消息", merged.snippet)
        assertEquals(9000L, merged.date)
        assertEquals(2, merged.messageCount)
    }

    @Test
    fun mergeConversationsReturnsBaseWhenOverlayEmpty() {
        val base = listOf(ConversationSummary(threadId = 1, address = "10086", snippet = "x", date = 1))
        assertTrue(SentOverlay.mergeConversations(base, emptyList()) === base)
    }
}
