package com.example.services

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.SpeechCleaner
import com.example.controllers.JarvisBackgroundCoordinator
import com.example.data.local.JarvisDatabase
import com.example.data.local.JarvisUserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.model.AssistantLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.util.Locale

data class VoiceForegroundServiceState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isListeningNow: Boolean = false,
    val statusText: String = "Always Listen inactive",
    val triggerCount: Int = 0
)

class JarvisVoiceForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var prefsRepo: UserPreferencesRepository
    private lateinit var coordinator: JarvisBackgroundCoordinator
    private lateinit var db: JarvisDatabase

    private var latestPrefs = JarvisUserPreferences()
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isBusyProcessing = false
    private var micAlertSent = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefsRepo = UserPreferencesRepository(this)
        coordinator = JarvisBackgroundCoordinator(this)
        db = JarvisDatabase.getInstance(this)
        createNotificationChannel()

        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) applyTtsLocale(latestPrefs)
        }

        serviceScope.launch {
            prefsRepo.preferences.collect { prefs ->
                latestPrefs = prefs
                if (ttsReady) applyTtsLocale(prefs)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                val keepPref = intent.getBooleanExtra(EXTRA_KEEP_PREF, false)
                if (!keepPref) {
                    serviceScope.launch(Dispatchers.IO) {
                        runCatching { prefsRepo.setAlwaysListenEnabled(false) }
                    }
                }
                stopRecognizer()
                _serviceState.value = VoiceForegroundServiceState(
                    isRunning = false,
                    isPaused = false,
                    isListeningNow = false,
                    statusText = "Always Listen stopped"
                )
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                val cur = _serviceState.value
                val nextPaused = !cur.isPaused
                if (nextPaused) {
                    stopRecognizer()
                }
                _serviceState.value = cur.copy(
                    isRunning = true,
                    isPaused = nextPaused,
                    isListeningNow = false,
                    statusText = if (nextPaused) "Always Listen paused" else "Always Listen active"
                )
                promoteForeground(_serviceState.value)
                if (!nextPaused) {
                    scheduleNextListenCycle(250L)
                }
            }
            ACTION_LISTEN_TRIGGER -> {
                val cur = _serviceState.value
                _serviceState.value = cur.copy(
                    isRunning = true,
                    isPaused = false,
                    statusText = "Listening for voice command...",
                    triggerCount = cur.triggerCount + 1
                )
                promoteForeground(_serviceState.value)
                scheduleNextListenCycle(100L)
            }
            else -> {
                micAlertSent = false
                _serviceState.value = _serviceState.value.copy(
                    isRunning = true,
                    isPaused = false,
                    statusText = "Always Listen active"
                )
                promoteForeground(_serviceState.value)
                scheduleNextListenCycle(250L)
            }
        }
        return START_STICKY
    }

    private fun promoteForeground(state: VoiceForegroundServiceState) {
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val locked = km?.isKeyguardLocked == true

        val types = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (hasMic && !locked) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (hasMic) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(state), types)
        }
    }

    private fun scheduleNextListenCycle(delayMs: Long) {
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({ startBackgroundRecognizer() }, delayMs)
    }

    private fun startBackgroundRecognizer() {
        val state = _serviceState.value
        if (!state.isRunning || state.isPaused || isBusyProcessing) return

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            updateBlockedState(
                title = "Always Listen Blocked: Microphone Off",
                body = "Grant Microphone permission so Jarvis can listen in the background.",
                fixIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                fixLabel = "Grant Mic"
            )
            return
        }

        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km?.isKeyguardLocked == true) {
            updateBlockedState(
                title = "Always Listen Paused While Locked",
                body = "Android pauses background microphone capture while the screen is locked. Unlock your device to resume.",
                fixIntent = null,
                fixLabel = "Open Jarvis"
            )
            scheduleNextListenCycle(8_000L)
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            updateBlockedState(
                title = "Speech Recognizer Unavailable",
                body = "No speech recognition service is installed on this device.",
                fixIntent = null,
                fixLabel = "Open Jarvis"
            )
            return
        }

        stopRecognizer()
        runCatching {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        micAlertSent = false
                        _serviceState.value = _serviceState.value.copy(
                            isListeningNow = true,
                            statusText = "Listening in background..."
                        )
                        promoteForeground(_serviceState.value)
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        _serviceState.value = _serviceState.value.copy(isListeningNow = false)
                    }

                    override fun onError(error: Int) {
                        _serviceState.value = _serviceState.value.copy(isListeningNow = false)
                        when (error) {
                            SpeechRecognizer.ERROR_AUDIO,
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                                updateBlockedState(
                                    title = "Microphone Busy or Unavailable",
                                    body = "Another app is currently using the microphone or audio input is blocked.",
                                    fixIntent = null,
                                    fixLabel = "Check Jarvis"
                                )
                                scheduleNextListenCycle(5_000L)
                            }
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                updateBlockedState(
                                    title = "Microphone Permission Revoked",
                                    body = "Re-enable Microphone permission in Settings for Always Listen.",
                                    fixIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", packageName, null)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    },
                                    fixLabel = "Open App Settings"
                                )
                            }
                            else -> {
                                // Silence or timeout -> resume gently without spamming notifications
                                scheduleNextListenCycle(1_200L)
                            }
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        _serviceState.value = _serviceState.value.copy(isListeningNow = false)
                        val transcript = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()?.trim().orEmpty()
                        if (transcript.isNotBlank()) {
                            handleSpokenTranscript(transcript)
                        } else {
                            scheduleNextListenCycle(1_000L)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val recIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                val lang = when {
                    latestPrefs.phoneticBanglaModeEnabled -> "en-US"
                    latestPrefs.autoVoiceSpeechEnabled || latestPrefs.language == AssistantLanguage.AUTO -> Locale.getDefault().toLanguageTag()
                    else -> latestPrefs.language.bcp47
                }
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            }
            speechRecognizer?.startListening(recIntent)
        }.onFailure {
            scheduleNextListenCycle(4_000L)
        }
    }

    private fun handleSpokenTranscript(transcript: String) {
        isBusyProcessing = true
        _serviceState.value = _serviceState.value.copy(statusText = "Processing: \"${transcript.take(36)}\"")
        promoteForeground(_serviceState.value)

        serviceScope.launch {
            try {
                val activeSessionId = db.conversationDao().observeSessions().firstOrNull()
                    ?.firstOrNull()?.id ?: System.currentTimeMillis()
                val report = coordinator.executePromptWithVisionContext(
                    rawCommand = transcript,
                    language = latestPrefs.language,
                    includeScreenContext = true,
                    postNotification = true,
                    persistSessionId = activeSessionId,
                    isAppForeground = false
                )
                if (ttsReady && latestPrefs.voiceResponsesEnabled && report.spokenReply.isNotBlank()) {
                    val clean = SpeechCleaner.forSpeech(report.spokenReply).take(500)
                    val params = Bundle().apply {
                        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, latestPrefs.voiceVolume)
                    }
                    tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, params, "always_listen_tts")
                    delay(1_800L)
                }
                _serviceState.value = _serviceState.value.copy(statusText = "Always Listen active")
                promoteForeground(_serviceState.value)
            } finally {
                isBusyProcessing = false
                if (_serviceState.value.isRunning && !_serviceState.value.isPaused) {
                    scheduleNextListenCycle(1_200L)
                }
            }
        }
    }

    private fun updateBlockedState(
        title: String,
        body: String,
        fixIntent: Intent?,
        fixLabel: String
    ) {
        _serviceState.value = _serviceState.value.copy(
            isListeningNow = false,
            statusText = title
        )
        promoteForeground(_serviceState.value)
        if (!micAlertSent) {
            micAlertSent = true
            JarvisTaskNotifier.notifyMicBlockedAlert(
                context = this,
                title = title,
                body = body,
                fixIntent = fixIntent,
                fixLabel = fixLabel
            )
        }
    }

    private fun stopRecognizer() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    private fun applyTtsLocale(prefs: JarvisUserPreferences) {
        val locale = when {
            prefs.phoneticBanglaModeEnabled || prefs.language == AssistantLanguage.BENGALI -> Locale("bn", "BD")
            prefs.language == AssistantLanguage.HINDI -> Locale("hi", "IN")
            else -> Locale.US
        }
        runCatching {
            tts?.language = locale
            tts?.setPitch(prefs.voicePitch)
            tts?.setSpeechRate(prefs.voiceSpeed)
        }
    }

    override fun onDestroy() {
        stopRecognizer()
        runCatching { tts?.shutdown() }
        serviceScope.cancel()
        _serviceState.value = _serviceState.value.copy(
            isRunning = false,
            isListeningNow = false,
            statusText = "Always Listen stopped"
        )
        super.onDestroy()
    }

    private fun buildNotification(state: VoiceForegroundServiceState): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val listenIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, JarvisVoiceForegroundService::class.java).setAction(ACTION_LISTEN_TRIGGER),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pauseIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, JarvisVoiceForegroundService::class.java).setAction(ACTION_PAUSE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, JarvisVoiceForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Jarvis Always Listen")
            .setContentText(state.statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Listen Now", listenIntent)
            .addAction(0, if (state.isPaused) "Resume" else "Pause", pauseIntent)
            .addAction(0, "Stop Listening", stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Jarvis Always Listen",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent foreground notification while Always Listen is enabled"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "jarvis_voice_fg_channel"
        private const val NOTIFICATION_ID = 4102

        const val ACTION_START = "com.example.action.VOICE_FG_START"
        const val ACTION_PAUSE = "com.example.action.VOICE_FG_PAUSE"
        const val ACTION_STOP = "com.example.action.VOICE_FG_STOP"
        const val ACTION_LISTEN_TRIGGER = "com.example.action.VOICE_FG_LISTEN"
        const val EXTRA_VOICE_TRIGGER = "extra_voice_trigger"
        const val EXTRA_KEEP_PREF = "extra_keep_pref"

        private val _serviceState = MutableStateFlow(VoiceForegroundServiceState())
        val serviceState: StateFlow<VoiceForegroundServiceState> = _serviceState.asStateFlow()

        fun startService(context: Context) {
            val intent = Intent(context, JarvisVoiceForegroundService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context, keepPref: Boolean = false) {
            val intent = Intent(context, JarvisVoiceForegroundService::class.java).apply {
                action = ACTION_STOP
                putExtra(EXTRA_KEEP_PREF, keepPref)
            }
            runCatching { context.startService(intent) }
        }
    }
}

