package com.example.services

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScreenInspectionSnapshot(
    val activePackage: String = "",
    val visibleText: String = "",
    val hasEditableField: Boolean = false,
    val clickableLabels: List<String> = emptyList(),
    val isProtected: Boolean = false,
    val protectionReason: String = ""
)

data class ProtectedScreenGuardResult(
    val isProtected: Boolean,
    val reason: String = ""
)

/**
 * User-approved AccessibilityService for explicit on-demand navigation,
 * UI interaction, code/text insertion into editors, and non-password screen understanding.
 * Enforces strict guards against lock screens, password/PIN fields, secure windows, and system permission dialogs.
 */
class JarvisAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Explicit on-demand inspection only — never passively logs keystrokes or events.
    }

    override fun onInterrupt() {
        // No continuous state to interrupt.
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
    }

    companion object {
        @Volatile
        private var instance: JarvisAccessibilityService? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val PROTECTED_PERMISSION_PACKAGES = setOf(
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.samsung.android.permissioncontroller"
        )

        fun isEnabled(context: Context): Boolean {
            if (instance != null && _isConnected.value) return true
            val expectedComponent = ComponentName(context, JarvisAccessibilityService::class.java).flattenToString()
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            return enabledServices.split(':').any { it.equals(expectedComponent, ignoreCase = true) }
        }

        fun checkProtectedScreen(context: Context? = null): ProtectedScreenGuardResult {
            val ctx = context ?: instance
            if (ctx != null) {
                val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                if (km?.isKeyguardLocked == true) {
                    return ProtectedScreenGuardResult(
                        isProtected = true,
                        reason = "Screen is locked. Unlock your phone manually so Jarvis can continue."
                    )
                }
            }

            val service = instance ?: return ProtectedScreenGuardResult(false)
            val root = service.rootInActiveWindow
                ?: return ProtectedScreenGuardResult(
                    isProtected = true,
                    reason = "Active window is protected (FLAG_SECURE or system prompt). Complete this step manually."
                )

            val pkg = root.packageName?.toString().orEmpty().lowercase()
            if (pkg in PROTECTED_PERMISSION_PACKAGES) {
                return ProtectedScreenGuardResult(
                    isProtected = true,
                    reason = "Android permission dialogs must be confirmed manually by you."
                )
            }

            var detectedProtectedField: String? = null
            fun scanForSensitiveUi(node: AccessibilityNodeInfo?, depth: Int) {
                if (node == null || depth > 24 || detectedProtectedField != null) return
                if (node.isPassword) {
                    detectedProtectedField = "Password or PIN field detected. Complete this entry manually."
                    return
                }
                val combined = "${node.text ?: ""} ${node.contentDescription ?: ""} ${node.hintText ?: ""}".lowercase()
                if (pkg == "com.android.settings" && (
                        "confirm your pin" in combined ||
                            "confirm your pattern" in combined ||
                            "confirm your password" in combined ||
                            "biometric" in combined ||
                            "restricted settings" in combined
                        )
                ) {
                    detectedProtectedField = "System security confirmation screen detected. Complete it manually."
                    return
                }
                for (i in 0 until node.childCount) {
                    scanForSensitiveUi(node.getChild(i), depth + 1)
                }
            }
            scanForSensitiveUi(root, 0)

            return detectedProtectedField?.let {
                ProtectedScreenGuardResult(isProtected = true, reason = it)
            } ?: ProtectedScreenGuardResult(false)
        }

        fun launchIntentFromAccessibility(intent: Intent): Boolean {
            val service = instance ?: return false
            return runCatching {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                service.startActivity(intent)
                true
            }.getOrDefault(false)
        }

        fun performHome(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_HOME) == true

        fun performRecents(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_RECENTS) == true

        fun performBack(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_BACK) == true

        fun performNotifications(): Boolean =
            instance?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) == true

        fun performQuickSettings(): Boolean =
            instance?.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS) == true

        /**
         * Captures visible non-password text, clickable controls, and editor presence
         * ONLY when explicitly triggered by the user via JARVIS Vision / Floating Overlay.
         */
        fun collectVisibleScreenContext(maxChars: Int = 4500): ScreenInspectionSnapshot {
            val guard = checkProtectedScreen()
            if (guard.isProtected) {
                return ScreenInspectionSnapshot(
                    isProtected = true,
                    protectionReason = guard.reason
                )
            }
            val service = instance ?: return ScreenInspectionSnapshot()
            val root = service.rootInActiveWindow ?: return ScreenInspectionSnapshot()
            val pkg = root.packageName?.toString().orEmpty()
            val textLines = LinkedHashSet<String>()
            val clickables = LinkedHashSet<String>()
            var editableFound = false

            fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
                if (node == null || depth > 28) return
                if (node.isPassword) return // Strict safety: never read password fields

                if (node.isEditable) {
                    editableFound = true
                }
                val txt = node.text?.toString()?.trim().orEmpty()
                val desc = node.contentDescription?.toString()?.trim().orEmpty()
                val combined = when {
                    txt.isNotBlank() -> txt
                    desc.isNotBlank() -> desc
                    else -> ""
                }
                if (combined.isNotBlank()) {
                    if (node.isEditable) {
                        textLines += "[EDITOR] $combined"
                    } else if (node.isClickable) {
                        clickables += combined.take(60)
                        textLines += "[BTN] $combined"
                    } else {
                        textLines += combined
                    }
                }
                for (i in 0 until node.childCount) {
                    traverse(node.getChild(i), depth + 1)
                }
            }

            traverse(root, 0)
            val joined = textLines.joinToString("\n").take(maxChars)
            return ScreenInspectionSnapshot(
                activePackage = pkg,
                visibleText = joined,
                hasEditableField = editableFound,
                clickableLabels = clickables.take(25)
            )
        }

        /**
         * Finds a visible node whose text or contentDescription contains [targetText]
         * and performs Accessibility click on it (or its closest clickable parent).
         */
        fun clickNodeByText(targetText: String): Boolean {
            if (checkProtectedScreen().isProtected) return false
            val clean = targetText.trim()
            if (clean.isBlank()) return false
            val service = instance ?: return false
            val root = service.rootInActiveWindow ?: return false

            val candidates = root.findAccessibilityNodeInfosByText(clean)
            for (node in candidates) {
                var cur: AccessibilityNodeInfo? = node
                var hops = 0
                while (cur != null && hops < 5) {
                    if (cur.isClickable && cur.isEnabled && !cur.isPassword) {
                        if (cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                            return true
                        }
                    }
                    cur = cur.parent
                    hops++
                }
            }

            fun findByDesc(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
                if (node == null || depth > 25 || node.isPassword) return null
                val d = node.contentDescription?.toString().orEmpty()
                val t = node.text?.toString().orEmpty()
                if (d.contains(clean, ignoreCase = true) || t.contains(clean, ignoreCase = true)) {
                    return node
                }
                for (i in 0 until node.childCount) {
                    findByDesc(node.getChild(i), depth + 1)?.let { return it }
                }
                return null
            }

            val hit = findByDesc(root, 0) ?: return false
            var cur: AccessibilityNodeInfo? = hit
            var hops = 0
            while (cur != null && hops < 5) {
                if (cur.isClickable && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
                cur = cur.parent
                hops++
            }
            return false
        }

        fun pressSendOrSubmit(): Boolean {
            if (checkProtectedScreen().isProtected) return false
            for (label in listOf("Send", "Search", "Submit", "Post", "Done", "Go")) {
                if (clickNodeByText(label)) return true
            }
            return false
        }

        fun scrollScreen(forward: Boolean): Boolean {
            if (checkProtectedScreen().isProtected) return false
            val service = instance ?: return false
            val root = service.rootInActiveWindow ?: return false
            val action = if (forward) {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            } else {
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }

            fun findScrollable(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
                if (node == null || depth > 22) return null
                if (node.isScrollable) return node
                for (i in 0 until node.childCount) {
                    findScrollable(node.getChild(i), depth + 1)?.let { return it }
                }
                return null
            }

            val target = findScrollable(root, 0) ?: return false
            return target.performAction(action)
        }

        /**
         * Copies [text] to system clipboard and inserts it directly into the focused or
         * first editable field in the active app (e.g. external code editor, browser search box).
         */
        fun pasteOrInsertTextIntoFocusedEditor(context: Context, text: String): Boolean {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("JARVIS Output", text))

            if (checkProtectedScreen(context).isProtected) return false
            val service = instance ?: return false
            val root = service.rootInActiveWindow ?: return false

            var target: AccessibilityNodeInfo? = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (target == null || !target.isEditable || target.isPassword) {
                target = findFirstEditable(root, 0)
            }
            if (target == null || target.isPassword) return false

            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            if (target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                return true
            }
            return target.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        }

        fun startActivityFromAccessibility(intent: Intent): Boolean {
            val service = instance ?: return false
            return runCatching {
                val safeIntent = Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                service.startActivity(safeIntent)
                true
            }.getOrDefault(false)
        }

        private fun findFirstEditable(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
            if (node == null || depth > 25) return null
            if (node.isEditable && !node.isPassword && node.isEnabled) return node
            for (i in 0 until node.childCount) {
                findFirstEditable(node.getChild(i), depth + 1)?.let { return it }
            }
            return null
        }
    }
}

