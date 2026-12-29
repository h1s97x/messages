package com.zenkit.messages.domain

import com.zenkit.messages.domain.sms.SmsSendStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SmsSendStatusTest {

    @Test
    fun mapsResultCodes() {
        assertEquals(SmsSendStatus.SENT, SmsSendStatus.fromResultCode(-1))
        assertEquals(SmsSendStatus.GENERIC_FAILURE, SmsSendStatus.fromResultCode(1))
        assertEquals(SmsSendStatus.RADIO_OFF, SmsSendStatus.fromResultCode(2))
        assertEquals(SmsSendStatus.NULL_PDU, SmsSendStatus.fromResultCode(3))
        assertEquals(SmsSendStatus.NO_SERVICE, SmsSendStatus.fromResultCode(4))
        assertEquals(SmsSendStatus.LIMIT_EXCEEDED, SmsSendStatus.fromResultCode(5))
        assertEquals(SmsSendStatus.FDN_CHECK_FAILURE, SmsSendStatus.fromResultCode(6))
        assertEquals(SmsSendStatus.SHORT_CODE_NOT_ALLOWED, SmsSendStatus.fromResultCode(7))
        assertEquals(SmsSendStatus.SHORT_CODE_NOT_ALLOWED, SmsSendStatus.fromResultCode(8))
        assertEquals(SmsSendStatus.GENERIC_FAILURE, SmsSendStatus.fromResultCode(99))
    }

    @Test
    fun failureReasons() {
        assertFalse(SmsSendStatus.SENT.failed)
        assertNull(SmsSendStatus.SENT.failureReason())
        assertTrue(SmsSendStatus.NO_SERVICE.failed)
        assertEquals("无移动网络信号", SmsSendStatus.NO_SERVICE.failureReason())
        SmsSendStatus.entries.filter { it.failed }.forEach { status ->
            assertTrue(!status.failureReason().isNullOrBlank(), "${status.name} 应有失败原因")
        }
    }
}
