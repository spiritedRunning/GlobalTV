package com.globaltv.signaldesk

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.globaltv.signaldesk.theme.SignalDeskTheme
import com.globaltv.signaldesk.ui.SignalDeskScreen
import com.globaltv.signaldesk.ui.SignalDeskViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: SignalDeskViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel.handleDeepLink(intent?.data)
        setContent {
            SignalDeskTheme {
                SignalDeskScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleDeepLink(intent.data)
    }
}
