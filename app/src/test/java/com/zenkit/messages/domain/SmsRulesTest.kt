package com.zenkit.messages.domain

import com.zenkit.messages.domain.sms.SmsRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
    fun bodyValidation() {
        assertEquals("请输入短信内容", SmsRules.bodyError(""))
        assertEquals("请输入短信内容", SmsRules.bodyError(" \n\t "))
        assertNull(SmsRules.bodyError("你好"))
        assertNull(SmsRules.bodyError("😀"))
    }
}
