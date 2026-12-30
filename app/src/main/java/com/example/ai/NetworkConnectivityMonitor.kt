package com.example.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

interface ConnectivityProbe {
    fun isOnlineValidated(): Boolean
}

object AlwaysOnlineProbe : ConnectivityProbe {
    override fun isOnlineValidated(): Boolean = true
}

/**
 * Checks real internet connectivity using ConnectivityManager + NetworkCapabilities.
 * Uses NET_CAPABILITY_INTERNET on active or available networks so VPNs, captive/metered links,
 * or devices behind strict firewalls are allowed to attempt real HTTPS calls and surface
 * exact DNS/TLS/timeout diagnostics instead of false-positive offline blocks.
 */
class AndroidConnectivityProbe(context: Context) : ConnectivityProbe {
    private val appContext = context.applicationContext

    override fun isOnlineValidated(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val active = cm.activeNetwork
            if (active != null) {
                val caps = cm.getNetworkCapabilities(active)
                if (hasUsableInternet(caps)) return true
            }
            @Suppress("DEPRECATION")
            val all = cm.allNetworks
            if (all.isEmpty()) return false
            all.any { network -> hasUsableInternet(cm.getNetworkCapabilities(network)) }
        }.getOrDefault(false)
    }

    fun hasStrictValidation(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val active = cm.activeNetwork ?: return false
            hasValidatedInternet(cm.getNetworkCapabilities(active))
        }.getOrDefault(false)
    }

    fun isBackgroundDataRestricted(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        }.getOrDefault(false)
    }

    companion object {
        fun hasUsableInternet(caps: NetworkCapabilities?): Boolean {
            if (caps == null) return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
        }

        fun hasValidatedInternet(caps: NetworkCapabilities?): Boolean {
            if (caps == null) return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }

        fun classifyNetworkError(t: Throwable, hostHint: String = ""): String {
            return when (t) {
                is java.net.UnknownHostException ->
                    "DNS lookup failed${if (hostHint.isNotBlank()) " for $hostHint" else ""}. Check DNS, Private DNS, or Wi-Fi/mobile data."
                is javax.net.ssl.SSLHandshakeException, is javax.net.ssl.SSLException ->
                    "TLS/SSL certificate error (${t.localizedMessage ?: "handshake failed"}). Verify device date/time or network proxy."
                is java.net.SocketTimeoutException ->
                    "Request timed out waiting for server response${if (hostHint.isNotBlank()) " ($hostHint)" else ""}."
                is java.net.ConnectException, is java.net.NoRouteToHostException ->
                    "Could not reach server${if (hostHint.isNotBlank()) " ($hostHint)" else ""}: ${t.localizedMessage ?: "connection refused"}."
                else -> t.localizedMessage?.takeIf { it.isNotBlank() } ?: "Network error (${t.javaClass.simpleName})."
            }
        }
    }
}

object OnlineBackoffPolicy {
    val DEFAULT_DELAYS_MS = listOf(1_000L, 2_000L, 4_000L)

    suspend fun <T> runWithBackoff(
        connectivityProbe: ConnectivityProbe,
        delaysMs: List<Long> = DEFAULT_DELAYS_MS,
        delayFn: suspend (Long) -> Unit = { delay(it) },
        isTransientFailure: (T) -> Boolean,
        isConnectionError: (T) -> Boolean,
        onOfflineFastFail: () -> T,
        block: suspend (attempt: Int) -> T
    ): T {
        if (!connectivityProbe.isOnlineValidated()) {
            return onOfflineFastFail()
        }

        var lastResult: T? = null
        for (attempt in 0..delaysMs.size) {
            try {
                val res = block(attempt)
                lastResult = res
                if (!isTransientFailure(res)) {
                    return res
                }
                if (isConnectionError(res) && !connectivityProbe.isOnlineValidated()) {
                    return onOfflineFastFail()
                }
            } catch (e: CancellationException) {
                throw e
            }
            if (attempt < delaysMs.size) {
                delayFn(delaysMs[attempt])
                if (!connectivityProbe.isOnlineValidated()) {
                    return onOfflineFastFail()
                }
            }
        }
        return lastResult ?: onOfflineFastFail()
    }
}
