package com.zenkit.messages.receiver

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/**
 * 默认短信应用的新短信入口：收到 SMS_DELIVER 后写入系统收件箱并提醒。
 * 只有被设为默认短信应用时系统才会发送该广播。
 */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent?.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val now = System.currentTimeMillis()
        val resolver = context.contentResolver
        IncomingSms.parse(intent).forEach { message ->
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, message.address)
                put(Telephony.Sms.BODY, message.body)
                put(Telephony.Sms.DATE, now)
                put(Telephony.Sms.DATE_SENT, now)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
                put(Telephony.Sms.READ, 0)
                put(Telephony.Sms.SEEN, 0)
            }
            runCatching { resolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values) }
            SmsNotifier.notifyIncoming(context, message.address, message.body, now)
        }
        SmsRefreshBus.notifyChanged()
    }
}
