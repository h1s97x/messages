package com.zenkit.messages.data

import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.model.MessageSearchHit
import com.zenkit.messages.domain.model.SmsMessage

/** 短信读写失败（无权限、非默认应用、号码或内容无效），[message] 为可直接展示的中文提示。 */
class MessageWriteException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class SmsSendOutcome(
    val parts: Int,
    /** 是否成功写入系统短信库（非默认短信应用通常写不进去）。 */
    val persisted: Boolean,
    /** 写入后查到的会话 thread_id；未写入时为 null。 */
    val threadId: Long?,
)

interface MessagesRepository {
    /** 读取全部会话摘要；需要 READ_SMS。 */
    fun loadConversations(): List<ConversationSummary>

    /** 读取某个会话或某个号码的短信，按时间升序；需要 READ_SMS。 */
    fun loadMessages(threadId: Long?, address: String): List<SmsMessage>

    /** 全文搜索短信内容，按时间倒序，最多返回 [limit] 条；需要 READ_SMS。 */
    fun searchMessages(query: String, limit: Int = 50): List<MessageSearchHit>

    /** 发送短信；需要 SEND_SMS。 */
    fun sendSms(address: String, body: String): SmsSendOutcome

    /** 删除整个会话；非默认短信应用会被系统拒绝并抛出 [MessageWriteException]。 */
    fun deleteConversation(threadId: Long?, address: String)

    /** 删除单条短信；非默认短信应用会被系统拒绝并抛出 [MessageWriteException]。 */
    fun deleteMessage(messageId: Long)

    /** 标记会话已读；无权限或非默认应用时静默忽略（界面层已乐观更新）。 */
    fun markConversationRead(threadId: Long?, address: String)

    /** 按号码查找最近的 thread_id。 */
    fun findThreadId(address: String): Long?

    /** 按号码解析联系人名称；无 READ_CONTACTS 权限或查不到时返回 null。 */
    fun resolveContactName(address: String): String?
}
