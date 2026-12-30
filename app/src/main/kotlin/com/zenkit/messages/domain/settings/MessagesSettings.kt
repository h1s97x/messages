package com.zenkit.messages.domain.settings

import com.zenkit.messages.domain.rules.AutoDeletePolicy
import com.zenkit.messages.domain.rules.BlockRules

/** 应用私有设置：全部保存在本地 SharedPreferences。 */
data class MessagesSettings(
    val splitTabs: Boolean = true,
    val swipeDelete: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val blockRules: BlockRules = BlockRules(),
    val autoDelete: AutoDeletePolicy = AutoDeletePolicy(),
)

/** 设置编解码：键值行，字符串集合用 \u001f 分隔并转义。 */
object MessagesSettingsCodec {

    fun encode(settings: MessagesSettings): String {
        val rules = settings.blockRules
        val auto = settings.autoDelete
        return listOf(
            "splitTabs=${bool(settings.splitTabs)}",
            "swipeDelete=${bool(settings.swipeDelete)}",
            "notifications=${bool(settings.notificationsEnabled)}",
            "blockUnknown=${bool(rules.blockUnknown)}",
            "blockService=${bool(rules.blockService)}",
            "blockNumbers=${escapeSet(rules.numbers)}",
            "blockPrefixes=${escapeSet(rules.prefixes)}",
            "blockKeywords=${escapeSet(rules.keywords)}",
            "blockBuiltin=${bool(rules.builtinKeywords)}",
            "allowed=${escapeSet(rules.allowed)}",
            "autoDays=${auto.byDays ?: 0}",
            "autoOtp=${bool(auto.deleteOtp)}",
            "autoOtp24h=${bool(auto.deleteOtpAfter24h)}",
            "autoNotifications=${bool(auto.deleteNotifications)}",
        ).joinToString("\n")
    }

    fun decode(raw: String?): MessagesSettings {
        if (raw.isNullOrBlank()) return MessagesSettings()
        val map = HashMap<String, String>()
        for (line in raw.split('\n')) {
            val index = line.indexOf('=')
            if (index <= 0) continue
            map[line.substring(0, index)] = line.substring(index + 1)
        }
        val days = map["autoDays"]?.toIntOrNull()?.takeIf { it > 0 }
        return MessagesSettings(
            splitTabs = parseBool(map["splitTabs"], true),
            swipeDelete = parseBool(map["swipeDelete"], true),
            notificationsEnabled = parseBool(map["notifications"], true),
            blockRules = BlockRules(
                numbers = unescapeSet(map["blockNumbers"]),
                prefixes = unescapeSet(map["blockPrefixes"]),
                keywords = unescapeSet(map["blockKeywords"]),
                builtinKeywords = parseBool(map["blockBuiltin"], false),
                blockUnknown = parseBool(map["blockUnknown"], false),
                blockService = parseBool(map["blockService"], false),
                allowed = unescapeSet(map["allowed"]),
            ),
            autoDelete = AutoDeletePolicy(
                byDays = days,
                deleteOtp = parseBool(map["autoOtp"], false),
                deleteNotifications = parseBool(map["autoNotifications"], false),
                deleteOtpAfter24h = parseBool(map["autoOtp24h"], false),
            ),
        )
    }

    private fun bool(value: Boolean) = if (value) "1" else "0"

    private fun parseBool(raw: String?, default: Boolean): Boolean = when (raw) {
        "1" -> true
        "0" -> false
        else -> default
    }

    private fun escapeSet(values: Set<String>): String =
        values.filter { it.isNotBlank() }.joinToString(SEPARATOR) { escape(it) }

    private fun unescapeSet(raw: String?): Set<String> {
        if (raw.isNullOrEmpty()) return emptySet()
        val out = LinkedHashSet<String>()
        for (part in raw.split(SEPARATOR)) {
            val value = unescape(part).trim()
            if (value.isNotEmpty()) out += value
        }
        return out
    }

    private const val SEPARATOR = "\u001f"

    private fun escape(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\u001f' -> append("\\s")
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
                    's' -> {
                        append(SEPARATOR)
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
