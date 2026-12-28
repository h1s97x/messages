package com.zenkit.messages.domain.format

/**
 * 短信号码的归一化、规范化与中文习惯格式化。
 * 纯字符串规则，不依赖系统 Locale 或 libphonenumber。
 */
object PhoneNumber {

    const val UNKNOWN = "未知号码"

    /** 保留前导 `+` 和全部数字，去掉空格、横线、括号等分隔符。 */
    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return if (trimmed.startsWith("+")) "+$digits" else digits
    }

    fun digits(raw: String): String = raw.filter { it.isDigit() }

    /** 用于归并、搜索比对的键：去掉中国区号 0086 / 86。 */
    fun canonicalKey(raw: String): String {
        var d = digits(raw)
        if (d.startsWith("0086") && d.length > 11) {
            d = d.drop(4)
        } else if (d.startsWith("86") && d.length in 12..13) {
            d = d.drop(2)
        }
        return d
    }

    /** 中国大陆 11 位手机号 3-4-4、带区号固话按区号分组；其余原样返回数字。 */
    fun format(raw: String): String {
        val norm = normalize(raw)
        if (norm.isEmpty()) return raw.trim()
        val intl = norm.startsWith("+")
        val d = if (intl) norm.substring(1) else norm
        val cnLocal = intl && d.startsWith("86") && d.length in 12..13
        val local = if (cnLocal) d.drop(2) else d
        return when {
            cnLocal -> "+86 ${formatLocal(local)}"
            intl -> "+$d"
            else -> formatLocal(local)
        }
    }

    /** 界面展示用：空号码回退为「未知号码」。 */
    fun display(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return UNKNOWN
        val formatted = format(trimmed)
        return formatted.ifEmpty { trimmed }
    }

    /**
     * 向系统短信库按号码查询时尝试的写法：
     * 原始文本、去分隔符、纯数字、去中国区号，以及带 86 / +86 / 0086 前缀的形式。
     */
    fun lookupVariants(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        out += trimmed
        normalize(trimmed).takeIf { it.isNotEmpty() }?.let { out += it }
        val d = digits(trimmed)
        if (d.isNotEmpty()) out += d
        val key = canonicalKey(trimmed)
        if (key.isNotEmpty()) {
            out += key
            if (key.length == 11 || key.startsWith("0")) {
                out += "86$key"
                out += "+86$key"
                out += "0086$key"
            }
        }
        return out.toList()
    }

    private fun formatLocal(d: String): String {
        if (d.length == 11 && d.startsWith("1")) {
            return "${d.substring(0, 3)} ${d.substring(3, 7)} ${d.substring(7)}"
        }
        if (d.startsWith("0") && d.length in 10..12) {
            val areaLen = if (d.startsWith("010") || d.startsWith("02")) 3 else 4
            if (d.length > areaLen) {
                val area = d.substring(0, areaLen)
                val rest = d.substring(areaLen)
                val grouped = when (rest.length) {
                    8 -> "${rest.substring(0, 4)} ${rest.substring(4)}"
                    7 -> "${rest.substring(0, 3)} ${rest.substring(3)}"
                    else -> rest
                }
                return "$area $grouped"
            }
        }
        return d
    }

    /** 规范化后 5–15 位数字视为可用号码。 */
    fun isValid(raw: String): Boolean {
        val key = canonicalKey(raw)
        return key.length in 5..15
    }
}
