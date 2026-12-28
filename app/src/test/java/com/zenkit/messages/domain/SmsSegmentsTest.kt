package com.zenkit.messages.domain

import com.zenkit.messages.domain.sms.SmsEncoding
import com.zenkit.messages.domain.sms.SmsSegments
import kotlin.test.Test
import kotlin.test.assertEquals

class SmsSegmentsTest {

    @Test
    fun emptyBodyHasNoParts() {
        val info = SmsSegments.analyze("")
        assertEquals(0, info.parts)
        assertEquals(0, info.units)
        assertEquals(SmsEncoding.GSM7, info.encoding)
    }

    @Test
    fun asciiSingleAndMultipartBoundaries() {
        val single = SmsSegments.analyze("a".repeat(160))
        assertEquals(SmsEncoding.GSM7, single.encoding)
        assertEquals(1, single.parts)
        assertEquals(160, single.units)
        assertEquals(160, single.limitPerPart)

        val two = SmsSegments.analyze("a".repeat(161))
        assertEquals(2, two.parts)
        assertEquals(161, two.units)
        assertEquals(153, two.limitPerPart)

        assertEquals(2, SmsSegments.analyze("a".repeat(306)).parts)
        assertEquals(3, SmsSegments.analyze("a".repeat(307)).parts)
    }

    @Test
    fun gsmExtendedCharactersCostTwoUnits() {
        assertEquals(160, SmsSegments.analyze("€".repeat(80)).units)
        assertEquals(1, SmsSegments.analyze("€".repeat(80)).parts)
        val overflow = SmsSegments.analyze("€".repeat(81))
        assertEquals(162, overflow.units)
        assertEquals(2, overflow.parts)
        assertEquals(16, SmsSegments.analyze("^{}\\[~]|").units) // 8 个扩展字符 × 2
    }

    @Test
    fun chineseUsesUcs2Limits() {
        val single = SmsSegments.analyze("中".repeat(70))
        assertEquals(SmsEncoding.UCS2, single.encoding)
        assertEquals(1, single.parts)
        assertEquals(70, single.units)
        assertEquals(70, single.limitPerPart)

        val two = SmsSegments.analyze("中".repeat(71))
        assertEquals(2, two.parts)
        assertEquals(71, two.units)
        assertEquals(67, two.limitPerPart)

        assertEquals(2, SmsSegments.analyze("中".repeat(134)).parts)
        assertEquals(3, SmsSegments.analyze("中".repeat(135)).parts)
    }

    @Test
    fun mixedOrEmojiFallsBackToUcs2() {
        val mixed = SmsSegments.analyze("hi 你好")
        assertEquals(SmsEncoding.UCS2, mixed.encoding)
        assertEquals(5, mixed.units)
        assertEquals(1, mixed.parts)

        val emoji = SmsSegments.analyze("😀")
        assertEquals(SmsEncoding.UCS2, emoji.encoding)
        assertEquals(2, emoji.units)
        assertEquals(1, emoji.parts)
    }
}
