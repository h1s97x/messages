package com.zenkit.messages.data

import com.zenkit.messages.domain.model.SmsDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SmsAssemblerTest {

    private fun row(
        id: Long,
        address: String = "10086",
        body: String = "内容$id",
        date: Long = id * 1000,
        type: Int = SmsAssembler.TYPE_INBOX,
        read: Boolean = true,
        threadId: Long? = 1L,
    ) = RawSmsRow(
        id = id,
        threadId = threadId,
        address = address,
        body = body,
        date = date,
        type = type,
        read = read,
    )

    @Test
    fun directionMapsSystemTypes() {
        assertEquals(SmsDirection.INBOX, SmsAssembler.direction(1))
        assertEquals(SmsDirection.SENT, SmsAssembler.direction(2))
        assertEquals(SmsDirection.DRAFT, SmsAssembler.direction(3))
        assertEquals(SmsDirection.OUTBOX, SmsAssembler.direction(4))
        assertEquals(SmsDirection.FAILED, SmsAssembler.direction(5))
        assertEquals(SmsDirection.QUEUED, SmsAssembler.direction(6))
        assertEquals(SmsDirection.UNKNOWN, SmsAssembler.direction(0))
        assertEquals(SmsDirection.UNKNOWN, SmsAssembler.direction(99))
    }

    @Test
    fun assembleTrimsAddressAndDropsNonPositiveThreadId() {
        val inbox = SmsAssembler.assemble(row(1, address = " 10086 ", threadId = 0))
        assertEquals("10086", inbox.address)
        assertNull(inbox.threadId)
        assertEquals(SmsDirection.INBOX, inbox.direction)
        assertTrue(inbox.isIncoming)

        val failed = SmsAssembler.assemble(row(2, type = SmsAssembler.TYPE_FAILED, threadId = -1))
        assertEquals(SmsDirection.FAILED, failed.direction)
        assertTrue(failed.isFailed)
        assertNull(failed.threadId)
    }

    @Test
    fun buildConversationsGroupsByThreadIdAndSortsByLatest() {
        val rows = listOf(
            row(1, address = "10086", date = 1000, threadId = 10),
            row(2, address = "10010", date = 5000, threadId = 20),
            row(3, address = "10086", date = 3000, threadId = 10),
            row(4, address = "10010", date = 4000, threadId = 20),
        )
        val conversations = SmsAssembler.buildConversations(rows)
        assertEquals(2, conversations.size)
        assertEquals(20L, conversations[0].threadId)
        assertEquals("10010", conversations[0].address)
        assertEquals("内容2", conversations[0].snippet)
        assertEquals(5000L, conversations[0].date)
        assertEquals(2, conversations[0].messageCount)
        assertEquals(SmsDirection.INBOX, conversations[0].lastDirection)

        assertEquals(10L, conversations[1].threadId)
        assertEquals("内容3", conversations[1].snippet)
        assertEquals(3000L, conversations[1].date)
        assertEquals(2, conversations[1].messageCount)
    }

    @Test
    fun buildConversationsFallsBackToCanonicalAddressWhenThreadMissing() {
        val rows = listOf(
            row(1, address = "+86 138 0013 8000", date = 1000, threadId = null),
            row(2, address = "13800138000", date = 2000, threadId = 0),
            row(3, address = "10086", date = 1500, threadId = null),
        )
        val conversations = SmsAssembler.buildConversations(rows)
        assertEquals(2, conversations.size)
        assertEquals("13800138000", conversations[0].address)
        assertEquals(2, conversations[0].messageCount)
        assertNull(conversations[0].threadId)
        assertEquals("10086", conversations[1].address)
        assertEquals(1, conversations[1].messageCount)
    }

    @Test
    fun buildConversationsCountsUnreadIncomingOnly() {
        val rows = listOf(
            row(1, date = 1000, read = false, type = SmsAssembler.TYPE_INBOX),
            row(2, date = 2000, read = false, type = SmsAssembler.TYPE_SENT),
            row(3, date = 3000, read = true, type = SmsAssembler.TYPE_INBOX),
            row(4, date = 4000, read = false, type = SmsAssembler.TYPE_FAILED),
        )
        val conversation = SmsAssembler.buildConversations(rows).single()
        assertEquals(1, conversation.unreadCount)
        assertEquals(4, conversation.messageCount)
        assertEquals(SmsDirection.FAILED, conversation.lastDirection)
    }

    @Test
    fun buildConversationsSkipsDrafts() {
        val rows = listOf(
            row(1, date = 1000),
            row(2, date = 2000, type = SmsAssembler.TYPE_DRAFT, body = "草稿"),
        )
        val conversation = SmsAssembler.buildConversations(rows).single()
        assertEquals("内容1", conversation.snippet)
        assertEquals(1, conversation.messageCount)
        assertEquals(1000L, conversation.date)
    }

    @Test
    fun buildConversationsResolvesContactNamesByCanonicalKey() {
        val rows = listOf(
            row(1, address = "+86 138 0013 8000", threadId = 7),
        )
        val conversation = SmsAssembler.buildConversations(
            rows,
            contactNames = mapOf("13800138000" to "张三"),
        ).single()
        assertEquals("张三", conversation.contactName)
        assertEquals("+86 138 0013 8000", conversation.address)
    }

    @Test
    fun buildConversationsRecordsLatestMessageId() {
        val rows = listOf(
            row(10, address = "10086", date = 1000, threadId = 5),
            row(11, address = "10086", date = 3000, threadId = 5),
            row(12, address = "10086", date = 2000, threadId = 5),
            row(13, address = "10010", date = 500, threadId = 6),
        )
        val conversations = SmsAssembler.buildConversations(rows)
        assertEquals(5L, conversations[0].threadId)
        assertEquals(11L, conversations[0].latestMessageId)
        assertEquals(13L, conversations[1].latestMessageId)
    }

    @Test
    fun buildConversationsHandlesEmptyInput() {
        assertTrue(SmsAssembler.buildConversations(emptyList()).isEmpty())
        assertTrue(SmsAssembler.buildConversations(listOf(row(1, type = SmsAssembler.TYPE_DRAFT))).isEmpty())
    }

    @Test
    fun buildConversationsSortsByDateThenIdDescending() {
        val rows = listOf(
            row(1, address = "10086", date = 1000, threadId = 1),
            row(2, address = "10010", date = 1000, threadId = 2),
        )
        val conversations = SmsAssembler.buildConversations(rows)
        assertEquals("10010", conversations[0].address)
        assertEquals("10086", conversations[1].address)
    }
}
