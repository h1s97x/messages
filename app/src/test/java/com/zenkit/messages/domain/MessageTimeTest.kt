package com.zenkit.messages.domain

import com.zenkit.messages.domain.time.MessageTime
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class MessageTimeTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun millis(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private val now = millis(2024, 1, 15, 10, 0) // 2024-01-15 周一

    @Test
    fun listLabelUsesClockToday() {
        assertEquals("09:05", MessageTime.listLabel(millis(2024, 1, 15, 9, 5), now, zone))
        assertEquals("00:00", MessageTime.listLabel(millis(2024, 1, 15, 0, 0), now, zone))
        assertEquals("23:59", MessageTime.listLabel(millis(2024, 1, 15, 23, 59), now, zone))
    }

    @Test
    fun listLabelYesterdayAndWithinWeek() {
        assertEquals("昨天", MessageTime.listLabel(millis(2024, 1, 14, 23, 0), now, zone))
        assertEquals("星期六", MessageTime.listLabel(millis(2024, 1, 13, 8, 0), now, zone))
        assertEquals("星期三", MessageTime.listLabel(millis(2024, 1, 10, 8, 0), now, zone))
        assertEquals("星期二", MessageTime.listLabel(millis(2024, 1, 9, 8, 0), now, zone))
    }

    @Test
    fun listLabelThisYearAndEarlier() {
        assertEquals("1月8日", MessageTime.listLabel(millis(2024, 1, 8, 8, 0), now, zone))
        assertEquals("12月31日", MessageTime.listLabel(millis(2024, 12, 31, 8, 0), now, zone))
        assertEquals("2023/12/20", MessageTime.listLabel(millis(2023, 12, 20, 8, 0), now, zone))
        assertEquals("2022/1/1", MessageTime.listLabel(millis(2022, 1, 1, 8, 0), now, zone))
    }

    @Test
    fun dayLabelForChatSeparators() {
        val today = LocalDate.of(2024, 1, 15)
        assertEquals("今天", MessageTime.dayLabel(today, today))
        assertEquals("昨天", MessageTime.dayLabel(today.minusDays(1), today))
        assertEquals("1月10日 星期三", MessageTime.dayLabel(LocalDate.of(2024, 1, 10), today))
        assertEquals("2023年12月20日 星期三", MessageTime.dayLabel(LocalDate.of(2023, 12, 20), today))
    }

    @Test
    fun fullLabelAndDayKeyAndClock() {
        val ts = millis(2024, 1, 15, 9, 5)
        assertEquals("2024年1月15日 09:05", MessageTime.fullLabel(ts, zone))
        assertEquals(LocalDate.of(2024, 1, 15), MessageTime.dayKey(ts, zone))
        assertEquals("09:05", MessageTime.clock(ts, zone))
    }
}
