package com.zenkit.messages.data

import android.content.Context

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val messagesRepository: MessagesRepository = SystemMessagesRepository(appContext)
}
