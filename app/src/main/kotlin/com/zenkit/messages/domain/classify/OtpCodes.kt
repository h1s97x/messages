package com.zenkit.messages.domain.classify

import com.zenkit.messages.domain.sms.VerificationCode

/** 通知页顶部验证码卡片数据：最新一条能提取出验证码的通知。 */
data class OtpCodeEntry(
    val code: String,
    val address: String,
    val senderName: String,
    val date: Long,
)

object OtpCodes {

    /** 从通知分组中挑出日期最新的验证码；没有可提取的验证码时返回 null。 */
    fun latest(groups: List<NotificationGroup>): OtpCodeEntry? {
        var best: OtpCodeEntry? = null
        for (group in groups) {
            val code = VerificationCode.extract(group.latest.snippet) ?: continue
            val entry = OtpCodeEntry(
                code = code,
                address = group.address,
                senderName = group.senderName,
                date = group.latest.date,
            )
            if (best == null || entry.date > best.date) best = entry
        }
        return best
    }
}
