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
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.SpeechCleaner
import com.example.controllers.JarvisBackgroundCoordinator
import com.example.model.AssistantLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

data class FloatingOverlayState(
    val isRunning: Boolean = false,
    val isExpanded: Boolean = false,
    val lastStatus: String = "Overlay inactive"
)

/**
 * Floating Neon JARVIS Overlay HUD (SYSTEM_ALERT_WINDOW) running as a foreground service.
 * Lets users speak, inspect other apps/coding editors via Vision/Accessibility, fix code errors,
 * launch websites/apps, and get rich notifications without leaving their active app.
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

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        coordinator = JarvisBackgroundCoordinator(this)
        createNotificationChannel()
        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.language = Locale.US
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, buildNotification("Tap Floating Orb anywhere on screen"))

        if (!Settings.canDrawOverlays(this)) {
            JarvisTaskNotifier.notifyAction(
                this,
                "Overlay Permission Needed",
                "Grant 'Display over other apps' in Android Settings to show the floating JARVIS Vision orb.",
                isError = true
            )
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        if (rootContainer == null) {
            attachFloatingHud()
        }
        _overlayState.value = FloatingOverlayState(
            isRunning = true,
            isExpanded = false,
            lastStatus = "Floating Vision & Voice Orb active over all apps"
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
            x = dp(18)
            y = dp(160)
        }
        layoutParams = params

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // 1. Draggable Neon Orb
        val orb = TextView(this).apply {
            text = "J"
            textSize = 20f
            setTextColor(Color.parseColor("#39FF14"))
            gravity = Gravity.CENTER
            width = dp(56)
            height = dp(56)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#EE08120D"))
                setStroke(dp(2), Color.parseColor("#39FF14"))
            }
            elevation = dp(8).toFloat()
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
                    if (!moved) togglePanelExpanded()
                    true
                }
                else -> false
            }
        }

        // 2. Expanded Neon Mini-HUD Panel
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
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(dp(300), LinearLayout.LayoutParams.WRAP_CONTENT)
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(Color.parseColor("#F2070D0A"))
                setStroke(dp(1), Color.parseColor("#00FFA3"))
            }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "JARVIS VISION HUD"
            textSize = 14f
            setTextColor(Color.parseColor("#39FF14"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val minBtn = makePillButton("Min", "#1A2B22", "#00FFA3") { togglePanelExpanded() }
        val stopBtn = makePillButton("Off", "#361118", "#FF4D6D") { stopSelfCleanly() }
        headerRow.addView(title)
        headerRow.addView(minBtn)
        headerRow.addView(stopBtn)
        panel.addView(headerRow)

        val statusScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(95)
            ).apply { topMargin = dp(8) }
        }
        val statusTv = TextView(this).apply {
            val accReady = JarvisAccessibilityService.isEnabled(this@JarvisFloatingOverlayService)
            text = if (accReady) {
                "Vision Accessibility READY. Tap Voice, See & Fix Code, or type any command."
            } else {
                "Accessibility Helper OFF — enable in Permission Center so JARVIS can read & paste code in other apps."
            }
            textSize = 12f
            setTextColor(Color.parseColor("#E2E8F0"))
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
            ).apply { topMargin = dp(8) }
        }
        val voiceBtn = makeActionBtn("Voice Cmd", "#39FF14", Color.BLACK) { startOverlayVoiceInput() }
        val fixBtn = makeActionBtn("Fix Code / Error", "#00FFA3", Color.BLACK) {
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
            ).apply { topMargin = dp(6) }
        }
        val explainBtn = makeActionBtn("See & Explain", "#132920", Color.parseColor("#00FFA3")) {
            runBackgroundCommand("Read what is visible on my screen and explain or answer clearly.")
        }
        val openMainBtn = makeActionBtn("Open JARVIS", "#132029", Color.WHITE) {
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
            ).apply { topMargin = dp(8) }
        }
        val et = EditText(this).apply {
            hint = "Open site, search, fix code..."
            setHintTextColor(Color.parseColor("#78909C"))
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#111B16"))
                setStroke(1, Color.parseColor("#2E6B4E"))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        commandInput = et
        val sendBtn = makePillButton("Go", "#39FF14", "#000000") {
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
            updateOverlayStatus("Microphone permission needed. Grant it in JARVIS Permission Center.")
            JarvisTaskNotifier.notifyAction(this, "Mic Permission Required", "Grant Microphone permission to use Voice Cmd from overlay.", isError = true)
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
                    updateOverlayStatus("Processing speech...")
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
        }
        runCatching { speechRecognizer?.startListening(intent) }
    }

    private fun runBackgroundCommand(command: String) {
        updateOverlayStatus("Working: \"$command\"...")
        // Briefly hide panel if reading screen context so JARVIS inspects the underlying app instead of its own overlay
        val wasExpanded = panelView?.visibility == View.VISIBLE
        if (wasExpanded) {
            panelView?.visibility = View.INVISIBLE
        }

        serviceScope.launch {
            val report = coordinator.executePromptWithVisionContext(
                rawCommand = command,
                language = AssistantLanguage.AUTO,
                includeScreenContext = true,
                postNotification = true
            )
            if (wasExpanded) {
                panelView?.visibility = View.VISIBLE
            }
            updateOverlayStatus("${report.title}\n${report.detail}")
            if (ttsReady && report.spokenReply.isNotBlank()) {
                val cleanSpeech = SpeechCleaner.forSpeech(report.spokenReply).take(500)
                tts?.speak(cleanSpeech, TextToSpeech.QUEUE_FLUSH, null, "overlay_tts")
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
            textSize = 11f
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
            textSize = 11f
            setTextColor(Color.parseColor(textHex))
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(6), dp(10), dp(6))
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
            .setContentTitle("JARVIS Vision Floating HUD")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop HUD", stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "JARVIS Floating Vision HUD",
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
