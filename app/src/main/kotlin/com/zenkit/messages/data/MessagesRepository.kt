package com.zenkit.messages.data

import com.zenkit.messages.domain.model.CallLogItem
import com.zenkit.messages.domain.model.ContactGroupItem
import com.zenkit.messages.domain.model.ContactItem
import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.model.MessageSearchHit
import com.zenkit.messages.domain.model.SimOption
import com.zenkit.messages.domain.model.SmsDirection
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

    /**
     * 全文搜索短信：匹配正文、号码片段以及联系人姓名对应的号码，按时间倒序。
     * 最多返回 [limit] 条，跳过前 [offset] 条用于分页；需要 READ_SMS。
     */
    fun searchMessages(query: String, limit: Int = 50, offset: Int = 0): List<MessageSearchHit>

    /**
     * 导出最近 [limit] 条非草稿短信用于本地备份，按时间倒序；需要 READ_SMS。
     * 只读取前 [limit] 条，避免一次性加载全部历史短信导致内存占用过高。
     */
    fun exportMessages(limit: Int): List<SmsMessage>

    /**
     * 发送短信；需要 SEND_SMS。
     * [clientToken] 非空时为每条分条附带发送结果回执（广播携带 token）。
     * [subscriptionId] 非空时使用指定 SIM 卡发送，否则使用系统默认。
     */
    fun sendSms(
        address: String,
        body: String,
        clientToken: String? = null,
        subscriptionId: Int? = null,
    ): SmsSendOutcome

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

    /** 清空联系人名称缓存，通讯录变更后调用。 */
    fun invalidateContactCache()

    /** 读取通讯录联系人姓名与号码（按姓名排序，最多 1000 条）；无权限时返回空列表。 */
    fun loadContacts(): List<ContactItem>

    /** 枚举当前可用的 SIM 卡；单卡、无权限或获取失败时返回空列表。 */
    fun loadSimOptions(): List<SimOption>

    /** 读取最近通话记录（按时间倒序，最多 [limit] 条）；无 READ_CALL_LOG 权限时返回空列表。 */
    fun loadCallLog(limit: Int = 200): List<CallLogItem>

    /** 读取联系人群组及成员号码；无 READ_CONTACTS 权限时返回空列表。 */
    fun loadContactGroups(): List<ContactGroupItem>

    /** 从最近删除恢复一条短信：写回系统短信库并返回新 id；非默认应用会抛出 [MessageWriteException]。 */
    fun restoreMessage(
        address: String,
        body: String,
        date: Long,
        direction: SmsDirection,
        read: Boolean,
    ): Long
}
