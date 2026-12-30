package com.example.services

import android.Manifest
import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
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
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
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
import com.example.model.VoiceGenderProfile
import com.example.voice.ActiveMicOwner
import com.example.voice.AudioSessionController
import com.example.voice.VoiceCatalogAdvisor
import com.example.voice.VoiceOptionItem
import kotlinx.coroutines.CancellationException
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
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class FloatingOverlayState(
    val isRunning: Boolean = false,
    val isExpanded: Boolean = false,
    val lastStatus: String = "Overlay inactive"
)

private enum class OrbVisualMode {
    IDLE,
    LISTENING,
    WORKING,
    ERROR
}

/**
 * Floating JARVIS 5 Holographic Mesh Orb & Assistant Card (SYSTEM_ALERT_WINDOW).
 * Uses animated 3D wireframe lattice mesh glow, safe Android 14+ foreground-service fallback,
 * clamped screen coordinates so neither the orb nor the expanded panel ever clips off-screen,
 * and persistent (x, y) coordinates via UserPreferencesRepository.
 */
class JarvisFloatingOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var rootContainer: LinearLayout? = null
    private var orbContainer: FrameLayout? = null
    private var glowHaloView: View? = null
    private var orbRingView: HolographicMeshOrbView? = null
    private var orbCoreView: TextView? = null
    private var glowAnimator: ValueAnimator? = null
    private var panelView: LinearLayout? = null
    private var statusTextView: TextView? = null
    private var commandInput: EditText? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListeningVoice = false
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
    private var accSetupBtn: Button? = null

    private var collapsedX: Int = 24
    private var collapsedY: Int = 220

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        coordinator = JarvisBackgroundCoordinator(this)
        prefsRepo = UserPreferencesRepository(this)
        db = JarvisDatabase.getInstance(this)
        createNotificationChannel()
        AudioSessionController.registerStopHandler(ActiveMicOwner.FLOATING_OVERLAY) {
            runCatching { speechRecognizer?.stopListening() }
            isListeningVoice = false
        }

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
                    collapsedX = prefs.overlayX
                    collapsedY = prefs.overlayY
                    if (panelView?.visibility != View.VISIBLE) {
                        applyClampedOrbPosition(collapsedX, collapsedY)
                    }
                }
            }
        }
    }

    private fun applyClampedOrbPosition(targetX: Int, targetY: Int) {
        val wm = windowManager ?: return
        val container = rootContainer ?: return
        val params = layoutParams ?: return
        val (clampedX, clampedY) = clampToScreen(targetX, targetY, dp(76), dp(76))
        collapsedX = clampedX
        collapsedY = clampedY
        params.x = clampedX
        params.y = clampedY
        runCatching { wm.updateViewLayout(container, params) }
    }

    private fun clampToScreen(rawX: Int, rawY: Int, viewWidth: Int, viewHeight: Int): Pair<Int, Int> {
        val dm = resources.displayMetrics
        val minY = dp(28)
        val maxX = (dm.widthPixels - viewWidth).coerceAtLeast(0)
        val maxY = (dm.heightPixels - viewHeight - dp(24)).coerceAtLeast(minY)
        return rawX.coerceIn(0, maxX) to rawY.coerceIn(minY, maxY)
    }

    private fun applySavedFemaleTts(prefs: JarvisUserPreferences) {
        val engine = tts ?: return
        val locale = when (prefs.language) {
            AssistantLanguage.BENGALI -> Locale.forLanguageTag("bn-BD")
            AssistantLanguage.HINDI -> Locale.forLanguageTag("hi-IN")
            else -> Locale.US
        }
        engine.language = locale
        engine.setPitch(prefs.voicePitch)
        engine.setSpeechRate(prefs.voiceSpeed)

        val voices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        if (voices.isEmpty()) return

        val options = voices.map { v ->
            val feats = v.features ?: emptySet()
            val female = VoiceCatalogAdvisor.isFemaleVoiceDescriptor(v.name, feats)
            val male = VoiceCatalogAdvisor.isExplicitlyMaleDescriptor(v.name, feats)
            VoiceOptionItem(
                name = v.name,
                displayLabel = v.name,
                localeTag = v.locale.toLanguageTag(),
                isFemaleHeuristic = female,
                isMaleHeuristic = male,
                requiresNetwork = v.isNetworkConnectionRequired,
                qualityScore = v.quality
            )
        }
        val advice = VoiceCatalogAdvisor.resolveVoiceForProfile(
            voices = options,
            language = prefs.language,
            gender = prefs.voiceGender,
            requestedVoiceName = prefs.voiceName
        )
        val matched = voices.firstOrNull { it.name == advice.selectedVoiceName }
            ?: voices.firstOrNull {
                val feats = it.features ?: emptySet()
                val ok = if (prefs.voiceGender == VoiceGenderProfile.MALE) {
                    VoiceCatalogAdvisor.isExplicitlyMaleDescriptor(it.name, feats)
                } else {
                    VoiceCatalogAdvisor.isFemaleVoiceDescriptor(it.name, feats)
                }
                it.locale.language.equals(locale.language, ignoreCase = true) && ok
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

        val notification = buildNotification("Tap the glowing Jarvis Orb anywhere on screen")
        if (!tryStartForegroundCompat(notification)) {
            _overlayState.value = FloatingOverlayState(
                isRunning = false,
                isExpanded = false,
                lastStatus = "System blocked floating service startup. Please try toggling again."
            )
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            _overlayState.value = FloatingOverlayState(
                isRunning = false,
                isExpanded = false,
                lastStatus = "Grant 'Display over other apps' in Android Settings to show the floating orb."
            )
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        if (rootContainer == null) {
            val attached = attachFloatingHud()
            if (!attached) {
                stopSelfCleanly()
                return START_NOT_STICKY
            }
        }
        setOrbVisualMode(OrbVisualMode.IDLE)
        _overlayState.value = FloatingOverlayState(
            isRunning = true,
            isExpanded = panelView?.visibility == View.VISIBLE,
            lastStatus = "Glowing JARVIS Orb active over all apps"
        )
        return START_STICKY
    }

    private fun tryStartForegroundCompat(notification: Notification): Boolean {
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val primaryTypes = if (hasMic) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
            val primaryOk = runCatching {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, primaryTypes)
                true
            }.getOrDefault(false)
            if (primaryOk) return true

            // Android 14+ throws SecurityException for MICROPHONE FGS when launched without mic eligibility;
            // immediately retry with SPECIAL_USE so the floating orb foreground service never crashes.
            return runCatching {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
                true
            }.getOrDefault(false)
        }

        val legacyType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasMic) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        val legacyOk = runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, legacyType)
            true
        }.getOrDefault(false)
        if (legacyOk) return true

        return runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, 0)
            true
        }.getOrDefault(false)
    }

    private fun attachFloatingHud(): Boolean {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return false
        val wm = windowManager ?: return false

        val (startX, startY) = clampToScreen(latestPrefs.overlayX, latestPrefs.overlayY, dp(76), dp(76))
        collapsedX = startX
        collapsedY = startY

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
            x = startX
            y = startY
        }
        layoutParams = params

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        // JARVIS 5 Glowing Animated Holographic Wireframe Mesh Orb
        val orbSizePx = dp(78)
        val orbFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(orbSizePx, orbSizePx)
            clipChildren = false
            clipToPadding = false
        }

        val halo = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(orbSizePx, orbSizePx, Gravity.CENTER)
        }
        val ring = HolographicMeshOrbView(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(66), dp(66), Gravity.CENTER)
        }
        val core = TextView(this).apply {
            text = "J5"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#E2E8F0"))
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(dp(46), dp(46), Gravity.CENTER)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#E61A1038"),
                    Color.parseColor("#E6060B1E")
                )
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(1).coerceAtLeast(1), Color.parseColor("#AA8B5CF6"))
            }
            elevation = dp(8).toFloat()
        }

        orbFrame.addView(halo)
        orbFrame.addView(core)
        orbFrame.addView(ring)

        glowHaloView = halo
        orbRingView = ring
        orbCoreView = core
        orbContainer = orbFrame

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop.coerceAtLeast(8)
        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        orbFrame.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    orbFrame.animate().scaleX(0.93f).scaleY(0.93f).setDuration(90L).start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                        moved = true
                    }
                    if (moved) {
                        val (cx, cy) = clampToScreen(initX + dx, initY + dy, orbSizePx, orbSizePx)
                        params.x = cx
                        params.y = cy
                        collapsedX = cx
                        collapsedY = cy
                        runCatching { wm.updateViewLayout(container, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    orbFrame.animate().scaleX(1f).scaleY(1f).setDuration(110L).start()
                    if (!moved) {
                        togglePanelExpanded()
                    } else {
                        val finalX = params.x
                        val finalY = params.y
                        collapsedX = finalX
                        collapsedY = finalY
                        serviceScope.launch {
                            prefsRepo.saveOverlayPosition(finalX, finalY)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    orbFrame.animate().scaleX(1f).scaleY(1f).setDuration(110L).start()
                    true
                }
                else -> false
            }
        }

        // JARVIS 5 Graphite Floating Card
        val panel = buildExpandedPanel()
        panel.visibility = View.GONE

        container.addView(orbFrame)
        container.addView(panel)
        rootContainer = container
        panelView = panel

        val added = runCatching {
            wm.addView(container, params)
            true
        }.getOrElse { e ->
            rootContainer = null
            orbContainer = null
            panelView = null
            _overlayState.value = FloatingOverlayState(
                isRunning = false,
                isExpanded = false,
                lastStatus = "Overlay blocked: ${e.localizedMessage ?: "Re-grant Display over other apps"}"
            )
            false
        }
        if (added) {
            setOrbVisualMode(OrbVisualMode.IDLE)
        }
        return added
    }

    private fun setOrbVisualMode(mode: OrbVisualMode) {
        val halo = glowHaloView ?: return
        val ring = orbRingView ?: return
        val core = orbCoreView ?: return

        val (coreHex, midHex, edgeHex, textHex) = when (mode) {
            OrbVisualMode.IDLE -> listOf("#CC8B5CF6", "#6638BDF8", "#008B5CF6", "#E2E8F0")
            OrbVisualMode.LISTENING -> listOf("#E638BDF8", "#778B5CF6", "#0038BDF8", "#7DD3FC")
            OrbVisualMode.WORKING -> listOf("#DDA78BFA", "#6638BDF8", "#00A78BFA", "#C4B5FD")
            OrbVisualMode.ERROR -> listOf("#DDF59E0B", "#66EF4444", "#00F59E0B", "#FCD34D")
        }

        halo.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = dp(38).toFloat()
            colors = intArrayOf(
                Color.parseColor(coreHex),
                Color.parseColor(midHex),
                Color.parseColor(edgeHex)
            )
        }
        ring.updateColors(Color.parseColor(textHex), Color.parseColor(midHex))
        core.setTextColor(Color.parseColor(textHex))

        glowAnimator?.cancel()
        glowAnimator = null

        val animatorScale = runCatching {
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        if (animatorScale == 0f) {
            halo.scaleX = 1f
            halo.scaleY = 1f
            halo.alpha = 0.85f
            ring.phase = 0.35f
            ring.invalidate()
            return
        }

        val durationMs = when (mode) {
            OrbVisualMode.LISTENING, OrbVisualMode.WORKING -> 900L
            OrbVisualMode.ERROR -> 1300L
            OrbVisualMode.IDLE -> 2200L
        }
        glowAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                val pulse = 0.5f + 0.5f * sin(t * 2f * Math.PI).toFloat()
                val scale = 0.88f + 0.16f * pulse
                halo.scaleX = scale
                halo.scaleY = scale
                halo.alpha = 0.50f + 0.45f * pulse
                ring.phase = t
                ring.alpha = 0.82f + 0.18f * pulse
                ring.invalidate()
            }
            start()
        }
    }

    private class HolographicMeshOrbView(context: Context) : View(context) {
        var phase: Float = 0f
        private var primaryColor: Int = Color.parseColor("#6EE7B7")
        private var secondaryColor: Int = Color.parseColor("#34D399")
        private val wirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = context.resources.displayMetrics.density * 1.1f
        }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = context.resources.displayMetrics.density * 1.6f
        }
        private val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val ovalRect = RectF()

        fun updateColors(primary: Int, secondary: Int) {
            primaryColor = primary
            secondaryColor = secondary
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = (minOf(width, height) / 2f) - rimPaint.strokeWidth - 2f
            if (radius <= 0f) return

            val angle = phase * (Math.PI * 2.0)

            // Outer translucent specular rim
            rimPaint.color = primaryColor
            rimPaint.alpha = 200
            canvas.drawCircle(cx, cy, radius, rimPaint)

            // Latitude wireframe rings
            wirePaint.color = primaryColor
            val latFractions = floatArrayOf(-0.6f, -0.25f, 0.25f, 0.6f)
            for (frac in latFractions) {
                val ry = radius * kotlin.math.sqrt((1f - frac * frac).coerceAtLeast(0f))
                val y = cy + radius * frac
                ovalRect.set(cx - ry, y - ry * 0.22f, cx + ry, y + ry * 0.22f)
                wirePaint.alpha = 115
                canvas.drawOval(ovalRect, wirePaint)
            }

            // Rotating longitude wireframe meridians ("জালি জালি ইফেক্ট")
            for (i in 0 until 4) {
                val lonAngle = angle + i * (Math.PI / 4.0)
                val rx = kotlin.math.abs(cos(lonAngle)).toFloat() * radius
                ovalRect.set(cx - rx.coerceAtLeast(2f), cy - radius, cx + rx.coerceAtLeast(2f), cy + radius)
                wirePaint.color = if (i % 2 == 0) primaryColor else secondaryColor
                wirePaint.alpha = if (i % 2 == 0) 145 else 105
                canvas.drawOval(ovalRect, wirePaint)
            }

            // Orbiting holographic nodes on the outer lattice
            nodePaint.color = primaryColor
            for (j in 0 until 6) {
                val theta = angle + j * (Math.PI / 3.0)
                val tilt = if (j % 2 == 0) 0.35f else -0.35f
                val nx = cx + cos(theta).toFloat() * radius * 0.96f
                val ny = cy + sin(theta).toFloat() * radius * tilt
                nodePaint.alpha = if (sin(theta) > 0) 235 else 120
                canvas.drawCircle(nx, ny, if (sin(theta) > 0) 3.4f else 2.0f, nodePaint)
            }
        }
    }

    private fun buildExpandedPanel(): LinearLayout {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(dp(316), LinearLayout.LayoutParams.WRAP_CONTENT)
            background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(Color.parseColor("#F5090E22"))
                setStroke(dp(1), Color.parseColor("#8B5CF6"))
            }
            elevation = dp(14).toFloat()
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "JARVIS 5.0 Orb"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#F3F6FF"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val minBtn = makePillButton("Min", "#141B34", "#B6C2E2") { togglePanelExpanded() }
        val stopCmd = makePillButton("Stop", "#2A1215", "#FBBF24") {
            coordinator.stopAutomation()
            activeCommandJob?.cancel()
            activeCommandJob = null
            stopCommandBtn?.visibility = View.GONE
            setOrbVisualMode(OrbVisualMode.IDLE)
            updateOverlayStatus("Stopped.")
        }.apply { visibility = View.GONE }
        stopCommandBtn = stopCmd
        val retryBtn = makePillButton("Retry", "#1C1436", "#A78BFA") {
            if (lastCommandText.isNotBlank()) runBackgroundCommand(lastCommandText)
        }.apply { visibility = View.GONE }
        retryOverlayBtn = retryBtn
        val closeBtn = makePillButton("Close", "#2A1215", "#F87171") { stopSelfCleanly() }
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
                "Glowing Orb ready. Speak, open apps, inspect screen content, or fix code."
            } else {
                "Orb ready for voice, chat & app launch. Enable Accessibility Helper if you want screen reading."
            }
            textSize = 12.5f
            setTextColor(Color.parseColor("#B6C2CD"))
        }
        statusTextView = statusTv
        statusScroll.addView(statusTv)
        panel.addView(statusScroll)

        // Optional Accessibility 1-tap button (shown only when Accessibility Helper is OFF)
        val enableAccBtn = Button(this).apply {
            text = "Enable Accessibility Screen Read"
            textSize = 11.5f
            isAllCaps = false
            setTextColor(Color.parseColor("#FBBF24"))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#241C0E"))
                setStroke(1, Color.parseColor("#785519"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(36)
            ).apply { topMargin = dp(8) }
            visibility = if (JarvisAccessibilityService.isEnabled(this@JarvisFloatingOverlayService)) View.GONE else View.VISIBLE
            setOnClickListener {
                togglePanelExpanded()
                runCatching {
                    startActivity(
                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            }
        }
        accSetupBtn = enableAccBtn
        panel.addView(enableAccBtn)

        // Quick Action Row 1: Voice + AI Call + Fix Code
        val actionsRow1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        val voiceBtn = makeActionBtn("Voice", "#8B5CF6", Color.parseColor("#FFFFFF")) { startOverlayVoiceInput() }
        val callBtn = makeActionBtn("AI Call", "#38BDF8", Color.parseColor("#040611")) {
            togglePanelExpanded()
            runCatching {
                startActivity(
                    Intent(this, MainActivity::class.java).apply {
                        putExtra(EXTRA_OPEN_ROUTE, "ai_call")
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                )
            }
        }
        val fixBtn = makeActionBtn("Fix Screen", "#1E2646", Color.parseColor("#E2E8F0")) {
            runBackgroundCommand("Inspect visible code or error on screen, fix it cleanly, and return the complete corrected code.")
        }
        actionsRow1.addView(voiceBtn)
        actionsRow1.addView(callBtn)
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
        val explainBtn = makeActionBtn("Explain Screen", "#141B34", Color.parseColor("#A78BFA")) {
            runBackgroundCommand("Read what is visible on my screen and explain or answer clearly.")
        }
        val openMainBtn = makeActionBtn("Open Jarvis", "#141B34", Color.parseColor("#F3F6FF")) {
            togglePanelExpanded()
            runCatching {
                startActivity(
                    Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                )
            }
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
            hint = "Ask JARVIS 5.0..."
            setHintTextColor(Color.parseColor("#7D8BAE"))
            setTextColor(Color.parseColor("#F3F6FF"))
            textSize = 13f
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#0D132A"))
                setStroke(1, Color.parseColor("#334474"))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        commandInput = et
        val sendBtn = makePillButton("Send", "#8B5CF6", "#FFFFFF") {
            val txt = et.text?.toString()?.trim().orEmpty()
            if (txt.isNotBlank()) {
                et.setText("")
                hideOverlayKeyboard()
                runBackgroundCommand(txt)
            }
        }
        inputRow.addView(et)
        inputRow.addView(sendBtn)
        panel.addView(inputRow)

        return panel
    }

    private fun hideOverlayKeyboard() {
        val et = commandInput ?: return
        runCatching {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(et.windowToken, 0)
        }
    }

    private fun togglePanelExpanded() {
        val wm = windowManager ?: return
        val container = rootContainer ?: return
        val params = layoutParams ?: return
        val panel = panelView ?: return
        val orb = orbContainer ?: return

        val willExpand = panel.visibility != View.VISIBLE
        if (willExpand) {
            collapsedX = params.x
            collapsedY = params.y
            accSetupBtn?.visibility =
                if (JarvisAccessibilityService.isEnabled(this)) View.GONE else View.VISIBLE

            panel.visibility = View.VISIBLE
            orb.visibility = View.GONE
            params.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
            val (expX, expY) = clampToScreen(collapsedX, collapsedY, dp(320), dp(340))
            params.x = expX
            params.y = expY
        } else {
            hideOverlayKeyboard()
            panel.visibility = View.GONE
            orb.visibility = View.VISIBLE
            params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            val (orbX, orbY) = clampToScreen(collapsedX, collapsedY, dp(76), dp(76))
            params.x = orbX
            params.y = orbY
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
            setOrbVisualMode(OrbVisualMode.ERROR)
            updateOverlayStatus("Microphone permission required. Tap 'Open App' to allow Microphone access.")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            setOrbVisualMode(OrbVisualMode.ERROR)
            updateOverlayStatus("Speech recognition service unavailable on this device. Type your message below.")
            return
        }

        AudioSessionController.claimMicSession(this, ActiveMicOwner.FLOATING_OVERLAY)
        speechRecognizer?.destroy()
        speechRecognizer = runCatching {
            SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        isListeningVoice = true
                        setOrbVisualMode(OrbVisualMode.LISTENING)
                        updateOverlayStatus("Listening...")
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        isListeningVoice = false
                        setOrbVisualMode(OrbVisualMode.WORKING)
                        updateOverlayStatus("Thinking...")
                    }
                    override fun onError(error: Int) {
                        isListeningVoice = false
                        AudioSessionController.releaseMicSession(this@JarvisFloatingOverlayService, ActiveMicOwner.FLOATING_OVERLAY)
                        setOrbVisualMode(OrbVisualMode.IDLE)
                        val reason = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                                "Didn't hear speech clearly. Tap Voice or type below."
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                "Network unavailable for speech recognition. Check internet or type below."
                            else -> "Mic unavailable right now. Try Voice again or type below."
                        }
                        updateOverlayStatus(reason)
                    }
                    override fun onResults(results: Bundle?) {
                        isListeningVoice = false
                        AudioSessionController.releaseMicSession(this@JarvisFloatingOverlayService, ActiveMicOwner.FLOATING_OVERLAY)
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                        if (text.isNotBlank()) {
                            runBackgroundCommand(text)
                        } else {
                            setOrbVisualMode(OrbVisualMode.IDLE)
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
        }.getOrNull()

        if (speechRecognizer == null) {
            AudioSessionController.releaseMicSession(this, ActiveMicOwner.FLOATING_OVERLAY)
            setOrbVisualMode(OrbVisualMode.ERROR)
            updateOverlayStatus("Could not initialize SpeechRecognizer. Type your prompt below.")
            return
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (latestPrefs.language != AssistantLanguage.AUTO) {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, latestPrefs.language.bcp47)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                    arrayListOf("en-US", "bn-BD", "hi-IN")
                )
            }
        }
        runCatching { speechRecognizer?.startListening(intent) }
            .onFailure {
                isListeningVoice = false
                setOrbVisualMode(OrbVisualMode.ERROR)
                updateOverlayStatus("Could not start microphone in background. Type below or tap Voice in app.")
            }
    }

    private fun runBackgroundCommand(command: String) {
        lastCommandText = command
        activeCommandJob?.cancel()
        retryOverlayBtn?.visibility = View.GONE
        stopCommandBtn?.visibility = View.VISIBLE
        setOrbVisualMode(OrbVisualMode.WORKING)
        updateOverlayStatus("Working: \"$command\"...")

        activeCommandJob = serviceScope.launch {
            try {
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
                retryOverlayBtn?.visibility = if (report.isError) View.VISIBLE else View.GONE
                if (report.needsAccessibilitySetup) {
                    accSetupBtn?.visibility = View.VISIBLE
                }
                setOrbVisualMode(if (report.isError) OrbVisualMode.ERROR else OrbVisualMode.IDLE)
                updateOverlayStatus("${report.title}\n${report.detail}")

                if (ttsReady && latestPrefs.voiceResponsesEnabled && report.spokenReply.isNotBlank()) {
                    val cleanSpeech = SpeechCleaner.forSpeech(report.spokenReply).take(500)
                    val params = Bundle().apply {
                        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, latestPrefs.voiceVolume)
                    }
                    runCatching {
                        tts?.speak(cleanSpeech, TextToSpeech.QUEUE_FLUSH, params, "overlay_tts")
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                setOrbVisualMode(OrbVisualMode.ERROR)
                retryOverlayBtn?.visibility = View.VISIBLE
                updateOverlayStatus("Error: ${t.localizedMessage ?: "Request failed. Tap Retry."}")
            } finally {
                stopCommandBtn?.visibility = View.GONE
                if (!isListeningVoice) {
                    // Preserve ERROR color if just failed; otherwise return to IDLE glow
                    if (retryOverlayBtn?.visibility != View.VISIBLE) {
                        setOrbVisualMode(OrbVisualMode.IDLE)
                    }
                }
            }
        }
    }

    private fun updateOverlayStatus(msg: String) {
        statusTextView?.text = msg
        _overlayState.value = _overlayState.value.copy(lastStatus = msg)
    }

    private fun stopSelfCleanly() {
        glowAnimator?.cancel()
        glowAnimator = null
        activeCommandJob?.cancel()
        activeCommandJob = null
        runCatching {
            rootContainer?.let { windowManager?.removeView(it) }
        }
        rootContainer = null
        orbContainer = null
        panelView = null
        speechRecognizer?.destroy()
        speechRecognizer = null
        _overlayState.value = FloatingOverlayState(isRunning = false, isExpanded = false, lastStatus = "Overlay stopped")
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        AudioSessionController.unregisterStopHandler(ActiveMicOwner.FLOATING_OVERLAY)
        AudioSessionController.releaseMicSession(this, ActiveMicOwner.FLOATING_OVERLAY)
        glowAnimator?.cancel()
        glowAnimator = null
        activeCommandJob?.cancel()
        runCatching {
            rootContainer?.let { windowManager?.removeView(it) }
        }
        rootContainer = null
        orbContainer = null
        panelView = null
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
            .setContentTitle("JARVIS 5 Mesh Orb")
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
        const val EXTRA_OPEN_ROUTE = "com.example.extra.OPEN_ROUTE"

        private val _overlayState = MutableStateFlow(FloatingOverlayState())
        val overlayState: StateFlow<FloatingOverlayState> = _overlayState.asStateFlow()

        fun markPermissionRequired() {
            _overlayState.value = _overlayState.value.copy(
                isRunning = false,
                isExpanded = false,
                lastStatus = "Allow 'Display over other apps' in Settings — Orb starts automatically when you return."
            )
        }

        fun startOverlay(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) {
                markPermissionRequired()
                return false
            }
            val intent = Intent(context, JarvisFloatingOverlayService::class.java).setAction(ACTION_START)
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrElse { e ->
                _overlayState.value = FloatingOverlayState(
                    isRunning = false,
                    isExpanded = false,
                    lastStatus = "Unable to launch Floating Orb: ${e.localizedMessage ?: "Background launch restricted"}"
                )
                false
            }
        }

        fun stopOverlay(context: Context) {
            val stopIntent = Intent(context, JarvisFloatingOverlayService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(stopIntent) }
                .onFailure {
                    runCatching { context.stopService(Intent(context, JarvisFloatingOverlayService::class.java)) }
                }
            _overlayState.value = FloatingOverlayState(
                isRunning = false,
                isExpanded = false,
                lastStatus = "Overlay stopped"
            )
        }
    }
}
