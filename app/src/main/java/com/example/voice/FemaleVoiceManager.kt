package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.ai.SpeechCleaner
import com.example.model.AssistantLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

data class VoiceOptionItem(
    val name: String,
    val displayLabel: String,
    val localeTag: String,
    val isFemaleHeuristic: Boolean,
    val requiresNetwork: Boolean,
    val qualityScore: Int = 0
)

data class TtsEngineInfo(
    val packageName: String,
    val label: String
)

data class VoiceSelectionAdvice(
    val selectedVoiceName: String,
    val warningMessage: String? = null,
    val missingFemaleForLanguage: Boolean = false
)

data class FemaleVoiceUiState(
    val ttsReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
    val isMuted: Boolean = false,
    val liveAudioAmplitude: Float = 0f,
    val availableVoices: List<VoiceOptionItem> = emptyList(),
    val installedEngines: List<TtsEngineInfo> = emptyList(),
    val selectedVoiceName: String = "",
    val selectedLanguage: AssistantLanguage = AssistantLanguage.AUTO,
    val pitch: Float = 1.08f,
    val speed: Float = 1.00f,
    val volume: Float = 0.92f,
    val externalTtsProviderUrl: String = "",
    val aiNaturalVoiceEnabled: Boolean = true,
    val geminiVoicePersona: String = "Aoede",
    val isAiVoiceActive: Boolean = false,
    val lastVoiceEngineLabel: String = "Android Neural TTS",
    val voiceAvailabilityWarning: String? = null,
    val missingFemaleVoiceForLanguage: Boolean = false,
    val recognizerAvailable: Boolean = false,
    val isListening: Boolean = false,
    val continuousMode: Boolean = false,
    val partialTranscript: String = "",
    val rmsLevel: Float = 0f,
    val speechHistory: List<String> = emptyList(),
    val lastSpokenText: String = "",
    val errorMessage: String? = null
)

object VoiceCatalogAdvisor {
    private val FEMALE_HINTS = listOf(
        "female", "woman", "sfg", "tpf", "sfb", "iob", "gba", "ban", "hia",
        "karen", "samantha", "victoria", "moira", "tessa", "veena", "lekha",
        "heera", "kalpana", "neerja", "tanishaa", "nabanita", "swara",
        "bn-bd-x-ban", "bn-in-x-bnf", "bn-in-x-bna", "hi-in-x-hia",
        "en-us-x-sfg", "en-us-x-iob", "en-us-x-tpf", "en-gb-x-gba"
    )

    private val MALE_HINTS = listOf(
        "male", "man", "iom", "tpd", "sfg-m", "rjs", "daniel", "arthur",
        "prabhat", "bashkar", "madhur", "bn-bd-x-bdb", "hi-in-x-hid",
        "en-us-x-iom", "en-gb-x-rjs"
    )

    fun isFemaleVoiceDescriptor(name: String, features: Set<String> = emptySet()): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        val featLower = features.joinToString(" ").lowercase(Locale.ROOT)
        if ("female" in featLower) return true
        if ("male" in featLower && "female" !in featLower) return false
        if (FEMALE_HINTS.any { lower.contains(it) }) return true
        if (MALE_HINTS.any { lower.contains(it) }) return false
        return false
    }

    fun isExplicitlyMaleDescriptor(name: String, features: Set<String> = emptySet()): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        val featLower = features.joinToString(" ").lowercase(Locale.ROOT)
        if ("male" in featLower && "female" !in featLower) return true
        return MALE_HINTS.any { lower.contains(it) } && !FEMALE_HINTS.any { lower.contains(it) }
    }

    fun resolveBestFemaleVoice(
        voices: List<VoiceOptionItem>,
        language: AssistantLanguage,
        requestedVoiceName: String
    ): VoiceSelectionAdvice {
        val langCode = when (language) {
            AssistantLanguage.BENGALI -> "bn"
            AssistantLanguage.HINDI -> "hi"
            AssistantLanguage.ENGLISH, AssistantLanguage.AUTO -> "en"
        }

        if (requestedVoiceName.isNotBlank()) {
            val manual = voices.firstOrNull { it.name == requestedVoiceName }
            if (manual != null) {
                val warn = if (!manual.isFemaleHeuristic) {
                    "Selected voice (${manual.displayLabel}) could not be confirmed as a female voice."
                } else {
                    null
                }
                return VoiceSelectionAdvice(manual.name, warn, missingFemaleForLanguage = false)
            }
        }

        val matchingLang = voices
            .filter { it.localeTag.lowercase(Locale.ROOT).startsWith(langCode) }
            .sortedWith(
                compareByDescending<VoiceOptionItem> { it.isFemaleHeuristic }
                    .thenByDescending { it.qualityScore }
                    .thenByDescending { it.name.contains("network", ignoreCase = true) || it.requiresNetwork }
            )
        val langFemale = matchingLang.firstOrNull { it.isFemaleHeuristic }
        if (langFemale != null) {
            return VoiceSelectionAdvice(langFemale.name, null, missingFemaleForLanguage = false)
        }

        val langDisplay = when (langCode) {
            "bn" -> "Bengali"
            "hi" -> "Hindi"
            else -> "English"
        }

        // Check if any female English voice exists as fallback rather than switching to a male voice silently
        val neutralOrNonMale = matchingLang.firstOrNull { !isExplicitlyMaleDescriptor(it.name) }
        if (neutralOrNonMale != null) {
            return VoiceSelectionAdvice(
                selectedVoiceName = neutralOrNonMale.name,
                warningMessage = "$langDisplay female voice profile not clearly labeled on device; using ${neutralOrNonMale.displayLabel}. Install Google Speech female voice data if needed.",
                missingFemaleForLanguage = true
            )
        }

        val englishFemale = voices
            .filter { it.localeTag.lowercase(Locale.ROOT).startsWith("en") && it.isFemaleHeuristic }
            .maxByOrNull { it.qualityScore + if (it.requiresNetwork) 100 else 0 }
        if (matchingLang.isNotEmpty()) {
            return VoiceSelectionAdvice(
                selectedVoiceName = englishFemale?.name.orEmpty(),
                warningMessage = "No female $langDisplay voice is installed (only male voices detected). Refusing silent switch to male voice — tap Install Voice Data or use Gemini AI Natural Voice.",
                missingFemaleForLanguage = true
            )
        }

        return VoiceSelectionAdvice(
            selectedVoiceName = englishFemale?.name.orEmpty(),
            warningMessage = "No $langDisplay TTS voice pack is installed on this device. Install Google Speech voice data or add a Gemini API key for AI Natural Voice.",
            missingFemaleForLanguage = true
        )
    }

    fun computeNormalizedPcmRms(pcmBytes: ByteArray, length: Int, bitsPerSample: Int): Float {
        if (length <= 1) return 0f
        var sumSq = 0.0
        var count = 0
        if (bitsPerSample == 16) {
            var i = 0
            while (i + 1 < length) {
                val sample = ((pcmBytes[i + 1].toInt() shl 8) or (pcmBytes[i].toInt() and 0xFF)).toShort()
                val norm = sample / 32768.0
                sumSq += norm * norm
                count++
                i += 2
            }
        } else {
            for (i in 0 until length) {
                val sample = (pcmBytes[i].toInt() and 0xFF) - 128
                val norm = sample / 128.0
                sumSq += norm * norm
                count++
            }
        }
        if (count == 0) return 0f
        val rms = sqrt(sumSq / count)
        return (rms * 3.8).toFloat().coerceIn(0f, 1f)
    }
}

class FemaleVoiceManager(
    private val context: Context,
    private val onFinalTranscript: (String) -> Unit
) : TextToSpeech.OnInitListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val geminiTtsClient = GeminiNaturalTtsClient()
    @Volatile
    private var geminiApiKeys: List<String> = emptyList()
    @Volatile
    private var geminiTtsModelSlugs: List<String> = emptyList()
    @Volatile
    private var geminiTtsCooldownUntilMs: Long = 0L
    private var geminiKeyCursor: Int = 0
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var playbackJob: Job? = null
    private var activeAudioTrack: AudioTrack? = null
    private var activeMediaPlayer: MediaPlayer? = null
    private var rawVoices: List<Voice> = emptyList()

    private val _state = MutableStateFlow(
        FemaleVoiceUiState(
            recognizerAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        )
    )
    val state: StateFlow<FemaleVoiceUiState> = _state.asStateFlow()

    fun setGeminiVoiceConfig(
        apiKeys: List<String>,
        ttsModelSlugs: List<String> = emptyList(),
        enabled: Boolean,
        personaName: String
    ) {
        geminiApiKeys = apiKeys.map { it.trim() }.filter { it.isNotBlank() }
        geminiTtsModelSlugs = ttsModelSlugs.map { it.trim() }.filter { it.isNotBlank() }
        if (geminiApiKeys.isEmpty()) {
            geminiTtsCooldownUntilMs = 0L
        }
        val resolvedPersona = GeminiVoicePersona.fromName(personaName).voiceName
        val engineLabel = if (enabled && geminiApiKeys.isNotEmpty() && geminiTtsModelSlugs.isNotEmpty()) {
            "Gemini AI ($resolvedPersona)"
        } else {
            "Android Neural TTS"
        }
        _state.value = _state.value.copy(
            aiNaturalVoiceEnabled = enabled,
            geminiVoicePersona = resolvedPersona,
            lastVoiceEngineLabel = engineLabel
        )
    }

    @Volatile
    private var activeSynthUtteranceId: String? = null
    @Volatile
    private var activeSynthLatch: CountDownLatch? = null
    @Volatile
    private var activeSynthSucceeded: Boolean = false

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext, this)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    if (utteranceId?.startsWith("jarvis_direct_") == true) {
                        _state.value = _state.value.copy(
                            isSpeaking = true,
                            isPaused = false,
                            liveAudioAmplitude = 0.25f
                        )
                    }
                }

                override fun onDone(utteranceId: String?) {
                    if (utteranceId != null && utteranceId == activeSynthUtteranceId) {
                        activeSynthSucceeded = true
                        activeSynthLatch?.countDown()
                    } else if (utteranceId?.startsWith("jarvis_direct_") == true) {
                        onPlaybackFinished()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId != null && utteranceId == activeSynthUtteranceId) {
                        activeSynthSucceeded = false
                        activeSynthLatch?.countDown()
                    } else if (utteranceId?.startsWith("jarvis_direct_") == true) {
                        onPlaybackFinished()
                    }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    if (utteranceId != null && utteranceId == activeSynthUtteranceId) {
                        activeSynthSucceeded = false
                        activeSynthLatch?.countDown()
                    } else if (utteranceId?.startsWith("jarvis_direct_") == true) {
                        onPlaybackFinished()
                    }
                }
            })
            refreshVoices()
            _state.value = _state.value.copy(ttsReady = true)
            applyLanguageAndVoice(_state.value.selectedLanguage, _state.value.selectedVoiceName)
        } else {
            _state.value = _state.value.copy(
                ttsReady = false,
                voiceAvailabilityWarning = "Android Text-to-Speech engine failed to initialize on this device."
            )
        }
    }

    fun refreshVoices() {
        val engine = tts ?: return
        val voices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        val engines = runCatching {
            engine.engines.map { TtsEngineInfo(it.name, it.label) }
        }.getOrDefault(emptyList())

        rawVoices = voices
        val options = voices
            .filter { v ->
                val lang = v.locale.language.lowercase(Locale.ROOT)
                lang == "en" || lang == "bn" || lang == "hi"
            }
            .sortedWith(
                compareByDescending<Voice> { VoiceCatalogAdvisor.isFemaleVoiceDescriptor(it.name, it.features ?: emptySet()) }
                    .thenByDescending { it.quality }
                    .thenByDescending { it.isNetworkConnectionRequired }
                    .thenBy { it.locale.language }
                    .thenBy { it.name }
            )
            .map { v ->
                val female = VoiceCatalogAdvisor.isFemaleVoiceDescriptor(v.name, v.features ?: emptySet())
                val tag = v.locale.toLanguageTag()
                val neuralHint = if (v.isNetworkConnectionRequired || v.quality >= Voice.QUALITY_HIGH) " • Neural" else ""
                VoiceOptionItem(
                    name = v.name,
                    displayLabel = "${v.locale.displayLanguage} ($tag) - ${v.name.takeLast(12)}${if (female) " [Female]" else ""}$neuralHint",
                    localeTag = tag,
                    isFemaleHeuristic = female,
                    requiresNetwork = v.isNetworkConnectionRequired,
                    qualityScore = v.quality
                )
            }

        val advice = VoiceCatalogAdvisor.resolveBestFemaleVoice(
            voices = options,
            language = _state.value.selectedLanguage,
            requestedVoiceName = _state.value.selectedVoiceName
        )

        _state.value = _state.value.copy(
            availableVoices = options,
            installedEngines = engines,
            selectedVoiceName = advice.selectedVoiceName,
            voiceAvailabilityWarning = advice.warningMessage,
            missingFemaleVoiceForLanguage = advice.missingFemaleForLanguage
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
        val advice = VoiceCatalogAdvisor.resolveBestFemaleVoice(
            voices = _state.value.availableVoices,
            language = language,
            requestedVoiceName = voiceName
        )
        _state.value = _state.value.copy(
            selectedLanguage = language,
            selectedVoiceName = advice.selectedVoiceName,
            pitch = pitch.coerceIn(0.6f, 1.6f),
            speed = speed.coerceIn(0.6f, 1.8f),
            volume = volume.coerceIn(0f, 1f),
            externalTtsProviderUrl = externalProviderUrl.trim(),
            voiceAvailabilityWarning = if (_state.value.ttsReady) advice.warningMessage else _state.value.voiceAvailabilityWarning,
            missingFemaleVoiceForLanguage = if (_state.value.ttsReady) advice.missingFemaleForLanguage else false
        )
        applyLanguageAndVoice(language, advice.selectedVoiceName)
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
            ?: rawVoices
                .filter {
                    it.locale.language.equals(locale.language, ignoreCase = true) &&
                        VoiceCatalogAdvisor.isFemaleVoiceDescriptor(it.name, it.features ?: emptySet())
                }
                .maxByOrNull { it.quality + if (it.isNetworkConnectionRequired) 100 else 0 }
        if (match != null) {
            engine.voice = match
        }
        engine.setPitch(_state.value.pitch)
        engine.setSpeechRate(_state.value.speed)
    }

    fun toggleMute(): Boolean {
        val next = !_state.value.isMuted
        _state.value = _state.value.copy(isMuted = next)
        if (next) {
            stopSpeech()
        }
        return next
    }

    fun speak(text: String, interrupt: Boolean = true, preferCloudAiVoice: Boolean = true) {
        val clean = text.trim()
        if (clean.isBlank()) return
        _state.value = _state.value.copy(lastSpokenText = clean)
        if (_state.value.isMuted) return

        val extUrl = _state.value.externalTtsProviderUrl
        if (extUrl.isNotBlank()) {
            if (interrupt) stopAudioPlaybackOnly()
            playExternalTts(extUrl, clean)
            return
        }

        if (interrupt) {
            stopAudioPlaybackOnly()
            tts?.stop()
        }

        // Priority 1: Gemini AI Natural Neural Voice (when enabled, requested, key + TTS model exist, and not in 429 cooldown)
        val keys = geminiApiKeys
        val ttsModels = geminiTtsModelSlugs
        val now = System.currentTimeMillis()
        if (preferCloudAiVoice &&
            _state.value.aiNaturalVoiceEnabled &&
            keys.isNotEmpty() &&
            ttsModels.isNotEmpty() &&
            now >= geminiTtsCooldownUntilMs
        ) {
            val persona = _state.value.geminiVoicePersona
            playbackJob = scope.launch {
                val playedViaGemini = speakWithGeminiNaturalVoice(clean, keys, ttsModels, persona)
                if (!playedViaGemini && isActive) {
                    speakViaDeviceTtsInternal(clean)
                }
            }
            return
        }

        // Priority 2: Best Android Neural / High-Quality TTS voice
        playbackJob = scope.launch {
            speakViaDeviceTtsInternal(clean)
        }
    }

    private suspend fun speakWithGeminiNaturalVoice(
        cleanText: String,
        keys: List<String>,
        ttsModels: List<String>,
        persona: String
    ): Boolean {
        val chunks = SpeechCleaner.splitNaturalChunks(cleanText, maxChunkChars = 340)
        if (chunks.isEmpty() || ttsModels.isEmpty()) return false

        _state.value = _state.value.copy(
            isAiVoiceActive = true,
            lastVoiceEngineLabel = "Gemini AI ($persona)"
        )

        var anyPlayed = false
        for (index in chunks.indices) {
            val currentResult = withContext(Dispatchers.IO) {
                geminiTtsClient.synthesizePcm(
                    apiKeys = keys,
                    ttsModelSlugs = ttsModels,
                    text = chunks[index],
                    voiceName = persona,
                    startKeyIndex = geminiKeyCursor
                )
            }
            if (currentResult !is GeminiTtsResult.Success) {
                if (currentResult is GeminiTtsResult.Failure &&
                    (currentResult.statusCode == 429 || currentResult.statusCode == 403 || currentResult.statusCode == 404)
                ) {
                    geminiTtsCooldownUntilMs = System.currentTimeMillis() + 3L * 60_000L
                }
                if (!anyPlayed) {
                    _state.value = _state.value.copy(
                        isAiVoiceActive = false,
                        lastVoiceEngineLabel = "Android Neural TTS"
                    )
                    return false
                }
                break
            }

            geminiKeyCursor = (geminiKeyCursor + 1) % keys.size.coerceAtLeast(1)
            anyPlayed = true
            playRawPcmStream(
                pcmBytes = currentResult.pcmBytes,
                sampleRate = currentResult.sampleRate,
                isLastChunk = index == chunks.lastIndex
            )
        }

        if (anyPlayed) {
            onPlaybackFinished()
        }
        return anyPlayed
    }

    private suspend fun playRawPcmStream(
        pcmBytes: ByteArray,
        sampleRate: Int,
        isLastChunk: Boolean
    ) {
        withContext(Dispatchers.IO) {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            activeAudioTrack = track
            track.setVolume(_state.value.volume)
            runCatching {
                val speed = _state.value.speed.coerceIn(0.65f, 1.75f)
                if (speed != 1.0f) {
                    track.playbackParams = PlaybackParams().setSpeed(speed)
                }
            }
            track.play()

            scope.launch(Dispatchers.Main.immediate) {
                _state.value = _state.value.copy(isSpeaking = true, isPaused = false, errorMessage = null)
            }

            val chunkSize = 2400
            var offset = 0
            while (offset < pcmBytes.size && isActive) {
                if (_state.value.isPaused) {
                    delay(60L)
                    continue
                }
                val toWrite = minOf(chunkSize, pcmBytes.size - offset)
                val slice = pcmBytes.copyOfRange(offset, offset + toWrite)
                val rms = VoiceCatalogAdvisor.computeNormalizedPcmRms(slice, toWrite, 16)
                _state.value = _state.value.copy(liveAudioAmplitude = rms)
                track.write(slice, 0, toWrite)
                offset += toWrite
            }

            if (isLastChunk) {
                runCatching { delay(90L) }
            }
            runCatching {
                track.stop()
                track.release()
            }
            if (activeAudioTrack == track) activeAudioTrack = null
        }
    }

    private suspend fun speakViaDeviceTtsInternal(clean: String) {
        if (!_state.value.ttsReady) return
        val engine = tts ?: return
        applyLanguageAndVoice(_state.value.selectedLanguage, _state.value.selectedVoiceName)
        _state.value = _state.value.copy(
            isAiVoiceActive = false,
            lastVoiceEngineLabel = "Android Neural TTS"
        )

        val wavFile = File(context.cacheDir, "jarvis_utt_${System.currentTimeMillis()}.wav")
        val synthesized = withContext(Dispatchers.IO) {
            synthesizeToWavFile(engine, clean, wavFile)
        }
        if (synthesized && wavFile.exists() && wavFile.length() > 64L) {
            playWavWithRealAmplitude(wavFile)
            wavFile.delete()
        } else {
            wavFile.delete()
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, _state.value.volume)
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
            }
            engine.speak(clean, TextToSpeech.QUEUE_FLUSH, params, "jarvis_direct_${System.currentTimeMillis()}")
        }
    }

    private fun synthesizeToWavFile(engine: TextToSpeech, text: String, outFile: File): Boolean {
        val uttId = "synth_${System.currentTimeMillis()}"
        val latch = CountDownLatch(1)
        activeSynthSucceeded = false
        activeSynthUtteranceId = uttId
        activeSynthLatch = latch
        val res = engine.synthesizeToFile(text, Bundle(), outFile, uttId)
        if (res != TextToSpeech.SUCCESS) {
            activeSynthUtteranceId = null
            activeSynthLatch = null
            return false
        }
        latch.await(12, TimeUnit.SECONDS)
        val ok = activeSynthSucceeded
        activeSynthUtteranceId = null
        activeSynthLatch = null
        return ok
    }

    private suspend fun playWavWithRealAmplitude(wavFile: File) {
        withContext(Dispatchers.IO) {
            val bytes = runCatching { wavFile.readBytes() }.getOrNull() ?: return@withContext
            val header = parseWavHeader(bytes) ?: return@withContext
            val channelConfig = if (header.channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
            val encoding = if (header.bitsPerSample == 8) AudioFormat.ENCODING_PCM_8BIT else AudioFormat.ENCODING_PCM_16BIT
            val minBuf = AudioTrack.getMinBufferSize(header.sampleRate, channelConfig, encoding).coerceAtLeast(2048)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(header.sampleRate)
                        .setChannelMask(channelConfig)
                        .setEncoding(encoding)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            activeAudioTrack = track
            track.setVolume(_state.value.volume)
            track.play()

            scope.launch(Dispatchers.Main.immediate) {
                _state.value = _state.value.copy(isSpeaking = true, isPaused = false)
            }

            val chunkSize = 2048
            var offset = header.dataOffset
            while (offset < bytes.size && isActive) {
                if (_state.value.isPaused) {
                    delay(60L)
                    continue
                }
                val toWrite = minOf(chunkSize, bytes.size - offset)
                val slice = bytes.copyOfRange(offset, offset + toWrite)
                val rms = VoiceCatalogAdvisor.computeNormalizedPcmRms(slice, toWrite, header.bitsPerSample)
                _state.value = _state.value.copy(liveAudioAmplitude = rms)
                track.write(slice, 0, toWrite)
                offset += toWrite
            }

            runCatching {
                track.stop()
                track.release()
            }
            if (activeAudioTrack == track) activeAudioTrack = null
        }
        onPlaybackFinished()
    }

    private fun playExternalTts(endpointUrl: String, text: String) {
        playbackJob = scope.launch {
            val audioFile = File(context.cacheDir, "jarvis_ext_${System.currentTimeMillis()}.audio")
            val downloaded = withContext(Dispatchers.IO) {
                runCatching {
                    val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 15_000
                        readTimeout = 25_000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    }
                    val body = JSONObject()
                        .put("text", text)
                        .put("voice", "female")
                        .put("language", _state.value.selectedLanguage.bcp47)
                        .put("speed", _state.value.speed.toDouble())
                        .toString()
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                        it.write(body)
                        it.flush()
                    }
                    if (conn.responseCode in 200..299) {
                        conn.inputStream.use { input ->
                            audioFile.outputStream().use { out -> input.copyTo(out) }
                        }
                        conn.disconnect()
                        audioFile.length() > 64L
                    } else {
                        conn.disconnect()
                        false
                    }
                }.getOrDefault(false)
            }

            if (downloaded) {
                _state.value = _state.value.copy(isSpeaking = true, isPaused = false, liveAudioAmplitude = 0.35f)
                val mp = MediaPlayer().apply {
                    setDataSource(audioFile.absolutePath)
                    setVolume(_state.value.volume, _state.value.volume)
                    prepare()
                    setOnCompletionListener {
                        it.release()
                        activeMediaPlayer = null
                        audioFile.delete()
                        onPlaybackFinished()
                    }
                    start()
                }
                activeMediaPlayer = mp
            } else {
                audioFile.delete()
                _state.value = _state.value.copy(
                    errorMessage = "External TTS endpoint unreachable. Falling back to device voice."
                )
                // Retry locally with external URL temporarily bypassed
                val engine = tts
                if (engine != null && _state.value.ttsReady) {
                    val params = Bundle().apply {
                        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, _state.value.volume)
                    }
                    engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "jarvis_direct_${System.currentTimeMillis()}")
                }
            }
        }
    }

    fun previewSelectedVoice() {
        val sample = when (_state.value.selectedLanguage) {
            AssistantLanguage.BENGALI -> "নমস্কার, আমি জার্ভিস। আপনার সকল কাজে সাহায্য করতে আমি প্রস্তুত।"
            AssistantLanguage.HINDI -> "नमस्ते, मैं जार्विस हूँ। आपकी सहायता के लिए हमेशा तैयार हूँ।"
            else -> "Hello. I am JARVIS, your personal AI assistant. Systems are ready."
        }
        speak(sample, interrupt = true)
    }

    fun pauseSpeech() {
        if (!_state.value.isSpeaking) return
        runCatching { activeAudioTrack?.pause() }
        runCatching { if (activeMediaPlayer?.isPlaying == true) activeMediaPlayer?.pause() }
        if (activeAudioTrack == null && activeMediaPlayer == null) {
            tts?.stop()
        }
        _state.value = _state.value.copy(
            isPaused = true,
            isSpeaking = false,
            liveAudioAmplitude = 0f
        )
    }

    fun resumeSpeech() {
        if (!_state.value.isPaused) return
        val track = activeAudioTrack
        val mp = activeMediaPlayer
        when {
            track != null -> {
                runCatching { track.play() }
                _state.value = _state.value.copy(isPaused = false, isSpeaking = true)
            }
            mp != null -> {
                runCatching { mp.start() }
                _state.value = _state.value.copy(isPaused = false, isSpeaking = true)
            }
            _state.value.lastSpokenText.isNotBlank() -> {
                speak(_state.value.lastSpokenText, interrupt = true)
            }
        }
    }

    fun stopSpeech() {
        stopAudioPlaybackOnly()
        tts?.stop()
        _state.value = _state.value.copy(
            isSpeaking = false,
            isPaused = false,
            liveAudioAmplitude = 0f
        )
    }

    fun pauseOrStopSpeech() {
        if (_state.value.isSpeaking) pauseSpeech() else stopSpeech()
    }

    fun replayLastSpeech() {
        val last = _state.value.lastSpokenText
        if (last.isNotBlank()) {
            speak(last, interrupt = true)
        }
    }

    fun openInstallVoiceData(): Boolean {
        return runCatching {
            context.startActivity(
                Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            )
            true
        }.getOrDefault(false)
    }

    fun openTtsEngineSettings(): Boolean {
        return runCatching {
            context.startActivity(
                Intent("com.android.settings.TTS_SETTINGS").apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            )
            true
        }.getOrDefault(false)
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
        if (_state.value.isSpeaking) {
            stopSpeech()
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
                    SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap mic to try again."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
                    else -> "Voice input error ($error)."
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
        runCatching { recognizer.startListening(intent) }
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

    private fun stopAudioPlaybackOnly() {
        playbackJob?.cancel()
        playbackJob = null
        runCatching {
            activeAudioTrack?.stop()
            activeAudioTrack?.release()
        }
        activeAudioTrack = null
        runCatching {
            activeMediaPlayer?.stop()
            activeMediaPlayer?.release()
        }
        activeMediaPlayer = null
    }

    private fun onPlaybackFinished() {
        scope.launch {
            _state.value = _state.value.copy(
                isSpeaking = false,
                isPaused = false,
                liveAudioAmplitude = 0f
            )
            if (_state.value.continuousMode) {
                delay(320L)
                if (_state.value.continuousMode && !_state.value.isSpeaking) {
                    startListening()
                }
            }
        }
    }

    private data class WavHeader(
        val sampleRate: Int,
        val channels: Int,
        val bitsPerSample: Int,
        val dataOffset: Int
    )

    private fun parseWavHeader(bytes: ByteArray): WavHeader? {
        if (bytes.size < 44) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val channels = buf.getShort(22).toInt().coerceIn(1, 2)
        val sampleRate = buf.getInt(24).coerceIn(8000, 48000)
        val bitsPerSample = buf.getShort(34).toInt().let { if (it == 8) 8 else 16 }
        var pos = 12
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkLen = buf.getInt(pos + 4)
            if (id == "data") {
                return WavHeader(sampleRate, channels, bitsPerSample, pos + 8)
            }
            pos += 8 + chunkLen.coerceAtLeast(0)
        }
        return WavHeader(sampleRate, channels, bitsPerSample, 44)
    }

    fun release() {
        stopListening()
        stopAudioPlaybackOnly()
        tts?.stop()
        tts?.shutdown()
        tts = null
        scope.cancel()
    }
}
