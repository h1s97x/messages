package com.zenkit.messages.domain

import com.zenkit.messages.domain.classify.CategoryOverrides
import com.zenkit.messages.domain.classify.MessageCategory
import com.zenkit.messages.domain.classify.MessageClassifier
import com.zenkit.messages.domain.classify.SenderDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MessageClassifierTest {

    @Test
    fun contactMessagesAreAlwaysMessageCategory() {
        assertEquals(MessageCategory.MESSAGE, MessageClassifier.classify("13800138000", "明天见", "张三"))
        // 即使正文含通知关键词，已存联系人仍按普通消息
        assertEquals(MessageCategory.MESSAGE, MessageClassifier.classify("13800138000", "您的验证码是 1234", "张三"))
    }

    @Test
    fun serviceAddressesAreNotification() {
        assertEquals(MessageCategory.NOTIFICATION, MessageClassifier.classify("10086", "你好", null))
        assertEquals(MessageCategory.NOTIFICATION, MessageClassifier.classify("10690001", "活动开始", null))
        assertEquals(MessageCategory.NOTIFICATION, MessageClassifier.classify("95588", "余额变动", null))
        assertEquals(MessageCategory.NOTIFICATION, MessageClassifier.classify("12306", "购票成功", null))
    }

    @Test
    fun keywordsTurnNormalNumbersIntoNotification() {
        assertEquals(MessageCategory.NOTIFICATION, MessageClassifier.classify("13800138000", "您的验证码是 1234", null))
        assertEquals(MessageCategory.NOTIFICATION, MessageClassifier.classify("13800138000", "本月账单已出，回复T退订", null))
        assertEquals(MessageCategory.MESSAGE, MessageClassifier.classify("13800138000", "晚上一起吃饭吗", null))
        assertEquals(MessageCategory.MESSAGE, MessageClassifier.classify("13800138000", "   ", null))
    }

    @Test
    fun serviceAddressDetection() {
        assertTrue(MessageClassifier.isServiceAddress("10086"))
        assertTrue(MessageClassifier.isServiceAddress("95588"))
        assertTrue(MessageClassifier.isServiceAddress("10690001"))
        assertTrue(MessageClassifier.isServiceAddress("12306"))
        assertEquals(false, MessageClassifier.isServiceAddress("13800138000"))
        assertEquals(false, MessageClassifier.isServiceAddress("13800138000", "张三"))
        assertEquals(false, MessageClassifier.isServiceAddress("  "))
    }

    @Test
    fun senderDirectoryNamesAndFallback() {
        assertEquals("中国移动", SenderDirectory.name("10086"))
        assertEquals("中国联通", SenderDirectory.name("10010"))
        assertEquals("顺丰速运", SenderDirectory.name("95338"))
        assertNull(SenderDirectory.name("13800138000"))
        assertEquals("中国移动", SenderDirectory.displayName("10086"))
        assertEquals(SenderDirectory.displayName("13800138000"), "138 0013 8000")
        assertEquals(
            SenderDirectory.colorSeed("13800138000"),
            SenderDirectory.colorSeed("+86 138 0013 8000"),
        )
    }

    @Test
    fun overridesRespectConversationThenMessagePriority() {
        val base = CategoryOverrides()
        assertEquals(MessageCategory.MESSAGE, base.categoryFor("13800138000", "你好"))

        // 单条覆盖仅在未命中会话覆盖时生效
        val messageOverride = base.withMessage(42L, MessageCategory.NOTIFICATION)
        assertEquals(
            MessageCategory.NOTIFICATION,
            messageOverride.categoryFor("13800138000", "你好", messageId = 42L),
        )
        assertEquals(MessageCategory.MESSAGE, messageOverride.categoryFor("13800138000", "你好", messageId = 43L))

        // 会话覆盖优先于单条覆盖与默认分类
        val conversationOverride = messageOverride.withConversation("+86 138 0013 8000", MessageCategory.NOTIFICATION)
        assertEquals(
            MessageCategory.NOTIFICATION,
            conversationOverride.categoryFor("13800138000", "你好", messageId = 43L),
        )

        // 将服务号标为消息
        val serviceAsMessage = base.withConversation("10086", MessageCategory.MESSAGE)
        assertEquals(MessageCategory.MESSAGE, serviceAsMessage.categoryFor("10086", "余额提醒"))
    }

    @Test
    fun overridesEncodeDecodeRoundTrip() {
        val overrides = CategoryOverrides()
            .withConversation("+86 138 0013 8000", MessageCategory.NOTIFICATION)
            .withConversation("10086", MessageCategory.MESSAGE)
            .withMessage(99L, MessageCategory.NOTIFICATION)
        val decoded = CategoryOverrides.decode(overrides.encode())
        assertEquals(overrides, decoded)
        assertEquals(CategoryOverrides(), CategoryOverrides.decode(null))
        assertEquals(CategoryOverrides(), CategoryOverrides.decode(emptySet()))
        // 非法条目被忽略
        assertTrue(CategoryOverrides.decode(setOf("bad", "c:X:1", "m:N:abc")).conversations.isEmpty())
    }
}
