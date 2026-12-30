package com.zenkit.messages.domain

import com.zenkit.messages.domain.schedule.SchedulePresets
import com.zenkit.messages.domain.schedule.ScheduledMessage
import com.zenkit.messages.domain.schedule.ScheduledMessagesCodec
import com.zenkit.messages.domain.schedule.ScheduledSendRules
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScheduledSendTest {

    private fun millis(year: Int, month: Int, day: Int, hour: Int, minute: Int, zone: ZoneId): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun codecRoundTripsWithEscapingAndOptionalSubscription() {
        val items = listOf(
            ScheduledMessage("id-1", "13800138000", "第一行\n第二行\t带制表符\\反斜杠", 1_900_000_000_000L, 2),
            ScheduledMessage("id\"2", "10086", "不带卡槽", 1_800_000_000_000L, null),
        )
        assertEquals(items, ScheduledMessagesCodec.decode(ScheduledMessagesCodec.encode(items)))
        assertTrue(ScheduledMessagesCodec.decode(null).isEmpty())
        assertTrue(ScheduledMessagesCodec.decode("  ").isEmpty())
    }

    @Test
    fun codecSkipsMalformedLines() {
        val raw = listOf(
            "ok\t1900000000000\t\t13800138000\thello",
            "missing-fields\t1900000000000\t13800138000",
            "\t1900000000000\t\t13800138000\tblank id",
            "badtime\tnot-a-number\t\t13800138000\thello",
            "neg\t-5\t\t13800138000\thello",
            "noaddr\t1900000000000\t\t\tbody",
            "nobody\t1900000000000\t\t13800138000\t",
        ).joinToString("\n")
        val decoded = ScheduledMessagesCodec.decode(raw)
        assertEquals(1, decoded.size)
        assertEquals("ok", decoded.first().id)
        assertEquals("hello", decoded.first().body)
    }

    @Test
    fun validateChecksRecipientBodyTimeAndLimit() {
        val now = 1_900_000_000_000L
        assertEquals("请输入收件人号码", ScheduledSendRules.validate("", "内容", now + 120_000L, now, 0))
        assertEquals("收件人号码格式不正确", ScheduledSendRules.validate("12ab", "内容", now + 120_000L, now, 0))
        assertEquals("请输入短信内容", ScheduledSendRules.validate("13800138000", "  ", now + 120_000L, now, 0))
        assertNotNull(ScheduledSendRules.validate("13800138000", "内容", now + 30_000L, now, 0))
        assertNotNull(ScheduledSendRules.validate("13800138000", "内容", now + ScheduledSendRules.MAX_LEAD_MS + 1, now, 0))
        assertNotNull(ScheduledSendRules.validate("13800138000", "内容", now + 120_000L, now, ScheduledSendRules.MAX_PENDING))
        assertNull(
            ScheduledSendRules.validate(
                "13800138000, 13900139000",
                "内容",
                now + ScheduledSendRules.MIN_LEAD_MS,
                now,
                ScheduledSendRules.MAX_PENDING - 1,
            ),
        )
        assertNull(
            ScheduledSendRules.validate(
                "13800138000",
                "内容",
                now + ScheduledSendRules.MAX_LEAD_MS,
                now,
                0,
            ),
        )
    }

    @Test
    fun upcomingAndDueSplitSortedByTime() {
        val now = 10_000L
        val items = listOf(
            ScheduledMessage("late", "13800138000", "a", 20_000L),
            ScheduledMessage("due2", "13800138000", "b", 9_000L),
            ScheduledMessage("soon", "13800138000", "c", 15_000L),
            ScheduledMessage("due1", "13800138000", "d", 5_000L),
            ScheduledMessage("exact", "13800138000", "e", 10_000L),
        )
        assertEquals(listOf("soon", "late"), ScheduledSendRules.upcoming(items, now).map { it.id })
        assertEquals(listOf("due1", "due2", "exact"), ScheduledSendRules.due(items, now).map { it.id })
    }

    @Test
    fun presetsRespectZoneAndMinimumLead() {
        val zone = ZoneId.of("Asia/Shanghai")
        val morning = millis(2026, 12, 31, 10, 0, zone)
        assertEquals(morning + 3_600_000L, SchedulePresets.inOneHour(morning))
        assertEquals(millis(2026, 12, 31, 20, 0, zone), SchedulePresets.tonight(morning, zone))
        assertEquals(millis(2027, 1, 1, 9, 0, zone), SchedulePresets.tomorrowMorning(morning, zone))

        val afterEvening = millis(2026, 12, 31, 20, 30, zone)
        assertEquals(millis(2027, 1, 1, 20, 0, zone), SchedulePresets.tonight(afterEvening, zone))

        val tooClose = millis(2026, 12, 31, 19, 59, zone)
        assertEquals(millis(2027, 1, 1, 20, 0, zone), SchedulePresets.tonight(tooClose, zone))
    }
}
