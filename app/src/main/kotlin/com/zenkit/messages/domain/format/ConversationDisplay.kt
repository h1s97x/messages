package com.zenkit.messages.domain.format

/** 会话展示文案：标题回退链、头像缩写、短信预览与未读角标。 */
object ConversationDisplay {

    const val EMPTY_SNIPPET = "（空白短信）"

    /** 联系人姓名 → 格式化号码 → 未知号码。 */
    fun title(address: String, contactName: String?): String {
        val name = contactName?.trim().orEmpty()
        if (name.isNotEmpty()) return name
        return PhoneNumber.display(address)
    }

    /** 已有联系人姓名时，副标题展示号码；否则不重复显示。 */
    fun subtitle(address: String, contactName: String?): String? {
        if (contactName.isNullOrBlank()) return null
        val formatted = PhoneNumber.format(address).trim()
        return formatted.takeIf { it.isNotEmpty() }
    }

    /** 列表预览：压缩换行与连续空白，空白内容给占位文案。 */
    fun snippet(body: String): String {
        val collapsed = body.trim().replace(Regex("\\s+"), " ")
        return collapsed.ifEmpty { EMPTY_SNIPPET }
    }

    /** 未读角标：1–99 显示数字，超过 99 显示 99+，0 不显示。 */
    fun unreadBadge(count: Int): String? = when {
        count <= 0 -> null
        count > 99 -> "99+"
        else -> count.toString()
    }

    /**
     * 头像占位文字：中文取首字；含字母的名称取前两个词首字母；
     * 纯号码取末尾两位数字；其余用 `#`。
     */
    fun initials(title: String): String {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return "#"
        val first = trimmed.first()
        if (isCjk(first)) return first.toString()
        val digits = PhoneNumber.digits(trimmed)
        if (trimmed.all { it.isDigit() || it == '+' || it == ' ' || it == '-' } && digits.isNotEmpty()) {
            return if (digits.length >= 2) digits.takeLast(2) else digits
        }
        val words = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val letters = words.mapNotNull { word ->
            word.firstOrNull()?.takeIf { it.isLetter() }?.uppercaseChar()
        }
        return if (letters.isEmpty()) "#" else letters.take(2).joinToString("")
    }

    private fun isCjk(ch: Char): Boolean =
        ch in '\u4e00'..'\u9fff' || ch in '\u3400'..'\u4dbf'
}
