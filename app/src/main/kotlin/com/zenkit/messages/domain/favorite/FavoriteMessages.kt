package com.zenkit.messages.domain.favorite

import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.model.SmsMessage

/** 收藏的短信：仅保存在应用私有存储，不随原会话删除而消失。 */
data class FavoriteMessage(
    val address: String,
    val body: String,
    val date: Long,
    val direction: SmsDirection = SmsDirection.INBOX,
    val threadId: Long? = null,
) {
    val key: String get() = FavoriteMessages.key(address, date, direction, body)
}

object FavoriteMessages {

    const val MAX_FAVORITES = 500

    private val ORDER = compareByDescending<FavoriteMessage> { it.date }.thenBy { it.key }

    fun key(address: String, date: Long, direction: SmsDirection, body: String): String {
        val normalized = PhoneNumber.canonicalKey(address).ifEmpty { address.trim() }
        return "$normalized\u001f$date\u001f${direction.name}\u001f$body"
    }

    fun keyOf(message: SmsMessage): String =
        key(message.address, message.date, message.direction, message.body)

    fun fromMessage(message: SmsMessage): FavoriteMessage = FavoriteMessage(
        address = message.address.trim(),
        body = message.body,
        date = message.date,
        direction = message.direction,
        threadId = message.threadId,
    )

    fun contains(favorites: List<FavoriteMessage>, message: SmsMessage): Boolean =
        favorites.any { it.key == keyOf(message) }

    /** 已收藏则移除，未收藏则按时间倒序加入，最多保留 [MAX_FAVORITES] 条。 */
    fun toggle(favorites: List<FavoriteMessage>, message: SmsMessage): List<FavoriteMessage> {
        val key = keyOf(message)
        if (favorites.any { it.key == key }) return favorites.filterNot { it.key == key }
        return sorted(favorites + fromMessage(message)).take(MAX_FAVORITES)
    }

    fun remove(favorites: List<FavoriteMessage>, favorite: FavoriteMessage): List<FavoriteMessage> =
        favorites.filterNot { it.key == favorite.key }

    /** 去重并按时间倒序排列。 */
    fun sorted(favorites: List<FavoriteMessage>): List<FavoriteMessage> =
        favorites.distinctBy { it.key }.sortedWith(ORDER)
}

/**
 * 本地收藏的持久化编解码：每条收藏一行，字段用制表符分隔，
 * 字符串字段转义反斜杠、换行、回车与制表符。纯 Kotlin，便于单元测试。
 */
object FavoriteMessagesCodec {

    private const val FIELD_COUNT = 5

    fun encode(favorites: List<FavoriteMessage>): String =
        FavoriteMessages.sorted(favorites).take(FavoriteMessages.MAX_FAVORITES).joinToString("\n") { favorite ->
            listOf(
                escape(favorite.address),
                favorite.date.toString(),
                favorite.threadId?.toString().orEmpty(),
                favorite.direction.name,
                escape(favorite.body),
            ).joinToString("\t")
        }

    fun decode(raw: String?): List<FavoriteMessage> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = ArrayList<FavoriteMessage>()
        val seen = HashSet<String>()
        for (line in raw.split('\n')) {
            if (line.isBlank()) continue
            val item = decodeLine(line) ?: continue
            if (seen.add(item.key)) out += item
            if (out.size >= FavoriteMessages.MAX_FAVORITES) break
        }
        return FavoriteMessages.sorted(out)
    }

    private fun decodeLine(line: String): FavoriteMessage? {
        val parts = line.split('\t', limit = FIELD_COUNT)
        if (parts.size != FIELD_COUNT) return null
        val address = unescape(parts[0]).trim()
        val date = parts[1].toLongOrNull() ?: return null
        val threadId = parts[2].toLongOrNull()?.takeIf { it > 0 }
        val direction = runCatching { SmsDirection.valueOf(parts[3]) }.getOrNull() ?: return null
        val body = unescape(parts[4])
        if (address.isEmpty() || date <= 0) return null
        return FavoriteMessage(
            address = address,
            body = body,
            date = date,
            direction = direction,
            threadId = threadId,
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
