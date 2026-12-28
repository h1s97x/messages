package com.zenkit.messages

import android.app.Application
import com.zenkit.messages.data.AppContainer

class MessagesApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
