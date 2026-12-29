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
                keywords = setOf("发票", "带\u001f分隔", "带\n换行", "带\\反斜杠"),
                blockUnknown = true,
                blockService = true,
                allowed = setOf("13900139000"),
            ),
            autoDelete = AutoDeletePolicy(byDays = 30, deleteOtp = true, deleteNotifications = true),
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
    fun decodeTrimsEntriesAndKeepsUnknownEscapesLiteral() {
        val raw = "blockNumbers= 13800138000 \u001f\u001f 10086 \nblockKeywords=a\\qb\\"
        val settings = MessagesSettingsCodec.decode(raw)
        assertEquals(setOf("13800138000", "10086"), settings.blockRules.numbers)
        assertEquals(setOf("a\\qb\\"), settings.blockRules.keywords)
    }
}
