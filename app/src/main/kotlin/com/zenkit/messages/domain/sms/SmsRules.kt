package com.zenkit.messages.domain.sms

import com.zenkit.messages.domain.format.PhoneNumber

/** 发送前校验，返回中文错误提示；null 表示通过。 */
object SmsRules {

    fun recipientError(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "请输入收件人号码"
        if (!PhoneNumber.isValid(trimmed)) return "收件人号码格式不正确"
        return null
    }

    fun bodyError(raw: String): String? {
        if (raw.isBlank()) return "请输入短信内容"
        return null
    }
}
