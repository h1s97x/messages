package com.zenkit.messages.domain

import com.zenkit.messages.domain.favorite.FavoriteMessage
import com.zenkit.messages.domain.favorite.FavoriteMessages
import com.zenkit.messages.domain.favorite.FavoriteMessagesCodec
import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.model.SmsMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FavoriteMessagesTest {

    private fun message(
        id: Long = 1L,
        address: String = "13800138000",
        body: String = "周五一起吃饭",
        date: Long = 1_000L,
        direction: SmsDirection = SmsDirection.INBOX,
        threadId: Long? = 10L,
    ) = SmsMessage(id, threadId, address, body, date, direction, read = true)

    @Test
    fun keyNormalizesPhoneNumberAndDistinguishesContent() {
        val first = FavoriteMessages.key("+86 138 0013 8000", 100L, SmsDirection.INBOX, "内容")
        val second = FavoriteMessages.key("13800138000", 100L, SmsDirection.INBOX, "内容")
        assertEquals(first, second)
        assertTrue(first != FavoriteMessages.key("13800138000", 100L, SmsDirection.SENT, "内容"))
        assertTrue(first != FavoriteMessages.key("13800138000", 101L, SmsDirection.INBOX, "内容"))
        assertTrue(first != FavoriteMessages.key("13800138000", 100L, SmsDirection.INBOX, "其他"))
    }

    @Test
    fun toggleAddsNewestFirstAndRemovesExisting() {
        val older = message(id = 1L, body = "旧短信", date = 1_000L)
        val newer = message(id = 2L, body = "新短信", date = 2_000L)
        val added = FavoriteMessages.toggle(FavoriteMessages.toggle(emptyList(), older), newer)
        assertEquals(listOf(newer.body, older.body), added.map { it.body })
        assertTrue(FavoriteMessages.contains(added, newer))
        assertFalse(FavoriteMessages.contains(added, message(id = 3L, body = "未收藏", date = 3_000L)))

        val removed = FavoriteMessages.toggle(added, older)
        assertEquals(listOf(newer.body), removed.map { it.body })
        assertFalse(FavoriteMessages.contains(removed, older))
    }

    @Test
    fun removeDropsOnlyMatchingFavoriteAndKeepsOriginalSnapshot() {
        val favorite = FavoriteMessage(
            address = "10086",
            body = "验证码 123456",
            date = 5_000L,
            direction = SmsDirection.INBOX,
            threadId = null,
        )
        val other = FavoriteMessage("10010", "账单", 4_000L)
        val list = listOf(favorite, other)
        assertEquals(listOf(other), FavoriteMessages.remove(list, favorite.copy(body = "验证码 123456")))
        assertEquals(listOf(favorite, other), FavoriteMessages.sorted(list))
    }

    @Test
    fun codecRoundTripsEscapingEmptyBodyAndDedupes() {
        val favorites = listOf(
            FavoriteMessage(
                address = "+86 138 0013 8000",
                body = "第一行\n第二行\t制表符\\反斜杠",
                date = 3_000L,
                direction = SmsDirection.SENT,
                threadId = 9L,
            ),
            FavoriteMessage("10086", "", 2_000L, SmsDirection.INBOX, null),
            // 与第一条规范化后 key 相同，编码后应去重
            FavoriteMessage("13800138000", "第一行\n第二行\t制表符\\反斜杠", 3_000L, SmsDirection.SENT, 9L),
        )
        val raw = FavoriteMessagesCodec.encode(favorites)
        val decoded = FavoriteMessagesCodec.decode(raw)
        assertEquals(2, decoded.size)
        assertEquals("+86 138 0013 8000", decoded[0].address)
        assertEquals("第一行\n第二行\t制表符\\反斜杠", decoded[0].body)
        assertEquals(SmsDirection.SENT, decoded[0].direction)
        assertEquals(9L, decoded[0].threadId)
        assertEquals("", decoded[1].body)
        assertEquals(null, decoded[1].threadId)
    }

    @Test
    fun codecSkipsMalformedLinesAndLimitsSize() {
        val raw = listOf(
            "10086\t1000\t\tINBOX\t正常",
            "bad-line",
            "\t1000\t\tINBOX\t无号码",
            "10086\tnot-a-date\t\tINBOX\t坏时间",
            "10086\t1000\t\tNOPE\t坏方向",
            "10086\t0\t\tINBOX\t零时间",
        ).joinToString("\n")
        val decoded = FavoriteMessagesCodec.decode(raw)
        assertEquals(1, decoded.size)
        assertEquals("正常", decoded[0].body)

        val many = (1..(FavoriteMessages.MAX_FAVORITES + 5)).joinToString("\n") { index ->
            "10086\t${index + 1}\t\tINBOX\t消息$index"
        }
        assertEquals(FavoriteMessages.MAX_FAVORITES, FavoriteMessagesCodec.decode(many).size)
        assertTrue(FavoriteMessagesCodec.decode(null).isEmpty())
        assertTrue(FavoriteMessagesCodec.decode("  ").isEmpty())
    }
}
