package com.zenkit.messages.domain

import com.zenkit.messages.domain.format.PhoneNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhoneNumberTest {

    @Test
    fun normalizeKeepsLeadingPlusAndDigits() {
        assertEquals("+8613800138000", PhoneNumber.normalize("+86 138-0013-8000"))
        assertEquals("01012345678", PhoneNumber.normalize("(010) 1234-5678"))
        assertEquals("", PhoneNumber.normalize("abc"))
        assertEquals("", PhoneNumber.normalize(""))
        assertEquals("", PhoneNumber.normalize("   "))
    }

    @Test
    fun canonicalKeyStripsChinaCountryCode() {
        assertEquals("13800138000", PhoneNumber.canonicalKey("+8613800138000"))
        assertEquals("13800138000", PhoneNumber.canonicalKey("008613800138000"))
        assertEquals("13800138000", PhoneNumber.canonicalKey("8613800138000"))
        assertEquals("13800138000", PhoneNumber.canonicalKey("138 0013 8000"))
        assertEquals("14155550100", PhoneNumber.canonicalKey("+1 4155550100"))
        assertEquals("10086", PhoneNumber.canonicalKey("10086"))
    }

    @Test
    fun formatMobileLandlineAndServiceNumbers() {
        assertEquals("138 0013 8000", PhoneNumber.format("138-0013-8000"))
        assertEquals("+86 138 0013 8000", PhoneNumber.format("+8613800138000"))
        assertEquals("010 1234 5678", PhoneNumber.format("010-12345678"))
        assertEquals("0755 123 4567", PhoneNumber.format("0755-1234567"))
        assertEquals("10086", PhoneNumber.format("10086"))
        assertEquals("+14155550100", PhoneNumber.format("+1 415-555-0100"))
    }

    @Test
    fun displayFallsBackToUnknown() {
        assertEquals("未知号码", PhoneNumber.display(""))
        assertEquals("未知号码", PhoneNumber.display("   "))
        assertEquals("138 0013 8000", PhoneNumber.display("13800138000"))
    }

    @Test
    fun lookupVariantsCoverCommonAddressForms() {
        assertEquals(
            listOf(
                "+86 138 0013 8000",
                "+8613800138000",
                "8613800138000",
                "13800138000",
                "008613800138000",
            ),
            PhoneNumber.lookupVariants("+86 138 0013 8000"),
        )
        assertEquals(
            listOf(
                "13800138000",
                "8613800138000",
                "+8613800138000",
                "008613800138000",
            ),
            PhoneNumber.lookupVariants("13800138000"),
        )
        assertEquals(listOf("10086"), PhoneNumber.lookupVariants("10086"))
        assertEquals(emptyList(), PhoneNumber.lookupVariants("   "))
    }

    @Test
    fun isValidRequiresFiveToFifteenDigits() {
        assertFalse(PhoneNumber.isValid("1234"))
        assertFalse(PhoneNumber.isValid(""))
        assertFalse(PhoneNumber.isValid("abc"))
        assertTrue(PhoneNumber.isValid("10086"))
        assertTrue(PhoneNumber.isValid("+86 138 0013 8000"))
        assertFalse(PhoneNumber.isValid("1234567890123456"))
    }

    @Test
    fun formatKeepsUnusualLandlineLengthWithoutGrouping() {
        // 区号后仅 6 位：不满足 7 / 8 位分组规则，只按区号切开
        assertEquals("0755 123456", PhoneNumber.format("0755-123456"))
        assertEquals("0755 1234 5678", PhoneNumber.format("0755-12345678"))
    }
}
