package com.zenkit.messages.domain.backup

import com.zenkit.messages.domain.classify.CategoryOverrides
import com.zenkit.messages.domain.classify.MessageCategory
import com.zenkit.messages.domain.favorite.FavoriteMessage
import com.zenkit.messages.domain.favorite.FavoriteMessages
import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.model.SmsDirection
import com.zenkit.messages.domain.model.SmsMessage
import com.zenkit.messages.domain.rules.AutoDeletePolicy
import com.zenkit.messages.domain.rules.BlockRules
import com.zenkit.messages.domain.schedule.ScheduledMessage
import com.zenkit.messages.domain.schedule.ScheduledSendRules
import com.zenkit.messages.domain.settings.MessagesSettings

/** 一次本地备份包含的全部内容：应用设置、拦截规则、分类纠正、置顶、归档、收藏、定时短信与最近短信。 */
data class BackupData(
    val version: Int = BackupCodec.FORMAT_VERSION,
    val exportedAt: Long = 0L,
    val settings: MessagesSettings = MessagesSettings(),
    val overrides: CategoryOverrides = CategoryOverrides(),
    val pinnedKeys: List<String> = emptyList(),
    val archivedKeys: List<String> = emptyList(),
    val scheduledMessages: List<ScheduledMessage> = emptyList(),
    val messages: List<SmsMessage> = emptyList(),
    val favorites: List<FavoriteMessage> = emptyList(),
)

/** 本地备份文件（JSON）的纯 Kotlin 编解码器；文件读写与 SAF 权限由界面层负责。 */
object BackupCodec {

    const val FORMAT_ID = "zenkit-messages-backup"
    const val FORMAT_VERSION = 1
    const val MAX_MESSAGES = 5000
    const val MAX_BYTES = 20 * 1024 * 1024

    fun encode(data: BackupData): String {
        val settings = data.settings
        val rules = settings.blockRules
        val auto = settings.autoDelete
        val root = linkedMapOf<String, Any?>(
            "format" to FORMAT_ID,
            "version" to data.version,
            "exportedAt" to data.exportedAt,
            "settings" to linkedMapOf(
                "splitTabs" to settings.splitTabs,
                "swipeDelete" to settings.swipeDelete,
                "notificationsEnabled" to settings.notificationsEnabled,
                "blockRules" to linkedMapOf(
                    "numbers" to rules.numbers.toList(),
                    "prefixes" to rules.prefixes.toList(),
                    "keywords" to rules.keywords.toList(),
                    "builtinKeywords" to rules.builtinKeywords,
                    "blockUnknown" to rules.blockUnknown,
                    "blockService" to rules.blockService,
                    "allowed" to rules.allowed.toList(),
                ),
                "autoDelete" to linkedMapOf(
                    "byDays" to auto.byDays,
                    "deleteOtp" to auto.deleteOtp,
                    "deleteNotifications" to auto.deleteNotifications,
                    "deleteOtpAfter24h" to auto.deleteOtpAfter24h,
                ),
            ),
            "overrides" to linkedMapOf(
                "conversations" to data.overrides.conversations.entries.associate { (key, category) ->
                    key to category.name
                },
                "messages" to data.overrides.messages.entries.associate { (id, category) ->
                    id.toString() to category.name
                },
            ),
            "pinnedKeys" to data.pinnedKeys,
            "archivedKeys" to data.archivedKeys,
            "scheduledMessages" to data.scheduledMessages.take(ScheduledSendRules.MAX_PENDING).map { item ->
                linkedMapOf(
                    "id" to item.id,
                    "address" to item.address,
                    "body" to item.body,
                    "scheduledAt" to item.scheduledAt,
                    "subscriptionId" to item.subscriptionId,
                )
            },
            "messages" to data.messages.take(MAX_MESSAGES).map { message ->
                linkedMapOf(
                    "id" to message.id,
                    "threadId" to message.threadId,
                    "address" to message.address,
                    "body" to message.body,
                    "date" to message.date,
                    "direction" to message.direction.name,
                    "read" to message.read,
                )
            },
            "favorites" to FavoriteMessages.sorted(data.favorites).take(FavoriteMessages.MAX_FAVORITES).map { favorite ->
                linkedMapOf(
                    "address" to favorite.address,
                    "body" to favorite.body,
                    "date" to favorite.date,
                    "direction" to favorite.direction.name,
                    "threadId" to favorite.threadId,
                )
            },
        )
        return MiniJson.stringify(root)
    }

    /** 解析备份文本；格式错误时抛出带中文说明的 [IllegalArgumentException]。 */
    fun decode(raw: String): BackupData {
        if (raw.isBlank()) throw IllegalArgumentException("备份文件为空")
        val root = MiniJson.parse(raw) as? Map<*, *>
            ?: throw IllegalArgumentException("备份文件格式不正确")
        val format = root["format"] as? String
        if (format != FORMAT_ID) throw IllegalArgumentException("不是本应用导出的备份文件")
        val version = (root["version"] as? Number)?.toInt()
            ?: throw IllegalArgumentException("备份文件缺少版本号")
        if (version <= 0 || version > FORMAT_VERSION) {
            throw IllegalArgumentException("不支持的备份版本：$version")
        }
        val exportedAt = (root["exportedAt"] as? Number)?.toLong() ?: 0L
        return BackupData(
            version = version,
            exportedAt = exportedAt,
            settings = decodeSettings(root["settings"] as? Map<*, *>),
            overrides = decodeOverrides(root["overrides"] as? Map<*, *>),
            pinnedKeys = readStringList(root["pinnedKeys"]),
            archivedKeys = readStringList(root["archivedKeys"]),
            scheduledMessages = decodeScheduled(root["scheduledMessages"]),
            messages = decodeMessages(root["messages"]),
            favorites = decodeFavorites(root["favorites"]),
        )
    }

    private fun decodeSettings(raw: Map<*, *>?): MessagesSettings {
        val rules = raw?.get("blockRules") as? Map<*, *>
        val auto = raw?.get("autoDelete") as? Map<*, *>
        return MessagesSettings(
            splitTabs = raw?.get("splitTabs") as? Boolean ?: true,
            swipeDelete = raw?.get("swipeDelete") as? Boolean ?: true,
            notificationsEnabled = raw?.get("notificationsEnabled") as? Boolean ?: true,
            blockRules = BlockRules(
                numbers = readStringSet(rules?.get("numbers")),
                prefixes = readStringSet(rules?.get("prefixes")),
                keywords = readStringSet(rules?.get("keywords")),
                builtinKeywords = rules?.get("builtinKeywords") as? Boolean ?: false,
                blockUnknown = rules?.get("blockUnknown") as? Boolean ?: false,
                blockService = rules?.get("blockService") as? Boolean ?: false,
                allowed = readStringSet(rules?.get("allowed")),
            ),
            autoDelete = AutoDeletePolicy(
                byDays = (auto?.get("byDays") as? Number)?.toInt()?.takeIf { it > 0 },
                deleteOtp = auto?.get("deleteOtp") as? Boolean ?: false,
                deleteNotifications = auto?.get("deleteNotifications") as? Boolean ?: false,
                deleteOtpAfter24h = auto?.get("deleteOtpAfter24h") as? Boolean ?: false,
            ),
        )
    }

    private fun decodeOverrides(raw: Map<*, *>?): CategoryOverrides {
        val conversations = LinkedHashMap<String, MessageCategory>()
        (raw?.get("conversations") as? Map<*, *>)?.forEach { (key, value) ->
            val address = (key as? String)?.trim().orEmpty()
            val category = parseCategory(value)
            if (address.isNotEmpty() && category != null) conversations[address] = category
        }
        val messages = LinkedHashMap<Long, MessageCategory>()
        (raw?.get("messages") as? Map<*, *>)?.forEach { (key, value) ->
            val id = (key as? String)?.toLongOrNull()
            val category = parseCategory(value)
            if (id != null && category != null) messages[id] = category
        }
        return CategoryOverrides(conversations = conversations, messages = messages)
    }

    private fun parseCategory(value: Any?): MessageCategory? = when (value) {
        is String -> when (value.uppercase()) {
            "MESSAGE", "M" -> MessageCategory.MESSAGE
            "NOTIFICATION", "N" -> MessageCategory.NOTIFICATION
            else -> null
        }

        else -> null
    }

    private fun decodeScheduled(raw: Any?): List<ScheduledMessage> {
        val items = raw as? List<*> ?: return emptyList()
        val out = ArrayList<ScheduledMessage>()
        val seenIds = HashSet<String>()
        for (entry in items) {
            if (out.size >= ScheduledSendRules.MAX_PENDING) break
            val map = entry as? Map<*, *> ?: continue
            val id = (map["id"] as? String)?.trim().orEmpty()
            val address = (map["address"] as? String)?.trim().orEmpty()
            val body = map["body"] as? String ?: continue
            val scheduledAt = (map["scheduledAt"] as? Number)?.toLong() ?: continue
            if (id.isEmpty() || address.isEmpty() || body.isBlank() || scheduledAt <= 0) continue
            if (!seenIds.add(id)) continue
            val subscriptionId = (map["subscriptionId"] as? Number)?.toInt()?.takeIf { it >= 0 }
            out += ScheduledMessage(id, address, body, scheduledAt, subscriptionId)
        }
        return out
    }

    private fun decodeMessages(raw: Any?): List<SmsMessage> {
        val items = raw as? List<*> ?: return emptyList()
        val out = ArrayList<SmsMessage>()
        for (entry in items) {
            if (out.size >= MAX_MESSAGES) break
            val map = entry as? Map<*, *> ?: continue
            val address = (map["address"] as? String)?.trim().orEmpty()
            val body = map["body"] as? String ?: continue
            val date = (map["date"] as? Number)?.toLong() ?: continue
            if (address.isEmpty() || date <= 0) continue
            val id = (map["id"] as? Number)?.toLong() ?: 0L
            val threadId = (map["threadId"] as? Number)?.toLong()?.takeIf { it > 0 }
            val direction = parseDirection(map["direction"])
            val read = map["read"] as? Boolean ?: true
            out += SmsMessage(
                id = id,
                threadId = threadId,
                address = address,
                body = body,
                date = date,
                direction = direction,
                read = read,
            )
        }
        return out
    }

    private fun decodeFavorites(raw: Any?): List<FavoriteMessage> {
        val items = raw as? List<*> ?: return emptyList()
        val out = ArrayList<FavoriteMessage>()
        val seen = HashSet<String>()
        for (entry in items) {
            if (out.size >= FavoriteMessages.MAX_FAVORITES) break
            val map = entry as? Map<*, *> ?: continue
            val address = (map["address"] as? String)?.trim().orEmpty()
            val body = map["body"] as? String ?: continue
            val date = (map["date"] as? Number)?.toLong() ?: continue
            if (address.isEmpty() || date <= 0) continue
            val direction = parseDirection(map["direction"])
            val threadId = (map["threadId"] as? Number)?.toLong()?.takeIf { it > 0 }
            val favorite = FavoriteMessage(
                address = address,
                body = body,
                date = date,
                direction = direction,
                threadId = threadId,
            )
            if (seen.add(favorite.key)) out += favorite
        }
        return FavoriteMessages.sorted(out)
    }

    private fun parseDirection(value: Any?): SmsDirection {
        val name = value as? String ?: return SmsDirection.INBOX
        return SmsDirection.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: SmsDirection.INBOX
    }

    private fun readStringList(raw: Any?): List<String> {
        val list = raw as? List<*> ?: return emptyList()
        val out = LinkedHashSet<String>()
        for (item in list) {
            val text = (item as? String)?.trim().orEmpty()
            if (text.isNotEmpty()) out += text
        }
        return out.toList()
    }

    private fun readStringSet(raw: Any?): Set<String> = LinkedHashSet(readStringList(raw))
}

/** 导入时的合并与提示规则：按号码、时间、方向、正文去重，自动跳过已存在的短信。 */
object BackupImportRules {

    fun messageKey(message: SmsMessage): String {
        val address = PhoneNumber.canonicalKey(message.address).ifEmpty { message.address.trim() }
        return "$address|${message.date}|${message.direction.name}|${message.body}"
    }

    /** 返回 [candidates] 中系统短信库尚不存在的短信，按时间升序排列。 */
    fun missingMessages(candidates: List<SmsMessage>, existing: List<SmsMessage>): List<SmsMessage> {
        if (candidates.isEmpty()) return emptyList()
        val seen = HashSet<String>(existing.size + candidates.size)
        existing.forEach { seen += messageKey(it) }
        val out = ArrayList<SmsMessage>()
        candidates.sortedBy { it.date }.forEach { message ->
            if (message.address.isBlank()) return@forEach
            if (seen.add(messageKey(message))) out += message
        }
        return out
    }

    fun summary(
        restored: Int,
        duplicates: Int,
        failed: Int,
        skippedNoDefault: Int,
        expiredScheduled: Int,
    ): String {
        val details = ArrayList<String>()
        if (restored > 0) details += "恢复短信 $restored 条"
        if (duplicates > 0) details += "跳过重复 $duplicates 条"
        if (failed > 0) details += "写入失败 $failed 条"
        if (skippedNoDefault > 0) details += "未写入短信 $skippedNoDefault 条（需设为默认短信应用）"
        if (expiredScheduled > 0) details += "忽略过期定时短信 $expiredScheduled 条"
        val head = "已导入备份：设置、规则与收藏已更新"
        return if (details.isEmpty()) head else "$head，${details.joinToString("，")}"
    }
}
