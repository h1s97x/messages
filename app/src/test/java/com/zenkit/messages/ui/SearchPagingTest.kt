package com.zenkit.messages.ui

import com.zenkit.messages.domain.model.MessageSearchHit
import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.model.SmsMessage
import kotlin.test.Test
import kotlin.test.assertEquals

class SearchPagingTest {

    private fun hit(id: Long) = MessageSearchHit(
        message = SmsMessage(id, null, "10086", "m$id", 1000 + id, SmsDirection.INBOX, true),
    )

    @Test
    fun appendsAndDeduplicatesById() {
        val existing = listOf(hit(3), hit(2))
        val incoming = listOf(hit(2), hit(1), hit(1))
        assertEquals(listOf(3L, 2L, 1L), SearchPaging.merge(existing, incoming).map { it.message.id })
    }

    @Test
    fun emptyIncomingKeepsExistingInstance() {
        val existing = listOf(hit(1))
        assertEquals(existing, SearchPaging.merge(existing, emptyList()))
        assertEquals(emptyList(), SearchPaging.merge(emptyList(), emptyList()))
    }
}
