package com.example.ai

import com.example.model.ActionCategory
import com.example.model.AllowlistedActionId
import com.example.model.StructuredAction

data class AllowlistValidationResult(
    val isAllowed: Boolean,
    val reason: String? = null
)

object ActionAllowlistValidator {

    private val prohibitedShellOrCodePatterns = listOf(
        "rm -rf", "su ", "sudo ", "chmod ", "chown ", "adb ", "/system/bin",
        "sh -c", "bash ", "runtime.getruntime", "processbuilder", "eval(",
        "dexclassloader", "loadlibrary", "shell command", "execute code", "run script"
    )

    private val allowedActions: Set<AllowlistedActionId> = AllowlistedActionId.entries.toSet()

    fun validateRawInputSafety(rawInput: String): AllowlistValidationResult {
        val normalized = rawInput.trim().lowercase()
        if (normalized.isBlank()) {
            return AllowlistValidationResult(false, "Empty command received.")
        }
        val matchedPattern = prohibitedShellOrCodePatterns.firstOrNull { pattern ->
            normalized.contains(pattern)
        }
        if (matchedPattern != null) {
            return AllowlistValidationResult(
                isAllowed = false,
                reason = "Blocked by Jarvis Allowlist: Arbitrary shell commands or dynamic code execution ('$matchedPattern') are strictly prohibited."
            )
        }
        return AllowlistValidationResult(isAllowed = true)
    }

    fun validateAction(action: StructuredAction?): AllowlistValidationResult {
        if (action == null) {
            return AllowlistValidationResult(
                isAllowed = false,
                reason = "Command did not match an allowlisted Android device action."
            )
        }
        if (action.category == ActionCategory.BLOCKED || action.actionId !in allowedActions) {
            return AllowlistValidationResult(
                isAllowed = false,
                reason = "Action ${action.actionId} is not in the permitted Android API allowlist."
            )
        }
        return AllowlistValidationResult(isAllowed = true)
    }
}
