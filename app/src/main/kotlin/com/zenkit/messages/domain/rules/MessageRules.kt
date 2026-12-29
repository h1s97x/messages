package com.zenkit.messages.domain.rules

import com.zenkit.messages.domain.classify.MessageCategory
import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.sms.VerificationCode

enum class BlockReason(val label: String) {
    BLACKLIST("号码黑名单"),
    KEYWORD("关键字"),
    SERVICE("服务号"),
    UNKNOWN("陌生号码"),
}

/** 拦截规则：只在本应用内过滤与提醒层面生效，不阻止运营商送达。 */
data class BlockRules(
    val numbers: Set<String> = emptySet(),
    val keywords: Set<String> = emptySet(),
    val blockUnknown: Boolean = false,
    val blockService: Boolean = false,
    val allowed: Set<String> = emptySet(),
) {
    val active: Boolean
        get() = numbers.isNotEmpty() || keywords.isNotEmpty() || blockUnknown || blockService

    fun match(
        address: String,
        body: String,
        contactName: String?,
        category: MessageCategory,
        checkUnknown: Boolean = true,
    ): BlockReason? {
        val key = PhoneNumber.canonicalKey(address).ifEmpty { address.trim() }
        if (key.isNotEmpty() && key in allowed) return null
        if (numbers.any { normalizeNumber(it) == key }) return BlockReason.BLACKLIST
        if (keywords.any { keyword -> keyword.isNotBlank() && body.contains(keyword.trim(), ignoreCase = true) }) {
            return BlockReason.KEYWORD
        }
        if (blockService && (category == MessageCategory.NOTIFICATION || isServiceAddress(address))) {
            return BlockReason.SERVICE
        }
        if (checkUnknown && blockUnknown && category == MessageCategory.MESSAGE && contactName.isNullOrBlank()) {
            return BlockReason.UNKNOWN
        }
        return null
    }

    fun isServiceAddress(address: String): Boolean {
        val key = PhoneNumber.canonicalKey(address)
        if (key.isEmpty()) return false
        return key.startsWith("106") || key.startsWith("95") || key.length <= 8
    }

    fun withNumber(raw: String): BlockRules {
        val normalized = normalizeNumber(raw)
        if (normalized.isEmpty()) return this
        return copy(
            numbers = numbers + normalized,
            allowed = allowed - normalized,
        )
    }

    fun withoutNumber(raw: String): BlockRules {
        val normalized = normalizeNumber(raw)
        return copy(numbers = numbers - normalized)
    }

    fun withKeyword(raw: String): BlockRules {
        val keyword = raw.trim()
        if (keyword.isEmpty()) return this
        return copy(keywords = keywords + keyword)
    }

    fun withoutKeyword(raw: String): BlockRules =
        copy(keywords = keywords - raw.trim())

    fun allow(address: String): BlockRules {
        val key = PhoneNumber.canonicalKey(address).ifEmpty { address.trim() }
        if (key.isEmpty()) return this
        return copy(allowed = allowed + key, numbers = numbers - key)
    }

    fun summary(): String {
        val parts = ArrayList<String>()
        if (numbers.isNotEmpty()) parts += "号码 ${numbers.size}"
        if (keywords.isNotEmpty()) parts += "关键字 ${keywords.size}"
        if (blockUnknown) parts += "陌生号码"
        if (blockService) parts += "服务号"
        return if (parts.isEmpty()) "未开启" else parts.joinToString(" · ")
    }

    companion object {
        fun normalizeNumber(raw: String): String =
            PhoneNumber.canonicalKey(raw).ifEmpty { raw.trim() }
    }
}

/** 自动删除规则：按保留天数与按类型（验证码 / 通知类）。 */
data class AutoDeletePolicy(
    /** null 表示不按天数删除。 */
    val byDays: Int? = null,
    val deleteOtp: Boolean = false,
    val deleteNotifications: Boolean = false,
) {
    val active: Boolean
        get() = (byDays != null && byDays > 0) || deleteOtp || deleteNotifications

    fun shouldDelete(
        body: String,
        date: Long,
        category: MessageCategory,
        now: Long,
    ): Boolean {
        val days = byDays
        if (days != null && days > 0 && now - date >= days * DAY_MS) return true
        if (deleteOtp && VerificationCode.extract(body) != null) return true
        if (deleteNotifications && category == MessageCategory.NOTIFICATION) return true
        return false
    }

    fun summary(): String {
        val parts = ArrayList<String>()
        byDays?.takeIf { it > 0 }?.let { parts += "$it 天后删除" }
        if (deleteOtp) parts += "验证码"
        if (deleteNotifications) parts += "通知类"
        return if (parts.isEmpty()) "未开启" else parts.joinToString(" · ")
    }

    companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
        val DAY_CHOICES = listOf(7, 30, 90, 180)
    }
}
