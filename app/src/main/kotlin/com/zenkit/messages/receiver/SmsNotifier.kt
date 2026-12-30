package com.zenkit.messages.receiver

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.zenkit.messages.MainActivity
import com.zenkit.messages.R
import com.zenkit.messages.data.LocalRulesStore
import com.zenkit.messages.domain.classify.MessageClassifier
import com.zenkit.messages.domain.format.ConversationDisplay

/** 新短信通知：Android 8+ 通知渠道 + 点击打开应用；未授予通知权限时静默跳过。 */
object SmsNotifier {

    const val CHANNEL_ID = "incoming_sms"
    const val SCHEDULED_CHANNEL_ID = "scheduled_sms"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        createChannel(manager, CHANNEL_ID, "新短信", "收到新短信时的提醒", NotificationManager.IMPORTANCE_HIGH)
        createChannel(manager, SCHEDULED_CHANNEL_ID, "定时短信", "定时短信发送结果", NotificationManager.IMPORTANCE_DEFAULT)
    }

    private fun createChannel(
        manager: NotificationManager,
        id: String,
        name: String,
        description: String,
        importance: Int,
    ) {
        if (manager.getNotificationChannel(id) != null) return
        val channel = NotificationChannel(id, name, importance).apply {
            this.description = description
        }
        manager.createNotificationChannel(channel)
    }

    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.areNotificationsEnabled()
    }

    fun notifyIncoming(context: Context, address: String, body: String, timestamp: Long) {
        if (!canNotify(context)) return
        val settings = LocalRulesStore(context).load()
        if (!settings.notificationsEnabled) return
        val category = MessageClassifier.classify(address, body, null)
        // 广播里拿不到通讯录姓名，只按号码黑名单 / 关键字 / 服务号判断，避免「陌生号码」误伤联系人。
        if (settings.blockRules.match(address, body, null, category, checkUnknown = false) != null) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(context)
        val title = ConversationDisplay.title(address, null)
        val openIntent = Intent(context, MainActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentIntent = PendingIntent.getActivity(context, address.hashCode(), openIntent, flags)
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sms)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setWhen(timestamp)
            .setShowWhen(true)
            .setContentIntent(contentIntent)
            .build()
        try {
            manager.notify(address.hashCode(), notification)
        } catch (_: SecurityException) {
        }
    }

    /** 定时短信发送结果通知（成功 / 失败均提醒，不受「新短信通知」开关影响）。 */
    fun notifyScheduled(context: Context, title: String, text: String) {
        if (!canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentIntent = PendingIntent.getActivity(context, title.hashCode(), openIntent, flags)
        val notification = Notification.Builder(context, SCHEDULED_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sms)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis())
            .setContentIntent(contentIntent)
            .build()
        try {
            manager.notify(0x10000 + title.hashCode(), notification)
        } catch (_: SecurityException) {
        }
    }
}
