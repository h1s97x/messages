package com.zenkit.messages.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.zenkit.messages.domain.schedule.ScheduledMessage
import com.zenkit.messages.receiver.ScheduledSendReceiver

/**
 * 定时短信的 AlarmManager 调度：优先精确闹钟（可用时），否则退回允许休眠唤醒的普通定时。
 * 广播接收器用同一个 requestCode / PendingIntent 取消或重排。
 */
object ScheduledSendScheduler {

    const val ACTION_SEND = "com.zenkit.messages.action.SCHEDULED_SEND"
    const val EXTRA_ID = "com.zenkit.messages.extra.SCHEDULED_ID"

    fun schedule(context: Context, message: ScheduledMessage) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(context, message.id)
        runCatching {
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
            if (canExact) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, message.scheduledAt, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, message.scheduledAt, pending)
            }
        }.onFailure {
            runCatching { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, message.scheduledAt, pending) }
        }
    }

    fun cancel(context: Context, id: String) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        manager.cancel(pendingIntent(context, id))
    }

    /** 重启或应用更新后按本地存储重排全部待发送定时短信。 */
    fun rescheduleAll(context: Context) {
        ScheduledSendStore(context).load().forEach { schedule(context, it) }
    }

    private fun pendingIntent(context: Context, id: String): PendingIntent {
        val intent = Intent(context, ScheduledSendReceiver::class.java)
            .setAction(ACTION_SEND)
            .putExtra(EXTRA_ID, id)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, id.hashCode() and 0x7fffffff, intent, flags)
            ?: throw IllegalStateException("无法创建定时短信广播")
    }
}
