package com.zenkit.messages.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.zenkit.messages.domain.sms.SmsSendStatus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** 发送短信的 sentIntent 回执：系统完成单条/每条分条的发送尝试后发出。 */
object SmsSendResultBus {

    data class Event(
        val token: String,
        val status: SmsSendStatus,
        val partIndex: Int,
        val totalParts: Int,
    )

    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 16)
    val events: SharedFlow<Event> = _events.asSharedFlow()

    fun notify(event: Event) {
        _events.tryEmit(event)
    }
}

object SmsSendIntents {
    const val ACTION = "com.zenkit.messages.action.SMS_SENT"
    const val EXTRA_TOKEN = "com.zenkit.messages.extra.SEND_TOKEN"
    const val EXTRA_PART = "com.zenkit.messages.extra.SEND_PART"
    const val EXTRA_PARTS = "com.zenkit.messages.extra.SEND_PARTS"
}

class SmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action != SmsSendIntents.ACTION) return
        val token = intent.getStringExtra(SmsSendIntents.EXTRA_TOKEN) ?: return
        val part = intent.getIntExtra(SmsSendIntents.EXTRA_PART, 0)
        val total = intent.getIntExtra(SmsSendIntents.EXTRA_PARTS, 1)
        SmsSendResultBus.notify(
            SmsSendResultBus.Event(
                token = token,
                status = SmsSendStatus.fromResultCode(resultCode),
                partIndex = part,
                totalParts = total,
            ),
        )
    }
}
