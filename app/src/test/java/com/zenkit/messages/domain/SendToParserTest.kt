package com.zenkit.messages.domain

import com.zenkit.messages.domain.sms.SendToParser
import com.zenkit.messages.domain.sms.SendToRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SendToParserTest {

    @Test
    fun parsesPlainAddress() {
        assertEquals(SendToRequest("10086"), SendToParser.parse("sms:10086"))
        assertEquals(SendToRequest("10086"), SendToParser.parse("smsto:10086"))
        assertEquals(SendToRequest("+8613800138000"), SendToParser.parse("SMSTO:+8613800138000"))
        assertEquals(SendToRequest("10086"), SendToParser.parse("sms://10086"))
    }

    @Test
    fun parsesBodyFromQueryAndDecodesPercentEscapes() {
        assertEquals(
            SendToRequest("10086", "你好 世界"),
            SendToParser.parse("sms:10086?body=%E4%BD%A0%E5%A5%BD%20%E4%B8%96%E7%95%8C"),
        )
        assertEquals(
            SendToRequest("13800138000", "Hello+World"),
            SendToParser.parse("smsto:13800138000?body=Hello+World"),
        )
        assertEquals(
            SendToRequest("10086", "a&b"),
            SendToParser.parse("sms:10086?body=a%26b"),
        )
    }

    @Test
    fun prefersExtraBodyOverQueryBody() {
        assertEquals(
            SendToRequest("10086", "来自输入框"),
            SendToParser.parse("sms:10086?body=old", "来自输入框"),
        )
        assertEquals(
            SendToRequest("10086", "来自链接"),
            SendToParser.parse("sms:10086?body=%E6%9D%A5%E8%87%AA%E9%93%BE%E6%8E%A5", "   "),
        )
    }

    @Test
    fun handlesMissingAddressOrInvalidInput() {
        assertEquals(SendToRequest("", "你好"), SendToParser.parse("sms:?body=%E4%BD%A0%E5%A5%BD"))
        assertEquals(SendToRequest("", "只有正文"), SendToParser.parse(null, "只有正文"))
        assertNull(SendToParser.parse(null))
        assertNull(SendToParser.parse(""))
        assertNull(SendToParser.parse("sms:"))
        assertNull(SendToParser.parse("http://example.com"))
        assertEquals(SendToRequest("10086"), SendToParser.parse("sms:10086?body="))
    }

    @Test
    fun skipsQueryPairsWithoutKeyAndToleratesBrokenPercentEscapes() {
        assertEquals(SendToRequest("10086", "正文"), SendToParser.parse("sms:10086?flag&body=%E6%AD%A3%E6%96%87"))
        assertEquals(SendToRequest("10086", "正文"), SendToParser.parse("sms:10086?=x&body=%E6%AD%A3%E6%96%87"))
        assertEquals(SendToRequest("10086", "100%"), SendToParser.parse("sms:10086?body=100%"))
        assertEquals(SendToRequest("10086", "a%2"), SendToParser.parse("sms:10086?body=a%2"))
        assertEquals(SendToRequest("10086", "%ZZ"), SendToParser.parse("sms:10086?body=%ZZ"))
        assertEquals(SendToRequest("10086", "中文"), SendToParser.parse("sms:10086?BODY=%E4%B8%AD%E6%96%87"))
    }
}
