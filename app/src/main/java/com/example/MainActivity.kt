package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.configureAppCheck
import com.example.services.JarvisVoiceForegroundService
import com.example.ui.JarvisApp
import com.example.ui.theme.JarvisV3Theme
import com.example.viewmodel.JarvisViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: JarvisViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureAppCheck(this, intent)
        enableEdgeToEdge()
        handleVoiceTriggerIntent(intent)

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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleVoiceTriggerIntent(intent)
    }

    private fun handleVoiceTriggerIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(JarvisVoiceForegroundService.EXTRA_VOICE_TRIGGER, false) == true) {
            viewModel.startVoiceListening()
        }
    }
}
