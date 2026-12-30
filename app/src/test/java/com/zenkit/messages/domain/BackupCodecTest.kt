package com.zenkit.messages.domain.backup

import com.zenkit.messages.domain.classify.CategoryOverrides
import com.zenkit.messages.domain.classify.MessageCategory
import com.zenkit.messages.domain.favorite.FavoriteMessage
import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.model.SmsMessage
import com.zenkit.messages.domain.rules.AutoDeletePolicy
import com.zenkit.messages.domain.rules.BlockRules
import com.zenkit.messages.domain.schedule.ScheduledMessage
import com.zenkit.messages.domain.settings.MessagesSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BackupCodecTest {

    private fun message(
        id: Long,
        address: String = "13800138000",
        body: String = "正文",
        date: Long = 1_900_000_000_000L,
        direction: SmsDirection = SmsDirection.INBOX,
        read: Boolean = true,
    ) = SmsMessage(id, id * 10, address, body, date, direction, read)

    @Test
    fun roundTripsAllFieldsWithEscaping() {
        val settings = MessagesSettings(
            splitTabs = false,
            swipeDelete = false,
            notificationsEnabled = false,
            blockRules = BlockRules(
                numbers = linkedSetOf("13800138000", "10690001"),
                prefixes = linkedSetOf("1069", "+852"),
                keywords = linkedSetOf("发票", "quote\"slash\\"),
                builtinKeywords = true,
                blockUnknown = true,
                blockService = true,
                allowed = linkedSetOf("10086"),
            ),
            autoDelete = AutoDeletePolicy(byDays = 30, deleteOtp = true, deleteNotifications = true, deleteOtpAfter24h = true),
        )
        val overrides = CategoryOverrides(
            conversations = linkedMapOf("13800138000" to MessageCategory.MESSAGE, "10690001" to MessageCategory.NOTIFICATION),
            messages = linkedMapOf(42L to MessageCategory.NOTIFICATION),
        )
        val data = BackupData(
            version = BackupCodec.FORMAT_VERSION,
            exportedAt = 1_900_000_000_123L,
            settings = settings,
            overrides = overrides,
            pinnedKeys = listOf("13800138000", "10086"),
            archivedKeys = listOf("13900139000"),
            scheduledMessages = listOf(
                ScheduledMessage("id-1", "13800138000", "稍后发送", 1_900_000_100_000L, 2),
                ScheduledMessage("id-2", "10086", "无卡槽", 1_900_000_200_000L, null),
            ),
            messages = listOf(
                message(
                    id = 1,
                    body = "第一行\n第二行\t制表符\\反斜杠\"引号\"\u0001控制符 🎉",
                    address = "+86 138 0013 8000",
                    direction = SmsDirection.SENT,
                    read = false,
                ),
                message(id = 2, body = "", date = 1_800_000_000_000L, direction = SmsDirection.FAILED),
            ),
            favorites = listOf(
                FavoriteMessage(
                    address = "+86 138 0013 8000",
                    body = "收藏正文\n带换行",
                    date = 1_900_000_000_500L,
                    direction = SmsDirection.INBOX,
                    threadId = 10L,
                ),
                FavoriteMessage("10086", "无会话收藏", 1_800_000_000_000L, SmsDirection.SENT, null),
            ),
        )
        val json = BackupCodec.encode(data)
        val decoded = BackupCodec.decode(json)
        assertEquals(data, decoded)
        assertTrue(json.startsWith("{\"format\":\"zenkit-messages-backup\""))
    }

    @Test
    fun decodeRejectsInvalidDocuments() {
        assertFailsWith<IllegalArgumentException> { BackupCodec.decode("  ") }
        assertFailsWith<IllegalArgumentException> { BackupCodec.decode("not json") }
        assertFailsWith<IllegalArgumentException> { BackupCodec.decode("[]") }
        assertFailsWith<IllegalArgumentException> { BackupCodec.decode("{\"format\":\"other\",\"version\":1}") }
        assertFailsWith<IllegalArgumentException> { BackupCodec.decode("{\"format\":\"zenkit-messages-backup\"}") }
        assertFailsWith<IllegalArgumentException> { BackupCodec.decode("{\"format\":\"zenkit-messages-backup\",\"version\":0}") }
        assertFailsWith<IllegalArgumentException> { BackupCodec.decode("{\"format\":\"zenkit-messages-backup\",\"version\":99}") }
        assertFailsWith<IllegalArgumentException> {
            BackupCodec.decode("{\"format\":\"zenkit-messages-backup\",\"version\":1} trailing")
        }
    }

    @Test
    fun decodeUsesDefaultsForMissingSectionsAndSkipsMalformedEntries() {
        val minimal = BackupCodec.decode("{\"format\":\"zenkit-messages-backup\",\"version\":1}")
        assertEquals(BackupData(version = 1), minimal)

        val raw = """
            {
              "format": "zenkit-messages-backup",
              "version": 1,
              "overrides": {
                "conversations": {"13800138000": "M", "bad": "X", "": "N"},
                "messages": {"7": "N", "x": "M"}
              },
              "pinnedKeys": ["  ", "13800138000", "13800138000"],
              "favorites": [
                {"address": "10086", "body": "保留", "date": 300, "direction": "sent", "threadId": 8},
                {"address": "", "body": "无号码", "date": 100},
                {"address": "10086", "body": "无时间"},
                {"address": "10086", "body": "坏时间", "date": "soon"},
                {"address": "10086", "body": "保留", "date": 300, "direction": "sent", "threadId": 9}
              ],
              "scheduledMessages": [
                {"id": "ok", "address": "10086", "body": "hi", "scheduledAt": 100, "subscriptionId": 1},
                {"id": "", "address": "10086", "body": "hi", "scheduledAt": 100},
                {"id": "badtime", "address": "10086", "body": "hi", "scheduledAt": "soon"},
                {"id": "nobody", "address": "10086", "scheduledAt": 100},
                {"id": "ok", "address": "10086", "body": "dup id", "scheduledAt": 200}
              ],
              "messages": [
                {"id": 1, "address": "10086", "body": "a", "date": 100, "direction": "sent", "read": false},
                {"id": 2, "address": "", "body": "no address", "date": 100},
                {"id": 3, "address": "10086", "body": "no date"},
                {"id": 4, "address": "10086", "body": "zero date", "date": 0},
                {"id": 5, "address": "10086", "date": 100}
              ]
            }
        """.trimIndent()
        val decoded = BackupCodec.decode(raw)
        assertEquals(mapOf("13800138000" to MessageCategory.MESSAGE), decoded.overrides.conversations)
        assertEquals(mapOf(7L to MessageCategory.NOTIFICATION), decoded.overrides.messages)
        assertEquals(listOf("13800138000"), decoded.pinnedKeys)
        assertEquals(1, decoded.scheduledMessages.size)
        assertEquals("ok", decoded.scheduledMessages.first().id)
        assertEquals(1, decoded.messages.size)
        assertEquals("a", decoded.messages.first().body)
        assertEquals(SmsDirection.SENT, decoded.messages.first().direction)
        assertEquals(false, decoded.messages.first().read)
        assertEquals(1, decoded.favorites.size)
        assertEquals("保留", decoded.favorites.first().body)
        assertEquals(SmsDirection.SENT, decoded.favorites.first().direction)
        assertEquals(8L, decoded.favorites.first().threadId)
    }

    @Test
    fun decodeParsesUnicodeEscapes() {
        val raw = "{\"format\":\"zenkit-messages-backup\",\"version\":1,\"pinnedKeys\":[\"\\u4e2d\\u6587\"]}"
        assertEquals(listOf("中文"), BackupCodec.decode(raw).pinnedKeys)
    }

    @Test
    fun encodeCapsMessageCount() {
        val messages = (1..(BackupCodec.MAX_MESSAGES + 10)).map { index ->
            message(id = index.toLong(), date = 1_900_000_000_000L + index)
        }
        val json = BackupCodec.encode(BackupData(messages = messages))
        val decoded = BackupCodec.decode(json)
        assertEquals(BackupCodec.MAX_MESSAGES, decoded.messages.size)
        assertEquals(1L, decoded.messages.first().id)
        assertEquals(BackupCodec.MAX_MESSAGES.toLong(), decoded.messages.last().id)
    }

    @Test
    fun missingMessagesDedupesByCanonicalAddressDateDirectionAndBody() {
        val existing = listOf(
            message(id = 1, address = "+86 138-0013-8000", body = "同一会话", date = 1000L),
            message(id = 2, address = "10086", body = "通知", date = 2000L, direction = SmsDirection.INBOX),
        )
        val candidates = listOf(
            message(id = 10, address = "13800138000", body = "同一会话", date = 1000L),
            message(id = 11, address = "10086", body = "通知", date = 2000L, direction = SmsDirection.SENT),
            message(id = 12, address = "10086", body = "新短信", date = 3000L),
            message(id = 13, address = "10086", body = "新短信", date = 3000L),
            message(id = 14, address = "10086", body = "更早", date = 500L),
            message(id = 15, address = "  ", body = "无号码", date = 400L),
        )
        val missing = BackupImportRules.missingMessages(candidates, existing)
        assertEquals(listOf(14L, 11L, 12L), missing.map { it.id })
        assertTrue(BackupImportRules.missingMessages(emptyList(), existing).isEmpty())
        assertTrue(BackupImportRules.missingMessages(candidates, emptyList()).isNotEmpty())
    }

    @Test
    fun summaryDescribesEveryOutcome() {
        val head = "已导入备份：设置、规则与收藏已更新"
        assertEquals(head, BackupImportRules.summary(0, 0, 0, 0, 0))
        assertEquals(
            "$head，恢复短信 3 条，跳过重复 2 条，写入失败 1 条，" +
                "未写入短信 4 条（需设为默认短信应用），忽略过期定时短信 1 条",
            BackupImportRules.summary(3, 2, 1, 4, 1),
        )
        assertEquals(
            "$head，恢复短信 1 条",
            BackupImportRules.summary(1, 0, 0, 0, 0),
        )
    }
}
