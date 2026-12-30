package com.zenkit.messages.domain

import com.zenkit.messages.domain.search.PinyinSearch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PinyinSearchTest {

    @Test
    fun initialsExtractsPinyinFirstLettersAndAscii() {
        assertEquals("zs", PinyinSearch.initials("张三"))
        assertEquals("zgyd", PinyinSearch.initials("中国移动"))
        assertEquals("ls", PinyinSearch.initials("李四"))
        assertEquals("ww", PinyinSearch.initials("王五"))
        assertEquals("ab", PinyinSearch.initials("阿波"))
        assertEquals("bob", PinyinSearch.initials("Bob"))
        assertEquals("zsbob", PinyinSearch.initials("张三Bob123"))
        assertEquals("", PinyinSearch.initials(""))
        assertEquals("", PinyinSearch.initials("123 #"))
    }

    @Test
    fun firstLetterHandlesChineseAsciiAndUnknown() {
        assertEquals('z', PinyinSearch.firstLetter("张三"))
        assertEquals('b', PinyinSearch.firstLetter("Bob"))
        assertEquals('a', PinyinSearch.firstLetter("阿波"))
        assertNull(PinyinSearch.firstLetter("123"))
        assertNull(PinyinSearch.firstLetter("𠮷"))
    }

    @Test
    fun fullPinyinFromSortKeyNormalizesSeparators() {
        assertEquals("zhangsan", PinyinSearch.fullPinyinFromSortKey("Zhang San"))
        assertEquals("zhangsan2", PinyinSearch.fullPinyinFromSortKey("zhang'san-2"))
        assertEquals("", PinyinSearch.fullPinyinFromSortKey(null))
        assertEquals("", PinyinSearch.fullPinyinFromSortKey(" 阿波 "))
    }

    @Test
    fun matchesInitialsFullPinyinAndFallsBackToSortKey() {
        assertTrue(PinyinSearch.matches("张三", "zhang san", "张"))
        assertTrue(PinyinSearch.matches("张三", "zhang san", "zs"))
        assertTrue(PinyinSearch.matches("张三", "zhang san", "ZS"))
        assertTrue(PinyinSearch.matches("张三", "zhang san", "zhang"))
        assertTrue(PinyinSearch.matches("张三", "zhang san", "zhang san"))
        assertTrue(PinyinSearch.matches("张三", "zhang san", "san"))
        assertTrue(PinyinSearch.matches("张三", "zhang san", ""))
        assertTrue(PinyinSearch.matches("张三", "zhang san", "  "))

        assertFalse(PinyinSearch.matches("张三", "zhang san", "ls"))
        assertFalse(PinyinSearch.matches("张三", "zhang san", "138"))
        assertFalse(PinyinSearch.matches("张三", "zhang san", "张3"))
        assertFalse(PinyinSearch.matches("张三", "zhang san", "zhang3"))

        assertTrue(PinyinSearch.matches("张三", null, "zs"))
        assertFalse(PinyinSearch.matches("张三", null, "zhang"))
        assertTrue(PinyinSearch.matches("Bob", "阿波", "ab"))
        assertFalse(PinyinSearch.matches("", null, "a"))
    }

    @Test
    fun initialsDoNotMatchNonPinyinQueries() {
        assertFalse(PinyinSearch.matches("王五", null, "不存在"))
        assertFalse(PinyinSearch.matches("李四", "lisi", "139"))
    }
}
