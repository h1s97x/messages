package com.zenkit.messages.domain

import com.zenkit.messages.domain.sms.VerificationCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VerificationCodeTest {

    @Test
    fun extractsCodeAfterChineseKeyword() {
        assertEquals("482913", VerificationCode.extract("【示例】您的验证码是 482913，5 分钟内有效。"))
        assertEquals("1234", VerificationCode.extract("验证码：1234，请勿泄露给他人。"))
        assertEquals("12345678", VerificationCode.extract("您的登录验证码为12345678"))
        assertEquals("7788", VerificationCode.extract("验证码：G-7788，请在页面中输入。"))
    }

    @Test
    fun extractsCodeBeforeKeyword() {
        assertEquals("123456", VerificationCode.extract("123456 是您的登录验证码，请查收。"))
        assertEquals("668899", VerificationCode.extract("【银行】668899（动态码），切勿转发。"))
    }

    @Test
    fun extractsEnglishCode() {
        assertEquals("908172", VerificationCode.extract("Your verification code is 908172. Do not share it."))
        assertEquals("445566", VerificationCode.extract("code: 445566"))
    }

    @Test
    fun ignoresLongNumbersAndUnrelatedText() {
        assertNull(VerificationCode.extract("我的手机号是 13800138000，方便时回电。"))
        assertNull(VerificationCode.extract("订单号 20261229 已发货，物流单号 123456789012"))
        assertNull(VerificationCode.extract("验证码已发送至您的手机，请查收。"))
        assertNull(VerificationCode.extract("明天下午三点开会，记得带电脑。"))
        assertNull(VerificationCode.extract(""))
        assertNull(VerificationCode.extract("   "))
    }

    @Test
    fun respectsKeywordWindow() {
        assertNull(
            VerificationCode.extract("验证码将在稍后发送，请耐心等待系统处理完成之后再查看通知消息 123456"),
        )
        assertEquals(
            "246810",
            VerificationCode.extract("验证码将在稍后发送，请耐心等待 246810"),
        )
    }
}
