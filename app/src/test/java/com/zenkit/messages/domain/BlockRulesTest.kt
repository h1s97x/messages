package com.zenkit.messages.domain

import com.zenkit.messages.domain.classify.MessageCategory
import com.zenkit.messages.domain.rules.AutoDeletePolicy
import com.zenkit.messages.domain.rules.BlockReason
import com.zenkit.messages.domain.rules.BlockRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BlockRulesTest {

    @Test
    fun blacklistMatchesNormalizedNumber() {
        val rules = BlockRules().withNumber("+86 138 0013 8000")
        assertTrue(rules.active)
        assertTrue("13800138000" in rules.numbers)
        assertEquals(
            BlockReason.BLACKLIST,
            rules.match("13800138000", "你好", null, MessageCategory.MESSAGE),
        )
        assertEquals(
            BlockReason.BLACKLIST,
            rules.match("+86 138 0013 8000", "你好", "张三", MessageCategory.MESSAGE),
        )
        assertNull(rules.match("13900139000", "你好", null, MessageCategory.MESSAGE))
        val removed = rules.withoutNumber("13800138000")
        assertFalse(removed.active)
    }

    @Test
    fun keywordBlockIsCaseInsensitive() {
        val rules = BlockRules().withKeyword(" 发票 ")
        assertEquals(
            BlockReason.KEYWORD,
            rules.match("13800138000", "专业代开发票", null, MessageCategory.MESSAGE),
        )
        val english = BlockRules().withKeyword("loan")
        assertEquals(
            BlockReason.KEYWORD,
            english.match("13800138000", "Quick LOAN offer", null, MessageCategory.MESSAGE),
        )
        assertNull(BlockRules().withKeyword("   ").match("13800138000", "任意内容", null, MessageCategory.MESSAGE))
    }

    @Test
    fun serviceAndUnknownSwitches() {
        val serviceRules = BlockRules(blockService = true)
        assertEquals(
            BlockReason.SERVICE,
            serviceRules.match("10086", "余额提醒", null, MessageCategory.NOTIFICATION),
        )
        assertEquals(
            BlockReason.SERVICE,
            serviceRules.match("10690001", "活动推广", null, MessageCategory.MESSAGE),
        )
        assertNull(serviceRules.match("13800138000", "晚上见", null, MessageCategory.MESSAGE))

        val unknownRules = BlockRules(blockUnknown = true)
        assertEquals(
            BlockReason.UNKNOWN,
            unknownRules.match("13800138000", "晚上见", null, MessageCategory.MESSAGE),
        )
        assertNull(unknownRules.match("13800138000", "晚上见", "张三", MessageCategory.MESSAGE))
        assertNull(unknownRules.match("10086", "余额提醒", null, MessageCategory.NOTIFICATION))
        assertNull(unknownRules.match("13800138000", "晚上见", null, MessageCategory.MESSAGE, checkUnknown = false))
    }

    @Test
    fun allowListBypassesAllRules() {
        val rules = BlockRules(blockUnknown = true, blockService = true)
            .withNumber("13800138000")
            .withKeyword("验证码")
            .allow("13800138000")
        assertFalse("13800138000" in rules.numbers)
        assertTrue("13800138000" in rules.allowed)
        assertNull(rules.match("13800138000", "验证码 1234", null, MessageCategory.MESSAGE))
        assertEquals(
            BlockReason.KEYWORD,
            rules.match("13900139000", "验证码 1234", "李四", MessageCategory.MESSAGE),
        )
        // 重新拉黑会移除白名单
        val reblocked = rules.withNumber("13800138000")
        assertEquals(BlockReason.BLACKLIST, reblocked.match("13800138000", "你好", null, MessageCategory.MESSAGE))
    }

    @Test
    fun summaryReflectsEnabledRules() {
        assertEquals("未开启", BlockRules().summary())
        val rules = BlockRules(numbers = setOf("10086"), keywords = setOf("发票", "贷款"), blockUnknown = true, blockService = true)
        assertEquals("号码 1 · 关键字 2 · 陌生号码 · 服务号", rules.summary())
    }

    @Test
    fun prefixRulesMatchNormalizedAndWildcardInput() {
        val rules = BlockRules()
            .withPrefix(" 1069* ")
            .withPrefix("+852")
        assertTrue(rules.active)
        assertTrue("1069" in rules.prefixes)
        assertTrue("+852" in rules.prefixes)
        assertEquals(
            BlockReason.PREFIX,
            rules.match("10691234", "你好", null, MessageCategory.MESSAGE),
        )
        assertEquals(
            BlockReason.PREFIX,
            rules.match("+852 9123 4567", "你好", null, MessageCategory.MESSAGE),
        )
        assertEquals(
            BlockReason.PREFIX,
            rules.match("85291234567", "你好", null, MessageCategory.MESSAGE),
        )
        assertNull(rules.match("13800138000", "你好", null, MessageCategory.MESSAGE))
        assertNull(rules.match("10086", "你好", null, MessageCategory.NOTIFICATION))
        val removed = rules.withoutPrefix("1069*").withoutPrefix("+852")
        assertFalse(removed.active)
    }

    @Test
    fun prefixNormalizationRejectsInvalidAndBlankInput() {
        assertEquals("1069", BlockRules.normalizePrefix(" 1069* "))
        assertEquals("+852", BlockRules.normalizePrefix("+852*"))
        assertEquals("106912", BlockRules.normalizePrefix("1069 12"))
        assertEquals("", BlockRules.normalizePrefix("   "))
        assertEquals("", BlockRules.normalizePrefix("***"))
        assertEquals("", BlockRules.normalizePrefix("1"))
        assertEquals("", BlockRules.normalizePrefix("abc"))
        val empty = BlockRules()
        assertEquals(empty, empty.withPrefix("   "))
        assertEquals(empty, empty.withPrefix("1*"))
        assertEquals(empty, empty.withoutPrefix("   "))
    }

    @Test
    fun builtinKeywordLibraryIsOptInAndConstantOnly() {
        val disabled = BlockRules()
        assertFalse(disabled.active)
        assertNull(disabled.match("13800138000", "专业代开发票，稳赚不赔", null, MessageCategory.MESSAGE))

        val enabled = BlockRules(builtinKeywords = true)
        assertTrue(enabled.active)
        assertEquals(
            BlockReason.KEYWORD,
            enabled.match("13800138000", "专业代开发票，稳赚不赔", null, MessageCategory.MESSAGE),
        )
        assertNull(enabled.match("13800138000", "晚上一起吃饭", null, MessageCategory.MESSAGE))
        assertTrue(BlockRules.BUILTIN_KEYWORDS.contains("刷单"))
        assertEquals("内置词库", enabled.summary())
    }

    @Test
    fun rulePrecedenceNumbersBeforePrefixesBeforeKeywordsAndAllowBypasses() {
        val rules = BlockRules(
            numbers = setOf("10691234"),
            prefixes = setOf("1069"),
            keywords = setOf("发票"),
            builtinKeywords = true,
        )
        assertEquals(
            BlockReason.BLACKLIST,
            rules.match("10691234", "代开发票", null, MessageCategory.MESSAGE),
        )
        assertEquals(
            BlockReason.PREFIX,
            rules.match("10699999", "代开发票", null, MessageCategory.MESSAGE),
        )
        assertNull(rules.allow("10699999").match("10699999", "代开发票", null, MessageCategory.MESSAGE))
    }

    @Test
    fun summaryReflectsPrefixAndBuiltinRules() {
        val rules = BlockRules(
            prefixes = setOf("1069", "+852"),
            builtinKeywords = true,
        )
        assertEquals("号段 2 · 内置词库", rules.summary())
    }

    @Test
    fun autoDeleteByDaysOtpAndNotifications() {
        val now = 10 * AutoDeletePolicy.DAY_MS
        val byDays = AutoDeletePolicy(byDays = 30)
        assertTrue(byDays.active)
        assertTrue(byDays.shouldDelete("你好", now - 30 * AutoDeletePolicy.DAY_MS, MessageCategory.MESSAGE, now))
        assertFalse(byDays.shouldDelete("你好", now - 29 * AutoDeletePolicy.DAY_MS, MessageCategory.MESSAGE, now))

        val otp = AutoDeletePolicy(deleteOtp = true)
        assertTrue(otp.shouldDelete("您的验证码是 123456", now, MessageCategory.MESSAGE, now))
        assertFalse(otp.shouldDelete("晚上一起吃饭", now, MessageCategory.MESSAGE, now))

        val notifications = AutoDeletePolicy(deleteNotifications = true)
        assertTrue(notifications.shouldDelete("本月账单", now, MessageCategory.NOTIFICATION, now))
        assertFalse(notifications.shouldDelete("晚上见", now, MessageCategory.MESSAGE, now))

        val otp24h = AutoDeletePolicy(deleteOtpAfter24h = true)
        assertTrue(otp24h.active)
        assertFalse(otp24h.shouldDelete("您的验证码是 123456", now - AutoDeletePolicy.DAY_MS + 1, MessageCategory.MESSAGE, now))
        assertTrue(otp24h.shouldDelete("您的验证码是 123456", now - AutoDeletePolicy.DAY_MS, MessageCategory.MESSAGE, now))
        assertFalse(otp24h.shouldDelete("晚上一起吃饭", now - 3 * AutoDeletePolicy.DAY_MS, MessageCategory.MESSAGE, now))

        assertFalse(AutoDeletePolicy().active)
        assertEquals("未开启", AutoDeletePolicy().summary())
        assertEquals("7 天后删除 · 验证码 · 通知类", AutoDeletePolicy(byDays = 7, deleteOtp = true, deleteNotifications = true).summary())
        assertEquals("验证码 · 验证码 24 小时", AutoDeletePolicy(deleteOtp = true, deleteOtpAfter24h = true).summary())
    }

    @Test
    fun blankInputsAreIgnoredAndEmptyAddressIsNeverService() {
        assertFalse(BlockRules().isServiceAddress("   "))
        val empty = BlockRules()
        assertEquals(empty, empty.withNumber("   "))
        assertEquals(empty, empty.withoutNumber("13800138000"))
        assertEquals(empty, empty.allow("   "))
        assertEquals(empty, empty.withKeyword("   "))
        val blankKeyword = BlockRules(keywords = setOf("  ", "发票"))
        assertEquals(
            BlockReason.KEYWORD,
            blankKeyword.match("13800138000", "需要发票", null, MessageCategory.MESSAGE),
        )
        assertNull(blankKeyword.match("13800138000", "今晚见", null, MessageCategory.MESSAGE))
    }
}
