package com.zenkit.messages.domain.sms

/** 外部应用通过 `sms:` / `smsto:` / `mmsto:` Intent 打开新建短信时解析出的收件人与正文。 */
data class SendToRequest(
    val address: String,
    val body: String = "",
)

object SendToParser {

    private val SCHEMES = listOf("sms:", "smsto:", "mms:", "mmsto:")

    fun parse(uriString: String?, extraBody: String? = null): SendToRequest? {
        val raw = uriString?.trim().orEmpty()
        val scheme = SCHEMES.firstOrNull { raw.startsWith(it, ignoreCase = true) }
        val bodyFromExtra = extraBody?.trim().orEmpty()
        if (scheme == null) {
            return if (bodyFromExtra.isNotEmpty()) SendToRequest("", bodyFromExtra) else null
        }
        val rest = raw.substring(scheme.length)
        val queryIndex = rest.indexOf('?')
        val addressPart = if (queryIndex >= 0) rest.substring(0, queryIndex) else rest
        val query = if (queryIndex >= 0) rest.substring(queryIndex + 1) else ""
        val address = decodeComponent(addressPart).trim().trimStart('/').trim()
        val bodyFromQuery = query.split('&')
            .mapNotNull { pair ->
                val eq = pair.indexOf('=')
                if (eq <= 0) null else decodeComponent(pair.substring(0, eq)) to decodeComponent(pair.substring(eq + 1))
            }
            .firstOrNull { (key, _) -> key.equals("body", ignoreCase = true) }
            ?.second
            ?.trim()
            .orEmpty()
        val body = bodyFromExtra.ifEmpty { bodyFromQuery }
        if (address.isEmpty() && body.isEmpty()) return null
        return SendToRequest(address = address, body = body)
    }

    /** 只解码百分号转义，保留号码中的 `+` 号（不能用 URLDecoder，它会把 `+` 变成空格）。 */
    private fun decodeComponent(text: String): String {
        if ('%' !in text) return text
        val bytes = ArrayList<Byte>(text.length)
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '%' && i + 2 < text.length) {
                val value = text.substring(i + 1, i + 3).toIntOrNull(16)
                if (value != null) {
                    bytes += value.toByte()
                    i += 3
                    if (i >= text.length || text[i] != '%') {
                        out.append(String(bytes.toByteArray(), Charsets.UTF_8))
                        bytes.clear()
                    }
                    continue
                }
            }
            if (bytes.isNotEmpty()) {
                out.append(String(bytes.toByteArray(), Charsets.UTF_8))
                bytes.clear()
            }
            out.append(ch)
            i++
        }
        if (bytes.isNotEmpty()) out.append(String(bytes.toByteArray(), Charsets.UTF_8))
        return out.toString()
    }
}
