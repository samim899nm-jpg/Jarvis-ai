package com.example.voice

import android.util.Base64
import android.util.Log
import com.example.model.VoiceGenderProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

private const val GEMINI_TTS_TAG = "GeminiNaturalTts"
private const val GEMINI_TTS_BASE = "https://generativelanguage.googleapis.com/v1beta/models"

enum class GeminiVoicePersona(
    val voiceName: String,
    val label: String,
    val toneDescription: String,
    val gender: VoiceGenderProfile
) {
    AOEDE("Aoede", "Aoede • Warm Female", "Warm, human-like, expressive female voice", VoiceGenderProfile.FEMALE),
    KORE("Kore", "Kore • Clear Female", "Clear, confident, studio-grade female voice", VoiceGenderProfile.FEMALE),
    LEDA("Leda", "Leda • Gentle Female", "Soft, friendly, bright female voice", VoiceGenderProfile.FEMALE),
    ZEPHYR("Zephyr", "Zephyr • Crisp Female", "Crisp, modern, balanced female voice", VoiceGenderProfile.FEMALE),
    CHARON("Charon", "Charon • Deep Male", "Calm, deep, authoritative male voice", VoiceGenderProfile.MALE),
    PUCK("Puck", "Puck • Friendly Male", "Upbeat, warm, conversational male voice", VoiceGenderProfile.MALE),
    FENRIR("Fenrir", "Fenrir • Dynamic Male", "Clear, expressive, energetic male voice", VoiceGenderProfile.MALE),
    ORUS("Orus", "Orus • Steady Male", "Measured, composed, refined male voice", VoiceGenderProfile.MALE);

    companion object {
        fun fromName(name: String?): GeminiVoicePersona {
            if (name.isNullOrBlank()) return AOEDE
            return entries.firstOrNull { it.voiceName.equals(name.trim(), ignoreCase = true) } ?: AOEDE
        }

        fun forGender(gender: VoiceGenderProfile): List<GeminiVoicePersona> =
            entries.filter { it.gender == gender }

        fun defaultForGender(gender: VoiceGenderProfile): GeminiVoicePersona =
            if (gender == VoiceGenderProfile.MALE) CHARON else AOEDE
    }
}

sealed interface GeminiTtsResult {
    data class Success(
        val pcmBytes: ByteArray,
        val sampleRate: Int,
        val voiceUsed: String
    ) : GeminiTtsResult

    data class Failure(
        val message: String,
        val statusCode: Int = 0
    ) : GeminiTtsResult
}

/**
 * Generates neural speech (PCM) dynamically using discovered >= 3.0 TTS-capable Gemini models.
 * Zero hardcoded model slugs: if no eligible TTS model is discovered, callers fall back smoothly
 * to on-device Android Neural TTS.
 */
class GeminiNaturalTtsClient {

    suspend fun synthesizePcm(
        apiKeys: List<String>,
        ttsModelSlugs: List<String>,
        text: String,
        voiceName: String = GeminiVoicePersona.AOEDE.voiceName,
        startKeyIndex: Int = 0,
        timeoutMs: Int = 20_000
    ): GeminiTtsResult {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            return GeminiTtsResult.Failure("Empty speech text")
        }
        val cleanKeys = apiKeys.map { it.trim() }.filter { it.isNotBlank() }
        if (cleanKeys.isEmpty()) {
            return GeminiTtsResult.Failure("No Gemini API key available")
        }
        val cleanModels = ttsModelSlugs.map { it.trim() }.filter { it.isNotBlank() }
        if (cleanModels.isEmpty()) {
            return GeminiTtsResult.Failure("No eligible Gemini TTS model discovered — using device voice")
        }

        val resolvedVoice = GeminiVoicePersona.fromName(voiceName).voiceName
        val rotationOrder = buildKeyRotationOrder(cleanKeys.size, startKeyIndex)
        var lastError = "Gemini AI Voice unavailable"
        var lastCode = 0

        for (keyIdx in rotationOrder) {
            currentCoroutineContext().ensureActive()
            val key = cleanKeys[keyIdx]
            for (modelSlug in cleanModels) {
                currentCoroutineContext().ensureActive()
                val result = callGeminiTtsEndpoint(
                    apiKey = key,
                    modelSlug = modelSlug,
                    text = cleanText,
                    voiceName = resolvedVoice,
                    timeoutMs = timeoutMs
                )
                when (result) {
                    is GeminiTtsResult.Success -> return result
                    is GeminiTtsResult.Failure -> {
                        lastError = result.message
                        lastCode = result.statusCode
                        val canTryNextModel = result.statusCode == 404 || result.statusCode == 429 || result.statusCode >= 500 || result.statusCode == 0
                        if (!canTryNextModel) {
                            return result
                        }
                        Log.w(GEMINI_TTS_TAG, "TTS call on $modelSlug failed (${result.statusCode}), trying fallback.")
                    }
                }
            }
        }
        return GeminiTtsResult.Failure(lastError, lastCode)
    }

    private fun callGeminiTtsEndpoint(
        apiKey: String,
        modelSlug: String,
        text: String,
        voiceName: String,
        timeoutMs: Int
    ): GeminiTtsResult {
        var conn: HttpURLConnection? = null
        return try {
            val endpoint = "$GEMINI_TTS_BASE/$modelSlug:generateContent?key=$apiKey"
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = minOf(timeoutMs, 10_000)
                readTimeout = timeoutMs.coerceIn(8_000, 30_000)
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }

            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", text))
                        )
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("responseModalities", JSONArray().put("AUDIO"))
                        put(
                            "speechConfig",
                            JSONObject().put(
                                "voiceConfig",
                                JSONObject().put(
                                    "prebuiltVoiceConfig",
                                    JSONObject().put("voiceName", voiceName)
                                )
                            )
                        )
                    }
                )
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(payload.toString())
                it.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val bodyText = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (code !in 200..299) {
                val errMsg = runCatching {
                    JSONObject(bodyText).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("").ifBlank { "HTTP $code" }
                return GeminiTtsResult.Failure(errMsg, code)
            }

            val root = JSONObject(bodyText)
            val candidates = root.optJSONArray("candidates") ?: return GeminiTtsResult.Failure("No audio candidates", code)
            for (c in 0 until candidates.length()) {
                val parts = candidates.optJSONObject(c)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts") ?: continue
                for (p in 0 until parts.length()) {
                    val inlineData = parts.optJSONObject(p)?.optJSONObject("inlineData") ?: continue
                    val b64 = inlineData.optString("data")
                    if (b64.isNotBlank()) {
                        val mime = inlineData.optString("mimeType", "audio/L16;codec=pcm;rate=24000")
                        val sampleRate = parseSampleRateFromMime(mime)
                        val pcmBytes = Base64.decode(b64, Base64.DEFAULT)
                        if (pcmBytes.size > 32) {
                            return GeminiTtsResult.Success(pcmBytes, sampleRate, voiceName)
                        }
                    }
                }
            }
            GeminiTtsResult.Failure("Empty audio stream returned by Gemini TTS", code)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            GeminiTtsResult.Failure(t.localizedMessage ?: "Network error", 0)
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        fun parseSampleRateFromMime(mimeType: String): Int {
            val match = Regex("rate=(\\d+)").find(mimeType)
            return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(8000, 48000) ?: 24000
        }

        fun buildKeyRotationOrder(totalKeys: Int, startIndex: Int): List<Int> {
            if (totalKeys <= 0) return emptyList()
            val safeStart = startIndex.coerceIn(0, totalKeys - 1)
            return (0 until totalKeys).map { offset -> (safeStart + offset) % totalKeys }
        }
    }
}
