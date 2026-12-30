package com.zenkit.messages.domain

import com.zenkit.messages.domain.rules.AutoDeletePolicy
import com.zenkit.messages.domain.rules.BlockRules
import com.zenkit.messages.domain.settings.MessagesSettings
import com.zenkit.messages.domain.settings.MessagesSettingsCodec
import kotlin.test.Test
import kotlin.test.assertEquals

class MessagesSettingsCodecTest {

    @Test
    fun defaultsWhenMissingOrBlank() {
        assertEquals(MessagesSettings(), MessagesSettingsCodec.decode(null))
        assertEquals(MessagesSettings(), MessagesSettingsCodec.decode(""))
        assertEquals(MessagesSettings(), MessagesSettingsCodec.decode("   "))
    }

    @Test
    fun roundTripPreservesAllFields() {
        val settings = MessagesSettings(
            splitTabs = false,
            swipeDelete = false,
            notificationsEnabled = false,
            blockRules = BlockRules(
                numbers = setOf("13800138000", "10086"),
                prefixes = setOf("1069", "+852"),
                keywords = setOf("发票", "带\u001f分隔", "带\n换行", "带\\反斜杠"),
                builtinKeywords = true,
                blockUnknown = true,
                blockService = true,
                allowed = setOf("13900139000"),
            ),
            autoDelete = AutoDeletePolicy(byDays = 30, deleteOtp = true, deleteNotifications = true, deleteOtpAfter24h = true),
        )
        val decoded = MessagesSettingsCodec.decode(MessagesSettingsCodec.encode(settings))
        assertEquals(settings, decoded)
    }

    @Test
    fun invalidValuesFallBackToDefaults() {
        val raw = listOf(
            "splitTabs=x",
            "swipeDelete=",
            "notifications=maybe",
            "autoDays=-3",
            "autoOtp=2",
            "malformed-line",
            "=novalue",
        ).joinToString("\n")
        val settings = MessagesSettingsCodec.decode(raw)
        assertEquals(MessagesSettings(), settings)
        assertEquals(null, settings.autoDelete.byDays)
    }

    @Test
    fun roundTripEscapesCarriageReturnAndTrailingBackslash() {
        val settings = MessagesSettings(
            blockRules = BlockRules(keywords = setOf("带\r回车", "结尾\\")),
        )
        assertEquals(settings, MessagesSettingsCodec.decode(MessagesSettingsCodec.encode(settings)))
    }

    @Test
    fun legacyKeysWithoutPrefixOrBuiltinFallBackToDefaults() {
        val legacy = listOf(
            "splitTabs=1",
            "swipeDelete=0",
            "notifications=1",
            "blockUnknown=1",
            "blockService=0",
            "blockNumbers=10086",
            "blockKeywords=发票",
            "allowed=13900139000",
            "autoDays=7",
            "autoOtp=0",
            "autoNotifications=1",
        ).joinToString("\n")
        val settings = MessagesSettingsCodec.decode(legacy)
        assertEquals(setOf("10086"), settings.blockRules.numbers)
        assertEquals(setOf("发票"), settings.blockRules.keywords)
        assertEquals(setOf("13900139000"), settings.blockRules.allowed)
        assertEquals(emptySet(), settings.blockRules.prefixes)
        assertEquals(false, settings.blockRules.builtinKeywords)
        assertEquals(true, settings.blockRules.blockUnknown)
        assertEquals(7, settings.autoDelete.byDays)
        assertEquals(false, settings.autoDelete.deleteOtpAfter24h)
    }

    @Test
    fun decodeTrimsEntriesAndKeepsUnknownEscapesLiteral() {
        val raw = "blockNumbers= 13800138000 \u001f\u001f 10086 \nblockKeywords=a\\qb\\"
        val settings = MessagesSettingsCodec.decode(raw)
        assertEquals(setOf("13800138000", "10086"), settings.blockRules.numbers)
        assertEquals(setOf("a\\qb\\"), settings.blockRules.keywords)
    }
}
