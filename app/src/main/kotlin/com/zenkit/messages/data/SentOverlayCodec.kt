package com.zenkit.messages.data

import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.model.SmsMessage

/**
 * 本地已发送叠加层的持久化编解码：每条短信一行，字段用制表符分隔，
 * 字符串字段转义反斜杠、换行、回车与制表符。纯 Kotlin，便于单元测试。
 */
object SentOverlayCodec {

    private const val FIELD_COUNT = 7

    fun encode(messages: List<SmsMessage>): String =
        messages.joinToString("\n") { m ->
            listOf(
                m.id.toString(),
                m.threadId?.toString().orEmpty(),
                escape(m.address),
                m.date.toString(),
                m.direction.name,
                if (m.read) "1" else "0",
                escape(m.body),
            ).joinToString("\t")
        }

    fun decode(raw: String?): List<SmsMessage> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split('\n').mapNotNull(::decodeLine)
    }

    private fun decodeLine(line: String): SmsMessage? {
        if (line.isBlank()) return null
        val parts = line.split('\t')
        if (parts.size != FIELD_COUNT) return null
        val id = parts[0].toLongOrNull() ?: return null
        if (id >= 0) return null
        val threadId = parts[1].toLongOrNull()
        val address = unescape(parts[2])
        val date = parts[3].toLongOrNull() ?: return null
        val direction = runCatching { SmsDirection.valueOf(parts[4]) }.getOrNull() ?: return null
        val read = when (parts[5]) {
            "1" -> true
            "0" -> false
            else -> return null
        }
        val body = unescape(parts[6])
        return SmsMessage(
            id = id,
            threadId = threadId,
            address = address,
            body = body,
            date = date,
            direction = direction,
            read = read,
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
