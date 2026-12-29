package com.zenkit.messages.domain.trash

import com.zenkit.messages.domain.model.SmsDirection

/** 最近删除的一条短信：保留 30 天，可恢复或彻底删除。 */
data class DeletedSms(
    val id: Long,
    val address: String,
    val contactName: String? = null,
    val body: String,
    val date: Long,
    val direction: SmsDirection,
    val read: Boolean = true,
    val deletedAt: Long,
    /** 仅存在于应用本地已发送叠加层的消息（标记为本地恢复）。 */
    val localOnly: Boolean = false,
)

object RecentlyDeletedRules {
    const val RETENTION_DAYS = 30
    const val RETENTION_MS = RETENTION_DAYS * 24L * 60 * 60 * 1000

    fun purgeExpired(
        items: List<DeletedSms>,
        now: Long,
        retentionMs: Long = RETENTION_MS,
    ): List<DeletedSms> = items.filter { now - it.deletedAt < retentionMs }

    /** 剩余保留天数（向上取整，至少 0）。 */
    fun remainingDays(item: DeletedSms, now: Long, retentionMs: Long = RETENTION_MS): Int {
        val left = retentionMs - (now - item.deletedAt)
        if (left <= 0) return 0
        return ((left + DAY_MS - 1) / DAY_MS).toInt()
    }

    private const val DAY_MS = 24L * 60 * 60 * 1000
}

/** 最近删除的持久化编解码：每条一行，制表符分隔，字符串转义。 */
object RecentlyDeletedCodec {

    private const val FIELD_COUNT = 10

    fun encode(items: List<DeletedSms>): String = items.joinToString("\n") { item ->
        listOf(
            item.id.toString(),
            escape(item.address),
            escape(item.contactName.orEmpty()),
            item.date.toString(),
            item.direction.name,
            if (item.read) "1" else "0",
            item.deletedAt.toString(),
            if (item.localOnly) "1" else "0",
            item.body.length.toString(),
            escape(item.body),
        ).joinToString("\t")
    }

    fun decode(raw: String?): List<DeletedSms> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split('\n').mapNotNull(::decodeLine)
    }

    private fun decodeLine(line: String): DeletedSms? {
        if (line.isBlank()) return null
        val parts = line.split('\t')
        if (parts.size != FIELD_COUNT) return null
        val id = parts[0].toLongOrNull() ?: return null
        val address = unescape(parts[1])
        val contactName = unescape(parts[2]).takeIf { it.isNotEmpty() }
        val date = parts[3].toLongOrNull() ?: return null
        val direction = runCatching { SmsDirection.valueOf(parts[4]) }.getOrNull() ?: return null
        val read = when (parts[5]) {
            "1" -> true
            "0" -> false
            else -> return null
        }
        val deletedAt = parts[6].toLongOrNull() ?: return null
        val localOnly = when (parts[7]) {
            "1" -> true
            "0" -> false
            else -> return null
        }
        val body = unescape(parts[9])
        return DeletedSms(
            id = id,
            address = address,
            contactName = contactName,
            body = body,
            date = date,
            direction = direction,
            read = read,
            deletedAt = deletedAt,
            localOnly = localOnly,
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
