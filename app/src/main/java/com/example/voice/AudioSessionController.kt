package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

enum class ActiveMicOwner {
    NONE,
    CHAT_MIC,
    VOICE_ASSISTANT,
    AI_CALL,
    FLOATING_OVERLAY
}

/**
 * Coordinates Android AudioFocus and exclusive microphone ownership across
 * Chat Voice Input, Voice Assistant, AI Call mode, and Floating Assistant
 * so two SpeechRecognizers never collide or leak audio focus.
 */
object AudioSessionController {

    private val _activeOwner = MutableStateFlow(ActiveMicOwner.NONE)
    val activeOwner: StateFlow<ActiveMicOwner> = _activeOwner.asStateFlow()

    private val stopHandlers = ConcurrentHashMap<ActiveMicOwner, () -> Unit>()
    private var focusRequest: AudioFocusRequest? = null

    fun registerStopHandler(owner: ActiveMicOwner, onStop: () -> Unit) {
        stopHandlers[owner] = onStop
    }

    fun unregisterStopHandler(owner: ActiveMicOwner) {
        stopHandlers.remove(owner)
    }

    @Synchronized
    fun claimMicSession(context: Context, owner: ActiveMicOwner): Boolean {
        val previous = _activeOwner.value
        if (previous != ActiveMicOwner.NONE && previous != owner) {
            runCatching { stopHandlers[previous]?.invoke() }
        }
        _activeOwner.value = owner
        requestAssistantAudioFocus(context)
        return true
    }

    @Synchronized
    fun releaseMicSession(context: Context, owner: ActiveMicOwner) {
        if (_activeOwner.value == owner) {
            _activeOwner.value = ActiveMicOwner.NONE
            abandonAssistantAudioFocus(context)
        }
    }

    @Synchronized
    fun forceStopAll(context: Context) {
        val current = _activeOwner.value
        if (current != ActiveMicOwner.NONE) {
            runCatching { stopHandlers[current]?.invoke() }
        }
        _activeOwner.value = ActiveMicOwner.NONE
        abandonAssistantAudioFocus(context)
    }

    private fun requestAssistantAudioFocus(context: Context) {
        val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAcceptsDelayedFocusGain(false)
                .build()
                .also { focusRequest = it }
            runCatching { am.requestAudioFocus(req) }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        }
    }

    private fun abandonAssistantAudioFocus(context: Context) {
        val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { req -> runCatching { am.abandonAudioFocusRequest(req) } }
        } else {
            @Suppress("DEPRECATION")
            runCatching { am.abandonAudioFocus(null) }
        }
    }
}
