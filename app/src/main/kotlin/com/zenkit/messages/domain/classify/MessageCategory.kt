package com.zenkit.messages.domain.classify

import com.zenkit.messages.domain.format.PhoneNumber

/** 短信列表的本地分类：普通消息 / 服务通知。 */
enum class MessageCategory {
    MESSAGE,
    NOTIFICATION,
}

/** 常见验证码、账单、提醒类关键词（命中即视为通知）。 */
object MessageClassifier {

    val NOTIFICATION_KEYWORDS: List<String> = listOf(
        "验证码", "校验码", "动态码", "确认码", "验证",
        "账单", "消费", "扣款", "入账", "交易", "支付", "还款", "欠费", "余额", "充值", "续费", "套餐",
        "提醒", "通知", "公告", "预警", "到期", "停水", "停电", "违章", "挂号", "就诊", "预约",
        "退订", "拒收", "回T",
        "流量", "话费", "积分", "优惠", "活动", "会员", "签到", "领券", "限时", "促销",
        "快递", "取件", "订单", "发票", "审核", "签约",
        "银行", "额度", "分期", "贷款",
    )

    /** 106 / 95 开头、短号码或内置服务号映射命中的号码视为服务号码。 */
    fun isServiceAddress(address: String, contactName: String? = null): Boolean {
        if (!contactName.isNullOrBlank()) return false
        val key = PhoneNumber.canonicalKey(address)
        if (key.isEmpty()) return false
        if (key.startsWith("106") || key.startsWith("95")) return true
        if (key.length <= 8) return true
        return SenderDirectory.name(address) != null
    }

    fun classify(address: String, body: String, contactName: String? = null): MessageCategory {
        if (!contactName.isNullOrBlank()) return MessageCategory.MESSAGE
        if (isServiceAddress(address)) return MessageCategory.NOTIFICATION
        val text = body.trim()
        if (text.isNotEmpty() && NOTIFICATION_KEYWORDS.any { keyword ->
                text.contains(keyword, ignoreCase = true)
            }
        ) {
            return MessageCategory.NOTIFICATION
        }
        return MessageCategory.MESSAGE
    }
}
