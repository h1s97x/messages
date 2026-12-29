package com.zenkit.messages.domain

import com.zenkit.messages.domain.chat.QuickReplies
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QuickRepliesTest {

    @Test
    fun defaultsAreNonBlankAndUnique() {
        assertTrue(QuickReplies.DEFAULTS.isNotEmpty())
        assertTrue(QuickReplies.DEFAULTS.all { it.isNotBlank() })
        assertEquals(QuickReplies.DEFAULTS.size, QuickReplies.DEFAULTS.distinct().size)
    }
}
