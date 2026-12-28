package com.zenkit.messages

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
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
        setContent {
            MessagesTheme {
                MessagesApp(viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onResume()
    }
}
