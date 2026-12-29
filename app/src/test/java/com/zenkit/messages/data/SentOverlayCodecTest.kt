package com.zenkit.messages.data

import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.model.SmsMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SentOverlayCodecTest {

    private fun message(
        id: Long = -1,
        threadId: Long? = 5,
        address: String = "10086",
        body: String = "你好",
        date: Long = 1000,
        direction: SmsDirection = SmsDirection.SENT,
        read: Boolean = true,
    ) = SmsMessage(id, threadId, address, body, date, direction, read)

    @Test
    fun roundTripPreservesAllFields() {
        val list = listOf(
            message(),
            message(
                id = -7,
                threadId = null,
                address = "+86 138 0013 8000",
                body = "第一行\n第二行\t带制表符\\和反斜杠 😀",
                date = 1767000000000,
                direction = SmsDirection.FAILED,
                read = false,
            ),
        )
        val encoded = SentOverlayCodec.encode(list)
        assertEquals(list, SentOverlayCodec.decode(encoded))
    }

    @Test
    fun decodeHandlesNullAndBlank() {
        assertTrue(SentOverlayCodec.decode(null).isEmpty())
        assertTrue(SentOverlayCodec.decode("").isEmpty())
        assertTrue(SentOverlayCodec.decode("  \n \n").isEmpty())
        assertTrue(SentOverlayCodec.encode(emptyList()).isEmpty())
    }

    @Test
    fun decodeSkipsMalformedLinesWithoutLosingValidOnes() {
        val valid = SentOverlayCodec.encode(listOf(message(id = -2, body = "保留")))
        val raw = listOf(
            "not-a-line",
            "-1\t\t10086\t1000\tSENT\t1", // 字段不足
            "-1\t\t10086\tnot-a-date\tSENT\t1\tx",
            "-1\t\t10086\t1000\tBOGUS\t1\tx",
            "-1\t\t10086\t1000\tSENT\tmaybe\tx",
            "3\t\t10086\t1000\tSENT\t1\t非本地 id",
            valid,
        ).joinToString("\n")
        val decoded = SentOverlayCodec.decode(raw)
        assertEquals(1, decoded.size)
        assertEquals("保留", decoded.single().body)
        assertEquals(-2L, decoded.single().id)
    }

    @Test
    fun roundTripKeepsCarriageReturnAndTrailingBackslash() {
        val list = listOf(message(id = -3, body = "回车\r结尾\\"))
        assertEquals(list, SentOverlayCodec.decode(SentOverlayCodec.encode(list)))
    }

    @Test
    fun decodeKeepsUnknownEscapesLiteralAndRejectsNonNumericId() {
        val decoded = SentOverlayCodec.decode("-5\t\t10086\t1000\tSENT\t1\ta\\qb\\").single()
        assertEquals("a\\qb\\", decoded.body)
        assertTrue(SentOverlayCodec.decode("abc\t\t10086\t1000\tSENT\t1\tbody").isEmpty())
    }
}
