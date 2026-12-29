package com.zenkit.messages.domain.classify

import com.zenkit.messages.domain.format.PhoneNumber

/** 内置常见服务号码名称映射：完全离线，查不到时回退为格式化号码。 */
object SenderDirectory {

    private val NAMES: Map<String, String> = mapOf(
        "10086" to "中国移动",
        "10085" to "中国移动",
        "10010" to "中国联通",
        "10015" to "中国联通",
        "10000" to "中国电信",
        "10001" to "中国电信",
        "12306" to "铁路12306",
        "11185" to "中国邮政",
        "95580" to "邮储银行",
        "95588" to "工商银行",
        "95533" to "建设银行",
        "95599" to "农业银行",
        "95566" to "中国银行",
        "95555" to "招商银行",
        "95559" to "交通银行",
        "95558" to "中信银行",
        "95568" to "民生银行",
        "95528" to "浦发银行",
        "95561" to "兴业银行",
        "95595" to "光大银行",
        "95577" to "华夏银行",
        "95518" to "中国人保",
        "95500" to "太平洋保险",
        "95511" to "平安保险",
        "95188" to "支付宝",
        "95017" to "微信支付",
        "95543" to "申通快递",
        "95546" to "韵达快递",
        "95554" to "圆通速递",
        "95338" to "顺丰速运",
        "95311" to "中通快递",
        "952532" to "京东",
        "10107888" to "美团",
        "10109777" to "饿了么",
        "950616" to "拼多多",
        "95152" to "抖音",
    )

    fun name(address: String): String? {
        val key = PhoneNumber.canonicalKey(address)
        if (key.isEmpty()) return null
        return NAMES[key] ?: NAMES[PhoneNumber.digits(address)]
    }

    /** 发送方名称：内置映射优先，否则格式化号码 / 未知号码。 */
    fun displayName(address: String): String = name(address) ?: PhoneNumber.display(address)

    /** 头像色块取色种子：按规范化号码稳定取值。 */
    fun colorSeed(address: String): Int {
        val key = PhoneNumber.canonicalKey(address).ifEmpty { address.trim() }
        var hash = 0
        for (ch in key) hash = 31 * hash + ch.code
        return hash
    }
}
