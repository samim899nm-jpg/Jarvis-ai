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
 * Checks real internet connectivity using ConnectivityManager + NetworkCapabilities,
 * requiring both NET_CAPABILITY_INTERNET and NET_CAPABILITY_VALIDATED on an active or available network.
 */
class AndroidConnectivityProbe(context: Context) : ConnectivityProbe {
    private val appContext = context.applicationContext

    override fun isOnlineValidated(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val active = cm.activeNetwork
            if (active != null && hasValidatedInternet(cm.getNetworkCapabilities(active))) {
                return true
            }
            @Suppress("DEPRECATION")
            val all = cm.allNetworks
            all.any { network ->
                hasValidatedInternet(cm.getNetworkCapabilities(network))
            }
        }.getOrDefault(false)
    }

    companion object {
        fun hasValidatedInternet(caps: NetworkCapabilities?): Boolean {
            if (caps == null) return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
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
