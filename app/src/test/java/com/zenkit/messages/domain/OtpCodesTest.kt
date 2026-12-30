package com.zenkit.messages.domain

import com.zenkit.messages.domain.classify.NotificationGrouping
import com.zenkit.messages.domain.classify.OtpCodeEntry
import com.zenkit.messages.domain.classify.OtpCodes
import com.zenkit.messages.domain.model.ConversationSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OtpCodesTest {

    private fun conversation(address: String, snippet: String, date: Long) = ConversationSummary(
        threadId = date,
        address = address,
        snippet = snippet,
        date = date,
    )

    @Test
    fun latestPicksNewestExtractableCode() {
        val groups = NotificationGrouping.group(
            listOf(
                conversation("10010", "您的登录验证码为 654321，5 分钟内有效", date = 1000L),
                conversation("10086", "本月账单已出", date = 2500L),
                conversation("10690001", "支付校验码 8888，请勿泄露", date = 3000L),
            ),
        )
        val latest = OtpCodes.latest(groups)
        assertEquals(OtpCodeEntry("8888", "10690001", "10690001", 3000L), latest)
    }

    @Test
    fun returnsNullWhenNoCodeCanBeExtracted() {
        val groups = NotificationGrouping.group(
            listOf(
                conversation("10086", "本月账单已出，请及时查看", date = 1000L),
                conversation("10010", "您的验证码已发送，请查收", date = 2000L),
            ),
        )
        assertNull(OtpCodes.latest(groups))
        assertNull(OtpCodes.latest(emptyList()))
    }

    @Test
    fun ignoresCodeLikeDigitsAwayFromOtpKeywords() {
        val groups = NotificationGrouping.group(
            listOf(
                conversation("10086", "余额 123456 元，点击查看账单", date = 1000L),
                conversation("10010", "您的动态码 246810，请勿转发", date = 2000L),
            ),
        )
        val latest = OtpCodes.latest(groups)
        assertEquals("246810", latest?.code)
        assertEquals("10010", latest?.address)
        assertEquals(2000L, latest?.date)
    }
}
