package com.zenkit.messages.domain

import com.zenkit.messages.domain.classify.NotificationClassifier
import com.zenkit.messages.domain.classify.NotificationGrouping
import com.zenkit.messages.domain.classify.NotificationKind
import com.zenkit.messages.domain.model.ConversationSummary
import kotlin.test.Test
import kotlin.test.assertEquals

class NotificationKindTest {

    @Test
    fun kindLabelsAndOrder() {
        assertEquals(
            listOf("验证码", "交易账单", "营销推广", "其他服务通知"),
            NotificationKind.entries.map { it.label },
        )
    }

    @Test
    fun classifiesOtpBeforeTransactionAndPromotion() {
        assertEquals(NotificationKind.OTP, NotificationClassifier.classify("【银行】验证码 123456，您正在支付 100 元，请勿泄露"))
        assertEquals(NotificationKind.OTP, NotificationClassifier.classify("动态码 8842，5 分钟内有效"))
        assertEquals(NotificationKind.OTP, NotificationClassifier.classify("您有一笔退款，确认码 6621"))
    }

    @Test
    fun classifiesTransactionBeforePromotion() {
        assertEquals(NotificationKind.TRANSACTION, NotificationClassifier.classify("您尾号 1234 卡消费 88.00 元，余额 900 元"))
        assertEquals(NotificationKind.TRANSACTION, NotificationClassifier.classify("本月账单已出，点击查看并参与优惠活动"))
        assertEquals(NotificationKind.TRANSACTION, NotificationClassifier.classify("入账提醒：工资到账 8000 元"))
    }

    @Test
    fun classifiesPromotionAndOtherFallback() {
        assertEquals(NotificationKind.PROMOTION, NotificationClassifier.classify("限时优惠，领券立减 20 元，回T退订"))
        assertEquals(NotificationKind.PROMOTION, NotificationClassifier.classify("会员积分换好礼，签到抽奖"))
        assertEquals(NotificationKind.OTHER, NotificationClassifier.classify("您的快递已送达驿站，请及时取件"))
        assertEquals(NotificationKind.OTHER, NotificationClassifier.classify(""))
        assertEquals(NotificationKind.OTHER, NotificationClassifier.classify("   "))
    }

    @Test
    fun groupingAssignsKindFromLatestSnippet() {
        val groups = NotificationGrouping.group(
            listOf(
                ConversationSummary(
                    threadId = 1L,
                    address = "10086",
                    snippet = "优惠活动限时抢购",
                    date = 1000L,
                    unreadCount = 0,
                    messageCount = 1,
                ),
                ConversationSummary(
                    threadId = 2L,
                    address = "10086",
                    snippet = "您的验证码是 123456",
                    date = 2000L,
                    unreadCount = 1,
                    messageCount = 1,
                ),
                ConversationSummary(
                    threadId = 3L,
                    address = "95588",
                    snippet = "您的账单已出",
                    date = 1500L,
                    unreadCount = 0,
                    messageCount = 1,
                ),
            ),
        )
        assertEquals(NotificationKind.OTP, groups.first { it.address == "10086" }.kind)
        assertEquals(NotificationKind.TRANSACTION, groups.first { it.address == "95588" }.kind)
    }
}
