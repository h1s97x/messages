package com.zenkit.messages.domain.rules

import com.zenkit.messages.domain.classify.MessageCategory
import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.sms.VerificationCode

enum class BlockReason(val label: String) {
    BLACKLIST("号码黑名单"),
    PREFIX("号段拦截"),
    KEYWORD("关键字"),
    SERVICE("服务号"),
    UNKNOWN("陌生号码"),
}

/** 拦截规则：只在本应用内过滤与提醒层面生效，不阻止运营商送达。 */
data class BlockRules(
    val numbers: Set<String> = emptySet(),
    val prefixes: Set<String> = emptySet(),
    val keywords: Set<String> = emptySet(),
    val builtinKeywords: Boolean = false,
    val blockUnknown: Boolean = false,
    val blockService: Boolean = false,
    val allowed: Set<String> = emptySet(),
) {
    val active: Boolean
        get() = numbers.isNotEmpty() || prefixes.isNotEmpty() || keywords.isNotEmpty() ||
            builtinKeywords || blockUnknown || blockService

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
        if (prefixes.any { prefix -> matchesPrefix(prefix, address, key) }) return BlockReason.PREFIX
        if (matchesKeyword(body)) {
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

    fun withPrefix(raw: String): BlockRules {
        val normalized = normalizePrefix(raw)
        if (normalized.isEmpty()) return this
        return copy(prefixes = prefixes + normalized)
    }

    fun withoutPrefix(raw: String): BlockRules {
        val normalized = normalizePrefix(raw)
        if (normalized.isEmpty()) return this
        return copy(prefixes = prefixes - normalized)
    }

    private fun matchesKeyword(body: String): Boolean {
        if (keywords.any { keyword -> keyword.isNotBlank() && body.contains(keyword.trim(), ignoreCase = true) }) {
            return true
        }
        if (builtinKeywords) {
            return BUILTIN_KEYWORDS.any { keyword -> body.contains(keyword, ignoreCase = true) }
        }
        return false
    }

    private fun matchesPrefix(prefix: String, address: String, key: String): Boolean {
        val digits = PhoneNumber.digits(address)
        if (prefix.startsWith("+")) {
            val bare = prefix.substring(1)
            if (bare.isEmpty()) return false
            return PhoneNumber.normalize(address).startsWith(prefix) ||
                digits.startsWith(bare) ||
                key.startsWith(bare)
        }
        return key.startsWith(prefix) || digits.startsWith(prefix)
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
        if (prefixes.isNotEmpty()) parts += "号段 ${prefixes.size}"
        if (keywords.isNotEmpty()) parts += "关键字 ${keywords.size}"
        if (builtinKeywords) parts += "内置词库"
        if (blockUnknown) parts += "陌生号码"
        if (blockService) parts += "服务号"
        return if (parts.isEmpty()) "未开启" else parts.joinToString(" · ")
    }

    companion object {
        /** 内置本地高频营销词库：仅常量匹配，可一键开关，不联网、不更新。 */
        val BUILTIN_KEYWORDS: List<String> = listOf(
            "代开发票", "无抵押贷款", "低息贷款", "高额回报", "内部渠道",
            "刷单", "高薪兼职", "兼职日结", "返利", "稳赚", "荐股",
            "博彩", "裸聊", "中奖", "免费领取", "套现", "征信修复",
        )

        fun normalizeNumber(raw: String): String =
            PhoneNumber.canonicalKey(raw).ifEmpty { raw.trim() }

        /** 号段前缀归一化：去掉尾部通配符 * 与空格分隔符，至少保留 2 位数字。 */
        fun normalizePrefix(raw: String): String {
            val trimmed = raw.trim().trimEnd('*').trim()
            if (trimmed.isEmpty()) return ""
            val normalized = PhoneNumber.normalize(trimmed)
            if (normalized.isEmpty()) return ""
            if (normalized.count { it.isDigit() } < 2) return ""
            return normalized
        }
    }
}

/** 自动删除规则：按保留天数与按类型（验证码 / 24 小时后验证码 / 通知类）。 */
data class AutoDeletePolicy(
    /** null 表示不按天数删除。 */
    val byDays: Int? = null,
    val deleteOtp: Boolean = false,
    val deleteNotifications: Boolean = false,
    /** 只删除收到超过 24 小时的验证码短信，保留当天验证码。 */
    val deleteOtpAfter24h: Boolean = false,
) {
    val active: Boolean
        get() = (byDays != null && byDays > 0) || deleteOtp || deleteNotifications || deleteOtpAfter24h

    fun shouldDelete(
        body: String,
        date: Long,
        category: MessageCategory,
        now: Long,
    ): Boolean {
        val days = byDays
        if (days != null && days > 0 && now - date >= days * DAY_MS) return true
        val hasOtp = (deleteOtp || deleteOtpAfter24h) && VerificationCode.extract(body) != null
        if (deleteOtp && hasOtp) return true
        if (deleteOtpAfter24h && hasOtp && now - date >= DAY_MS) return true
        if (deleteNotifications && category == MessageCategory.NOTIFICATION) return true
        return false
    }

    fun summary(): String {
        val parts = ArrayList<String>()
        byDays?.takeIf { it > 0 }?.let { parts += "$it 天后删除" }
        if (deleteOtp) parts += "验证码"
        if (deleteOtpAfter24h) parts += "验证码 24 小时"
        if (deleteNotifications) parts += "通知类"
        return if (parts.isEmpty()) "未开启" else parts.joinToString(" · ")
    }

    companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
        val DAY_CHOICES = listOf(7, 30, 90, 180)
    }
}
