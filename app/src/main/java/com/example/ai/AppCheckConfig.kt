package com.example.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

data class AppCheckDiagnosticStatus(
    val firebaseInitialized: Boolean,
    val providerMode: String,
    val hasDebugTokenExtra: Boolean,
    val hasRecaptchaKey: Boolean,
    val summary: String
)

private var lastAppCheckStatus = AppCheckDiagnosticStatus(
    firebaseInitialized = false,
    providerMode = "Not initialized",
    hasDebugTokenExtra = false,
    hasRecaptchaKey = false,
    summary = "App Check has not run yet."
)

fun getAppCheckDiagnosticStatus(): AppCheckDiagnosticStatus = lastAppCheckStatus

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val initialized = FirebaseApp.getApps(context).isNotEmpty()
        val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
        if (BuildConfig.DEBUG && !debugToken.isNullOrEmpty()) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            prefs.edit()
                .putString(DEBUG_SECRET_KEY, debugToken)
                .commit()

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            lastAppCheckStatus = AppCheckDiagnosticStatus(
                firebaseInitialized = initialized,
                providerMode = "Debug Token (Harness)",
                hasDebugTokenExtra = true,
                hasRecaptchaKey = false,
                summary = "Harness debug App Check token configured."
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed with harness debug token.")
            return
        }

        val resId = context.resources.getIdentifier(
            RECAPTCHA_SITE_KEY_RES,
            "string",
            context.packageName
        )
        val siteKey = if (resId != 0) context.getString(resId).trim() else ""
        if (siteKey.isNotEmpty()) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                RecaptchaAppCheckProviderFactory.getInstance(siteKey)
            )
            lastAppCheckStatus = AppCheckDiagnosticStatus(
                firebaseInitialized = initialized,
                providerMode = "reCAPTCHA Enterprise",
                hasDebugTokenExtra = false,
                hasRecaptchaKey = true,
                summary = "reCAPTCHA Enterprise App Check configured."
            )
            Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
        } else if (BuildConfig.DEBUG) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            lastAppCheckStatus = AppCheckDiagnosticStatus(
                firebaseInitialized = initialized,
                providerMode = "Debug Fallback (Local Sideload)",
                hasDebugTokenExtra = false,
                hasRecaptchaKey = false,
                summary = "Sideloaded APK without registered debug token; use Direct Gemini API Key or OpenRouter if Firebase AI returns 403."
            )
            Log.w(TAG, "No recaptcha_site_key or debug token; installed fallback DebugAppCheckProviderFactory.")
        } else {
            lastAppCheckStatus = AppCheckDiagnosticStatus(
                firebaseInitialized = initialized,
                providerMode = "Default",
                hasDebugTokenExtra = false,
                hasRecaptchaKey = false,
                summary = "Release build without reCAPTCHA site key; custom API key providers remain available."
            )
        }
    } catch (e: Exception) {
        lastAppCheckStatus = AppCheckDiagnosticStatus(
            firebaseInitialized = false,
            providerMode = "Error",
            hasDebugTokenExtra = false,
            hasRecaptchaKey = false,
            summary = "App Check init failed: ${e.localizedMessage ?: "unknown"}"
        )
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
