package com.zenkit.messages.data

import android.Manifest
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.model.CallLogItem
import com.zenkit.messages.domain.model.ContactGroupItem
import com.zenkit.messages.domain.model.ContactItem
import com.zenkit.messages.domain.model.ConversationSummary
import com.zenkit.messages.domain.model.MessageSearchHit
import com.zenkit.messages.domain.model.SimOption
import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.model.SmsMessage
import com.zenkit.messages.domain.search.SearchQuery
import com.zenkit.messages.domain.sms.SmsRules
import com.zenkit.messages.domain.sms.SmsSegments
import com.zenkit.messages.receiver.SmsSendIntents
import com.zenkit.messages.receiver.SmsSentReceiver

/**
 * 基于系统短信库（`content://sms`）的短信读写实现。
 * 读：按 thread_id / 号码查询并归并会话；联系人名称通过 PhoneLookup 解析。
 * 写：SmsManager 发送；非默认短信应用向系统短信库插入、更新、删除会被系统拒绝，失败时给出明确提示。
 */
class SystemMessagesRepository(context: Context) : MessagesRepository {

    private val appContext = context.applicationContext
    private val resolver: ContentResolver = appContext.contentResolver
    private val contactCache = HashMap<String, String?>()

    override fun loadConversations(): List<ConversationSummary> {
        val rows = queryRows(
            selection = "${Telephony.Sms.TYPE}!=?",
            selectionArgs = arrayOf(SmsAssembler.TYPE_DRAFT.toString()),
            sortOrder = "${Telephony.Sms.DATE} DESC, ${Telephony.Sms._ID} DESC",
        )
        val names = HashMap<String, String>()
        rows.asSequence()
            .map { PhoneNumber.canonicalKey(it.address) }
            .filter { it.isNotEmpty() }
            .distinct()
            .forEach { key ->
                resolveContactName(key)?.let { names[key] = it }
            }
        return SmsAssembler.buildConversations(rows, names)
    }

    override fun loadMessages(threadId: Long?, address: String): List<SmsMessage> {
        val rows = if (threadId != null && threadId > 0) {
            queryRows(
                selection = "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.TYPE}!=?",
                selectionArgs = arrayOf(threadId.toString(), SmsAssembler.TYPE_DRAFT.toString()),
                sortOrder = "${Telephony.Sms.DATE} ASC, ${Telephony.Sms._ID} ASC",
            )
        } else {
            val variants = PhoneNumber.lookupVariants(address)
            if (variants.isEmpty()) return emptyList()
            val placeholders = variants.joinToString(",") { "?" }
            queryRows(
                selection = "${Telephony.Sms.ADDRESS} IN ($placeholders) AND ${Telephony.Sms.TYPE}!=?",
                selectionArgs = (variants + SmsAssembler.TYPE_DRAFT.toString()).toTypedArray(),
                sortOrder = "${Telephony.Sms.DATE} ASC, ${Telephony.Sms._ID} ASC",
            )
        }
        return rows.map(SmsAssembler::assemble)
    }

    override fun exportMessages(limit: Int): List<SmsMessage> {
        if (limit <= 0) return emptyList()
        val rows = queryRows(
            selection = "${Telephony.Sms.TYPE}!=?",
            selectionArgs = arrayOf(SmsAssembler.TYPE_DRAFT.toString()),
            sortOrder = "${Telephony.Sms.DATE} DESC, ${Telephony.Sms._ID} DESC",
            limit = limit,
        )
        return rows.map(SmsAssembler::assemble)
    }

    override fun searchMessages(query: String, limit: Int, offset: Int): List<MessageSearchHit> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val max = limit.coerceIn(1, 200)
        val skip = offset.coerceIn(0, 400)
        val rows = ArrayList<RawSmsRow>()
        val filter = SearchQuery.messageFilter(
            query = trimmed,
            contactNumbers = findContactNumbers(trimmed),
            excludeType = SmsAssembler.TYPE_DRAFT,
        )
        var skipped = 0
        resolver.query(
            Telephony.Sms.CONTENT_URI,
            PROJECTION,
            filter.selection,
            filter.args,
            "${Telephony.Sms.DATE} DESC, ${Telephony.Sms._ID} DESC",
        )?.use { c ->
            while (c.moveToNext()) {
                if (skipped < skip) {
                    skipped++
                    continue
                }
                if (rows.size >= max) break
                rows += readRow(c)
            }
        }
        if (rows.isEmpty()) return emptyList()
        val names = HashMap<String, String>()
        return rows.map { row ->
            val message = SmsAssembler.assemble(row)
            val key = PhoneNumber.canonicalKey(message.address)
            val name = names.getOrPut(key) { resolveContactName(key).orEmpty() }.takeIf { it.isNotEmpty() }
            MessageSearchHit(message = message, contactName = name)
        }
    }

    /** 按联系人姓名查出号码及其查询写法变体（去重、最多 20 个号码）。 */
    private fun findContactNumbers(query: String): List<String> {
        if (!hasContactsPermission()) return emptyList()
        val numbers = LinkedHashSet<String>()
        runCatching {
            val pattern = SearchQuery.likePattern(query)
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.Contacts.DISPLAY_NAME} LIKE ? ESCAPE '\\'",
                arrayOf(pattern),
                "${ContactsContract.Contacts.DISPLAY_NAME} COLLATE NOCASE ASC",
            )?.use { c ->
                var count = 0
                while (c.moveToNext() && count < 20) {
                    val raw = c.getString(0)?.trim().orEmpty()
                    if (raw.isEmpty()) continue
                    count++
                    numbers += PhoneNumber.lookupVariants(raw).ifEmpty { listOf(raw) }
                }
            }
        }
        return numbers.toList()
    }

    override fun sendSms(
        address: String,
        body: String,
        clientToken: String?,
        subscriptionId: Int?,
    ): SmsSendOutcome {
        val recipient = address.trim()
        val message = body.trim()
        SmsRules.recipientError(recipient)?.let { throw MessageWriteException(it) }
        SmsRules.bodyError(message)?.let { throw MessageWriteException(it) }
        val info = SmsSegments.analyze(message)
        val manager = smsManager(subscriptionId)
        try {
            val parts = manager.divideMessage(message)
            val sentIntents = if (clientToken != null) {
                ArrayList(parts.indices.map { index -> sentPendingIntent(clientToken, index, parts.size) })
            } else {
                null
            }
            if (parts.size <= 1) {
                manager.sendTextMessage(recipient, null, message, sentIntents?.firstOrNull(), null)
            } else {
                manager.sendMultipartTextMessage(recipient, null, parts, sentIntents, null)
            }
        } catch (e: SecurityException) {
            throw MessageWriteException("没有发送短信的权限，请在系统设置中允许后重试", e)
        } catch (e: IllegalArgumentException) {
            throw MessageWriteException("收件人号码或短信内容无效", e)
        } catch (e: Exception) {
            throw MessageWriteException("发送短信失败，请稍后重试", e)
        }
        val persisted = persistSent(recipient, message)
        val threadId = if (persisted) findThreadId(recipient) else null
        return SmsSendOutcome(parts = info.parts.coerceAtLeast(1), persisted = persisted, threadId = threadId)
    }

    private fun sentPendingIntent(token: String, partIndex: Int, totalParts: Int): PendingIntent {
        val intent = Intent(appContext, SmsSentReceiver::class.java)
            .setAction(SmsSendIntents.ACTION)
            .putExtra(SmsSendIntents.EXTRA_TOKEN, token)
            .putExtra(SmsSendIntents.EXTRA_PART, partIndex)
            .putExtra(SmsSendIntents.EXTRA_PARTS, totalParts)
        val requestCode = (token.hashCode() * 31 + partIndex) and 0x7fffffff
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(appContext, requestCode, intent, flags)
            ?: throw MessageWriteException("无法创建发送结果回执")
    }

    override fun deleteConversation(threadId: Long?, address: String) {
        try {
            val deleted = if (threadId != null && threadId > 0) {
                resolver.delete(
                    Telephony.Sms.CONTENT_URI,
                    "${Telephony.Sms.THREAD_ID}=?",
                    arrayOf(threadId.toString()),
                )
            } else {
                val variants = PhoneNumber.lookupVariants(address)
                if (variants.isEmpty()) {
                    0
                } else {
                    val placeholders = variants.joinToString(",") { "?" }
                    resolver.delete(
                        Telephony.Sms.CONTENT_URI,
                        "${Telephony.Sms.ADDRESS} IN ($placeholders)",
                        variants.toTypedArray(),
                    )
                }
            }
            if (deleted <= 0) throw MessageWriteException("未找到要删除的短信")
        } catch (e: SecurityException) {
            throw MessageWriteException("删除失败：需要将本应用设为默认短信应用", e)
        } catch (e: MessageWriteException) {
            throw e
        } catch (e: Exception) {
            throw MessageWriteException("删除失败，请稍后重试", e)
        }
    }

    override fun deleteMessage(messageId: Long) {
        try {
            val deleted = resolver.delete(
                Telephony.Sms.CONTENT_URI,
                "${Telephony.Sms._ID}=?",
                arrayOf(messageId.toString()),
            )
            if (deleted <= 0) throw MessageWriteException("短信不存在或已被删除")
        } catch (e: SecurityException) {
            throw MessageWriteException("删除失败：需要将本应用设为默认短信应用", e)
        } catch (e: MessageWriteException) {
            throw e
        } catch (e: Exception) {
            throw MessageWriteException("删除失败，请稍后重试", e)
        }
    }

    override fun markConversationRead(threadId: Long?, address: String) {
        val values = ContentValues().apply {
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
        }
        try {
            if (threadId != null && threadId > 0) {
                resolver.update(
                    Telephony.Sms.CONTENT_URI,
                    values,
                    "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.READ}=0",
                    arrayOf(threadId.toString()),
                )
            } else {
                val variants = PhoneNumber.lookupVariants(address)
                if (variants.isNotEmpty()) {
                    val placeholders = variants.joinToString(",") { "?" }
                    resolver.update(
                        Telephony.Sms.CONTENT_URI,
                        values,
                        "${Telephony.Sms.ADDRESS} IN ($placeholders) AND ${Telephony.Sms.READ}=0",
                        variants.toTypedArray(),
                    )
                }
            }
        } catch (_: SecurityException) {
            // 非默认短信应用无法改写系统已读状态，界面层已乐观清除未读。
        } catch (_: Exception) {
        }
    }

    override fun findThreadId(address: String): Long? {
        val variants = PhoneNumber.lookupVariants(address)
        if (variants.isEmpty()) return null
        val placeholders = variants.joinToString(",") { "?" }
        resolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms.THREAD_ID),
            "${Telephony.Sms.ADDRESS} IN ($placeholders)",
            variants.toTypedArray(),
            "${Telephony.Sms.DATE} DESC, ${Telephony.Sms._ID} DESC",
        )?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) {
                val id = c.getLong(0)
                if (id > 0) return id
            }
        }
        return null
    }

    override fun resolveContactName(address: String): String? {
        val trimmed = address.trim()
        if (trimmed.isEmpty()) return null
        if (!hasContactsPermission()) return null
        val key = PhoneNumber.canonicalKey(trimmed).ifEmpty { trimmed }
        synchronized(contactCache) {
            if (contactCache.containsKey(key)) return contactCache[key]
        }
        val name = runCatching {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(trimmed),
            )
            resolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.trim()?.takeIf { it.isNotEmpty() }
                } else {
                    null
                }
            }
        }.getOrNull()
        synchronized(contactCache) { contactCache[key] = name }
        return name
    }

    override fun invalidateContactCache() {
        synchronized(contactCache) { contactCache.clear() }
    }

    override fun loadContacts(): List<ContactItem> {
        if (!hasContactsPermission()) return emptyList()
        val withSortKey = runCatching { queryContacts(includeSortKey = true) }.getOrNull()
        if (withSortKey != null) return withSortKey
        return runCatching { queryContacts(includeSortKey = false) }.getOrDefault(emptyList())
    }

    private fun queryContacts(includeSortKey: Boolean): List<ContactItem> {
        val result = ArrayList<ContactItem>()
        val seen = HashSet<String>()
        val projection = if (includeSortKey) {
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.Contacts.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.Contacts.SORT_KEY_PRIMARY,
            )
        } else {
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.Contacts.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            )
        }
        resolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.Contacts.DISPLAY_NAME} COLLATE NOCASE ASC",
        )?.use { c ->
            while (c.moveToNext() && result.size < 2000) {
                val contactId = if (c.isNull(0)) 0L else c.getLong(0)
                val name = c.getString(1)?.trim().orEmpty()
                val number = c.getString(2)?.trim().orEmpty()
                if (number.isEmpty()) continue
                val displayName = name.ifEmpty { number }
                if (seen.add("$displayName|$number")) {
                    val sortKey = if (includeSortKey && !c.isNull(3)) c.getString(3).orEmpty() else ""
                    result += ContactItem(
                        name = displayName,
                        number = number,
                        sortKey = sortKey,
                        contactId = contactId,
                    )
                }
            }
        }
        return result
    }

    override fun loadCallLog(limit: Int): List<CallLogItem> {
        if (!hasCallLogPermission()) return emptyList()
        val max = limit.coerceIn(1, 500)
        val result = ArrayList<CallLogItem>()
        runCatching {
            resolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(
                    CallLog.Calls.NUMBER,
                    CallLog.Calls.CACHED_NAME,
                    CallLog.Calls.DATE,
                ),
                null,
                null,
                "${CallLog.Calls.DATE} DESC",
            )?.use { c ->
                while (c.moveToNext() && result.size < max) {
                    val number = c.getString(0)?.trim().orEmpty()
                    if (number.isEmpty()) continue
                    val name = c.getString(1)?.trim()?.takeIf { it.isNotEmpty() }
                    val date = if (c.isNull(2)) 0L else c.getLong(2)
                    result += CallLogItem(number = number, name = name, date = date)
                }
            }
        }
        return result
    }

    override fun loadContactGroups(): List<ContactGroupItem> {
        if (!hasContactsPermission()) return emptyList()
        val result = ArrayList<ContactGroupItem>()
        runCatching {
            val groupTitles = LinkedHashMap<Long, String>()
            resolver.query(
                ContactsContract.Groups.CONTENT_URI,
                arrayOf(ContactsContract.Groups._ID, ContactsContract.Groups.TITLE),
                "${ContactsContract.Groups.DELETED}=0",
                null,
                "${ContactsContract.Groups.TITLE} COLLATE NOCASE ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val title = c.getString(1)?.trim().orEmpty()
                    if (title.isNotEmpty()) groupTitles[id] = title
                }
            }
            if (groupTitles.isEmpty()) return@runCatching
            val contactGroups = HashMap<Long, MutableList<Long>>()
            resolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.CONTACT_ID, ContactsContract.Data.DATA1),
                "${ContactsContract.Data.MIMETYPE}=?",
                arrayOf(ContactsContract.CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE),
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val contactId = c.getLong(0)
                    val groupId = c.getString(1)?.toLongOrNull() ?: continue
                    if (groupId !in groupTitles) continue
                    contactGroups.getOrPut(contactId) { ArrayList() } += groupId
                }
            }
            if (contactGroups.isEmpty()) return@runCatching
            val groupNumbers = HashMap<Long, LinkedHashSet<String>>()
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                ),
                null,
                null,
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val contactId = c.getLong(0)
                    val groups = contactGroups[contactId] ?: continue
                    val number = c.getString(1)?.trim().orEmpty()
                    if (number.isEmpty()) continue
                    for (groupId in groups) {
                        groupNumbers.getOrPut(groupId) { LinkedHashSet() } += number
                    }
                }
            }
            groupTitles.forEach { (id, title) ->
                val numbers = groupNumbers[id]?.toList().orEmpty()
                if (numbers.isNotEmpty()) result += ContactGroupItem(id = id, title = title, numbers = numbers)
            }
        }
        return result
    }

    override fun restoreMessage(
        address: String,
        body: String,
        date: Long,
        direction: SmsDirection,
        read: Boolean,
    ): Long {
        val type = when (direction) {
            SmsDirection.INBOX -> Telephony.Sms.MESSAGE_TYPE_INBOX
            SmsDirection.SENT, SmsDirection.OUTBOX, SmsDirection.QUEUED -> Telephony.Sms.MESSAGE_TYPE_SENT
            SmsDirection.FAILED -> Telephony.Sms.MESSAGE_TYPE_FAILED
            else -> Telephony.Sms.MESSAGE_TYPE_INBOX
        }
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, date)
            put(Telephony.Sms.DATE_SENT, date)
            put(Telephony.Sms.TYPE, type)
            put(Telephony.Sms.READ, if (read) 1 else 0)
            put(Telephony.Sms.SEEN, if (read) 1 else 0)
        }
        return try {
            val uri = resolver.insert(Telephony.Sms.CONTENT_URI, values)
                ?: throw MessageWriteException("恢复失败，请稍后重试")
            uri.lastPathSegment?.toLongOrNull()
                ?: throw MessageWriteException("恢复失败，请稍后重试")
        } catch (e: SecurityException) {
            throw MessageWriteException("恢复失败：需要将本应用设为默认短信应用", e)
        } catch (e: MessageWriteException) {
            throw e
        } catch (e: Exception) {
            throw MessageWriteException("恢复失败：需要将本应用设为默认短信应用", e)
        }
    }

    private fun hasCallLogPermission(): Boolean =
        appContext.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED

    override fun loadSimOptions(): List<SimOption> {
        val manager = appContext.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        return runCatching {
            @Suppress("DEPRECATION")
            val defaultId = SubscriptionManager.getDefaultSmsSubscriptionId()
            val infos = manager.activeSubscriptionInfoList ?: return@runCatching emptyList()
            infos.sortedBy { it.simSlotIndex }.map { info ->
                val display = info.displayName?.toString()?.trim().orEmpty()
                val carrier = info.carrierName?.toString()?.trim().orEmpty()
                val slot = info.simSlotIndex.coerceAtLeast(0)
                SimOption(
                    subscriptionId = info.subscriptionId,
                    slotIndex = slot,
                    label = display.ifEmpty { carrier }.ifEmpty { "SIM ${slot + 1}" },
                    isDefault = info.subscriptionId == defaultId,
                )
            }
        }.getOrElse { emptyList() }
    }

    private fun hasContactsPermission(): Boolean =
        appContext.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private fun smsManager(subscriptionId: Int?): SmsManager {
        if (subscriptionId != null) {
            val scoped = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appContext.getSystemService(SmsManager::class.java)?.createForSubscriptionId(subscriptionId)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
            }
            if (scoped != null) return scoped
        }
        val manager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
        return manager ?: throw MessageWriteException("此设备不支持短信功能")
    }

    private fun persistSent(address: String, body: String): Boolean {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, now)
            put(Telephony.Sms.DATE_SENT, now)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
        }
        return try {
            resolver.insert(Telephony.Sms.Sent.CONTENT_URI, values) != null
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun queryRows(
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
        limit: Int? = null,
    ): List<RawSmsRow> {
        val rows = ArrayList<RawSmsRow>()
        resolver.query(
            Telephony.Sms.CONTENT_URI,
            PROJECTION,
            selection,
            selectionArgs,
            sortOrder,
        )?.use { c ->
            while (c.moveToNext()) {
                if (limit != null && rows.size >= limit) break
                rows += readRow(c)
            }
        }
        return rows
    }

    private fun readRow(c: android.database.Cursor): RawSmsRow {
        val id = c.getLong(ID_INDEX)
        val threadId = if (c.isNull(THREAD_INDEX)) null else c.getLong(THREAD_INDEX)
        val address = if (c.isNull(ADDRESS_INDEX)) "" else c.getString(ADDRESS_INDEX).orEmpty()
        val body = if (c.isNull(BODY_INDEX)) "" else c.getString(BODY_INDEX).orEmpty()
        val date = if (c.isNull(DATE_INDEX)) 0L else c.getLong(DATE_INDEX)
        val type = if (c.isNull(TYPE_INDEX)) 0 else c.getInt(TYPE_INDEX)
        val read = if (c.isNull(READ_INDEX)) true else c.getInt(READ_INDEX) != 0
        return RawSmsRow(
            id = id,
            threadId = threadId,
            address = address,
            body = body,
            date = date,
            type = type,
            read = read,
        )
    }

    private companion object {
        val PROJECTION = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.READ,
        )
        const val ID_INDEX = 0
        const val THREAD_INDEX = 1
        const val ADDRESS_INDEX = 2
        const val BODY_INDEX = 3
        const val DATE_INDEX = 4
        const val TYPE_INDEX = 5
        const val READ_INDEX = 6
    }
}
