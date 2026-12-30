package com.zenkit.messages.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.zenkit.messages.data.ScheduledSendScheduler
import com.zenkit.messages.data.ScheduledSendStore
import com.zenkit.messages.data.SystemMessagesRepository
import com.zenkit.messages.domain.format.PhoneNumber
import com.zenkit.messages.domain.sms.SmsRules
import com.zenkit.messages.domain.time.MessageTime
import java.time.ZoneId

/**
 * 定时短信广播：到点发送并写回系统短信库（非默认应用降级为本地叠加层），
 * 接收开机 / 应用更新广播后重排全部待发送计划。
 */
class ScheduledSendReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val action = intent.action
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            ScheduledSendScheduler.rescheduleAll(context)
            return
        }
        if (action != ScheduledSendScheduler.ACTION_SEND) return
        val id = intent.getStringExtra(ScheduledSendScheduler.EXTRA_ID) ?: return
        val pendingResult = goAsync()
        try {
            handleSend(context.applicationContext, id)
        } finally {
            pendingResult.finish()
        }
    }

    private fun handleSend(context: Context, id: String) {
        val store = ScheduledSendStore(context)
        val all = store.load()
        val message = all.firstOrNull { it.id == id } ?: return
        val now = System.currentTimeMillis()
        // 闹钟早于计划时间触发时重新排程。
        if (message.scheduledAt > now + 1_000L) {
            ScheduledSendScheduler.schedule(context, message)
            return
        }
        val remaining = all.filterNot { it.id == id }
        store.save(remaining)
        val recipients = SmsRules.recipients(message.address)
        val repository = SystemMessagesRepository(context)
        var sent = 0
        var failure: String? = null
        for (recipient in recipients) {
            try {
                repository.sendSms(recipient, message.body, null, message.subscriptionId)
                sent++
            } catch (e: Exception) {
                failure = e.message ?: "发送失败"
                break
            }
        }
        val label = PhoneNumber.display(recipients.firstOrNull().orEmpty())
        val time = MessageTime.fullLabel(message.scheduledAt, ZoneId.systemDefault())
        val text = when {
            failure != null && sent == 0 -> "发送失败：$failure"
            failure != null -> "已发送 $sent 个，${recipients.size - sent} 个失败：$failure"
            recipients.size > 1 -> "已向 ${recipients.size} 个收件人发送定时短信"
            else -> "已发送定时短信"
        }
        SmsNotifier.notifyScheduled(context, "定时短信 · $label", "$text（$time）")
        SmsRefreshBus.notifyChanged()
    }
}
