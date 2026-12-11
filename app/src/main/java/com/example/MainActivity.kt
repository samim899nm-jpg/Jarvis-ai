package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.services.JarvisVoiceForegroundService
import com.example.ui.JarvisApp
import com.example.ui.theme.JarvisTheme
import com.example.viewmodel.JarvisViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: JarvisViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleVoiceTriggerIntent(intent)
        setContent {
            val prefs by viewModel.userPrefs.collectAsStateWithLifecycle()
            val rotatedId by viewModel.rotatedThemeId.collectAsStateWithLifecycle()
            val activeTheme = viewModel.resolveActiveTheme(prefs, rotatedId)
            JarvisTheme(themeSpec = activeTheme) {
                JarvisApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleVoiceTriggerIntent(intent)
    }

    private fun handleVoiceTriggerIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(JarvisVoiceForegroundService.EXTRA_VOICE_TRIGGER, false) == true) {
            viewModel.startVoiceListening()
        }
    }
}
