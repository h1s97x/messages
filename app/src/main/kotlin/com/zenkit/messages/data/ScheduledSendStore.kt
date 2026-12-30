package com.zenkit.messages.data

import android.content.Context
import com.zenkit.messages.domain.schedule.ScheduledMessage
import com.zenkit.messages.domain.schedule.ScheduledMessagesCodec

/** 待发送定时短信的本地持久化（与应用设置共用 SharedPreferences）。 */
class ScheduledSendStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(LocalRulesStore.PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<ScheduledMessage> =
        ScheduledMessagesCodec.decode(prefs.getString(KEY_SCHEDULED, null))

    fun save(items: List<ScheduledMessage>) {
        prefs.edit().putString(KEY_SCHEDULED, ScheduledMessagesCodec.encode(items)).apply()
    }

    companion object {
        const val KEY_SCHEDULED = "scheduled_messages"
    }
}
