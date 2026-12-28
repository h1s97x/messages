package com.zenkit.messages.domain.time

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** 会话列表时间、聊天日期分隔与完整时间戳。 */
object MessageTime {

    /** 会话列表右上角：今天 HH:mm、昨天、一周内星期、今年 M月d日、更早 yyyy/M/d。 */
    fun listLabel(timestampMillis: Long, nowMillis: Long, zone: ZoneId): String {
        val date = dayKey(timestampMillis, zone)
        val today = dayKey(nowMillis, zone)
        val days = ChronoUnit.DAYS.between(date, today)
        return when {
            days == 0L -> clock(timestampMillis, zone)
            days == 1L -> "昨天"
            days in 2..6 -> weekday(date)
            date.year == today.year -> "${date.monthValue}月${date.dayOfMonth}日"
            else -> "${date.year}/${date.monthValue}/${date.dayOfMonth}"
        }
    }

    /** 聊天内日期分隔：今天 / 昨天 / M月d日 星期X / yyyy年M月d日 星期X。 */
    fun dayLabel(date: LocalDate, today: LocalDate): String = when {
        date == today -> "今天"
        date == today.minusDays(1) -> "昨天"
        date.year == today.year -> "${date.monthValue}月${date.dayOfMonth}日 ${weekday(date)}"
        else -> "${date.year}年${date.monthValue}月${date.dayOfMonth}日 ${weekday(date)}"
    }

    /** 完整时间戳，用于搜索结果等场景。 */
    fun fullLabel(timestampMillis: Long, zone: ZoneId): String {
        val date = dayKey(timestampMillis, zone)
        return "${date.year}年${date.monthValue}月${date.dayOfMonth}日 ${clock(timestampMillis, zone)}"
    }

    fun clock(timestampMillis: Long, zone: ZoneId): String {
        val time = Instant.ofEpochMilli(timestampMillis).atZone(zone).toLocalTime()
        return "${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}"
    }

    fun dayKey(timestampMillis: Long, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(timestampMillis).atZone(zone).toLocalDate()

    fun weekday(date: LocalDate): String =
        "星期" + "一二三四五六日"[date.dayOfWeek.value - 1]
}
