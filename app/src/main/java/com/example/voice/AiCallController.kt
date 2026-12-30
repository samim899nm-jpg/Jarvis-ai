package com.example.voice

import android.content.Context
import android.os.SystemClock
import com.example.model.CallState
import com.example.model.VoiceGenderProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CallTranscriptTurn(
    val id: Long,
    val speaker: String, // "user" | "assistant" | "system"
    val text: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AiCallUiState(
    val callState: CallState = CallState.IDLE,
    val sessionId: Long = 0L,
    val callStartedAtMs: Long = 0L,
    val elapsedSeconds: Long = 0L,
    val isMuted: Boolean = false,
    val speakerphoneOn: Boolean = true,
    val hasGreetedInSession: Boolean = false,
    val partialUserTranscript: String = "",
    val activeAssistantCaption: String = "",
    val transcriptTurns: List<CallTranscriptTurn> = emptyList(),
    val statusDetail: String = "Tap Start Call to begin a real-time voice conversation."
)

/**
 * Deterministic, tap-debounced AI Call State Machine:
 * IDLE -> CONNECTING -> SPEAKING (single greeting per session) -> LISTENING -> THINKING -> SPEAKING ... -> ENDING -> IDLE
 * Guarantees zero repeated greetings, zero duplicate listeners, and clean cancellation on End Call.
 */
class AiCallController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val voiceManager: FemaleVoiceManager,
    private val onProcessUserTurn: suspend (userText: String, onStreamDelta: (String) -> Unit) -> String
) {
    private val _state = MutableStateFlow(AiCallUiState())
    val state: StateFlow<AiCallUiState> = _state.asStateFlow()

    private var lastActionElapsedMs: Long = -10_000L
    private var timerJob: Job? = null
    private var turnJob: Job? = null
    private var activeSessionToken: Long = 0L

    init {
        AudioSessionController.registerStopHandler(ActiveMicOwner.AI_CALL) {
            if (_state.value.callState != CallState.IDLE) {
                endCall()
            }
        }
    }

    @Synchronized
    fun startCall(userName: String, gender: VoiceGenderProfile) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastActionElapsedMs < 550L) return
        if (_state.value.callState != CallState.IDLE) return
        lastActionElapsedMs = now

        val token = System.currentTimeMillis()
        activeSessionToken = token
        AudioSessionController.claimMicSession(context, ActiveMicOwner.AI_CALL)

        _state.value = AiCallUiState(
            callState = CallState.CONNECTING,
            sessionId = token,
            callStartedAtMs = token,
            elapsedSeconds = 0L,
            isMuted = false,
            speakerphoneOn = true,
            hasGreetedInSession = false,
            statusDetail = "Connecting live voice session..."
        )

        timerJob?.cancel()
        timerJob = scope.launch {
            while (activeSessionToken == token && _state.value.callState != CallState.IDLE) {
                val secs = ((System.currentTimeMillis() - token) / 1000L).coerceAtLeast(0L)
                _state.value = _state.value.copy(elapsedSeconds = secs)
                delay(1000L)
            }
        }

        // Speak strictly ONE greeting for this session, then transition to LISTENING
        val personaTitle = if (gender == VoiceGenderProfile.MALE) "JARVIS Orion" else "JARVIS Aria"
        val cleanUser = userName.trim().ifBlank { "there" }
        val greeting = "Hi $cleanUser, $personaTitle is connected and listening. How can I help you today?"

        _state.value = _state.value.copy(
            callState = CallState.SPEAKING,
            hasGreetedInSession = true,
            activeAssistantCaption = greeting,
            transcriptTurns = listOf(CallTranscriptTurn(id = token, speaker = "assistant", text = greeting)),
            statusDetail = "Connected • Speaking"
        )

        voiceManager.setContinuousMode(false)
        voiceManager.onSpeechCompletedCallback = {
            if (activeSessionToken == token &&
                _state.value.callState == CallState.SPEAKING &&
                !_state.value.isMuted
            ) {
                beginListeningTurn(token)
            }
        }
        voiceManager.onSpeechFailedCallback = { reason ->
            if (activeSessionToken == token && _state.value.callState == CallState.LISTENING) {
                _state.value = _state.value.copy(statusDetail = "$reason • Tap mic to speak")
            }
        }
        voiceManager.speak(greeting, interrupt = true)
    }

    fun beginListeningTurn(expectedToken: Long = activeSessionToken) {
        if (activeSessionToken != expectedToken || _state.value.callState == CallState.IDLE || _state.value.callState == CallState.ENDING) {
            return
        }
        if (_state.value.isMuted) {
            _state.value = _state.value.copy(statusDetail = "Microphone muted")
            return
        }
        voiceManager.stopSpeech()
        _state.value = _state.value.copy(
            callState = CallState.LISTENING,
            partialUserTranscript = "",
            statusDetail = "Listening..."
        )
        voiceManager.startListening(owner = ActiveMicOwner.AI_CALL)
    }

    fun submitRecognizedUserTurn(userText: String) {
        val token = activeSessionToken
        if (token == 0L || _state.value.callState == CallState.IDLE || _state.value.callState == CallState.ENDING) {
            return
        }
        val clean = userText.trim()
        if (clean.isBlank()) return

        val turnsAfterUser = _state.value.transcriptTurns + CallTranscriptTurn(
            id = System.currentTimeMillis(),
            speaker = "user",
            text = clean
        )
        _state.value = _state.value.copy(
            callState = CallState.THINKING,
            partialUserTranscript = "",
            transcriptTurns = turnsAfterUser,
            activeAssistantCaption = "",
            statusDetail = "Thinking..."
        )

        turnJob?.cancel()
        turnJob = scope.launch {
            val reply = runCatching {
                onProcessUserTurn(clean) { partial ->
                    if (activeSessionToken == token && _state.value.callState == CallState.THINKING) {
                        _state.value = _state.value.copy(activeAssistantCaption = partial)
                    }
                }
            }.getOrElse { err ->
                "I encountered a connection issue: ${err.localizedMessage ?: "please try again"}."
            }

            if (activeSessionToken != token || _state.value.callState == CallState.IDLE || _state.value.callState == CallState.ENDING) {
                return@launch
            }

            val updatedTurns = _state.value.transcriptTurns + CallTranscriptTurn(
                id = System.currentTimeMillis(),
                speaker = "assistant",
                text = reply
            )
            _state.value = _state.value.copy(
                callState = CallState.SPEAKING,
                activeAssistantCaption = reply,
                transcriptTurns = updatedTurns,
                statusDetail = "Speaking..."
            )
            voiceManager.speak(reply, interrupt = true)
        }
    }

    fun toggleMute() {
        if (_state.value.callState == CallState.IDLE) return
        val nextMuted = !_state.value.isMuted
        _state.value = _state.value.copy(
            isMuted = nextMuted,
            statusDetail = if (nextMuted) "Microphone muted" else "Microphone unmuted"
        )
        if (nextMuted) {
            voiceManager.stopListening()
        } else if (_state.value.callState == CallState.LISTENING || _state.value.callState == CallState.SPEAKING) {
            if (!voiceManager.state.value.isSpeaking) {
                beginListeningTurn(activeSessionToken)
            }
        }
    }

    fun updateLivePartialTranscript(partial: String) {
        if (_state.value.callState == CallState.LISTENING) {
            _state.value = _state.value.copy(partialUserTranscript = partial)
        }
    }

    @Synchronized
    fun endCall() {
        val now = SystemClock.elapsedRealtime()
        if (_state.value.callState == CallState.IDLE) return
        lastActionElapsedMs = now

        activeSessionToken = 0L
        timerJob?.cancel()
        timerJob = null
        turnJob?.cancel()
        turnJob = null

        _state.value = _state.value.copy(callState = CallState.ENDING, statusDetail = "Ending call...")
        voiceManager.onSpeechCompletedCallback = null
        voiceManager.onSpeechFailedCallback = null
        voiceManager.stopListening()
        voiceManager.stopSpeech()
        AudioSessionController.releaseMicSession(context, ActiveMicOwner.AI_CALL)

        _state.value = AiCallUiState(
            callState = CallState.IDLE,
            statusDetail = "Call ended cleanly."
        )
    }

    fun release() {
        AudioSessionController.unregisterStopHandler(ActiveMicOwner.AI_CALL)
        endCall()
    }
}
