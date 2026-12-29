package com.zenkit.messages.domain.sms

import com.zenkit.messages.domain.format.PhoneNumber

/** 发送前校验，返回中文错误提示；null 表示通过。 */
object SmsRules {

    private val SEPARATORS = Regex("[,;，；\\n]+")
    const val MAX_RECIPIENTS = 20

    /** 把收件人输入拆分为多个号码（支持逗号 / 分号 / 换行分隔）。 */
    fun recipients(raw: String): List<String> =
        raw.split(SEPARATORS).map { it.trim() }.filter { it.isNotEmpty() }

    fun recipientError(raw: String): String? {
        val list = recipients(raw)
        if (list.isEmpty()) return "请输入收件人号码"
        if (list.size > MAX_RECIPIENTS) return "收件人过多，最多 $MAX_RECIPIENTS 个"
        if (list.any { !PhoneNumber.isValid(it) }) return "收件人号码格式不正确"
        return null
    }

    fun bodyError(raw: String): String? {
        if (raw.isBlank()) return "请输入短信内容"
        return null
    }
}
