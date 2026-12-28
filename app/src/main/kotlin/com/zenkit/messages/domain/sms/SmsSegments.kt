package com.zenkit.messages.domain.sms

import kotlin.math.ceil

enum class SmsEncoding { GSM7, UCS2 }

data class SmsSegmentInfo(
    val encoding: SmsEncoding,
    /** 需要发送的短信条数；空内容为 0。 */
    val parts: Int,
    /** GSM 按 7-bit 计费单位（扩展字符记 2），UCS-2 按 UTF-16 码元计。 */
    val units: Int,
    /** 单条 / 分段时每条的计费上限。 */
    val limitPerPart: Int,
)

/** 按 GSM 03.38 与 UCS-2 规则估算短信条数。 */
object SmsSegments {

    private const val GSM_BASIC =
        "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡" +
            "ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"

    // 扩展表字符按 2 个 GSM 字符计费。
    private const val GSM_EXTENDED = "\u000C^{}\\[~]|€"

    private const val GSM_SINGLE_LIMIT = 160
    private const val GSM_MULTI_LIMIT = 153
    private const val UCS2_SINGLE_LIMIT = 70
    private const val UCS2_MULTI_LIMIT = 67

    fun analyze(body: String): SmsSegmentInfo {
        if (body.isEmpty()) return SmsSegmentInfo(SmsEncoding.GSM7, 0, 0, GSM_SINGLE_LIMIT)

        var gsmUnits = 0
        var gsmOnly = true
        for (ch in body) {
            when {
                GSM_EXTENDED.indexOf(ch) >= 0 -> gsmUnits += 2
                GSM_BASIC.indexOf(ch) >= 0 -> gsmUnits += 1
                else -> {
                    gsmOnly = false
                    break
                }
            }
        }
        if (gsmOnly) {
            val parts = if (gsmUnits <= GSM_SINGLE_LIMIT) 1 else ceil(gsmUnits / GSM_MULTI_LIMIT.toDouble()).toInt()
            val limit = if (parts == 1) GSM_SINGLE_LIMIT else GSM_MULTI_LIMIT
            return SmsSegmentInfo(SmsEncoding.GSM7, parts, gsmUnits, limit)
        }

        val units = body.length
        val parts = if (units <= UCS2_SINGLE_LIMIT) 1 else ceil(units / UCS2_MULTI_LIMIT.toDouble()).toInt()
        val limit = if (parts == 1) UCS2_SINGLE_LIMIT else UCS2_MULTI_LIMIT
        return SmsSegmentInfo(SmsEncoding.UCS2, parts, units, limit)
    }
}
