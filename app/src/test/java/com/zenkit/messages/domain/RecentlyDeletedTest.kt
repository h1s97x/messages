package com.zenkit.messages.domain

import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.trash.DeletedSms
import com.zenkit.messages.domain.trash.RecentlyDeletedCodec
import com.zenkit.messages.domain.trash.RecentlyDeletedRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecentlyDeletedTest {

    private val day = 24L * 60 * 60 * 1000

    private fun item(
        id: Long = 1L,
        deletedAt: Long = 0L,
        body: String = "内容",
        contactName: String? = null,
        localOnly: Boolean = false,
    ) = DeletedSms(
        id = id,
        address = "10086",
        contactName = contactName,
        body = body,
        date = 1000L,
        direction = SmsDirection.INBOX,
        read = false,
        deletedAt = deletedAt,
        localOnly = localOnly,
    )

    @Test
    fun purgeExpiredKeepsOnlyWithinRetention() {
        val now = 31 * day
        val fresh = item(id = 1, deletedAt = now - 29 * day)
        val edge = item(id = 2, deletedAt = now - RecentlyDeletedRules.RETENTION_MS)
        val expired = item(id = 3, deletedAt = now - 31 * day)
        val kept = RecentlyDeletedRules.purgeExpired(listOf(fresh, edge, expired), now)
        assertEquals(listOf(fresh), kept)
    }

    @Test
    fun remainingDaysRoundsUp() {
        val deletedAt = 5 * day
        assertEquals(30, RecentlyDeletedRules.remainingDays(item(deletedAt = deletedAt), deletedAt))
        assertEquals(30, RecentlyDeletedRules.remainingDays(item(deletedAt = deletedAt), deletedAt + 1))
        assertEquals(1, RecentlyDeletedRules.remainingDays(item(deletedAt = deletedAt), deletedAt + 29 * day + day / 2))
        assertEquals(0, RecentlyDeletedRules.remainingDays(item(deletedAt = deletedAt), deletedAt + 30 * day))
        assertEquals(0, RecentlyDeletedRules.remainingDays(item(deletedAt = deletedAt), deletedAt + 40 * day))
    }

    @Test
    fun codecRoundTripPreservesSpecialCharacters() {
        val items = listOf(
            item(id = 1L, deletedAt = 100L, body = "第一行\n第二行\t带制表符\\反斜杠", contactName = "张三", localOnly = false),
            item(id = 2L, deletedAt = 200L, body = "本地记录", contactName = null, localOnly = true),
        )
        val encoded = RecentlyDeletedCodec.encode(items)
        val decoded = RecentlyDeletedCodec.decode(encoded)
        assertEquals(items, decoded)
        assertNull(decoded[1].contactName)
        assertTrue(decoded[1].localOnly)
    }

    @Test
    fun decodeSkipsMalformedLines() {
        assertTrue(RecentlyDeletedCodec.decode(null).isEmpty())
        assertTrue(RecentlyDeletedCodec.decode("  ").isEmpty())
        assertTrue(RecentlyDeletedCodec.decode("bad line").isEmpty())
        // 字段数不足、方向非法、布尔非法都会被丢弃
        val valid = RecentlyDeletedCodec.encode(listOf(item(id = 7L, deletedAt = 3L)))
        val corrupted = listOf(
            "1\t10086\t\t1000\tNOT_A_DIRECTION\t1\t5\t0\t1\tbody",
            "1\t10086\t\t1000\tINBOX\tX\t5\t0\t1\tbody",
            "1\t10086\t\t1000\tINBOX\t1\t5\t0\t1",
            "1\t10086\t\t1000\tINBOX\t0\t5\t1\t2\t仍可解析",
            valid,
        ).joinToString("\n")
        val decoded = RecentlyDeletedCodec.decode(corrupted)
        assertEquals(2, decoded.size)
        assertEquals("仍可解析", decoded[0].body)
        assertEquals(7L, decoded[1].id)
    }

    @Test
    fun codecRoundTripKeepsCarriageReturnAndTrailingBackslash() {
        val items = listOf(
            item(id = 11L, deletedAt = 300L, body = "回车\r结束", contactName = "李四"),
            item(id = 12L, deletedAt = 301L, body = "尾随反斜杠\\"),
        )
        assertEquals(items, RecentlyDeletedCodec.decode(RecentlyDeletedCodec.encode(items)))
    }

    @Test
    fun decodeKeepsUnknownEscapesLiteralAndRejectsBadLocalOnlyFlag() {
        // 不认识的转义与末尾孤立反斜杠都原样保留
        val decoded = RecentlyDeletedCodec.decode("9\t10086\t\t1000\tINBOX\t1\t5\t0\t4\ta\\qb\\").single()
        assertEquals("a\\qb\\", decoded.body)
        // localOnly 字段非法时整行丢弃
        assertTrue(RecentlyDeletedCodec.decode("9\t10086\t\t1000\tINBOX\t1\t5\tX\t4\tbody").isEmpty())
    }
}
