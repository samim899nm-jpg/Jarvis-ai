package com.example.services

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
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
import com.example.voice.VoiceCatalogAdvisor
import com.example.voice.VoiceOptionItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.util.Locale

data class FloatingOverlayState(
    val isRunning: Boolean = false,
    val isExpanded: Boolean = false,
    val lastStatus: String = "Overlay inactive"
)

/**
 * Floating JARVIS AI V3.0 Overlay Orb & Assistant Card (SYSTEM_ALERT_WINDOW).
 * Uses sleek Graphite + Emerald V3.0 styling, persists dragged (x, y) coordinates via
 * UserPreferencesRepository (BUG-08), and configures TextToSpeech with the user's
 * saved female voice and language preferences.
 */
class JarvisFloatingOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var rootContainer: LinearLayout? = null
    private var orbView: TextView? = null
    private var panelView: LinearLayout? = null
    private var statusTextView: TextView? = null
    private var commandInput: EditText? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var coordinator: JarvisBackgroundCoordinator
    private lateinit var prefsRepo: UserPreferencesRepository
    private lateinit var db: JarvisDatabase
    private var latestPrefs: JarvisUserPreferences = JarvisUserPreferences()
    private var hasRestoredOverlayPos = false
    private var activeCommandJob: Job? = null
    private var lastCommandText: String = ""
    private var retryOverlayBtn: TextView? = null
    private var stopCommandBtn: TextView? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        coordinator = JarvisBackgroundCoordinator(this)
        prefsRepo = UserPreferencesRepository(this)
        db = JarvisDatabase.getInstance(this)
        createNotificationChannel()

        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                applySavedFemaleTts(latestPrefs)
            }
        }

        serviceScope.launch {
            prefsRepo.preferences.collect { prefs ->
                latestPrefs = prefs
                if (ttsReady) {
                    applySavedFemaleTts(prefs)
                }
                if (!hasRestoredOverlayPos) {
                    hasRestoredOverlayPos = true
                    applySavedOverlayPosition(prefs.overlayX, prefs.overlayY)
                }
            }
        }
    }

    private fun applySavedOverlayPosition(savedX: Int, savedY: Int) {
        val wm = windowManager ?: return
        val container = rootContainer ?: return
        val params = layoutParams ?: return
        params.x = savedX
        params.y = savedY
        runCatching { wm.updateViewLayout(container, params) }
    }

    private fun applySavedFemaleTts(prefs: JarvisUserPreferences) {
        val engine = tts ?: return
        val locale = when (prefs.language) {
            AssistantLanguage.BENGALI -> Locale("bn", "BD")
            AssistantLanguage.HINDI -> Locale("hi", "IN")
            else -> Locale.US
        }
        engine.language = locale
        engine.setPitch(prefs.voicePitch)
        engine.setSpeechRate(prefs.voiceSpeed)

        val voices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        if (voices.isEmpty()) return

        val options = voices.map { v ->
            val female = VoiceCatalogAdvisor.isFemaleVoiceDescriptor(v.name, v.features ?: emptySet())
            VoiceOptionItem(
                name = v.name,
                displayLabel = v.name,
                localeTag = v.locale.toLanguageTag(),
                isFemaleHeuristic = female,
                requiresNetwork = v.isNetworkConnectionRequired
            )
        }
        val advice = VoiceCatalogAdvisor.resolveBestFemaleVoice(
            voices = options,
            language = prefs.language,
            requestedVoiceName = prefs.voiceName
        )
        val matched = voices.firstOrNull { it.name == advice.selectedVoiceName }
            ?: voices.firstOrNull {
                it.locale.language.equals(locale.language, ignoreCase = true) &&
                    VoiceCatalogAdvisor.isFemaleVoiceDescriptor(it.name, it.features ?: emptySet())
            }
        if (matched != null) {
            engine.voice = matched
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val fgsTypes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (hasMic) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasMic) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification("Tap Floating Orb anywhere on screen"),
                fgsTypes
            )
        }

        if (!Settings.canDrawOverlays(this)) {
            updateOverlayStatus("Grant 'Display over other apps' in Android Settings to show the floating orb.")
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        if (rootContainer == null) {
            attachFloatingHud()
        }
        _overlayState.value = FloatingOverlayState(
            isRunning = true,
            isExpanded = false,
            lastStatus = "Floating JARVIS AI Orb active over all apps"
        )
        return START_STICKY
    }

    private fun attachFloatingHud() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val wm = windowManager ?: return

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = latestPrefs.overlayX
            y = latestPrefs.overlayY
        }
        layoutParams = params

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // V3.0 Sleek Circular Emerald & Graphite Orb
        val orb = TextView(this).apply {
            text = "J"
            textSize = 19f
            setTextColor(Color.parseColor("#34D399"))
            gravity = Gravity.CENTER
            width = dp(56)
            height = dp(56)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#F0111417"),
                    Color.parseColor("#F0060708")
                )
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(2), Color.parseColor("#10B981"))
            }
            elevation = dp(10).toFloat()
        }

        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        orb.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (kotlin.math.abs(dx) > 10 || kotlin.math.abs(dy) > 10) moved = true
                    params.x = initX + dx
                    params.y = initY + dy
                    runCatching { wm.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        togglePanelExpanded()
                    } else {
                        val finalX = params.x
                        val finalY = params.y
                        serviceScope.launch {
                            prefsRepo.saveOverlayPosition(finalX, finalY)
                        }
                    }
                    true
                }
                else -> false
            }
        }

        // V3.0 Graphite Floating Card
        val panel = buildExpandedPanel()
        panel.visibility = View.GONE

        container.addView(orb)
        container.addView(panel)
        rootContainer = container
        orbView = orb
        panelView = panel

        runCatching { wm.addView(container, params) }
    }

    private fun buildExpandedPanel(): LinearLayout {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(dp(308), LinearLayout.LayoutParams.WRAP_CONTENT)
            background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(Color.parseColor("#F50D1013"))
                setStroke(dp(1), Color.parseColor("#232A31"))
            }
            elevation = dp(12).toFloat()
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "JARVIS Assistant"
            textSize = 14f
            setTextColor(Color.parseColor("#F3F6F8"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val minBtn = makePillButton("Min", "#191E23", "#9CA8B4") { togglePanelExpanded() }
        val stopCmd = makePillButton("Stop", "#2A1215", "#FBBF24") {
            coordinator.stopAutomation()
            activeCommandJob?.cancel()
            activeCommandJob = null
            stopCommandBtn?.visibility = View.GONE
            updateOverlayStatus("Stopped.")
        }.apply { visibility = View.GONE }
        stopCommandBtn = stopCmd
        val retryBtn = makePillButton("Retry", "#103224", "#34D399") {
            if (lastCommandText.isNotBlank()) runBackgroundCommand(lastCommandText)
        }.apply { visibility = View.GONE }
        retryOverlayBtn = retryBtn
        val closeBtn = makePillButton("Close", "#2A1215", "#EF4444") { stopSelfCleanly() }
        headerRow.addView(title)
        headerRow.addView(stopCmd)
        headerRow.addView(retryBtn)
        headerRow.addView(minBtn)
        headerRow.addView(closeBtn)
        panel.addView(headerRow)

        val statusScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(96)
            ).apply { topMargin = dp(10) }
        }
        val statusTv = TextView(this).apply {
            val accReady = JarvisAccessibilityService.isEnabled(this@JarvisFloatingOverlayService)
            text = if (accReady) {
                "Screen assistant ready. Speak, inspect visible content, or ask to fix code errors."
            } else {
                "Accessibility Helper is off — enable it in Device Hub to inspect screen text across apps."
            }
            textSize = 12.5f
            setTextColor(Color.parseColor("#9CA8B4"))
        }
        statusTextView = statusTv
        statusScroll.addView(statusTv)
        panel.addView(statusScroll)

        // Quick Action Row 1: Voice + Fix Code
        val actionsRow1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        val voiceBtn = makeActionBtn("Voice", "#10B981", Color.parseColor("#031A11")) { startOverlayVoiceInput() }
        val fixBtn = makeActionBtn("Fix Code", "#22D3EE", Color.parseColor("#031A11")) {
            runBackgroundCommand("Inspect visible code or error on screen, fix it cleanly, and return the complete corrected code.")
        }
        actionsRow1.addView(voiceBtn)
        actionsRow1.addView(fixBtn)
        panel.addView(actionsRow1)

        // Quick Action Row 2: Explain Screen + Open App
        val actionsRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        val explainBtn = makeActionBtn("Explain Screen", "#191E23", Color.parseColor("#34D399")) {
            runBackgroundCommand("Read what is visible on my screen and explain or answer clearly.")
        }
        val openMainBtn = makeActionBtn("Open App", "#191E23", Color.parseColor("#F3F6F8")) {
            togglePanelExpanded()
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
            )
        }
        actionsRow2.addView(explainBtn)
        actionsRow2.addView(openMainBtn)
        panel.addView(actionsRow2)

        // Command Input Row
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        val et = EditText(this).apply {
            hint = "Ask JARVIS..."
            setHintTextColor(Color.parseColor("#6B7785"))
            setTextColor(Color.parseColor("#F3F6F8"))
            textSize = 13f
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#111417"))
                setStroke(1, Color.parseColor("#323C46"))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        commandInput = et
        val sendBtn = makePillButton("Send", "#10B981", "#031A11") {
            val txt = et.text?.toString()?.trim().orEmpty()
            if (txt.isNotBlank()) {
                et.setText("")
                runBackgroundCommand(txt)
            }
        }
        inputRow.addView(et)
        inputRow.addView(sendBtn)
        panel.addView(inputRow)

        return panel
    }

    private fun togglePanelExpanded() {
        val wm = windowManager ?: return
        val container = rootContainer ?: return
        val params = layoutParams ?: return
        val panel = panelView ?: return
        val orb = orbView ?: return

        val willExpand = panel.visibility != View.VISIBLE
        if (willExpand) {
            panel.visibility = View.VISIBLE
            orb.visibility = View.GONE
            params.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            panel.visibility = View.GONE
            orb.visibility = View.VISIBLE
            params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        runCatching { wm.updateViewLayout(container, params) }
        _overlayState.value = _overlayState.value.copy(isExpanded = willExpand)
    }

    private fun startOverlayVoiceInput() {
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            updateOverlayStatus("Microphone permission required. Grant it inside JARVIS.")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            updateOverlayStatus("Speech recognition service unavailable on this device.")
            return
        }

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    updateOverlayStatus("Listening...")
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    updateOverlayStatus("Thinking...")
                }
                override fun onError(error: Int) {
                    updateOverlayStatus("Mic error ($error). Try speaking again or type below.")
                }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (text.isNotBlank()) {
                        runBackgroundCommand(text)
                    } else {
                        updateOverlayStatus("Didn't catch that. Try again.")
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!partial.isNullOrBlank()) {
                        updateOverlayStatus("Hearing: \"$partial\"")
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (latestPrefs.language != AssistantLanguage.AUTO) {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, latestPrefs.language.bcp47)
            }
        }
        runCatching { speechRecognizer?.startListening(intent) }
    }

    private fun runBackgroundCommand(command: String) {
        lastCommandText = command
        activeCommandJob?.cancel()
        retryOverlayBtn?.visibility = View.GONE
        stopCommandBtn?.visibility = View.VISIBLE
        updateOverlayStatus("Working: \"$command\"...")
        val wasExpanded = panelView?.visibility == View.VISIBLE
        if (wasExpanded) {
            panelView?.visibility = View.INVISIBLE
        }

        activeCommandJob = serviceScope.launch {
            val activeSessionId = runCatching {
                db.conversationDao().observeSessions().firstOrNull()?.firstOrNull()?.id
            }.getOrNull() ?: System.currentTimeMillis()
            val report = coordinator.executePromptWithVisionContext(
                rawCommand = command,
                language = latestPrefs.language,
                includeScreenContext = true,
                postNotification = true,
                persistSessionId = activeSessionId,
                isAppForeground = false
            )
            stopCommandBtn?.visibility = View.GONE
            retryOverlayBtn?.visibility = if (report.isError) View.VISIBLE else View.GONE
            if (wasExpanded) {
                panelView?.visibility = View.VISIBLE
            }
            updateOverlayStatus("${report.title}\n${report.detail}")
            if (ttsReady && latestPrefs.voiceResponsesEnabled && report.spokenReply.isNotBlank()) {
                val cleanSpeech = SpeechCleaner.forSpeech(report.spokenReply).take(500)
                val params = Bundle().apply {
                    putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, latestPrefs.voiceVolume)
                }
                tts?.speak(cleanSpeech, TextToSpeech.QUEUE_FLUSH, params, "overlay_tts")
            }
        }
    }

    private fun updateOverlayStatus(msg: String) {
        statusTextView?.text = msg
        _overlayState.value = _overlayState.value.copy(lastStatus = msg)
    }

    private fun stopSelfCleanly() {
        runCatching {
            rootContainer?.let { windowManager?.removeView(it) }
        }
        rootContainer = null
        speechRecognizer?.destroy()
        speechRecognizer = null
        _overlayState.value = FloatingOverlayState(isRunning = false, isExpanded = false, lastStatus = "Overlay stopped")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        runCatching {
            rootContainer?.let { windowManager?.removeView(it) }
        }
        rootContainer = null
        speechRecognizer?.destroy()
        tts?.shutdown()
        serviceScope.cancel()
        _overlayState.value = FloatingOverlayState(isRunning = false, isExpanded = false, lastStatus = "Overlay stopped")
        super.onDestroy()
    }

    private fun makeActionBtn(label: String, bgHex: String, textColor: Int, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 11.5f
            setTextColor(textColor)
            isAllCaps = false
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor(bgHex))
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makePillButton(label: String, bgHex: String, textHex: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 11.5f
            setTextColor(Color.parseColor(textHex))
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(50).toFloat()
                setColor(Color.parseColor(bgHex))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(6) }
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics
    ).toInt()

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            9,
            Intent(this, JarvisFloatingOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("JARVIS V3.0 Floating Assistant")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "JARVIS Floating Assistant",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        }
    }

    companion object {
        private const val CHANNEL_ID = "jarvis_overlay_fg_channel"
        private const val NOTIFICATION_ID = 4118
        const val ACTION_START = "com.example.action.OVERLAY_START"
        const val ACTION_STOP = "com.example.action.OVERLAY_STOP"

        private val _overlayState = MutableStateFlow(FloatingOverlayState())
        val overlayState: StateFlow<FloatingOverlayState> = _overlayState.asStateFlow()

        fun startOverlay(context: Context) {
            val intent = Intent(context, JarvisFloatingOverlayService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopOverlay(context: Context) {
            val intent = Intent(context, JarvisFloatingOverlayService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
