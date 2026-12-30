package com.zenkit.messages.domain.classify

import com.zenkit.messages.domain.sms.VerificationCode

/** 通知页进一步细分的四类：验证码 / 交易账单 / 营销推广 / 其他服务通知。 */
enum class NotificationKind(val label: String) {
    OTP("验证码"),
    TRANSACTION("交易账单"),
    PROMOTION("营销推广"),
    OTHER("其他服务通知"),
}

/**
 * 本地通知细分类：按正文关键词与验证码识别判断，不联网。
 * 优先级：验证码 > 交易账单 > 营销推广 > 其他服务通知。
 */
object NotificationClassifier {

    private val OTP_KEYWORDS = listOf(
        "验证码", "校验码", "动态码", "确认码", "安全码", "激活码", "口令",
    )

    private val TRANSACTION_KEYWORDS = listOf(
        "账单", "消费", "扣款", "入账", "交易", "支付", "还款", "欠费", "余额",
        "充值", "续费", "银行", "额度", "分期", "贷款", "转账", "到账", "退款", "发票",
    )

    private val PROMOTION_KEYWORDS = listOf(
        "优惠", "活动", "促销", "限时", "领券", "签到", "抽奖", "折扣", "立减", "秒杀",
        "特惠", "抢购", "红包", "福利", "免费", "会员", "积分", "退订", "拒收", "回T",
        "推销", "清仓", "甩卖", "上新", "试听", "体验官",
    )

    fun classify(body: String): NotificationKind {
        val text = body.trim()
        if (text.isEmpty()) return NotificationKind.OTHER
        val hasOtpKeyword = OTP_KEYWORDS.any { keyword -> text.contains(keyword, ignoreCase = true) }
        if (VerificationCode.extract(text) != null || hasOtpKeyword) {
            return NotificationKind.OTP
        }
        if (TRANSACTION_KEYWORDS.any { keyword -> text.contains(keyword, ignoreCase = true) }) {
            return NotificationKind.TRANSACTION
        }
        if (PROMOTION_KEYWORDS.any { keyword -> text.contains(keyword, ignoreCase = true) }) {
            return NotificationKind.PROMOTION
        }
        return NotificationKind.OTHER
    }
}
