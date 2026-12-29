package com.zenkit.messages.ui

import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.model.SmsMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChatScrollTargetTest {
    private fun message(id: Long, body: String = "内容 $id") = SmsMessage(
        id = id,
        threadId = 1L,
        address = "10086",
        body = body,
        date = id * 1000L,
        direction = SmsDirection.INBOX,
        read = true,
    )

    private val messages = listOf(message(1), message(2), message(3), message(4))

    @Test
    fun findsFocusMessageIndex() {
        assertEquals(2, ChatScrollTarget.indexOf(messages, 3L))
    }

    @Test
    fun missingFocusMessageReturnsNull() {
        assertNull(ChatScrollTarget.indexOf(messages, 99L))
        assertNull(ChatScrollTarget.indexOf(messages, null))
    }

    @Test
    fun scrollsOneItemAboveFocusForContext() {
        assertEquals(1, ChatScrollTarget.scrollIndex(messages, 3L))
    }

    @Test
    fun clampsToTopWhenFocusIsFirstMessage() {
        assertEquals(0, ChatScrollTarget.scrollIndex(messages, 1L))
    }

    @Test
    fun fallsBackToLastMessageWhenFocusMissingOrAbsent() {
        assertEquals(messages.lastIndex, ChatScrollTarget.scrollIndex(messages, 99L))
        assertEquals(messages.lastIndex, ChatScrollTarget.scrollIndex(messages, null))
    }

    @Test
    fun emptyListScrollsToZero() {
        assertEquals(0, ChatScrollTarget.scrollIndex(emptyList(), 1L))
        assertEquals(0, ChatScrollTarget.scrollIndex(emptyList(), null))
    }
}
