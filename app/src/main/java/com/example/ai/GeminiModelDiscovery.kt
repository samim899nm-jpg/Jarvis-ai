package com.example.ai

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest

private const val DISCOVERY_TAG = "GeminiDiscovery"
private const val GEMINI_MODELS_ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models"
const val MODEL_CACHE_TTL_MS = 24L * 60L * 60L * 1000L // 24 hours
val DISCOVERY_BACKOFF_DELAYS_MS = listOf(1_000L, 2_000L, 4_000L)

data class ModelDiscoveryOutcome(
    val chatModels: List<DiscoveredGeminiModel>,
    val ttsModels: List<DiscoveredGeminiModel>,
    val fromCache: Boolean,
    val errorCategory: AiErrorCategory? = null,
    val errorMessage: String? = null
)

object GeminiModelCatalogParser {

    // Match slugs starting with "gemini-<major>(.<minor>)?(.<patch>)?"
    private val VERSION_REGEX = Regex("^gemini-(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?(?:$|[-a-z0-9].*)")

    private val EXCLUDED_KEYWORDS = listOf(
        "deprecated",
        "legacy",
        "embedding",
        "aqa",
        "imagen",
        "veo",
        "lyria",
        "chirp",
        "robotics",
        "computer-use",
        "deep-research",
        "native-audio",
        "-live",
        "-image",
        "image-preview",
        "-customtools",
        "-dialog",
        "-audio",
        "nano",
        "bison",
        "alpha",
        "-exp",
        "experimental",
        "nightly",
        "canary",
        "gemini-plus",
        "gemini-lite"
    )

    private val PAID_ONLY_DESCRIPTION_MARKERS = listOf(
        "paid tier only",
        "billing required",
        "not available on free tier",
        "requires billing"
    )

    data class ParsedCatalog(
        val chatModels: List<DiscoveredGeminiModel>,
        val ttsModels: List<DiscoveredGeminiModel>
    )

    fun parseModelsResponse(rawJson: String): ParsedCatalog {
        if (rawJson.isBlank()) return ParsedCatalog(emptyList(), emptyList())
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return ParsedCatalog(emptyList(), emptyList())
        val arr = root.optJSONArray("models") ?: return ParsedCatalog(emptyList(), emptyList())

        val chatList = mutableListOf<DiscoveredGeminiModel>()
        val ttsList = mutableListOf<DiscoveredGeminiModel>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val rawName = obj.optString("name").trim()
            val slug = rawName.removePrefix("models/").trim()
            if (slug.isBlank()) continue

            val methodsArr = obj.optJSONArray("supportedGenerationMethods") ?: JSONArray()
            val supportsGenerateContent = (0 until methodsArr.length()).any { idx ->
                methodsArr.optString(idx).equals("generateContent", ignoreCase = true)
            }
            if (!supportsGenerateContent) continue

            val lowerSlug = slug.lowercase()
            val displayName = obj.optString("displayName").trim().ifBlank { slug }
            val description = obj.optString("description").trim().lowercase()

            if (!lowerSlug.startsWith("gemini-")) continue
            if (EXCLUDED_KEYWORDS.any { it in lowerSlug }) continue
            if ("deprecated" in description || "legacy" in description) continue
            if (PAID_ONLY_DESCRIPTION_MARKERS.any { it in description }) continue

            val versionMatch = VERSION_REGEX.matchEntire(lowerSlug) ?: continue
            val major = versionMatch.groupValues.getOrNull(1)?.toIntOrNull() ?: continue
            // Strict policy: exclude 2.x and older models completely
            if (major <= 2) continue

            val minor = versionMatch.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
            val patch = versionMatch.groupValues.getOrNull(3)?.toIntOrNull() ?: 0
            val isPreview = "-preview" in lowerSlug
            val isTts = "-tts" in lowerSlug
            val inputLimit = obj.optInt("inputTokenLimit", 1_048_576).coerceAtLeast(1024)
            val outputLimit = obj.optInt("outputTokenLimit", 8192).coerceAtLeast(512)

            val model = DiscoveredGeminiModel(
                slug = slug,
                displayName = displayName,
                versionMajor = major,
                versionMinor = minor,
                versionPatch = patch,
                isPreview = isPreview,
                inputTokenLimit = inputLimit,
                outputTokenLimit = outputLimit,
                isTtsCapable = isTts
            )
            if (isTts) {
                ttsList.add(model)
            } else {
                chatList.add(model)
            }
        }

        return ParsedCatalog(
            chatModels = chatList.distinctBy { it.slug }.sortedWith(MODEL_COMPARATOR),
            ttsModels = ttsList.distinctBy { it.slug }.sortedWith(MODEL_COMPARATOR)
        )
    }

    val MODEL_COMPARATOR: Comparator<DiscoveredGeminiModel> = compareByDescending<DiscoveredGeminiModel> { it.versionMajor }
        .thenByDescending { it.versionMinor }
        .thenByDescending { it.versionPatch }
        .thenBy { it.isPreview } // Stable GA before preview when versions match
        .thenBy { tierPriorityRank(it.slug) }
        .thenBy { it.slug }

    private fun tierPriorityRank(slug: String): Int {
        val lower = slug.lowercase()
        return when {
            "flash" in lower && "lite" !in lower -> 0
            "flash-lite" in lower -> 1
            "pro" in lower -> 2
            else -> 3
        }
    }

    fun encodeCachedList(models: List<DiscoveredGeminiModel>): String {
        val arr = JSONArray()
        models.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("slug", m.slug)
                    put("displayName", m.displayName)
                    put("versionMajor", m.versionMajor)
                    put("versionMinor", m.versionMinor)
                    put("versionPatch", m.versionPatch)
                    put("isPreview", m.isPreview)
                    put("inputTokenLimit", m.inputTokenLimit)
                    put("outputTokenLimit", m.outputTokenLimit)
                    put("isTtsCapable", m.isTtsCapable)
                }
            )
        }
        return arr.toString()
    }

    fun decodeCachedList(json: String): List<DiscoveredGeminiModel> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val slug = o.optString("slug").trim()
                    val lowerSlug = slug.lowercase()
                    val major = o.optInt("versionMajor", 0)
                    // Enforce > 2 rule & non-chat exclusions even when reading old cache entries
                    if (slug.isBlank() || major <= 2 || EXCLUDED_KEYWORDS.any { it in lowerSlug }) continue
                    add(
                        DiscoveredGeminiModel(
                            slug = slug,
                            displayName = o.optString("displayName").ifBlank { slug },
                            versionMajor = major,
                            versionMinor = o.optInt("versionMinor", 0),
                            versionPatch = o.optInt("versionPatch", 0),
                            isPreview = o.optBoolean("isPreview", false),
                            inputTokenLimit = o.optInt("inputTokenLimit", 1_048_576),
                            outputTokenLimit = o.optInt("outputTokenLimit", 8192),
                            isTtsCapable = o.optBoolean("isTtsCapable", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

interface ModelCacheBackend {
    fun getString(key: String): String?
    fun getLong(key: String): Long
    fun saveSnapshot(
        keyHash: String,
        fetchedAtMs: Long,
        chatJson: String,
        ttsJson: String
    )
    fun clear()
}

class SharedPrefsModelCacheBackend(context: Context) : ModelCacheBackend {
    private val prefs = context.applicationContext.getSharedPreferences(
        "jarvis_gemini_model_cache",
        Context.MODE_PRIVATE
    )

    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun getLong(key: String): Long = prefs.getLong(key, 0L)

    override fun saveSnapshot(keyHash: String, fetchedAtMs: Long, chatJson: String, ttsJson: String) {
        prefs.edit()
            .putString(KEY_FINGERPRINT, keyHash)
            .putLong(KEY_FETCHED_AT, fetchedAtMs)
            .putString(KEY_CHAT_MODELS, chatJson)
            .putString(KEY_TTS_MODELS, ttsJson)
            .commit()
    }

    override fun clear() {
        prefs.edit().clear().commit()
    }

    companion object {
        const val KEY_FINGERPRINT = "key_fingerprint"
        const val KEY_FETCHED_AT = "fetched_at_ms"
        const val KEY_CHAT_MODELS = "chat_models_json"
        const val KEY_TTS_MODELS = "tts_models_json"
    }
}

class InMemoryModelCacheBackend : ModelCacheBackend {
    private val strings = mutableMapOf<String, String>()
    private val longs = mutableMapOf<String, Long>()

    override fun getString(key: String): String? = strings[key]
    override fun getLong(key: String): Long = longs[key] ?: 0L

    override fun saveSnapshot(keyHash: String, fetchedAtMs: Long, chatJson: String, ttsJson: String) {
        strings[SharedPrefsModelCacheBackend.KEY_FINGERPRINT] = keyHash
        longs[SharedPrefsModelCacheBackend.KEY_FETCHED_AT] = fetchedAtMs
        strings[SharedPrefsModelCacheBackend.KEY_CHAT_MODELS] = chatJson
        strings[SharedPrefsModelCacheBackend.KEY_TTS_MODELS] = ttsJson
    }

    override fun clear() {
        strings.clear()
        longs.clear()
    }
}

class GeminiModelCacheStore(
    private val backend: ModelCacheBackend
) {
    constructor(context: Context) : this(SharedPrefsModelCacheBackend(context))

    fun readIfFresh(apiKey: String, nowMs: Long = System.currentTimeMillis()): Pair<List<DiscoveredGeminiModel>, List<DiscoveredGeminiModel>>? {
        val hash = fingerprint(apiKey)
        val storedHash = backend.getString(SharedPrefsModelCacheBackend.KEY_FINGERPRINT).orEmpty()
        val fetchedAt = backend.getLong(SharedPrefsModelCacheBackend.KEY_FETCHED_AT)
        if (storedHash != hash || fetchedAt <= 0L) return null
        if (nowMs - fetchedAt >= MODEL_CACHE_TTL_MS) return null
        return readLastKnownForKey(apiKey)
    }

    fun readLastKnownForKey(apiKey: String): Pair<List<DiscoveredGeminiModel>, List<DiscoveredGeminiModel>>? {
        val hash = fingerprint(apiKey)
        val storedHash = backend.getString(SharedPrefsModelCacheBackend.KEY_FINGERPRINT).orEmpty()
        if (storedHash != hash) return null
        val chat = GeminiModelCatalogParser.decodeCachedList(
            backend.getString(SharedPrefsModelCacheBackend.KEY_CHAT_MODELS).orEmpty()
        )
        val tts = GeminiModelCatalogParser.decodeCachedList(
            backend.getString(SharedPrefsModelCacheBackend.KEY_TTS_MODELS).orEmpty()
        )
        return if (chat.isEmpty() && tts.isEmpty()) null else chat to tts
    }

    fun save(
        apiKey: String,
        chatModels: List<DiscoveredGeminiModel>,
        ttsModels: List<DiscoveredGeminiModel>,
        nowMs: Long = System.currentTimeMillis()
    ) {
        backend.saveSnapshot(
            keyHash = fingerprint(apiKey),
            fetchedAtMs = nowMs,
            chatJson = GeminiModelCatalogParser.encodeCachedList(chatModels),
            ttsJson = GeminiModelCatalogParser.encodeCachedList(ttsModels)
        )
    }

    fun invalidate() {
        backend.clear()
    }

    companion object {
        fun fingerprint(apiKey: String): String {
            val clean = apiKey.trim()
            if (clean.isEmpty()) return ""
            val digest = MessageDigest.getInstance("SHA-256").digest(clean.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}

sealed interface RawModelListFetchResult {
    data class Success(val json: String) : RawModelListFetchResult
    data class Error(val category: AiErrorCategory, val message: String, val retryable: Boolean) : RawModelListFetchResult
}

fun interface ModelsEndpointFetcher {
    suspend fun fetchModelsPage(apiKey: String, pageToken: String?): RawModelListFetchResult
}

class HttpModelsEndpointFetcher(
    private val connectivityProbe: ConnectivityProbe = AlwaysOnlineProbe
) : ModelsEndpointFetcher {
    override suspend fun fetchModelsPage(apiKey: String, pageToken: String?): RawModelListFetchResult {
        var conn: HttpURLConnection? = null
        return try {
            val tokenQuery = if (!pageToken.isNullOrBlank()) "&pageToken=${java.net.URLEncoder.encode(pageToken, "UTF-8")}" else ""
            val url = URL("$GEMINI_MODELS_ENDPOINT?pageSize=100&key=$apiKey$tokenQuery")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code in 200..299) {
                RawModelListFetchResult.Success(body)
            } else {
                val (cat, msg) = DirectGeminiRestClient.classifyHttpStatus(code, body)
                RawModelListFetchResult.Error(
                    category = cat,
                    message = msg,
                    retryable = cat != AiErrorCategory.INVALID_KEY
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SocketTimeoutException) {
            RawModelListFetchResult.Error(AiErrorCategory.TIMEOUT, "Model list request timed out.", true)
        } catch (e: InterruptedIOException) {
            RawModelListFetchResult.Error(AiErrorCategory.TIMEOUT, "Model list request timed out.", true)
        } catch (e: UnknownHostException) {
            if (connectivityProbe.isOnlineValidated()) {
                RawModelListFetchResult.Error(AiErrorCategory.NETWORK_OR_SERVER, "Temporary DNS hiccup while online.", true)
            } else {
                RawModelListFetchResult.Error(AiErrorCategory.NO_INTERNET, "No internet connection. Connect to Wi-Fi or mobile data.", false)
            }
        } catch (e: ConnectException) {
            if (connectivityProbe.isOnlineValidated()) {
                RawModelListFetchResult.Error(AiErrorCategory.NETWORK_OR_SERVER, "Temporary server connection issue while online.", true)
            } else {
                RawModelListFetchResult.Error(AiErrorCategory.NO_INTERNET, "Cannot reach Google Gemini servers. Check internet connection.", false)
            }
        } catch (e: NoRouteToHostException) {
            if (connectivityProbe.isOnlineValidated()) {
                RawModelListFetchResult.Error(AiErrorCategory.NETWORK_OR_SERVER, "Temporary routing error while online.", true)
            } else {
                RawModelListFetchResult.Error(AiErrorCategory.NO_INTERNET, "No route to internet. Check network connectivity.", false)
            }
        } catch (e: Exception) {
            RawModelListFetchResult.Error(
                category = AiErrorCategory.NETWORK_OR_SERVER,
                message = "Unable to list Gemini models (${e.javaClass.simpleName}).",
                retryable = true
            )
        } finally {
            conn?.disconnect()
        }
    }
}

class GeminiModelCatalogEngine(
    private val cacheStore: GeminiModelCacheStore,
    private val fetcher: ModelsEndpointFetcher = HttpModelsEndpointFetcher(),
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val connectivityProbe: ConnectivityProbe = AlwaysOnlineProbe
) {

    fun clearCache() {
        cacheStore.invalidate()
    }

    fun getCachedChatModels(apiKey: String): List<DiscoveredGeminiModel> =
        cacheStore.readLastKnownForKey(apiKey)?.first.orEmpty()

    fun getCachedTtsModels(apiKey: String): List<DiscoveredGeminiModel> =
        cacheStore.readLastKnownForKey(apiKey)?.second.orEmpty()

    fun updateCachedChatOrder(apiKey: String, reorderedChatModels: List<DiscoveredGeminiModel>) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank() || reorderedChatModels.isEmpty()) return
        val existingTts = cacheStore.readLastKnownForKey(cleanKey)?.second.orEmpty()
        cacheStore.save(cleanKey, reorderedChatModels.distinctBy { it.slug }, existingTts, nowProvider())
    }

    suspend fun getOrDiscoverModels(
        apiKey: String,
        forceRefresh: Boolean = false
    ): ModelDiscoveryOutcome {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return ModelDiscoveryOutcome(
                chatModels = emptyList(),
                ttsModels = emptyList(),
                fromCache = false,
                errorCategory = AiErrorCategory.INVALID_KEY,
                errorMessage = "Please enter your Google Gemini API key."
            )
        }

        if (!forceRefresh) {
            cacheStore.readIfFresh(cleanKey, nowProvider())?.let { (cachedChat, cachedTts) ->
                if (cachedChat.isNotEmpty()) {
                    return ModelDiscoveryOutcome(cachedChat, cachedTts, fromCache = true)
                }
            }
        }

        if (!connectivityProbe.isOnlineValidated()) {
            val cached = cacheStore.readLastKnownForKey(cleanKey)
            if (cached != null && cached.first.isNotEmpty()) {
                return ModelDiscoveryOutcome(cached.first, cached.second, fromCache = true)
            }
            return ModelDiscoveryOutcome(
                chatModels = emptyList(),
                ttsModels = emptyList(),
                fromCache = false,
                errorCategory = AiErrorCategory.NO_INTERNET,
                errorMessage = "No validated internet connection. Connect to Wi-Fi or mobile data."
            )
        }

        var lastErrCat: AiErrorCategory = AiErrorCategory.NETWORK_OR_SERVER
        var lastErrMsg = "Failed to fetch Gemini models."

        for (attempt in 0..DISCOVERY_BACKOFF_DELAYS_MS.size) {
            val allPagesChat = mutableListOf<DiscoveredGeminiModel>()
            val allPagesTts = mutableListOf<DiscoveredGeminiModel>()
            var pageToken: String? = null
            var pagesRead = 0
            var pageSuccess = false

            while (pagesRead < 3) {
                when (val res = fetcher.fetchModelsPage(cleanKey, pageToken)) {
                    is RawModelListFetchResult.Success -> {
                        val parsed = GeminiModelCatalogParser.parseModelsResponse(res.json)
                        allPagesChat.addAll(parsed.chatModels)
                        allPagesTts.addAll(parsed.ttsModels)
                        pageToken = runCatching {
                            JSONObject(res.json).optString("nextPageToken").takeIf { it.isNotBlank() }
                        }.getOrNull()
                        pagesRead++
                        if (pageToken == null) {
                            pageSuccess = true
                            break
                        }
                    }
                    is RawModelListFetchResult.Error -> {
                        lastErrCat = res.category
                        lastErrMsg = res.message
                        if (!res.retryable) {
                            Log.w(DISCOVERY_TAG, "Model discovery aborted non-retryably: ${res.category}")
                            return ModelDiscoveryOutcome(
                                chatModels = emptyList(),
                                ttsModels = emptyList(),
                                fromCache = false,
                                errorCategory = res.category,
                                errorMessage = res.message
                            )
                        }
                        break
                    }
                }
            }

            if (pageSuccess) {
                val sortedChat = allPagesChat.distinctBy { it.slug }
                    .sortedWith(GeminiModelCatalogParser.MODEL_COMPARATOR)
                val sortedTts = allPagesTts.distinctBy { it.slug }
                    .sortedWith(GeminiModelCatalogParser.MODEL_COMPARATOR)
                if (sortedChat.isEmpty()) {
                    return ModelDiscoveryOutcome(
                        chatModels = emptyList(),
                        ttsModels = sortedTts,
                        fromCache = false,
                        errorCategory = AiErrorCategory.MODEL_UNAVAILABLE,
                        errorMessage = "No eligible Gemini 3+ free-tier chat models were returned for this API key."
                    )
                }
                cacheStore.save(cleanKey, sortedChat, sortedTts, nowProvider())
                return ModelDiscoveryOutcome(sortedChat, sortedTts, fromCache = false)
            }

            if (attempt < DISCOVERY_BACKOFF_DELAYS_MS.size) {
                delayFn(DISCOVERY_BACKOFF_DELAYS_MS[attempt])
            }
        }

        // Backoff exhausted: use last cached list if available
        val stale = cacheStore.readLastKnownForKey(cleanKey)
        if (stale != null && stale.first.isNotEmpty()) {
            return ModelDiscoveryOutcome(
                chatModels = stale.first,
                ttsModels = stale.second,
                fromCache = true,
                errorCategory = null,
                errorMessage = null
            )
        }

        return ModelDiscoveryOutcome(
            chatModels = emptyList(),
            ttsModels = emptyList(),
            fromCache = false,
            errorCategory = lastErrCat,
            errorMessage = lastErrMsg
        )
    }
}
