package com.zenkit.messages.data

import android.content.Context
import com.zenkit.messages.domain.settings.MessagesSettings
import com.zenkit.messages.domain.settings.MessagesSettingsCodec

/** 应用私有设置的读写入口，供 ViewModel 与广播接收器 / 通知共用。 */
class LocalRulesStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): MessagesSettings =
        MessagesSettingsCodec.decode(prefs.getString(KEY_SETTINGS, null))

    fun save(settings: MessagesSettings) {
        prefs.edit().putString(KEY_SETTINGS, MessagesSettingsCodec.encode(settings)).apply()
    }

    companion object {
        const val PREFS_NAME = "messages_prefs"
        const val KEY_SETTINGS = "messages_settings"
        const val KEY_CATEGORY_OVERRIDES = "category_overrides"
        const val KEY_TRASH = "recently_deleted"
        const val KEY_AUTO_DELETE_DAY = "last_auto_delete_day"
    }
}
