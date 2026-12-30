package com.zenkit.messages.domain.search

import java.nio.charset.Charset

/**
 * 拼音首字母与 sortKey 全拼匹配（纯 Kotlin，不依赖系统拼音库）。
 * 首字母通过 GB2312 一级汉字区间表推算，覆盖常用字；生僻字或非 GB2312 字符会被忽略。
 */
object PinyinSearch {

    /** GB2312 一级汉字按拼音首字母分段的起始区位值（区码 × 100 + 位码）。 */
    private val BOUNDARIES = intArrayOf(
        1601, 1637, 1833, 2078, 2274, 2302, 2433, 2594, 2787, 3106, 3212, 3472,
        3635, 3722, 3730, 3858, 4027, 4086, 4390, 4558, 4684, 4925, 5249, 5600,
    )

    /** 与 [BOUNDARIES] 相邻区间对应的首字母（不含 i、u、v）。 */
    private const val LETTERS = "abcdefghjklmnopqrstwxyz"

    private val gbk: Charset? = runCatching { Charset.forName("GBK") }.getOrNull()

    /** 提取姓名或词语的拼音首字母（小写）；ASCII 字母保留，数字与符号忽略。 */
    fun initials(text: String): String {
        if (text.isEmpty()) return ""
        val out = StringBuilder(text.length)
        for (ch in text) {
            if (ch in 'a'..'z') {
                out.append(ch)
            } else if (ch in 'A'..'Z') {
                out.append(ch.lowercaseChar())
            } else if (ch.code > 0x7F) {
                letterOf(ch)?.let { out.append(it) }
            }
        }
        return out.toString()
    }

    /** 返回文本中第一个可识别的拼音首字母；无法识别时返回 null。 */
    fun firstLetter(text: String): Char? {
        for (ch in text) {
            if (ch in 'a'..'z') return ch
            if (ch in 'A'..'Z') return ch.lowercaseChar()
            if (ch.code > 0x7F) {
                letterOf(ch)?.let { return it }
            }
        }
        return null
    }

    /** 从系统 sortKey 归一化出全拼字符串：只保留小写字母与数字。 */
    fun fullPinyinFromSortKey(sortKey: String?): String {
        val raw = sortKey?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        val out = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch in 'a'..'z' || ch.isDigit() -> out.append(ch)
                ch in 'A'..'Z' -> out.append(ch.lowercaseChar())
            }
        }
        return out.toString()
    }

    /**
     * 判断姓名 [text]（可附带系统 [sortKey]）是否匹配查询 [query]：
     * 支持原文包含、拼音首字母包含与 sortKey 全拼包含。
     */
    fun matches(text: String, sortKey: String?, query: String): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return true
        if (text.lowercase().contains(trimmed.lowercase())) return true
        val pinyinQuery = pinyinQuery(trimmed) ?: return false
        val initials = initials(text)
        if (initials.isNotEmpty() && initials.contains(pinyinQuery)) return true
        val fromSortKey = fullPinyinFromSortKey(sortKey)
        if (fromSortKey.isNotEmpty() && fromSortKey.contains(pinyinQuery)) return true
        val sortKeyInitials = initials(sortKey.orEmpty())
        return sortKeyInitials.isNotEmpty() && sortKeyInitials != initials && sortKeyInitials.contains(pinyinQuery)
    }

    private fun pinyinQuery(raw: String): String? {
        val lower = raw.trim().lowercase()
        val out = StringBuilder(lower.length)
        for (ch in lower) {
            when {
                ch in 'a'..'z' -> out.append(ch)
                ch == ' ' || ch == '\'' || ch == '-' || ch == '.' -> Unit
                else -> return null
            }
        }
        return out.toString().takeIf { it.isNotEmpty() }
    }

    private fun letterOf(ch: Char): Char? {
        val charset = gbk ?: return null
        val bytes = runCatching { ch.toString().toByteArray(charset) }.getOrNull() ?: return null
        if (bytes.size != 2) return null
        val first = bytes[0].toInt() and 0xFF
        val second = bytes[1].toInt() and 0xFF
        if (first < 0xB0 || first > 0xF7 || second < 0xA1 || second > 0xFE) return null
        val value = (first - 0xA0) * 100 + (second - 0xA0)
        for (index in LETTERS.indices) {
            if (value >= BOUNDARIES[index] && value < BOUNDARIES[index + 1]) {
                return LETTERS[index]
            }
        }
        return null
    }
}
