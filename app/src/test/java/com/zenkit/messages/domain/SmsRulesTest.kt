package com.zenkit.messages.domain

import com.zenkit.messages.domain.sms.SmsRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SmsRulesTest {

    @Test
    fun recipientValidation() {
        assertEquals("请输入收件人号码", SmsRules.recipientError(""))
        assertEquals("请输入收件人号码", SmsRules.recipientError("   "))
        assertEquals("收件人号码格式不正确", SmsRules.recipientError("abc"))
        assertEquals("收件人号码格式不正确", SmsRules.recipientError("1234"))
        assertNull(SmsRules.recipientError("13800138000"))
        assertNull(SmsRules.recipientError("+86 138 0013 8000"))
        assertNull(SmsRules.recipientError("10086"))
    }

    @Test
    fun recipientsSplitOnCommaSemicolonAndNewline() {
        assertEquals(
            listOf("13800138000", "13900139000", "10086"),
            SmsRules.recipients("13800138000, 13900139000；10086\n"),
        )
        assertEquals(
            listOf("13800138000", "13900139000"),
            SmsRules.recipients(" 13800138000 ，13900139000 "),
        )
        assertTrue(SmsRules.recipients("  ,; \n ").isEmpty())
    }

    @Test
    fun multiRecipientValidation() {
        assertNull(SmsRules.recipientError("13800138000, 13900139000"))
        assertNull(SmsRules.recipientError("13800138000；10086"))
        assertEquals("收件人号码格式不正确", SmsRules.recipientError("13800138000, abc"))
        assertEquals("收件人号码格式不正确", SmsRules.recipientError("13800138000, 123"))
        val tooMany = (1..(SmsRules.MAX_RECIPIENTS + 1)).joinToString(",") { "1380013%04d".format(it) }
        assertEquals("收件人过多，最多 ${SmsRules.MAX_RECIPIENTS} 个", SmsRules.recipientError(tooMany))
        val max = (1..SmsRules.MAX_RECIPIENTS).joinToString(",") { "1380013%04d".format(it) }
        assertNull(SmsRules.recipientError(max))
    }

    @Test
    fun bodyValidation() {
        assertEquals("请输入短信内容", SmsRules.bodyError(""))
        assertEquals("请输入短信内容", SmsRules.bodyError(" \n\t "))
        assertNull(SmsRules.bodyError("你好"))
        assertNull(SmsRules.bodyError("😀"))
    }
}
