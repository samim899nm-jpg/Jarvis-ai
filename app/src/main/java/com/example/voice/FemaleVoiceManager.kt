package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.model.AssistantLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

data class VoiceOptionItem(
    val name: String,
    val displayLabel: String,
    val localeTag: String,
    val isFemaleHeuristic: Boolean,
    val requiresNetwork: Boolean
)

data class FemaleVoiceUiState(
    val ttsReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
    val liveLipSyncLevel: Float = 0f,
    val availableVoices: List<VoiceOptionItem> = emptyList(),
    val selectedVoiceName: String = "",
    val selectedLanguage: AssistantLanguage = AssistantLanguage.ENGLISH,
    val pitch: Float = 1.08f,
    val speed: Float = 1.00f,
    val volume: Float = 0.90f,
    val externalTtsProviderUrl: String = "",
    val recognizerAvailable: Boolean = false,
    val isListening: Boolean = false,
    val continuousMode: Boolean = false,
    val partialTranscript: String = "",
    val rmsLevel: Float = 0f,
    val speechHistory: List<String> = emptyList(),
    val errorMessage: String? = null
)

class FemaleVoiceManager(
    private val context: Context,
    private val onFinalTranscript: (String) -> Unit
) : TextToSpeech.OnInitListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var lipSyncJob: Job? = null
    private var lastSpokenText: String = ""
    private var rawVoices: List<Voice> = emptyList()

    private val _state = MutableStateFlow(
        FemaleVoiceUiState(
            recognizerAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        )
    )
    val state: StateFlow<FemaleVoiceUiState> = _state.asStateFlow()

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    startLipSyncEnvelope()
                }

                override fun onDone(utteranceId: String?) {
                    stopLipSyncEnvelope()
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    stopLipSyncEnvelope()
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    stopLipSyncEnvelope()
                }
            })
            refreshVoices()
            _state.value = _state.value.copy(ttsReady = true)
            applyLanguageAndVoice(_state.value.selectedLanguage, _state.value.selectedVoiceName)
        }
    }

    fun refreshVoices() {
        val engine = tts ?: return
        val voices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        rawVoices = voices
        val options = voices
            .filter { v ->
                val lang = v.locale.language.lowercase(Locale.ROOT)
                lang == "en" || lang == "bn" || lang == "hi"
            }
            .sortedWith(
                compareByDescending<Voice> { isFemaleVoice(it) }
                    .thenBy { it.locale.language }
                    .thenBy { it.name }
            )
            .map { v ->
                val female = isFemaleVoice(v)
                val tag = v.locale.toLanguageTag()
                VoiceOptionItem(
                    name = v.name,
                    displayLabel = "${v.locale.displayLanguage} (${tag}) - ${v.name.takeLast(14)}${if (female) " [Female]" else ""}",
                    localeTag = tag,
                    isFemaleHeuristic = female,
                    requiresNetwork = v.isNetworkConnectionRequired
                )
            }
        val defaultPick = if (_state.value.selectedVoiceName.isBlank()) {
            options.firstOrNull { it.isFemaleHeuristic && it.localeTag.startsWith("en") }?.name
                ?: options.firstOrNull()?.name.orEmpty()
        } else {
            _state.value.selectedVoiceName
        }
        _state.value = _state.value.copy(
            availableVoices = options,
            selectedVoiceName = defaultPick
        )
    }

    fun setVoiceSettings(
        language: AssistantLanguage = _state.value.selectedLanguage,
        voiceName: String = _state.value.selectedVoiceName,
        pitch: Float = _state.value.pitch,
        speed: Float = _state.value.speed,
        volume: Float = _state.value.volume,
        externalProviderUrl: String = _state.value.externalTtsProviderUrl
    ) {
        _state.value = _state.value.copy(
            selectedLanguage = language,
            selectedVoiceName = voiceName,
            pitch = pitch.coerceIn(0.6f, 1.6f),
            speed = speed.coerceIn(0.6f, 1.6f),
            volume = volume.coerceIn(0f, 1f),
            externalTtsProviderUrl = externalProviderUrl
        )
        applyLanguageAndVoice(language, voiceName)
    }

    private fun applyLanguageAndVoice(language: AssistantLanguage, voiceName: String) {
        val engine = tts ?: return
        val locale = when (language) {
            AssistantLanguage.BENGALI -> Locale("bn", "BD")
            AssistantLanguage.HINDI -> Locale("hi", "IN")
            else -> Locale.US
        }
        engine.language = locale
        val match = rawVoices.firstOrNull { it.name == voiceName }
            ?: rawVoices.firstOrNull {
                it.locale.language.equals(locale.language, ignoreCase = true) && isFemaleVoice(it)
            }
        if (match != null) {
            engine.voice = match
        }
        engine.setPitch(_state.value.pitch)
        engine.setSpeechRate(_state.value.speed)
    }

    fun speak(text: String, interrupt: Boolean = true) {
        if (text.isBlank()) return
        lastSpokenText = text
        if (!_state.value.ttsReady) return
        val engine = tts ?: return
        applyLanguageAndVoice(_state.value.selectedLanguage, _state.value.selectedVoiceName)
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, _state.value.volume)
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
        }
        val mode = if (interrupt) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        engine.speak(text, mode, params, "jarvis_utt_${System.currentTimeMillis()}")
    }

    fun previewSelectedVoice() {
        val sample = when (_state.value.selectedLanguage) {
            AssistantLanguage.BENGALI -> "নমস্কার, আমি জার্ভিস। আপনার সকল কাজে সাহায্য করতে আমি প্রস্তুত।"
            AssistantLanguage.HINDI -> "नमस्ते, मैं जार्विस हूँ। आपकी सहायता के लिए हमेशा तैयार हूँ।"
            else -> "Good day. I am JARVIS, your personal AI assistant. All systems are online."
        }
        speak(sample, interrupt = true)
    }

    fun pauseOrStopSpeech() {
        tts?.stop()
        _state.value = _state.value.copy(
            isSpeaking = false,
            isPaused = lastSpokenText.isNotBlank(),
            liveLipSyncLevel = 0f
        )
        lipSyncJob?.cancel()
    }

    fun replayLastSpeech() {
        if (lastSpokenText.isNotBlank()) {
            _state.value = _state.value.copy(isPaused = false)
            speak(lastSpokenText, interrupt = true)
        }
    }

    fun setContinuousMode(enabled: Boolean) {
        _state.value = _state.value.copy(continuousMode = enabled)
    }

    fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = _state.value.copy(
                recognizerAvailable = false,
                isListening = false,
                errorMessage = "Speech recognition service is unavailable on this device."
            )
            return
        }
        // Voice interruption: pause TTS immediately when user speaks
        if (_state.value.isSpeaking) {
            pauseOrStopSpeech()
        }
        stopListening()

        val recognizer = SpeechRecognizer.createSpeechRecognizer(context).also {
            speechRecognizer = it
        }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.value = _state.value.copy(
                    isListening = true,
                    partialTranscript = "",
                    errorMessage = null
                )
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _state.value = _state.value.copy(rmsLevel = normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _state.value = _state.value.copy(isListening = false, rmsLevel = 0f)
            }

            override fun onError(error: Int) {
                val msg = when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                    SpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized. Try again."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
                    else -> "Speech error ($error)."
                }
                _state.value = _state.value.copy(
                    isListening = false,
                    rmsLevel = 0f,
                    errorMessage = msg
                )
            }

            override fun onResults(results: Bundle?) {
                val transcript = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                    .trim()
                val updatedHistory = if (transcript.isNotBlank()) {
                    (listOf(transcript) + _state.value.speechHistory).take(25)
                } else {
                    _state.value.speechHistory
                }
                _state.value = _state.value.copy(
                    isListening = false,
                    rmsLevel = 0f,
                    partialTranscript = transcript,
                    speechHistory = updatedHistory,
                    errorMessage = if (transcript.isBlank()) "No speech recognized." else null
                )
                if (transcript.isNotBlank()) {
                    onFinalTranscript(transcript)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (partial.isNotBlank()) {
                    _state.value = _state.value.copy(partialTranscript = partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val langTag = _state.value.selectedLanguage.bcp47
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (_state.value.selectedLanguage != AssistantLanguage.AUTO) {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
            }
        }
        recognizer.startListening(intent)
    }

    fun stopListening() {
        speechRecognizer?.runCatching {
            stopListening()
            destroy()
        }
        speechRecognizer = null
        _state.value = _state.value.copy(isListening = false, rmsLevel = 0f)
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    private fun startLipSyncEnvelope() {
        lipSyncJob?.cancel()
        _state.value = _state.value.copy(isSpeaking = true, isPaused = false)
        lipSyncJob = scope.launch {
            var tick = 0f
            while (true) {
                val cadence = abs(sin(tick * 3.1f)) * 0.65f + abs(sin(tick * 7.4f)) * 0.35f
                _state.value = _state.value.copy(liveLipSyncLevel = cadence.coerceIn(0.12f, 1f))
                tick += 0.14f
                delay(45L)
            }
        }
    }

    private fun stopLipSyncEnvelope() {
        lipSyncJob?.cancel()
        _state.value = _state.value.copy(isSpeaking = false, liveLipSyncLevel = 0f)
        if (_state.value.continuousMode) {
            scope.launch {
                delay(350L)
                if (_state.value.continuousMode && !_state.value.isSpeaking) {
                    startListening()
                }
            }
        }
    }

    private fun isFemaleVoice(voice: Voice): Boolean {
        val n = voice.name.lowercase(Locale.ROOT)
        val femaleHints = listOf(
            "female", "woman", "sfg", "tpf", "sfb", "iob", "gba", "karen", "samantha",
            "victoria", "moira", "tessa", "veena", "lekha", "heera", "kalpana",
            "bn-bd-x-ban", "hi-in-x-hia", "en-us-x-sfg", "en-us-x-iob"
        )
        return femaleHints.any { n.contains(it) }
    }

    fun release() {
        stopListening()
        lipSyncJob?.cancel()
        tts?.stop()
        tts?.shutdown()
        tts = null
        scope.cancel()
    }
}
