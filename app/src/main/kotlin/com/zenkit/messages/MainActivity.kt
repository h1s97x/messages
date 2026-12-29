package com.zenkit.messages

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.zenkit.messages.domain.sms.SendToParser
import com.zenkit.messages.ui.MessagesApp
import com.zenkit.messages.ui.MessagesViewModel
import com.zenkit.messages.ui.theme.MessagesTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MessagesViewModel by viewModels {
        val container = (application as MessagesApplication).container
        MessagesViewModel.factory(container.messagesRepository, applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleSendIntent(intent)
        setContent {
            MessagesTheme {
                MessagesApp(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSendIntent(intent)
    }

    private fun handleSendIntent(intent: android.content.Intent?) {
        if (intent == null) return
        val extraBody = intent.getStringExtra(android.content.Intent.EXTRA_TEXT)
            ?: intent.getStringExtra("sms_body")
        val request = SendToParser.parse(intent.dataString, extraBody) ?: return
        viewModel.handleSendTo(request)
    }

    override fun onResume() {
        super.onResume()
        viewModel.onResume()
    }
}
