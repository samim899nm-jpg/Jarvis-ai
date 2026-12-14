package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.example.ai.PhoneticBanglaTransliterator
import com.example.model.AssistantLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class ChatInputMicState(
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val errorMessage: String? = null
)

/**
 * Dedicated speech recognizer strictly for the inline Chat-input microphone button.
 * Completely isolated from [FemaleVoiceManager] and the Voice-mode Orb so recording in Chat
 * never opens the Voice screen or animates the Voice Orb.
 */
class ChatInputVoiceHelper(
    private val context: Context,
    private val onTranscriptReady: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow(ChatInputMicState())
    val state: StateFlow<ChatInputMicState> = _state.asStateFlow()

    fun startListening(
        language: AssistantLanguage,
        phoneticBanglaEnabled: Boolean,
        autoVoiceSpeechEnabled: Boolean
    ) {
        val hasMic = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            _state.value = ChatInputMicState(
                isListening = false,
                errorMessage = "Microphone permission needed for chat voice input. Allow it in Permissions."
            )
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _state.value = ChatInputMicState(
                isListening = false,
                errorMessage = "Speech recognition service is not available on this device."
            )
            return
        }

        mainHandler.post {
            runCatching {
                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            _state.value = ChatInputMicState(isListening = true)
                        }
                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() {
                            _state.value = _state.value.copy(isListening = false)
                        }
                        override fun onError(error: Int) {
                            val msg = when (error) {
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                                    "Microphone permission required for chat voice input."
                                SpeechRecognizer.ERROR_NO_MATCH,
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                                    "Didn't hear anything. Tap the chat mic and speak clearly."
                                SpeechRecognizer.ERROR_AUDIO,
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                                    "Microphone is busy right now. Try again."
                                else -> "Voice input stopped (code $error). Try again."
                            }
                            _state.value = ChatInputMicState(
                                isListening = false,
                                partialTranscript = "",
                                errorMessage = msg
                            )
                        }
                        override fun onResults(results: Bundle?) {
                            val raw = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()?.trim().orEmpty()
                            _state.value = ChatInputMicState(isListening = false)
                            if (raw.isNotBlank()) {
                                val resolved = if (phoneticBanglaEnabled && PhoneticBanglaTransliterator.containsLatinLetters(raw)) {
                                    PhoneticBanglaTransliterator.transliterateBanglishToBangla(raw)
                                } else {
                                    raw
                                }
                                onTranscriptReady(resolved)
                            }
                        }
                        override fun onPartialResults(partialResults: Bundle?) {
                            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()?.trim().orEmpty()
                            if (partial.isNotBlank()) {
                                _state.value = _state.value.copy(partialTranscript = partial)
                            }
                        }
                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    val tag = when {
                        phoneticBanglaEnabled -> "en-US"
                        autoVoiceSpeechEnabled || language == AssistantLanguage.AUTO -> Locale.getDefault().toLanguageTag()
                        else -> language.bcp47
                    }
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
                }
                speechRecognizer?.startListening(intent)
            }.onFailure {
                _state.value = ChatInputMicState(
                    isListening = false,
                    errorMessage = "Could not start chat microphone."
                )
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            runCatching { speechRecognizer?.stopListening() }
            _state.value = _state.value.copy(isListening = false)
        }
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    fun release() {
        mainHandler.post {
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = null
        }
    }
}
