package com.zenkit.messages.domain.schedule

import com.zenkit.messages.domain.sms.SmsRules
import java.time.ZoneId
import java.time.ZonedDateTime

/** 一条待发送的定时短信：到点由 AlarmManager 触发广播后发送。 */
data class ScheduledMessage(
    val id: String,
    val address: String,
    val body: String,
    val scheduledAt: Long,
    val subscriptionId: Int? = null,
)

/** 定时短信校验、排序与快捷时间（纯 Kotlin）。 */
object ScheduledSendRules {

    const val MIN_LEAD_MS = 60_000L
    const val MAX_LEAD_MS = 30L * 24 * 60 * 60 * 1000
    const val MAX_PENDING = 50

    /** 校验待定时的收件人、内容与时间；返回中文错误提示，null 表示通过。 */
    fun validate(
        address: String,
        body: String,
        scheduledAt: Long,
        now: Long,
        pendingCount: Int,
    ): String? {
        SmsRules.recipientError(address)?.let { return it }
        SmsRules.bodyError(body)?.let { return it }
        if (scheduledAt < now + MIN_LEAD_MS) return "定时时间需晚于当前时间至少 1 分钟"
        if (scheduledAt > now + MAX_LEAD_MS) return "定时时间最多支持 30 天内"
        if (pendingCount >= MAX_PENDING) return "定时短信数量已达上限（$MAX_PENDING 条）"
        return null
    }

    /** 尚未到点的定时短信，按发送时间升序。 */
    fun upcoming(items: List<ScheduledMessage>, now: Long): List<ScheduledMessage> =
        items.filter { it.scheduledAt > now }.sortedBy { it.scheduledAt }

    /** 已到点、应由广播接收器处理的定时短信，按发送时间升序。 */
    fun due(items: List<ScheduledMessage>, now: Long): List<ScheduledMessage> =
        items.filter { it.scheduledAt <= now }.sortedBy { it.scheduledAt }
}

/** 定时发送的快捷时间：一小时后、今晚 20:00（已过则次日晚）、明天 09:00。 */
object SchedulePresets {

    fun inOneHour(now: Long): Long = now + 60L * 60 * 1000

    fun tonight(now: Long, zone: ZoneId): Long {
        val local = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), zone)
        var target = local.toLocalDate().atTime(20, 0).atZone(zone)
        if (!target.isAfter(local.plusMinutes(1))) {
            target = target.plusDays(1)
        }
        return target.toInstant().toEpochMilli()
    }

    fun tomorrowMorning(now: Long, zone: ZoneId): Long {
        val local = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), zone)
        val target = local.toLocalDate().plusDays(1).atTime(9, 0).atZone(zone)
        return target.toInstant().toEpochMilli()
    }
}

/** 定时短信的持久化编解码：每条一行，制表符分隔，字符串转义。 */
object ScheduledMessagesCodec {

    private const val FIELD_COUNT = 5

    fun encode(items: List<ScheduledMessage>): String = items.joinToString("\n") { item ->
        listOf(
            escape(item.id),
            item.scheduledAt.toString(),
            item.subscriptionId?.toString().orEmpty(),
            escape(item.address),
            escape(item.body),
        ).joinToString("\t")
    }

    fun decode(raw: String?): List<ScheduledMessage> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split('\n').mapNotNull(::decodeLine)
    }

    private fun decodeLine(line: String): ScheduledMessage? {
        if (line.isBlank()) return null
        val parts = line.split('\t')
        if (parts.size != FIELD_COUNT) return null
        val id = unescape(parts[0])
        if (id.isBlank()) return null
        val scheduledAt = parts[1].toLongOrNull()?.takeIf { it > 0 } ?: return null
        val subscriptionId = parts[2].toIntOrNull()
        val address = unescape(parts[3])
        val body = unescape(parts[4])
        if (address.isBlank() || body.isBlank()) return null
        return ScheduledMessage(
            id = id,
            address = address,
            body = body,
            scheduledAt = scheduledAt,
            subscriptionId = subscriptionId,
        )
    }

    private fun escape(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun unescape(text: String): String = buildString(text.length) {
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '\\' && i + 1 < text.length) {
                when (text[i + 1]) {
                    '\\' -> {
                        append('\\')
                        i += 2
                    }
                    'n' -> {
                        append('\n')
                        i += 2
                    }
                    'r' -> {
                        append('\r')
                        i += 2
                    }
                    't' -> {
                        append('\t')
                        i += 2
                    }
                    else -> {
                        append(ch)
                        i++
                    }
                }
            } else {
                append(ch)
                i++
            }
        }
    }
}
