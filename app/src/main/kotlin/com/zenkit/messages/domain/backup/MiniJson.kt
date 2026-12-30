package com.zenkit.messages.domain.backup

/**
 * 备份文件使用的轻量 JSON 编解码器：只支持 JSON 子集（对象、数组、字符串、数字、布尔、null），
 * 不依赖组织.json，保证纯 JVM 单测可直接运行。
 */
internal object MiniJson {

    fun stringify(value: Any?): String {
        val out = StringBuilder()
        write(out, value)
        return out.toString()
    }

    fun parse(text: String): Any? {
        val parser = Parser(text)
        val value = parser.readValue()
        parser.skipWhitespace()
        if (!parser.atEnd()) throw IllegalArgumentException("备份文件格式不正确：JSON 末尾有多余内容")
        return value
    }

    private fun write(out: StringBuilder, value: Any?) {
        when (value) {
            null -> out.append("null")
            is Boolean -> out.append(if (value) "true" else "false")
            is Int, is Long -> out.append(value.toString())
            is Double -> {
                if (value.isNaN() || value.isInfinite()) throw IllegalArgumentException("JSON 不支持的数字")
                out.append(value.toString())
            }

            is String -> writeString(out, value)
            is Map<*, *> -> {
                out.append('{')
                var first = true
                for ((key, item) in value) {
                    if (key !is String) throw IllegalArgumentException("JSON 对象键必须为字符串")
                    if (!first) out.append(',')
                    first = false
                    writeString(out, key)
                    out.append(':')
                    write(out, item)
                }
                out.append('}')
            }

            is Iterable<*> -> {
                out.append('[')
                var first = true
                for (item in value) {
                    if (!first) out.append(',')
                    first = false
                    write(out, item)
                }
                out.append(']')
            }

            else -> throw IllegalArgumentException("JSON 不支持的类型：${value::class.simpleName}")
        }
    }

    private fun writeString(out: StringBuilder, text: String) {
        out.append('"')
        for (ch in text) {
            when (ch) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\b' -> out.append("\\b")
                '\u000c' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch < ' ') {
                    out.append("\\u")
                    out.append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    out.append(ch)
                }
            }
        }
        out.append('"')
    }

    private class Parser(private val source: String) {
        private var pos = 0

        fun atEnd(): Boolean = pos >= source.length

        fun skipWhitespace() {
            while (pos < source.length && source[pos] in " \t\r\n") pos++
        }

        fun readValue(): Any? {
            skipWhitespace()
            if (pos >= source.length) fail("内容不完整")
            return when (val ch = source[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> {
                    expect("true")
                    true
                }

                'f' -> {
                    expect("false")
                    false
                }

                'n' -> {
                    expect("null")
                    null
                }

                else -> if (ch == '-' || ch.isDigit()) readNumber() else fail("无法识别的字符 '$ch'")
            }
        }

        private fun readObject(): Map<String, Any?> {
            pos++
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (peek() != '"') fail("对象的键必须是字符串")
                val key = readString()
                skipWhitespace()
                if (peek() != ':') fail("缺少冒号")
                pos++
                map[key] = readValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }

                    else -> fail("对象缺少逗号或右花括号")
                }
            }
        }

        private fun readArray(): List<Any?> {
            pos++
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (peek() == ']') {
                pos++
                return list
            }
            while (true) {
                list += readValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }

                    else -> fail("数组缺少逗号或右方括号")
                }
            }
        }

        private fun readString(): String {
            pos++
            val out = StringBuilder()
            while (pos < source.length) {
                val ch = source[pos++]
                when {
                    ch == '"' -> return out.toString()
                    ch == '\\' -> {
                        if (pos >= source.length) fail("转义序列不完整")
                        when (val escaped = source[pos++]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000c')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (pos + 4 > source.length) fail("\\u 转义不完整")
                                val hex = source.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16) ?: fail("\\u 转义不是合法十六进制")
                                out.append(code.toChar())
                                pos += 4
                            }

                            else -> fail("不支持的转义字符 '\\$escaped'")
                        }
                    }

                    ch < ' ' -> fail("字符串包含未转义的控制字符")
                    else -> out.append(ch)
                }
            }
            fail("字符串未闭合")
        }

        private fun readNumber(): Any {
            val start = pos
            if (source[pos] == '-') pos++
            while (pos < source.length && (source[pos].isDigit() || source[pos] in ".eE+-")) pos++
            val raw = source.substring(start, pos)
            if (raw.isEmpty() || raw == "-") fail("数字格式不正确")
            return if (raw.any { it == '.' || it == 'e' || it == 'E' }) {
                raw.toDoubleOrNull() ?: fail("数字格式不正确")
            } else {
                raw.toLongOrNull() ?: fail("数字超出范围")
            }
        }

        private fun expect(literal: String) {
            if (!source.startsWith(literal, pos)) fail("无法识别的字面量")
            pos += literal.length
        }

        private fun peek(): Char? = if (pos < source.length) source[pos] else null

        private fun fail(message: String): Nothing =
            throw IllegalArgumentException("备份文件格式不正确：$message")
    }
}
