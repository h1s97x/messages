package com.zenkit.messages.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.zenkit.messages.permissions.MessagesPermissions
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** 新短信到达时通知前台页面刷新；仅进程存活时有效。 */
object SmsRefreshBus {
    private val _events = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val events: SharedFlow<Unit> = _events.asSharedFlow()

    fun notifyChanged() {
        _events.tryEmit(Unit)
    }
}

/**
 * 非默认短信应用收到 SMS_RECEIVED 时只刷新列表并弹出通知；
 * 默认短信应用由 SmsDeliverReceiver 负责写入系统短信库，避免重复。
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        if (MessagesPermissions.isDefaultSmsApp(context)) return
        val incoming = IncomingSms.parse(intent)
        if (incoming.isNotEmpty()) {
            SmsNotifier.ensureChannel(context)
            val now = System.currentTimeMillis()
            incoming.forEach { SmsNotifier.notifyIncoming(context, it.address, it.body, now) }
        }
        SmsRefreshBus.notifyChanged()
    }
}
