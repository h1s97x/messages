package com.zenkit.messages

import android.app.Application
import com.zenkit.messages.data.AppContainer
import com.zenkit.messages.receiver.SmsNotifier

class MessagesApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        SmsNotifier.ensureChannel(this)
    }
}
