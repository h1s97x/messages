package com.zenkit.messages.domain.sms

/**
 * 从短信正文中提取 4–8 位数字验证码。
 * 只在「验证码 / 校验码 / 动态码 / 口令 / code」等关键词前后 24 个字符内寻找，
 * 并排除更长数字串（例如 11 位手机号）的一部分，减少误判。
 */
object VerificationCode {

    private val KEYWORDS = listOf(
        "验证码", "校验码", "动态码", "确认码", "安全码", "激活码", "口令",
        "verification code", "verify code", "security code", "code",
    )

    private val CODE = Regex("(?<!\\d)(\\d{4,8})(?!\\d)")

    private const val WINDOW = 24

    fun extract(body: String): String? {
        if (body.isBlank()) return null
        val lower = body.lowercase()
        for (keyword in KEYWORDS) {
            var from = 0
            while (true) {
                val index = lower.indexOf(keyword, from)
                if (index < 0) break
                val keywordEnd = index + keyword.length
                CODE.find(body, keywordEnd)?.takeIf { it.range.first - keywordEnd <= WINDOW }
                    ?.let { return it.groupValues[1] }
                val beforeEnd = index
                val beforeStart = (index - WINDOW).coerceAtLeast(0)
                CODE.findAll(body.substring(beforeStart, beforeEnd))
                    .lastOrNull()
                    ?.let { return it.groupValues[1] }
                from = keywordEnd
            }
        }
        return null
    }
}
