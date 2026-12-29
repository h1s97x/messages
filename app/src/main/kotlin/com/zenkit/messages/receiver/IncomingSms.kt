package com.zenkit.messages.receiver

import android.content.Context
import android.content.Intent
import android.provider.Telephony

/** 从 SMS_RECEIVED / SMS_DELIVER 广播中解析并按发件人拼接分条短信。 */
object IncomingSms {

    data class Message(val address: String, val body: String)

    fun parse(intent: Intent): List<Message> {
        val parts = runCatching { Telephony.Sms.Intents.getMessagesFromIntent(intent) }.getOrNull()
            ?: return emptyList()
        val grouped = LinkedHashMap<String, StringBuilder>()
        for (part in parts) {
            val address = part.originatingAddress?.trim().orEmpty()
            val body = part.displayMessageBody ?: part.messageBody.orEmpty()
            if (address.isEmpty() && body.isEmpty()) continue
            grouped.getOrPut(address) { StringBuilder() }.append(body)
        }
        return grouped.map { (address, body) -> Message(address, body.toString()) }
    }
}
