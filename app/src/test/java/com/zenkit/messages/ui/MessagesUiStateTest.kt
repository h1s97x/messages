package com.zenkit.messages.ui

import com.zenkit.messages.domain.classify.NotificationGroup
import com.zenkit.messages.domain.classify.NotificationKind
import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.model.MessageSearchHit
import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.model.SmsMessage
import com.zenkit.messages.domain.rules.BlockReason
import com.zenkit.messages.domain.trash.DeletedSms
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MessagesUiStateTest {

    private fun conversation(address: String, unread: Int = 0, messageCount: Int = 1) = ConversationSummary(
        threadId = 1L,
        address = address,
        snippet = "内容",
        date = 1000L,
        unreadCount = unread,
        messageCount = messageCount,
    )

    private fun message(id: Long = 1L) = SmsMessage(
        id = id,
        threadId = 1L,
        address = "10086",
        body = "内容",
        date = 1000L,
        direction = SmsDirection.INBOX,
        read = false,
    )

    @Test
    fun defaultStateStartsOnCheckingWithEmptyCounters() {
        val state = MessagesUiState()
        assertEquals(PermissionUiState.CHECKING, state.permission)
        assertEquals(MessagesScreen.LIST, state.screen)
        assertEquals(ListTab.MESSAGES, state.listTab)
        assertEquals(0, state.totalCount)
        assertEquals(0, state.unreadCount)
        assertEquals(0, state.messageUnreadCount)
        assertEquals(0, state.notificationUnreadCount)
        assertFalse(state.queryActive)
        assertFalse(state.isDefaultSms)
    }

    @Test
    fun countersFollowConversationsMessageTabsAndNotificationGroups() {
        val conversations = listOf(
            conversation("10086", unread = 2),
            conversation("10010", unread = 0),
            conversation("13800138000", unread = 1),
        )
        val group = NotificationGroup(
            address = "10086",
            senderName = "中国移动",
            latest = conversations[0],
            messageCount = 3,
            unreadCount = 4,
        )
        val state = MessagesUiState(
            conversations = conversations,
            messageConversations = listOf(conversations[1], conversations[2]),
            notificationGroups = listOf(group),
            query = "发票",
        )
        assertEquals(3, state.totalCount)
        assertEquals(2, state.unreadCount)
        assertEquals(1, state.messageUnreadCount)
        assertEquals(4, state.notificationUnreadCount)
        assertTrue(state.queryActive)
        assertFalse(MessagesUiState(query = "   ").queryActive)
    }

    @Test
    fun notificationFilterNarrowsVisibleGroupsButKeepsUnreadTotal() {
        val otp = NotificationGroup(
            address = "10086",
            senderName = "中国移动",
            latest = conversation("10086", unread = 1),
            messageCount = 1,
            unreadCount = 2,
            kind = NotificationKind.OTP,
        )
        val promotion = NotificationGroup(
            address = "10010",
            senderName = "中国联通",
            latest = conversation("10010", unread = 1),
            messageCount = 1,
            unreadCount = 3,
            kind = NotificationKind.PROMOTION,
        )
        val all = MessagesUiState(notificationGroups = listOf(otp, promotion))
        assertEquals(listOf(otp, promotion), all.visibleNotificationGroups)
        assertEquals(5, all.notificationUnreadCount)

        val filtered = all.copy(notificationFilter = NotificationKind.OTP)
        assertEquals(listOf(otp), filtered.visibleNotificationGroups)
        assertEquals(5, filtered.notificationUnreadCount)

        assertTrue(filtered.copy(notificationFilter = NotificationKind.TRANSACTION).visibleNotificationGroups.isEmpty())
    }

    @Test
    fun chatHasInputRequiresDraftOrNewConversationAddress() {
        assertFalse(ChatUiState().hasInput)
        assertTrue(ChatUiState(draft = " 你好 ").hasInput)
        assertTrue(ChatUiState(isNew = true, address = "10086").hasInput)
        assertFalse(ChatUiState(isNew = false, address = "10086").hasInput)
        assertFalse(ChatUiState(isNew = true, address = "   ").hasInput)
        assertTrue(ChatUiState(isNew = true, address = "10086", draft = "   ").hasInput)
    }

    @Test
    fun screenStateTypesCarrySelectionPayloads() {
        val summary = conversation("13800138000")
        val target: LongPressTarget = LongPressTarget.Conversation(summary)
        val itemTarget: LongPressTarget = LongPressTarget.MessageItem(message(7L))
        assertEquals(summary, (target as LongPressTarget.Conversation).conversation)
        assertEquals(7L, (itemTarget as LongPressTarget.MessageItem).message.id)

        val blocked = BlockedEntry(summary, BlockReason.BLACKLIST)
        assertEquals(BlockReason.BLACKLIST, blocked.reason)

        val confirm = ConfirmDialogState(
            action = ConfirmAction.DELETE_MESSAGE,
            title = "删除短信",
            description = "删除后不可恢复",
            confirmLabel = "删除",
            destructive = true,
            message = message(7L),
        )
        assertTrue(confirm.destructive)
        assertEquals(ConfirmAction.DELETE_MESSAGE, confirm.action)
        assertEquals(
            listOf(
                ConfirmAction.DELETE_CONVERSATION,
                ConfirmAction.DELETE_CONVERSATIONS,
                ConfirmAction.DELETE_MESSAGE,
                ConfirmAction.DISCARD_CHAT,
                ConfirmAction.CLEAR_TRASH,
            ),
            ConfirmAction.entries,
        )
        assertEquals(
            listOf(
                PermissionUiState.CHECKING,
                PermissionUiState.ONBOARDING,
                PermissionUiState.DENIED,
                PermissionUiState.GRANTED,
            ),
            PermissionUiState.entries,
        )
        assertEquals(
            listOf(MessagesScreen.LIST, MessagesScreen.CHAT, MessagesScreen.SETTINGS, MessagesScreen.TRASH, MessagesScreen.BLOCKED),
            MessagesScreen.entries,
        )
        assertEquals(listOf(ListTab.MESSAGES, ListTab.NOTIFICATIONS), ListTab.entries)
        assertEquals(listOf(ContactPickerTab.CALLS, ContactPickerTab.GROUPS, ContactPickerTab.CONTACTS), ContactPickerTab.entries)
    }

    @Test
    fun eventsAndStateCopiesRemainValueEqual() {
        val events: List<MessagesEvent> = listOf(
            MessagesEvent.Message("已保存"),
            MessagesEvent.RequestPermission,
            MessagesEvent.RequestPermissions(listOf("android.permission.READ_SMS")),
            MessagesEvent.RequestDefaultSms,
            MessagesEvent.SaveToContacts("13800138000"),
        )
        assertEquals(MessagesEvent.Message("已保存"), events[0])
        assertEquals(MessagesEvent.SaveToContacts("13800138000"), events[4])
        assertEquals(5, events.distinct().size)

        val state = MessagesUiState(
            searchHits = listOf(MessageSearchHit(message(1L), "张三")),
            searchHasMore = true,
            trash = listOf(
                DeletedSms(
                    id = 9L,
                    address = "10086",
                    body = "内容",
                    date = 1000L,
                    direction = SmsDirection.INBOX,
                    deletedAt = 2000L,
                ),
            ),
        )
        val updated = state.copy(loading = true, error = "失败")
        assertTrue(updated.loading)
        assertEquals("失败", updated.error)
        assertEquals(state.conversations, updated.conversations)
        assertEquals(state.searchHits, updated.searchHits)
    }
}
