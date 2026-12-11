package com.example.services

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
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
    val clickableLabels: List<String> = emptyList()
)

/**
 * User-approved AccessibilityService for explicit on-demand navigation,
 * UI interaction, code/text insertion into editors, and non-password screen understanding.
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

        fun isEnabled(context: Context): Boolean {
            if (instance != null && _isConnected.value) return true
            val expectedComponent = ComponentName(context, JarvisAccessibilityService::class.java).flattenToString()
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            return enabledServices.split(':').any { it.equals(expectedComponent, ignoreCase = true) }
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
            val clean = targetText.trim()
            if (clean.isBlank()) return false
            val service = instance ?: return false
            val root = service.rootInActiveWindow ?: return false

            val candidates = root.findAccessibilityNodeInfosByText(clean)
            for (node in candidates) {
                var cur: AccessibilityNodeInfo? = node
                var hops = 0
                while (cur != null && hops < 5) {
                    if (cur.isClickable && cur.isEnabled) {
                        if (cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                            return true
                        }
                    }
                    cur = cur.parent
                    hops++
                }
            }

            // Fallback traversal matching contentDescription
            fun findByDesc(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
                if (node == null || depth > 25) return null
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

        fun scrollScreen(forward: Boolean): Boolean {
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
