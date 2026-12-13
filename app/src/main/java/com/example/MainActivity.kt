package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.services.JarvisTaskNotifier
import com.example.services.JarvisVoiceForegroundService
import com.example.ui.JarvisApp
import com.example.ui.theme.JarvisV3Theme
import com.example.viewmodel.JarvisViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: JarvisViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        JarvisTaskNotifier.ensureChannel(this)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val prefs by viewModel.userPrefs.collectAsStateWithLifecycle()
            JarvisV3Theme(
                themeMode = prefs.themeMode,
                accentPreset = prefs.accentPreset
            ) {
                JarvisApp(viewModel = viewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.setAppInForeground(true)
    }

    override fun onStop() {
        viewModel.setAppInForeground(false)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(JarvisVoiceForegroundService.EXTRA_VOICE_TRIGGER, false)) {
            viewModel.startVoiceListening()
        }
        val openChat = intent.getBooleanExtra(JarvisTaskNotifier.EXTRA_OPEN_CHAT, false)
        val sessionId = intent.getLongExtra(JarvisTaskNotifier.EXTRA_SESSION_ID, 0L)
        if (openChat || sessionId > 0L) {
            viewModel.openConversationFromNotification(sessionId)
        }
    }
}
